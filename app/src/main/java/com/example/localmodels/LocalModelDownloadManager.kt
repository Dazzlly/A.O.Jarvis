package com.example.localmodels

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.engine.ExternalAiEndpointResolver
import com.example.engine.NetworkEngineManager
import com.example.engine.OllamaInferenceEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "LocalModelDownloadMgr"
private const val PREFS_LOCAL_MODELS = "jarvis_local_models_prefs"
private const val KEY_CUSTOM_MODELS = "custom_models_json"
private const val KEY_DOWNLOADED_FILES = "downloaded_files_json"
private const val MODELS_DIR_NAME = "local_models"

/**
 * Gerenciador real de modelos locais/offline:
 * 1) Baixa modelos diretamente no servidor Ollama (Local no aparelho ou PC LAN) via `POST /api/pull`.
 * 2) Baixa arquivos de peso offline (`.gguf` / `.litertlm` / `.task`) via HTTPS para armazenamento privado do app.
 * 3) Permite cadastrar modelos personalizados (tag Ollama ou URL direta) e oferece definir como padrão após o download.
 * 4) Lê a RAM real do dispositivo (`ActivityManager.MemoryInfo`) para indicar compatibilidade.
 */
class LocalModelDownloadManager(
    context: Context,
    private val ollamaEngine: OllamaInferenceEngine,
    private val networkEngineManager: NetworkEngineManager
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_LOCAL_MODELS, Context.MODE_PRIVATE)
    private val modelsDir = File(appContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val moshi = Moshi.Builder().build()
    private val mapListAdapter = moshi.adapter<List<Map<String, Any?>>>(
        Types.newParameterizedType(
            List::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _customModels = MutableStateFlow<List<LocalModelSpec>>(emptyList())
    val customModels: StateFlow<List<LocalModelSpec>> = _customModels.asStateFlow()

    private val _downloadedFiles = MutableStateFlow<List<DownloadedLocalModelFile>>(emptyList())
    val downloadedFiles: StateFlow<List<DownloadedLocalModelFile>> = _downloadedFiles.asStateFlow()

    private val _activeDownload = MutableStateFlow<ActiveLocalModelDownload?>(null)
    val activeDownload: StateFlow<ActiveLocalModelDownload?> = _activeDownload.asStateFlow()

    private val _pendingDefaultModelPrompt = MutableStateFlow<LocalModelSpec?>(null)
    val pendingDefaultModelPrompt: StateFlow<LocalModelSpec?> = _pendingDefaultModelPrompt.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _deviceRam = MutableStateFlow(readDeviceRamSnapshot())
    val deviceRam: StateFlow<DeviceRamSnapshot> = _deviceRam.asStateFlow()

    private val _freeStorageBytes = MutableStateFlow(modelsDir.usableSpace)
    val freeStorageBytes: StateFlow<Long> = _freeStorageBytes.asStateFlow()

    private val _lastModelTestResult = MutableStateFlow<com.example.engine.OllamaModelTestResult?>(null)
    val lastModelTestResult: StateFlow<com.example.engine.OllamaModelTestResult?> = _lastModelTestResult.asStateFlow()

    private val _isTestingModel = MutableStateFlow(false)
    val isTestingModel: StateFlow<Boolean> = _isTestingModel.asStateFlow()

    private var activeDownloadJob: Job? = null

    @Volatile
    private var activeHttpCall: okhttp3.Call? = null

    init {
        loadCustomModels()
        loadDownloadedFiles()
        refreshStorageAndRam()
    }

    fun refreshDeviceRam() {
        refreshStorageAndRam()
    }

    fun refreshStorageAndRam() {
        _deviceRam.value = readDeviceRamSnapshot()
        _freeStorageBytes.value = runCatching { modelsDir.usableSpace }.getOrDefault(0L)
    }

    fun dismissStatusBanner() {
        _statusBanner.value = null
    }

    fun dismissDefaultPrompt() {
        _pendingDefaultModelPrompt.value = null
    }

    suspend fun testSelectedModel(ollamaBaseUrl: String, modelTag: String): com.example.engine.OllamaModelTestResult {
        _isTestingModel.value = true
        return try {
            val result = ollamaEngine.testModelInference(ollamaBaseUrl, modelTag)
            _lastModelTestResult.value = result
            _statusBanner.value = if (result.isSuccess) {
                val speed = if (result.tokensPerSec > 0.0) {
                    String.format(java.util.Locale.US, " · %.1f tok/s", result.tokensPerSec)
                } else ""
                "Modelo '${result.modelTag}' aprovado (${result.latencyMs}ms$speed): \"${result.replyPreview}\""
            } else {
                result.errorMessage ?: "Falha ao testar '${result.modelTag}'."
            }
            result
        } finally {
            _isTestingModel.value = false
        }
    }

    suspend fun autoDetectReachableServer(currentUrl: String): Pair<String, com.example.engine.OllamaHealthStatus>? {
        val candidates = listOf(
            "http://127.0.0.1:11434",
            currentUrl.trim().ifBlank { "http://192.168.1.100:11434" },
            "http://10.0.2.2:11434"
        ).distinct()
        for (url in candidates) {
            val health = networkEngineManager.probeOllama(url)
            if (health.isReachable) {
                _statusBanner.value = "Servidor Ollama detectado automaticamente em $url (${health.models.size} modelo(s))."
                return url to health
            }
        }
        _statusBanner.value = "Nenhum servidor Ollama ativo encontrado em 127.0.0.1 nem em $currentUrl. Inicie `ollama serve` no aparelho (Termux) ou `OLLAMA_HOST=0.0.0.0 ollama serve` no PC."
        return null
    }

    fun importDownloadedGgufIntoOllama(model: LocalModelSpec, downloadedFile: DownloadedLocalModelFile, ollamaBaseUrl: String) {
        cancelActiveDownload()
        activeDownloadJob = scope.launch {
            try {
                val targetUrl = ollamaBaseUrl.trim().ifBlank { "http://127.0.0.1:11434" }
                val file = File(downloadedFile.filePath)
                if (!file.exists()) {
                    _statusBanner.value = "Arquivo '${downloadedFile.fileName}' não encontrado no armazenamento."
                    return@launch
                }
                _activeDownload.value = ActiveLocalModelDownload(
                    modelId = model.id,
                    displayName = model.displayName,
                    ollamaTag = model.ollamaTag,
                    method = LocalDownloadMethod.OLLAMA_PULL,
                    statusText = "Verificando Ollama em $targetUrl…"
                )
                val probe = networkEngineManager.probeOllama(targetUrl)
                if (!probe.isReachable) {
                    _activeDownload.value = null
                    _statusBanner.value = "Ollama inacessível em $targetUrl para importar '${downloadedFile.fileName}'. Inicie `ollama serve` primeiro."
                    return@launch
                }
                ollamaEngine.importGgufModel(
                    rawBaseUrl = targetUrl,
                    modelTag = model.ollamaTag,
                    ggufFile = file,
                    onCallCreated = { call -> activeHttpCall = call }
                ).collect { progress ->
                    _activeDownload.value = ActiveLocalModelDownload(
                        modelId = model.id,
                        displayName = model.displayName,
                        ollamaTag = model.ollamaTag,
                        method = LocalDownloadMethod.OLLAMA_PULL,
                        statusText = progress.status,
                        progressFraction = progress.progressFraction,
                        downloadedBytes = progress.completedBytes,
                        totalBytes = progress.totalBytes
                    )
                }
                activeHttpCall = null
                _activeDownload.value = null
                networkEngineManager.probeOllama(targetUrl)
                _statusBanner.value = "Peso offline '${downloadedFile.fileName}' importado no Ollama como '${model.ollamaTag}'! Pronto para uso."
                _pendingDefaultModelPrompt.value = model
            } catch (e: CancellationException) {
                activeHttpCall?.cancel()
                activeHttpCall = null
                _activeDownload.value = null
                _statusBanner.value = "Importação cancelada."
                throw e
            } catch (e: Exception) {
                activeHttpCall = null
                _activeDownload.value = null
                _statusBanner.value = "Falha ao importar .gguf no Ollama: ${e.localizedMessage ?: "erro desconhecido"}"
            }
        }
    }

    fun addCustomModel(
        displayName: String,
        ollamaTag: String,
        directDownloadUrl: String,
        sizeLabel: String,
        supportsAudio: Boolean,
        supportsVision: Boolean,
        supportsVideo: Boolean
    ): LocalModelSpec {
        val cleanTag = ollamaTag.trim()
        val cleanName = displayName.trim().ifBlank { cleanTag.ifBlank { "Modelo Personalizado" } }
        val caps = buildSet {
            add(LocalModelCapability.TEXT)
            if (supportsAudio) add(LocalModelCapability.AUDIO)
            if (supportsVision) add(LocalModelCapability.VISION)
            if (supportsVideo) add(LocalModelCapability.VIDEO)
        }
        val spec = LocalModelSpec(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            displayName = cleanName,
            ollamaTag = cleanTag.ifBlank { LocalModelCatalogHelper.sanitizeFileName(cleanName).lowercase() },
            sizeLabel = sizeLabel.trim().ifBlank { "Personalizado" },
            approxSizeGb = 2.0f,
            minRamGb = 4,
            tier = LocalModelTier.CUSTOM,
            recommended = false,
            capabilities = caps,
            capabilityNote = "Modelo personalizado adicionado por você.",
            directDownloadUrl = directDownloadUrl.trim(),
            isCustom = true
        )
        val updated = listOf(spec) + _customModels.value
        persistCustomModels(updated)
        _statusBanner.value = "Modelo personalizado '${spec.displayName}' adicionado ao catálogo."
        return spec
    }

    fun deleteCustomModel(modelId: String) {
        persistCustomModels(_customModels.value.filterNot { it.id == modelId })
    }

    fun startOllamaPull(model: LocalModelSpec, ollamaBaseUrl: String) {
        cancelActiveDownload()
        activeDownloadJob = scope.launch {
            try {
                val targetUrl = ollamaBaseUrl.trim().ifBlank { "http://127.0.0.1:11434" }
                _activeDownload.value = ActiveLocalModelDownload(
                    modelId = model.id,
                    displayName = model.displayName,
                    ollamaTag = model.ollamaTag,
                    method = LocalDownloadMethod.OLLAMA_PULL,
                    statusText = "Verificando conexão com Ollama ($targetUrl)…"
                )
                val probe = networkEngineManager.probeOllama(targetUrl)
                if (!probe.isReachable) {
                    _activeDownload.value = null
                    val isLocal = targetUrl.contains("127.0.0.1") || targetUrl.contains("localhost")
                    _statusBanner.value = if (isLocal) {
                        "Servidor Ollama local não respondeu em $targetUrl. Inicie `ollama serve` no aparelho (ou mude para o IP do PC na LAN ou use 'Baixar peso offline .gguf')."
                    } else {
                        "Ollama não respondeu em $targetUrl (${probe.errorMessage ?: "sem conexão"}). Verifique o IP/Wi-Fi e `OLLAMA_HOST=0.0.0.0`."
                    }
                    return@launch
                }

                ollamaEngine.pullModel(
                    rawBaseUrl = targetUrl,
                    modelTag = model.ollamaTag,
                    onCallCreated = { call -> activeHttpCall = call }
                ).collect { progress ->
                    _activeDownload.value = ActiveLocalModelDownload(
                        modelId = model.id,
                        displayName = model.displayName,
                        ollamaTag = model.ollamaTag,
                        method = LocalDownloadMethod.OLLAMA_PULL,
                        statusText = progress.status,
                        progressFraction = progress.progressFraction,
                        downloadedBytes = progress.completedBytes,
                        totalBytes = progress.totalBytes
                    )
                }
                activeHttpCall = null
                _activeDownload.value = null
                // Refresh installed Ollama model list immediately so the card switches to "Apagar"
                networkEngineManager.probeOllama(targetUrl)
                refreshStorageAndRam()
                _statusBanner.value = "Modelo '${model.displayName}' (${model.ollamaTag}) baixado no Ollama! Use o botão 'Apagar' quando quiser liberar espaço."
                _pendingDefaultModelPrompt.value = model
            } catch (e: CancellationException) {
                activeHttpCall?.cancel()
                activeHttpCall = null
                _activeDownload.value = null
                _statusBanner.value = "Download de '${model.displayName}' cancelado."
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ollama pull failed for ${model.ollamaTag}: ${e.message}")
                activeHttpCall = null
                _activeDownload.value = null
                _statusBanner.value = "Falha ao baixar '${model.ollamaTag}' no Ollama: ${e.localizedMessage ?: "verifique se o Ollama está rodando em $ollamaBaseUrl"}"
            }
        }
    }

    fun startDirectFileDownload(model: LocalModelSpec, overrideUrl: String? = null) {
        val rawUrl = (overrideUrl ?: model.directDownloadUrl).trim()
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(rawUrl).getOrElse { err ->
            _statusBanner.value = err.message ?: "URL de download inválida. Use HTTPS ou servidor local."
            return
        }
        cancelActiveDownload()
        activeDownloadJob = scope.launch {
            val baseFileName = rawUrl.substringAfterLast('/').substringBefore('?').ifBlank { "${model.id}.gguf" }
            val safeName = LocalModelCatalogHelper.sanitizeFileName(baseFileName)
            val targetFile = File(modelsDir, safeName)
            val tempFile = File(modelsDir, "$safeName.part")
            try {
                val estimatedBytes = (model.approxSizeGb * 1024L * 1024L * 1024L).toLong()
                val usable = runCatching { modelsDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
                if (usable < 150L * 1024L * 1024L || (estimatedBytes > 0L && usable < estimatedBytes / 2)) {
                    _statusBanner.value = "Espaço insuficiente no aparelho (${LocalModelCatalogHelper.formatBytes(usable)} livres). Apague algum modelo antes de baixar '${model.displayName}'."
                    return@launch
                }

                _activeDownload.value = ActiveLocalModelDownload(
                    modelId = model.id,
                    displayName = model.displayName,
                    ollamaTag = model.ollamaTag,
                    method = LocalDownloadMethod.DIRECT_FILE,
                    statusText = "Conectando ao servidor de pesos…"
                )
                val req = Request.Builder()
                    .url(validUrl)
                    .header("User-Agent", "A.O.Jarvis-Android/1.8")
                    .get()
                    .build()
                val call = downloadClient.newCall(req)
                activeHttpCall = call

                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
                    }
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html")) {
                        throw IllegalStateException("O link retornou uma página HTML em vez do arquivo de modelo (.gguf). Use um link de download direto (ex: .../resolve/main/arquivo.gguf).")
                    }
                    val body = resp.body ?: throw IllegalStateException("Resposta vazia do servidor.")
                    val total = body.contentLength()
                    if (total > 0L && usable < total + 64L * 1024L * 1024L) {
                        throw IllegalStateException(
                            "Espaço insuficiente: precisa de ${LocalModelCatalogHelper.formatBytes(total)}, disponível ${LocalModelCatalogHelper.formatBytes(usable)}."
                        )
                    }

                    var downloaded = 0L
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 180L) {
                                    lastEmit = now
                                    val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                                    _activeDownload.value = ActiveLocalModelDownload(
                                        modelId = model.id,
                                        displayName = model.displayName,
                                        ollamaTag = model.ollamaTag,
                                        method = LocalDownloadMethod.DIRECT_FILE,
                                        statusText = "Baixando offline (${LocalModelCatalogHelper.formatBytes(downloaded)})…",
                                        progressFraction = fraction,
                                        downloadedBytes = downloaded,
                                        totalBytes = total.coerceAtLeast(0L)
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isActive || downloaded <= 0L) {
                        tempFile.delete()
                        if (downloaded <= 0L && isActive) {
                            throw IllegalStateException("Nenhum dado recebido do servidor.")
                        }
                        return@launch
                    }
                    if (total > 0L && downloaded < total) {
                        tempFile.delete()
                        throw IllegalStateException("Download incompleto (${LocalModelCatalogHelper.formatBytes(downloaded)} de ${LocalModelCatalogHelper.formatBytes(total)}).")
                    }

                    if (safeName.endsWith(".gguf", ignoreCase = true)) {
                        val header = ByteArray(4)
                        val headerRead = runCatching {
                            tempFile.inputStream().use { it.read(header) }
                        }.getOrDefault(0)
                        if (headerRead < 4 || !LocalModelCatalogHelper.hasValidGgufHeader(header)) {
                            tempFile.delete()
                            throw IllegalStateException("O arquivo baixado não tem cabeçalho GGUF válido (pode ser uma página de erro ou redirecionamento). Verifique o link direto .gguf.")
                        }
                    }

                    if (targetFile.exists()) targetFile.delete()
                    val moved = tempFile.renameTo(targetFile)
                    if (!moved) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    val entry = DownloadedLocalModelFile(
                        modelId = model.id,
                        displayName = model.displayName,
                        ollamaTag = model.ollamaTag,
                        fileName = safeName,
                        filePath = targetFile.absolutePath,
                        sizeBytes = targetFile.length(),
                        downloadedAt = System.currentTimeMillis()
                    )
                    val updated = listOf(entry) + _downloadedFiles.value.filterNot { it.modelId == model.id }
                    persistDownloadedFiles(updated)

                    activeHttpCall = null
                    _activeDownload.value = null
                    refreshStorageAndRam()
                    _statusBanner.value = "Peso offline '${model.displayName}' salvo (${LocalModelCatalogHelper.formatBytes(entry.sizeBytes)}). Toque em 'Importar no Ollama' no cartão para registrá-lo e usar agora!"
                    _pendingDefaultModelPrompt.value = model
                }
            } catch (e: CancellationException) {
                activeHttpCall?.cancel()
                activeHttpCall = null
                tempFile.delete()
                _activeDownload.value = null
                _statusBanner.value = "Download cancelado."
                throw e
            } catch (e: Exception) {
                activeHttpCall = null
                tempFile.delete()
                _activeDownload.value = null
                _statusBanner.value = "Erro ao baixar arquivo offline: ${e.localizedMessage ?: "falha de rede"}"
            }
        }
    }

    fun cancelActiveDownload() {
        runCatching { activeHttpCall?.cancel() }
        activeHttpCall = null
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _activeDownload.value = null
    }

    fun deleteDownloadedFile(modelId: String): Long {
        val existing = _downloadedFiles.value.firstOrNull { it.modelId == modelId } ?: return 0L
        val file = File(existing.filePath)
        val freed = if (file.exists()) file.length() else existing.sizeBytes
        runCatching { file.delete() }
        persistDownloadedFiles(_downloadedFiles.value.filterNot { it.modelId == modelId })
        refreshStorageAndRam()
        _statusBanner.value = "Arquivo '${existing.displayName}' apagado (${LocalModelCatalogHelper.formatBytes(freed)} liberados)."
        return freed
    }

    suspend fun deleteFromOllama(ollamaBaseUrl: String, modelTag: String): Result<String> {
        val res = ollamaEngine.deleteModel(ollamaBaseUrl, modelTag)
        _statusBanner.value = res.fold(
            onSuccess = { it },
            onFailure = { it.localizedMessage ?: "Falha ao apagar '$modelTag' do Ollama." }
        )
        networkEngineManager.probeOllama(ollamaBaseUrl)
        refreshStorageAndRam()
        return res
    }

    suspend fun deleteModelAndFreeSpace(
        model: LocalModelSpec,
        ollamaBaseUrl: String,
        installedOllamaName: String?,
        installedOllamaSizeBytes: Long,
        removeCustomSpec: Boolean = false
    ) {
        val notes = mutableListOf<String>()
        var totalFreed = 0L

        val localFile = _downloadedFiles.value.firstOrNull { it.modelId == model.id }
        if (localFile != null) {
            totalFreed += deleteDownloadedFile(model.id)
            notes.add("arquivo offline removido")
        }

        if (!installedOllamaName.isNullOrBlank()) {
            val res = ollamaEngine.deleteModel(ollamaBaseUrl, installedOllamaName)
            res.fold(
                onSuccess = {
                    totalFreed += installedOllamaSizeBytes.coerceAtLeast(0L)
                    notes.add("apagado do Ollama")
                },
                onFailure = { err ->
                    notes.add("falha Ollama: ${err.localizedMessage ?: "erro"}")
                }
            )
            networkEngineManager.probeOllama(ollamaBaseUrl)
        }

        if (removeCustomSpec && model.isCustom) {
            deleteCustomModel(model.id)
            notes.add("removido da lista personalizada")
        }

        refreshStorageAndRam()
        val freedLabel = if (totalFreed > 0L) " (${LocalModelCatalogHelper.formatBytes(totalFreed)} liberados)" else ""
        _statusBanner.value = if (notes.isNotEmpty()) {
            "Modelo '${model.displayName}' apagado$freedLabel — ${notes.joinToString(" · ")}."
        } else {
            "Nenhum arquivo encontrado para apagar em '${model.displayName}'."
        }
    }

    fun totalOfflineStorageBytes(): Long = _downloadedFiles.value.sumOf { it.sizeBytes }

    private fun readDeviceRamSnapshot(): DeviceRamSnapshot {
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return DeviceRamSnapshot()
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val totalGb = info.totalMem / (1024f * 1024f * 1024f)
            val availGb = info.availMem / (1024f * 1024f * 1024f)
            DeviceRamSnapshot(
                totalRamGb = totalGb,
                availableRamGb = availGb,
                isLowRamDevice = am.isLowRamDevice || totalGb <= 4.5f
            )
        }.getOrDefault(DeviceRamSnapshot())
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadCustomModels() {
        val raw = prefs.getString(KEY_CUSTOM_MODELS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _customModels.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val capNames = (m["capabilities"] as? List<String>) ?: listOf(LocalModelCapability.TEXT.name)
            val caps = capNames.mapNotNull { name ->
                runCatching { LocalModelCapability.valueOf(name) }.getOrNull()
            }.toSet().ifEmpty { setOf(LocalModelCapability.TEXT) }
            LocalModelSpec(
                id = id,
                displayName = m["displayName"]?.toString().orEmpty().ifBlank { "Personalizado" },
                ollamaTag = m["ollamaTag"]?.toString().orEmpty(),
                sizeLabel = m["sizeLabel"]?.toString().orEmpty().ifBlank { "Personalizado" },
                approxSizeGb = (m["approxSizeGb"] as? Number)?.toFloat() ?: 2.0f,
                minRamGb = (m["minRamGb"] as? Number)?.toInt() ?: 4,
                tier = LocalModelTier.CUSTOM,
                recommended = false,
                capabilities = caps,
                capabilityNote = m["capabilityNote"]?.toString().orEmpty(),
                directDownloadUrl = m["directDownloadUrl"]?.toString().orEmpty(),
                isCustom = true
            )
        }
    }

    private fun persistCustomModels(list: List<LocalModelSpec>) {
        val encoded = list.map { m ->
            mapOf(
                "id" to m.id,
                "displayName" to m.displayName,
                "ollamaTag" to m.ollamaTag,
                "sizeLabel" to m.sizeLabel,
                "approxSizeGb" to m.approxSizeGb,
                "minRamGb" to m.minRamGb,
                "capabilities" to m.capabilities.map { it.name },
                "capabilityNote" to m.capabilityNote,
                "directDownloadUrl" to m.directDownloadUrl
            )
        }
        prefs.edit().putString(KEY_CUSTOM_MODELS, mapListAdapter.toJson(encoded)).apply()
        _customModels.value = list
    }

    private fun loadDownloadedFiles() {
        val raw = prefs.getString(KEY_DOWNLOADED_FILES, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _downloadedFiles.value = list.mapNotNull { m ->
            val path = m["filePath"]?.toString().orEmpty()
            val file = File(path)
            if (!file.exists()) return@mapNotNull null
            DownloadedLocalModelFile(
                modelId = m["modelId"]?.toString().orEmpty(),
                displayName = m["displayName"]?.toString().orEmpty(),
                ollamaTag = m["ollamaTag"]?.toString().orEmpty(),
                fileName = m["fileName"]?.toString().orEmpty(),
                filePath = path,
                sizeBytes = file.length(),
                downloadedAt = (m["downloadedAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    private fun persistDownloadedFiles(list: List<DownloadedLocalModelFile>) {
        val encoded = list.map { f ->
            mapOf(
                "modelId" to f.modelId,
                "displayName" to f.displayName,
                "ollamaTag" to f.ollamaTag,
                "fileName" to f.fileName,
                "filePath" to f.filePath,
                "sizeBytes" to f.sizeBytes,
                "downloadedAt" to f.downloadedAt
            )
        }
        prefs.edit().putString(KEY_DOWNLOADED_FILES, mapListAdapter.toJson(encoded)).apply()
        _downloadedFiles.value = list
    }
}
