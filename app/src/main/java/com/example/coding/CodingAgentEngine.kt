package com.example.coding

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.core.AppUpdateManager
import com.example.core.EvolutionProposal
import com.example.core.ProposedFileChange
import com.example.core.SecureTokenStore
import com.example.core.SelfEvolutionManager
import com.example.core.SelfEvolutionState
import com.example.data.JarvisSettings
import com.example.engine.ConversationTurn
import com.example.engine.ExternalAiInferenceEngine
import com.example.engine.ExternalAiRepository
import com.example.engine.GeminiInferenceEngine
import com.example.engine.InferenceStreamEvent
import com.example.engine.OllamaInferenceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "CodingAgentEngine"
private const val MAX_AGENT_STEPS = 5
private const val MAX_FILE_READ_CHARS = 14_000
private val SAFE_PROJECT_NAME = Regex("^[a-zA-Z0-9_-]{2,40}$")
private val SAFE_REL_PATH = Regex("^[a-zA-Z0-9_./-]{1,140}$")

/**
 * Motor agêntico estilo ClaudeCode / OpenAI Codex:
 * - Executa loops multi-etapa (Listar → Ler → Buscar → Propor Diff → Aplicar / Criar PR)
 * - Opera em Workspace Local real (sandbox em filesDir/jarvis_workspaces) com Undo
 *   OU diretamente em Repositórios GitHub reais com criação de Pull Request.
 * - Compatível com Claude, OpenAI, DeepSeek, OpenRouter, Groq, Gemini Cloud e Ollama Local.
 */
class CodingAgentEngine(
    context: Context,
    private val externalAiRepository: ExternalAiRepository,
    private val externalAiEngine: ExternalAiInferenceEngine,
    private val geminiEngine: GeminiInferenceEngine,
    private val ollamaEngine: OllamaInferenceEngine,
    private val tokenStore: SecureTokenStore,
    private val appUpdateManager: AppUpdateManager,
    private val selfEvolutionManager: SelfEvolutionManager
) {
    private val workspacesRoot = File(context.applicationContext.filesDir, "jarvis_workspaces").apply {
        mkdirs()
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(CodingSessionState())
    val state: StateFlow<CodingSessionState> = _state.asStateFlow()

    // Snapshot for single-step undo on local workspace
    private val lastLocalBackup = mutableMapOf<String, String?>()

    init {
        ensureDefaultWorkspaceSeeded()
        refreshLocalWorkspace()
    }

    fun setWorkspaceMode(mode: CodingWorkspaceMode) {
        _state.update {
            it.copy(
                workspaceMode = mode,
                errorMessage = null,
                lastPrUrl = null
            )
        }
        if (mode == CodingWorkspaceMode.LOCAL) {
            refreshLocalWorkspace()
        }
    }

    fun setEngineChoice(choice: CodingEngineChoice) {
        _state.update { it.copy(engineChoice = choice, errorMessage = null) }
    }

    fun setAutoApply(enabled: Boolean) {
        _state.update { it.copy(autoApply = enabled) }
    }

    fun clearSession() {
        _state.update {
            it.copy(
                steps = emptyList(),
                pendingPatches = emptyList(),
                errorMessage = null,
                lastPrUrl = null,
                activeStatus = "Pronto para codar"
            )
        }
    }

    fun createOrSelectLocalProject(rawName: String) {
        val clean = rawName.trim().replace(Regex("[^a-zA-Z0-9_-]"), "-").take(36)
        if (!SAFE_PROJECT_NAME.matches(clean)) return
        val dir = File(workspacesRoot, clean)
        if (!dir.exists()) {
            dir.mkdirs()
            File(dir, "README.md").writeText("# $clean\n\nWorkspace criado pelo Jarvis Code Studio.\n")
        }
        _state.update { it.copy(projectName = clean, selectedFilePath = null, selectedFileContent = "") }
        refreshLocalWorkspace()
    }

    fun createOrUpdateLocalFile(relativePath: String, content: String): Result<String> {
        val cleanPath = sanitizeRelativePath(relativePath)
            ?: return Result.failure(IllegalArgumentException("Caminho de arquivo inválido: $relativePath"))
        val projectDir = currentProjectDir()
        val target = File(projectDir, cleanPath).canonicalFile
        if (!target.path.startsWith(projectDir.canonicalPath)) {
            return Result.failure(SecurityException("Caminho fora do workspace permitido."))
        }
        target.parentFile?.mkdirs()
        target.writeText(content)
        refreshLocalWorkspace(selectPath = cleanPath)
        return Result.success(cleanPath)
    }

    fun openLocalFile(relativePath: String) {
        val cleanPath = sanitizeRelativePath(relativePath) ?: return
        val projectDir = currentProjectDir()
        val target = File(projectDir, cleanPath).canonicalFile
        if (!target.path.startsWith(projectDir.canonicalPath) || !target.exists()) return
        val content = runCatching { target.readText().take(MAX_FILE_READ_CHARS) }.getOrDefault("")
        _state.update {
            it.copy(
                selectedFilePath = cleanPath,
                selectedFileContent = content
            )
        }
    }

    fun deleteLocalFile(relativePath: String) {
        val cleanPath = sanitizeRelativePath(relativePath) ?: return
        val projectDir = currentProjectDir()
        val target = File(projectDir, cleanPath).canonicalFile
        if (target.path.startsWith(projectDir.canonicalPath) && target.isFile) {
            target.delete()
            refreshLocalWorkspace()
        }
    }

    suspend fun refreshGitHubWorkspace(rawRepo: String) = withContext(Dispatchers.IO) {
        val repoSlug = appUpdateManager.normalizeGitHubRepo(rawRepo)
        val token = tokenStore.getGitHubToken()
        if (repoSlug.isBlank() || token.isNullOrBlank()) {
            _state.update {
                it.copy(
                    errorMessage = "Configure o repositório GitHub (Motores) e o GitHub Token para navegar arquivos remotos."
                )
            }
            return@withContext
        }
        runCatching {
            _state.update { it.copy(activeStatus = "Listando arquivos de $repoSlug…", errorMessage = null) }
            val repoMeta = githubGetJson("https://api.github.com/repos/$repoSlug", token)
            val branch = repoMeta.optString("default_branch", "main").ifBlank { "main" }
            val treeJson = githubGetJson("https://api.github.com/repos/$repoSlug/git/trees/$branch?recursive=1", token)
            val arr = treeJson.optJSONArray("tree") ?: JSONArray()
            val files = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.optString("type") == "blob") {
                    val p = item.optString("path")
                    if (selfEvolutionManager.isSafeSourcePath(p)) {
                        files.add(p)
                    }
                }
            }
            _state.update {
                it.copy(
                    files = files.take(120),
                    activeStatus = "${files.size} arquivos mapeados em $repoSlug ($branch)",
                    errorMessage = null
                )
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    errorMessage = err.localizedMessage ?: "Falha ao listar arquivos do GitHub.",
                    activeStatus = "Erro ao conectar ao GitHub"
                )
            }
        }
    }

    /**
     * Executa o loop autônomo estilo ClaudeCode / Codex:
     * planeja -> lê arquivos -> busca símbolos -> gera diffs unificados -> aplica ou aguarda aprovação.
     */
    suspend fun runCodingTask(
        userTask: String,
        settings: JarvisSettings
    ) = withContext(Dispatchers.IO) {
        val task = userTask.trim()
        if (task.isBlank()) return@withContext

        val currentMode = _state.value.workspaceMode
        val engineChoice = _state.value.engineChoice
        val autoApply = _state.value.autoApply

        _state.update {
            it.copy(
                isRunning = true,
                errorMessage = null,
                lastPrUrl = null,
                pendingPatches = emptyList(),
                steps = listOf(
                    CodingStep(
                        id = newId(),
                        kind = CodingStepKind.THINKING,
                        title = "Iniciando tarefa no ${currentMode.label}",
                        detail = task
                    )
                ),
                activeStatus = "Analisando projeto e planejando…"
            )
        }

        try {
            val repoSlug = appUpdateManager.normalizeGitHubRepo(settings.githubRepo)
            val ghToken = tokenStore.getGitHubToken()
            var ghBranch = "main"

            if (currentMode == CodingWorkspaceMode.GITHUB) {
                if (repoSlug.isBlank() || ghToken.isNullOrBlank()) {
                    throw IllegalStateException("Configure o repositório GitHub e o Token antes de rodar o modo GitHub.")
                }
                val meta = githubGetJson("https://api.github.com/repos/$repoSlug", ghToken)
                ghBranch = meta.optString("default_branch", "main").ifBlank { "main" }
                if (_state.value.files.isEmpty()) {
                    refreshGitHubWorkspace(repoSlug)
                }
            } else {
                refreshLocalWorkspace()
            }

            val initialFiles = _state.value.files
            val systemPrompt = buildCodingAgentSystemPrompt(currentMode, initialFiles)
            val history = mutableListOf<ConversationTurn>()
            var nextPrompt = buildString {
                append("Tarefa solicitada pelo usuário:\n$task\n\n")
                append("Arquivos atuais no workspace (${initialFiles.size}):\n")
                initialFiles.take(40).forEach { append("- $it\n") }
                append("\nComece inspecionando os arquivos necessários com [[TOOL:READ_FILE|caminho]] ou proponha diretamente os patches com [[TOOL:WRITE_FILE|caminho|resumo]]...[[END_FILE]] e finalize com [[TOOL:DONE|resumo]].")
            }

            val proposedPatches = linkedMapOf<String, ProposedFilePatch>()

            for (stepIdx in 1..MAX_AGENT_STEPS) {
                _state.update { it.copy(activeStatus = "Etapa $stepIdx/$MAX_AGENT_STEPS — raciocinando (${engineChoice.label})…") }

                val modelOutput = callSelectedCodingLlm(
                    choice = engineChoice,
                    settings = settings,
                    systemPrompt = systemPrompt,
                    userPrompt = nextPrompt,
                    history = history
                ).getOrThrow()

                history.add(ConversationTurn("user", nextPrompt))
                history.add(ConversationTurn("assistant", modelOutput))

                val actions = CodingDiffUtil.parseToolActions(modelOutput)
                if (actions.isEmpty()) {
                    appendStep(
                        CodingStepKind.COMPLETED,
                        "Resposta do agente",
                        modelOutput.take(600)
                    )
                    break
                }

                val toolFeedback = StringBuilder()
                var finished = false

                for (action in actions) {
                    when (action) {
                        CodingToolAction.ListFiles -> {
                            appendStep(CodingStepKind.TOOL_CALL, "LIST_FILES", "Listando arquivos do workspace")
                            val filesNow = if (currentMode == CodingWorkspaceMode.LOCAL) {
                                listLocalFiles()
                            } else {
                                _state.value.files
                            }
                            val listing = filesNow.take(80).joinToString("\n")
                            appendStep(CodingStepKind.TOOL_RESULT, "${filesNow.size} arquivo(s)", filesNow.take(8).joinToString(", "))
                            toolFeedback.append("Resultado LIST_FILES:\n$listing\n\n")
                        }

                        is CodingToolAction.ReadFile -> {
                            appendStep(CodingStepKind.TOOL_CALL, "READ_FILE", action.path)
                            val content = readFileFromActiveWorkspace(currentMode, action.path, repoSlug, ghBranch, ghToken)
                            if (content != null) {
                                appendStep(CodingStepKind.TOOL_RESULT, "Lido: ${action.path}", "${content.lines().size} linhas")
                                toolFeedback.append("--- CONTEÚDO ${action.path} ---\n$content\n--- FIM ---\n\n")
                            } else {
                                appendStep(CodingStepKind.TOOL_RESULT, "Arquivo não encontrado", action.path)
                                toolFeedback.append("Arquivo não encontrado: ${action.path}\n\n")
                            }
                        }

                        is CodingToolAction.SearchCode -> {
                            appendStep(CodingStepKind.TOOL_CALL, "SEARCH", action.query)
                            val matches = searchInLocalWorkspace(action.query)
                            appendStep(CodingStepKind.TOOL_RESULT, "Busca por \"${action.query}\"", "${matches.size} ocorrência(s)")
                            toolFeedback.append("Resultados da busca \"${action.query}\":\n${matches.take(20).joinToString("\n")}\n\n")
                        }

                        is CodingToolAction.WriteFile -> {
                            val cleanPath = sanitizeRelativePath(action.path)
                            if (cleanPath == null) {
                                appendStep(CodingStepKind.ERROR, "Caminho bloqueado", action.path)
                                toolFeedback.append("Caminho inválido ou inseguro: ${action.path}\n")
                                continue
                            }
                            if (currentMode == CodingWorkspaceMode.GITHUB && !selfEvolutionManager.isSafeSourcePath(cleanPath)) {
                                appendStep(CodingStepKind.ERROR, "Caminho protegido", cleanPath)
                                toolFeedback.append("Caminho bloqueado pela política de segurança GitHub: $cleanPath\n")
                                continue
                            }
                            val original = readFileFromActiveWorkspace(currentMode, cleanPath, repoSlug, ghBranch, ghToken).orEmpty()
                            val diff = CodingDiffUtil.generateUnifiedDiff(cleanPath, original, action.content)
                            val patch = ProposedFilePatch(
                                path = cleanPath,
                                summary = action.summary,
                                originalContent = original,
                                updatedContent = action.content,
                                unifiedDiff = diff.diffText,
                                addedLines = diff.addedLines,
                                removedLines = diff.removedLines,
                                isNewFile = original.isEmpty(),
                                applied = false
                            )
                            proposedPatches[cleanPath] = patch
                            appendStep(
                                CodingStepKind.DIFF_PROPOSED,
                                "Diff pronto: $cleanPath (+${diff.addedLines} / -${diff.removedLines})",
                                action.summary
                            )
                            toolFeedback.append("Patch registrado para $cleanPath (+${diff.addedLines}/-${diff.removedLines}).\n")
                        }

                        is CodingToolAction.Finish -> {
                            appendStep(
                                CodingStepKind.COMPLETED,
                                "Concluído",
                                action.summary.ifBlank { "Alterações prontas para revisão." }
                            )
                            finished = true
                        }
                    }
                }

                _state.update { it.copy(pendingPatches = proposedPatches.values.toList()) }

                if (finished || proposedPatches.isNotEmpty() && actions.none { it is CodingToolAction.ReadFile || it is CodingToolAction.SearchCode || it is CodingToolAction.ListFiles }) {
                    break
                }
                nextPrompt = toolFeedback.toString().ifBlank { "Continue e finalize com [[TOOL:DONE|resumo]]." }
            }

            if (autoApply && currentMode == CodingWorkspaceMode.LOCAL && proposedPatches.isNotEmpty()) {
                applyPendingLocalPatches()
            }

            _state.update {
                it.copy(
                    isRunning = false,
                    activeStatus = if (proposedPatches.isNotEmpty()) {
                        "${proposedPatches.size} diff(s) prontos para revisar"
                    } else {
                        "Execução concluída"
                    }
                )
            }
        } catch (e: CancellationException) {
            _state.update { it.copy(isRunning = false, activeStatus = "Cancelado") }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Coding task failed", e)
            val msg = e.localizedMessage ?: "Erro durante a execução do agente de código."
            appendStep(CodingStepKind.ERROR, "Falha na execução", msg)
            _state.update {
                it.copy(
                    isRunning = false,
                    errorMessage = msg,
                    activeStatus = "Erro na tarefa"
                )
            }
        }
    }

    fun applyPendingLocalPatches(): Result<Int> {
        val patches = _state.value.pendingPatches
        if (patches.isEmpty()) return Result.success(0)
        val projectDir = currentProjectDir()
        lastLocalBackup.clear()

        var appliedCount = 0
        val updatedList = patches.map { patch ->
            val target = File(projectDir, patch.path).canonicalFile
            if (!target.path.startsWith(projectDir.canonicalPath)) return@map patch
            lastLocalBackup[patch.path] = if (target.exists()) target.readText() else null
            target.parentFile?.mkdirs()
            target.writeText(patch.updatedContent)
            appliedCount++
            patch.copy(applied = true)
        }

        appendStep(
            CodingStepKind.APPLIED,
            "$appliedCount arquivo(s) aplicados no workspace",
            updatedList.joinToString(", ") { it.path }
        )
        _state.update {
            it.copy(
                pendingPatches = updatedList,
                canUndoLastApply = lastLocalBackup.isNotEmpty(),
                activeStatus = "$appliedCount patch(es) aplicados com sucesso"
            )
        }
        refreshLocalWorkspace(selectPath = updatedList.firstOrNull()?.path)
        return Result.success(appliedCount)
    }

    fun undoLastLocalApply(): Boolean {
        if (lastLocalBackup.isEmpty()) return false
        val projectDir = currentProjectDir()
        lastLocalBackup.forEach { (relPath, previousContent) ->
            val target = File(projectDir, relPath).canonicalFile
            if (!target.path.startsWith(projectDir.canonicalPath)) return@forEach
            if (previousContent == null) {
                target.delete()
            } else {
                target.parentFile?.mkdirs()
                target.writeText(previousContent)
            }
        }
        lastLocalBackup.clear()
        appendStep(CodingStepKind.APPLIED, "Alterações revertidas", "Workspace restaurado ao estado anterior.")
        _state.update {
            it.copy(
                canUndoLastApply = false,
                pendingPatches = it.pendingPatches.map { p -> p.copy(applied = false) },
                activeStatus = "Última aplicação revertida"
            )
        }
        refreshLocalWorkspace()
        return true
    }

    suspend fun publishPendingPatchesAsGitHubPr(
        rawGitHubRepo: String,
        prTitle: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val patches = _state.value.pendingPatches
        if (patches.isEmpty()) return@withContext Result.failure(IllegalStateException("Nenhum diff pendente para abrir PR."))
        val repoSlug = appUpdateManager.normalizeGitHubRepo(rawGitHubRepo)
        val token = tokenStore.getGitHubToken()
        if (repoSlug.isBlank() || token.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Configure o repositório GitHub e o Token antes de publicar o PR."))
        }
        _state.update { it.copy(isRunning = true, activeStatus = "Criando branch e Pull Request no GitHub…") }
        val repoMeta = runCatching { githubGetJson("https://api.github.com/repos/$repoSlug", token) }.getOrNull()
        val baseBranch = repoMeta?.optString("default_branch", "main")?.ifBlank { "main" } ?: "main"
        val proposal = EvolutionProposal(
            repoSlug = repoSlug,
            baseBranch = baseBranch,
            featureBranch = "jarvis/code-${System.currentTimeMillis() / 1000}",
            prTitle = prTitle.trim().ifBlank { "Jarvis Code Studio: atualização automatizada" }.take(90),
            commitMessage = "feat: ${prTitle.trim().ifBlank { "alterações via Jarvis Code Studio" }.take(90)}",
            summary = patches.joinToString("\n") { "- `${it.path}`: ${it.summary} (+${it.addedLines}/-${it.removedLines})" },
            fileChanges = patches.map {
                ProposedFileChange(
                    path = it.path,
                    changeSummary = it.summary,
                    updatedContent = it.updatedContent
                )
            }
        )
        return@withContext when (val res = selfEvolutionManager.approveAndCreatePullRequest(proposal)) {
            is SelfEvolutionState.PullRequestCreated -> {
                appendStep(CodingStepKind.APPLIED, "PR #${res.prNumber} criado no GitHub", res.prUrl)
                _state.update {
                    it.copy(
                        isRunning = false,
                        lastPrUrl = res.prUrl,
                        pendingPatches = it.pendingPatches.map { p -> p.copy(applied = true) },
                        activeStatus = "PR #${res.prNumber} publicado!"
                    )
                }
                Result.success(res.prUrl)
            }

            is SelfEvolutionState.Error -> {
                _state.update { it.copy(isRunning = false, errorMessage = res.message, activeStatus = "Falha ao abrir PR") }
                Result.failure(IllegalStateException(res.message))
            }

            else -> {
                _state.update { it.copy(isRunning = false) }
                Result.failure(IllegalStateException("Estado inesperado ao abrir PR."))
            }
        }
    }

    private suspend fun callSelectedCodingLlm(
        choice: CodingEngineChoice,
        settings: JarvisSettings,
        systemPrompt: String,
        userPrompt: String,
        history: List<ConversationTurn>
    ): Result<String> {
        return when (choice) {
            CodingEngineChoice.ACTIVE_EXTERNAL -> {
                val provider = externalAiRepository.getActiveProvider()
                    ?: return Result.failure(IllegalStateException("Nenhuma API externa ativa (Claude/OpenAI). Configure em Motores → APIs Externas."))
                val key = externalAiRepository.getApiKey(provider.id).orEmpty()
                externalAiEngine.completeOnce(
                    provider = provider,
                    apiKey = key,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    history = history,
                    temperature = 0.2f,
                    maxTokens = 4096
                )
            }

            CodingEngineChoice.GEMINI -> {
                val sb = StringBuilder()
                var errMsg: String? = null
                geminiEngine.streamResponse(
                    prompt = userPrompt,
                    history = history,
                    memories = emptyList(),
                    settings = settings.copy(systemPrompt = systemPrompt, temperature = 0.2f),
                    selfAwarenessContext = ""
                ).collect { event ->
                    when (event) {
                        is InferenceStreamEvent.Chunk -> Unit
                        is InferenceStreamEvent.Completed -> sb.append(event.fullText)
                        is InferenceStreamEvent.Error -> errMsg = event.message
                    }
                }
                if (errMsg != null) Result.failure(IllegalStateException(errMsg))
                else Result.success(sb.toString())
            }

            CodingEngineChoice.OLLAMA -> {
                val sb = StringBuilder()
                var errMsg: String? = null
                ollamaEngine.streamChat(
                    prompt = userPrompt,
                    history = history,
                    memories = emptyList(),
                    settings = settings.copy(systemPrompt = systemPrompt, temperature = 0.2f),
                    selfAwarenessContext = ""
                ).collect { event ->
                    when (event) {
                        is InferenceStreamEvent.Chunk -> Unit
                        is InferenceStreamEvent.Completed -> sb.append(event.fullText)
                        is InferenceStreamEvent.Error -> errMsg = event.message
                    }
                }
                if (errMsg != null) Result.failure(IllegalStateException(errMsg))
                else Result.success(sb.toString())
            }
        }
    }

    private fun readFileFromActiveWorkspace(
        mode: CodingWorkspaceMode,
        path: String,
        repoSlug: String,
        branch: String,
        ghToken: String?
    ): String? {
        val clean = sanitizeRelativePath(path) ?: return null
        return if (mode == CodingWorkspaceMode.LOCAL) {
            val projectDir = currentProjectDir()
            val target = File(projectDir, clean).canonicalFile
            if (target.path.startsWith(projectDir.canonicalPath) && target.isFile) {
                runCatching { target.readText().take(MAX_FILE_READ_CHARS) }.getOrNull()
            } else null
        } else {
            if (ghToken.isNullOrBlank()) return null
            runCatching {
                val obj = githubGetJson("https://api.github.com/repos/$repoSlug/contents/$clean?ref=$branch", ghToken)
                val b64 = obj.optString("content", "").replace("\n", "")
                if (b64.isBlank()) null
                else String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).take(MAX_FILE_READ_CHARS)
            }.getOrNull()
        }
    }

    private fun searchInLocalWorkspace(query: String): List<String> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val projectDir = currentProjectDir()
        val results = mutableListOf<String>()
        listLocalFiles().forEach { rel ->
            val file = File(projectDir, rel)
            runCatching {
                file.readLines().forEachIndexed { idx, line ->
                    if (line.contains(q, ignoreCase = true) && results.size < 30) {
                        results.add("$rel:${idx + 1}: ${line.trim().take(120)}")
                    }
                }
            }
        }
        return results
    }

    private fun ensureDefaultWorkspaceSeeded() {
        val defaultDir = File(workspacesRoot, "jarvis-sandbox")
        if (!defaultDir.exists()) {
            defaultDir.mkdirs()
            File(defaultDir, "README.md").writeText(
                "# Jarvis Code Sandbox\n\nProjeto local para prototipar, refatorar e gerar diffs com o Jarvis Code (estilo ClaudeCode & Codex).\n"
            )
            File(defaultDir, "Main.kt").writeText(
                """
                fun main() {
                    println("Olá do Jarvis Code Studio!")
                }
                """.trimIndent() + "\n"
            )
        }
    }

    private fun refreshLocalWorkspace(selectPath: String? = null) {
        val projects = workspacesRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
            .ifEmpty { listOf("jarvis-sandbox") }
        val files = listLocalFiles()
        val chosenPath = selectPath?.takeIf { it in files }
            ?: _state.value.selectedFilePath?.takeIf { it in files }
            ?: files.firstOrNull()
        val content = chosenPath?.let { path ->
            runCatching { File(currentProjectDir(), path).readText().take(MAX_FILE_READ_CHARS) }.getOrDefault("")
        }.orEmpty()
        _state.update {
            it.copy(
                availableProjects = projects,
                files = files,
                selectedFilePath = chosenPath,
                selectedFileContent = content
            )
        }
    }

    private fun currentProjectDir(): File {
        val name = _state.value.projectName.ifBlank { "jarvis-sandbox" }
        return File(workspacesRoot, name).apply { mkdirs() }
    }

    private fun listLocalFiles(): List<String> {
        val dir = currentProjectDir()
        return dir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(dir).path.replace("\\", "/") }
            .sorted()
            .toList()
    }

    private fun sanitizeRelativePath(raw: String): String? {
        val clean = raw.trim().removePrefix("./").removePrefix("/")
        if (clean.isBlank() || clean.contains("..") || clean.contains("\\")) return null
        if (!SAFE_REL_PATH.matches(clean)) return null
        return clean
    }

    private fun appendStep(kind: CodingStepKind, title: String, detail: String) {
        _state.update {
            it.copy(steps = it.steps + CodingStep(id = newId(), kind = kind, title = title, detail = detail))
        }
    }

    private fun githubGetJson(url: String, token: String): JSONObject {
        require(url.startsWith("https://api.github.com/")) { "Endpoint GitHub inválido." }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "A.O.Jarvis-CodeStudio")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("GitHub HTTP ${resp.code}: ${body.take(180)}")
            }
            return if (body.isBlank()) JSONObject() else JSONObject(body)
        }
    }

    private fun buildCodingAgentSystemPrompt(
        mode: CodingWorkspaceMode,
        files: List<String>
    ): String = buildString {
        append("Você é o Jarvis Code, um agente autônomo de programação estilo ClaudeCode e Codex.\n")
        append("Workspace ativo: ${mode.label} (${files.size} arquivos).\n")
        append("Você pode chamar ferramentas usando EXATAMENTE estas tags em sua resposta:\n")
        append("- [[TOOL:LIST_FILES]] -> lista arquivos do workspace\n")
        append("- [[TOOL:READ_FILE|caminho/arquivo]] -> lê o conteúdo atual de um arquivo\n")
        append("- [[TOOL:SEARCH|termo]] -> busca texto no workspace local\n")
        append("- [[TOOL:WRITE_FILE|caminho/arquivo|resumo curto da mudança]]\n<conteúdo completo do arquivo sem cercas markdown>\n[[END_FILE]]\n")
        append("- [[TOOL:DONE|resumo final em português do que foi alterado]]\n\n")
        append("Regras:\n")
        append("1. Antes de editar um arquivo existente, leia-o com [[TOOL:READ_FILE|...]] se ainda não conhece o conteúdo.\n")
        append("2. Sempre forneça o conteúdo COMPLETO e compilável dentro de [[TOOL:WRITE_FILE|...]]...[[END_FILE]].\n")
        append("3. Após propor as edições, encerre com [[TOOL:DONE|resumo]].\n")
    }

    private fun newId(): String = UUID.randomUUID().toString().take(8)
}
