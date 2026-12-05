package com.example.core

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.automation.AutomationRepository
import com.example.cloud.JarvisCloudRepository
import com.example.data.ChatMessageEntity
import com.example.data.ConversationSessionEntity
import com.example.data.JarvisDatabase
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.example.data.SettingsDataStore
import com.example.data.TraceEntity
import com.example.data.VoiceCommandEntity
import com.example.data.VoiceCommandLogEntity
import com.example.engine.ExternalAiProviderConfig
import com.example.engine.ExternalAiRepository
import com.example.extensions.ExtensionsRepository
import com.example.localmodels.LocalModelDownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class PrivacyDataInventory(
    val sessionsCount: Int = 0,
    val messagesCount: Int = 0,
    val memoriesCount: Int = 0,
    val voiceCommandsCount: Int = 0,
    val voiceLogsCount: Int = 0,
    val tracesCount: Int = 0,
    val externalProvidersCount: Int = 0,
    val hasGitHubToken: Boolean = false,
    val automationsTotalCount: Int = 0,
    val whatsAppMessagesCount: Int = 0,
    val customExtensionsCount: Int = 0,
    val downloadedOfflineModelsCount: Int = 0,
    val grantedPermissionsCount: Int = 0,
    val totalPermissionsCount: Int = 0,
    val isCloudSignedIn: Boolean = false,
    val cloudAccountEmail: String? = null
) {
    val totalLocalRecords: Int
        get() = sessionsCount + messagesCount + memoriesCount + voiceCommandsCount +
            voiceLogsCount + tracesCount + externalProvidersCount + automationsTotalCount +
            whatsAppMessagesCount + customExtensionsCount
}

data class PrivacyExportSummary(
    val byteSize: Long,
    val totalRecords: Int,
    val exportedAtIso: String
)

data class PrivacyDeletionSummary(
    val localItemsCleared: Int,
    val cloudDocumentsDeleted: Int,
    val cloudErrorMessage: String? = null
)

data class PrivacyDataCategoryInfo(
    val id: String,
    val title: String,
    val collectedData: String,
    val destination: String,
    val purpose: String,
    val lgpdLegalBasis: String,
    val retention: String,
    val isOptional: Boolean = true
)

/**
 * Formatador puro JVM para exportação portátil (LGPD Art. 18, V) com redação automática de segredos
 * e catálogo transparente de categorias de dados e conformidade LGPD.
 */
object PrivacyExportFormatter {

    val DATA_CATEGORIES: List<PrivacyDataCategoryInfo> = listOf(
        PrivacyDataCategoryInfo(
            id = "prompts_chat",
            title = "Mensagens, Prompts e Histórico de Conversas",
            collectedData = "Textos digitados ou transcritos por voz, respostas da IA e títulos de sessões.",
            destination = "Armazenamento local (SQLite/Room). Enviado apenas ao motor de IA ativo escolhido por você (Gemini Cloud via Firebase AI Logic, API Externa configurada por você ou Ollama na sua rede local/offline).",
            purpose = "Gerar respostas contextuais e manter continuidade entre turnos da conversa.",
            lgpdLegalBasis = "Execução de serviço solicitado pelo titular (Art. 7º, V) e Consentimento (Art. 7º, I).",
            retention = "Mantido localmente até você limpar conversas ou acionar 'Apagar Todos os Meus Dados'.",
            isOptional = false
        ),
        PrivacyDataCategoryInfo(
            id = "voice_audio",
            title = "Áudio do Microfone & Voz (STT / Wake Word / Gemini Live)",
            collectedData = "Fluxo de áudio em tempo real quando o microfone, 'Hey Jarvis' ou Gemini Live está ativo.",
            destination = "SpeechRecognizer nativo do Android (pode operar offline), AudioRecord local em memória para detecção de palavra de ativação, ou streaming efêmero para Gemini Live quando você inicia uma sessão Live.",
            purpose = "Reconhecer comandos de voz e manter conversa falada bidirecional.",
            lgpdLegalBasis = "Consentimento explícito via permissão RECORD_AUDIO (Art. 7º, I).",
            retention = "Áudio bruto não é gravado em disco pelo A.O.Jarvis; apenas o texto transcrito entra no histórico local."
        ),
        PrivacyDataCategoryInfo(
            id = "screen_vision",
            title = "Captura de Tela & Imagens Selecionadas",
            collectedData = "Quadros da tela apenas enquanto você ativa o compartilhamento de tela ou imagens escolhidas via Android Photo Picker.",
            destination = "Mantido somente em memória RAM no aparelho e enviado sob demanda ao modelo multimodal ativo (Gemini, API externa multimodal ou Ollama visão local) quando você faz uma pergunta.",
            purpose = "Compreender o contexto visual da tela ou analisar uma imagem escolhida por você.",
            lgpdLegalBasis = "Consentimento expresso por sessão via diálogo do sistema MediaProjection / Photo Picker (Art. 7º, I).",
            retention = "Descartado imediatamente ao encerrar o compartilhamento ou fechar o app."
        ),
        PrivacyDataCategoryInfo(
            id = "account_cloud",
            title = "Conta Google & Backup na Nuvem (Opcional)",
            collectedData = "UID Firebase, nome de exibição, e-mail, foto de perfil, memórias, comandos de voz e metadados de sessões.",
            destination = "Google Firebase Authentication e Cloud Firestore com regras zero-trust isoladas por usuário (/users/{uid}/...).",
            purpose = "Permitir sincronização e restauração opcional entre dispositivos.",
            lgpdLegalBasis = "Consentimento explícito ao conectar sua conta Google (Art. 7º, I). O uso local sem conta é totalmente permitido.",
            retention = "Mantido na sua coleção privada do Firestore até você clicar em 'Apagar Backup na Nuvem' ou 'Apagar Todos os Meus Dados'."
        ),
        PrivacyDataCategoryInfo(
            id = "device_integrations",
            title = "Contatos, Agenda, Localização GPS e Hardware",
            collectedData = "Leitura pontual de compromissos de hoje, busca de contato ao discar/enviar mensagem e coordenadas GPS sob comando direto.",
            destination = "Processado localmente no aparelho via APIs nativas do Android; apenas o resumo solicitado por você compõe a resposta.",
            purpose = "Executar comandos reais como ligar, consultar compromissos, abrir rotas no Maps ou ajustar brilho/Wi-Fi.",
            lgpdLegalBasis = "Consentimento granular por permissão do Android (Art. 7º, I) — revogável a qualquer momento.",
            retention = "Não criamos cópia permanente da sua lista de contatos ou histórico contínuo de GPS."
        ),
        PrivacyDataCategoryInfo(
            id = "automations_secrets",
            title = "Chaves de API, Tokens, Casa Inteligente & WhatsApp Meta",
            collectedData = "API Keys (Claude, OpenAI, DeepSeek, Groq), GitHub PAT, tokens Home Assistant/Webhooks e credenciais WhatsApp Cloud API.",
            destination = "Criptografados localmente via Android Keystore (AES-256-GCM). Enviados exclusivamente em cabeçalhos HTTPS ao endpoint que você cadastrou.",
            purpose = "Autenticar suas integrações pessoais, AutoCode e automações n8n/Casa Inteligente.",
            lgpdLegalBasis = "Execução de funcionalidade configurada diretamente pelo titular (Art. 7º, V).",
            retention = "Mantido localmente de forma cifrada até remoção individual ou limpeza de chaves."
        ),
        PrivacyDataCategoryInfo(
            id = "web_research",
            title = "Pesquisa na Internet & Leitura de URLs",
            collectedData = "Termos de busca e URLs públicas que você pede para pesquisar ou ler.",
            destination = "Consultas HTTPS diretas ao Google Search (grounding Gemini), DuckDuckGo HTML Lite, Wikipédia ou à URL pública informada.",
            purpose = "Fornecer respostas atualizadas em tempo real para todos os motores (inclusive Ollama local).",
            lgpdLegalBasis = "Execução da pesquisa solicitada pelo usuário (Art. 7º, V).",
            retention = "Sem rastreamento publicitário ou cookies persistentes."
        ),
        PrivacyDataCategoryInfo(
            id = "diagnostics",
            title = "Telemetria Local & Estabilidade (Crashlytics)",
            collectedData = "Latência por motor, taxa de tokens/s (armazenados localmente) e relatórios técnicos de falhas anômalas (Firebase Crashlytics quando configurado).",
            destination = "Traces ficam no SQLite local; relatórios de crash técnicos vão ao Firebase Crashlytics sem tokens ou senhas.",
            purpose = "Identificar travamentos e melhorar a estabilidade do aplicativo.",
            lgpdLegalBasis = "Legítimo interesse estrito para segurança e estabilidade técnica (Art. 7º, IX).",
            retention = "Traces locais podem ser limpos a qualquer momento na aba Histórico ou aqui em Privacidade."
        )
    )

    fun formatIsoUtc(timestampMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timestampMs))
    }

    fun suggestedExportFileName(timestampMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US)
        return "aojarvis_meus_dados_${sdf.format(Date(timestampMs))}.json"
    }

    fun buildExportJson(
        exportedAtIso: String,
        appVersion: String,
        inventory: PrivacyDataInventory,
        settings: JarvisSettings,
        sessions: List<ConversationSessionEntity>,
        messages: List<ChatMessageEntity>,
        memories: List<MemoryEntity>,
        voiceCommands: List<VoiceCommandEntity>,
        voiceLogs: List<VoiceCommandLogEntity>,
        traces: List<TraceEntity>,
        externalProviders: List<ExternalAiProviderConfig>,
        agentNames: List<String>,
        skillNames: List<String>,
        pluginNames: List<String>,
        smartHomeNames: List<String>,
        routineNames: List<String>,
        flowNames: List<String>,
        webhookNames: List<String>,
        whatsAppMessageBodies: List<String>,
        downloadedModelNames: List<String>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", "1.0")
        root.put("application", "A.O.Jarvis")
        root.put("appVersion", appVersion)
        root.put("exportedAtUtc", exportedAtIso)
        root.put(
            "lgpdComplianceNotice",
            "Arquivo gerado em atendimento ao Art. 18, incisos II e V da Lei Geral de Proteção de Dados (Lei nº 13.709/2018 — LGPD) e Art. 20 do GDPR. Por segurança, chaves de API, tokens GitHub, senhas e segredos cifrados no Android Keystore são omitidos desta exportação em texto legível."
        )

        root.put(
            "inventory",
            JSONObject()
                .put("sessionsCount", inventory.sessionsCount)
                .put("messagesCount", inventory.messagesCount)
                .put("memoriesCount", inventory.memoriesCount)
                .put("voiceCommandsCount", inventory.voiceCommandsCount)
                .put("voiceLogsCount", inventory.voiceLogsCount)
                .put("tracesCount", inventory.tracesCount)
                .put("externalProvidersCount", inventory.externalProvidersCount)
                .put("automationsTotalCount", inventory.automationsTotalCount)
                .put("whatsAppMessagesCount", inventory.whatsAppMessagesCount)
                .put("downloadedOfflineModelsCount", inventory.downloadedOfflineModelsCount)
                .put("cloudAccountEmail", inventory.cloudAccountEmail ?: "Modo local (sem conta)")
        )

        // Safe non-secret preferences
        root.put(
            "settings",
            JSONObject()
                .put("routingMode", settings.routingMode.name)
                .put("geminiModel", settings.geminiModel)
                .put("liveVoiceName", settings.liveVoiceName)
                .put("ollamaBaseUrl", settings.ollamaBaseUrl)
                .put("ollamaModel", settings.ollamaModel)
                .put("themeMode", settings.themeMode.name)
                .put("wakeWordEnabled", settings.wakeWordEnabled)
                .put("wakeWord", settings.wakeWord)
                .put("autoSpeakResponses", settings.autoSpeakResponses)
                .put("floatingHudEnabled", settings.floatingHudEnabled)
                .put("lanTriggerToken", "[OMITIDO POR SEGURANÇA]")
        )

        root.put(
            "sessions",
            JSONArray().apply {
                sessions.forEach { s ->
                    put(
                        JSONObject()
                            .put("id", s.id)
                            .put("title", s.title)
                            .put("createdAt", s.createdAt)
                            .put("updatedAt", s.updatedAt)
                    )
                }
            }
        )

        root.put(
            "messages",
            JSONArray().apply {
                messages.forEach { m ->
                    put(
                        JSONObject()
                            .put("id", m.id)
                            .put("sessionId", m.sessionId)
                            .put("role", m.role)
                            .put("content", m.content)
                            .put("engineType", m.engineType)
                            .put("modelName", m.modelName)
                            .put("timestamp", m.timestamp)
                    )
                }
            }
        )

        root.put(
            "memories",
            JSONArray().apply {
                memories.forEach { mem ->
                    put(
                        JSONObject()
                            .put("id", mem.id)
                            .put("key", mem.key)
                            .put("content", mem.content)
                            .put("category", mem.category)
                            .put("createdAt", mem.createdAt)
                    )
                }
            }
        )

        root.put(
            "voiceCommands",
            JSONArray().apply {
                voiceCommands.forEach { cmd ->
                    put(
                        JSONObject()
                            .put("triggerPhrase", cmd.triggerPhrase)
                            .put("actionType", cmd.actionType)
                            .put("actionPayload", cmd.actionPayload)
                            .put("enabled", cmd.enabled)
                    )
                }
            }
        )

        root.put(
            "voiceCommandLogs",
            JSONArray().apply {
                voiceLogs.forEach { log ->
                    put(
                        JSONObject()
                            .put("transcript", log.transcript)
                            .put("responsePreview", log.responsePreview)
                            .put("source", log.source)
                            .put("engineUsed", log.engineUsed)
                            .put("timestamp", log.timestamp)
                    )
                }
            }
        )

        root.put(
            "telemetryTraces",
            JSONArray().apply {
                traces.forEach { t ->
                    put(
                        JSONObject()
                            .put("engineType", t.engineType)
                            .put("modelName", t.modelName)
                            .put("latencyMs", t.latencyMs)
                            .put("tokensPerSec", t.tokensPerSec)
                            .put("success", t.success)
                            .put("timestamp", t.timestamp)
                    )
                }
            }
        )

        root.put(
            "externalAiProviders",
            JSONArray().apply {
                externalProviders.forEach { p ->
                    put(
                        JSONObject()
                            .put("id", p.id)
                            .put("name", p.name)
                            .put("platform", p.platform.name)
                            .put("baseUrl", p.baseUrl)
                            .put("model", p.model)
                            .put("enabled", p.enabled)
                            .put("apiKey", "[OMITIDA POR SEGURANÇA]")
                    )
                }
            }
        )

        root.put(
            "extensions",
            JSONObject()
                .put("agents", JSONArray(agentNames))
                .put("skills", JSONArray(skillNames))
                .put("plugins", JSONArray(pluginNames))
        )

        root.put(
            "automations",
            JSONObject()
                .put("smartHomeDevices", JSONArray(smartHomeNames))
                .put("routines", JSONArray(routineNames))
                .put("n8nFlows", JSONArray(flowNames))
                .put("webhooks", JSONArray(webhookNames))
                .put("whatsAppInboxMessages", JSONArray(whatsAppMessageBodies))
        )

        root.put("downloadedOfflineModels", JSONArray(downloadedModelNames))

        return root.toString(2)
    }
}

class PrivacyDataManager(
    private val context: Context,
    private val database: JarvisDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val secureTokenStore: SecureTokenStore,
    private val externalAiRepository: ExternalAiRepository,
    private val extensionsRepository: ExtensionsRepository,
    private val automationRepository: AutomationRepository,
    private val localModelDownloadManager: LocalModelDownloadManager,
    private val cloudRepositoryProvider: () -> JarvisCloudRepository?
) {

    suspend fun collectInventory(
        isCloudSignedIn: Boolean,
        cloudAccountEmail: String?
    ): PrivacyDataInventory = withContext(Dispatchers.IO) {
        val sessions = database.conversationSessionDao().getAllSessions()
        val messages = database.chatMessageDao().getAllMessages()
        val memories = database.memoryDao().getAllMemories()
        val commands = database.voiceCommandDao().getAllCommands()
        val logs = database.voiceCommandLogDao().getAllLogs()
        val traces = database.traceDao().getAllTraces()
        val perms = PermissionsManager.getPermissionSnapshot(context)

        val automationsCount = automationRepository.smartHomeDevices.value.size +
            automationRepository.routines.value.size +
            automationRepository.aiAutomations.value.size +
            automationRepository.webhooks.value.size +
            automationRepository.flows.value.size +
            automationRepository.appApiConnectors.value.size

        val customExtCount = extensionsRepository.skills.value.size +
            extensionsRepository.plugins.value.size +
            extensionsRepository.agents.value.count { !it.isBuiltIn }

        PrivacyDataInventory(
            sessionsCount = sessions.size,
            messagesCount = messages.size,
            memoriesCount = memories.size,
            voiceCommandsCount = commands.size,
            voiceLogsCount = logs.size,
            tracesCount = traces.size,
            externalProvidersCount = externalAiRepository.providers.value.size,
            hasGitHubToken = secureTokenStore.hasGitHubToken(),
            automationsTotalCount = automationsCount,
            whatsAppMessagesCount = automationRepository.whatsAppMessages.value.size,
            customExtensionsCount = customExtCount,
            downloadedOfflineModelsCount = localModelDownloadManager.downloadedFiles.value.size,
            grantedPermissionsCount = perms.count { it.isGranted },
            totalPermissionsCount = perms.size,
            isCloudSignedIn = isCloudSignedIn,
            cloudAccountEmail = cloudAccountEmail
        )
    }

    suspend fun exportAllUserDataToUri(
        destinationUri: Uri,
        isCloudSignedIn: Boolean,
        cloudAccountEmail: String?
    ): Result<PrivacyExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val exportedAtIso = PrivacyExportFormatter.formatIsoUtc()
            val inventory = collectInventory(isCloudSignedIn, cloudAccountEmail)
            val settings = settingsDataStore.settingsFlow.first()
            val sessions = database.conversationSessionDao().getAllSessions()
            val messages = database.chatMessageDao().getAllMessages()
            val memories = database.memoryDao().getAllMemories()
            val commands = database.voiceCommandDao().getAllCommands()
            val logs = database.voiceCommandLogDao().getAllLogs()
            val traces = database.traceDao().getAllTraces()

            val json = PrivacyExportFormatter.buildExportJson(
                exportedAtIso = exportedAtIso,
                appVersion = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                inventory = inventory,
                settings = settings,
                sessions = sessions,
                messages = messages,
                memories = memories,
                voiceCommands = commands,
                voiceLogs = logs,
                traces = traces,
                externalProviders = externalAiRepository.providers.value,
                agentNames = extensionsRepository.agents.value.map { it.name },
                skillNames = extensionsRepository.skills.value.map { "${it.name} (${it.triggerCommand})" },
                pluginNames = extensionsRepository.plugins.value.map { "${it.name} (${it.triggerKey})" },
                smartHomeNames = automationRepository.smartHomeDevices.value.map { it.name },
                routineNames = automationRepository.routines.value.map { it.name },
                flowNames = automationRepository.flows.value.map { it.name },
                webhookNames = automationRepository.webhooks.value.map { it.name },
                whatsAppMessageBodies = automationRepository.whatsAppMessages.value.map {
                    "[${it.direction}] ${it.senderName}: ${it.body}"
                },
                downloadedModelNames = localModelDownloadManager.downloadedFiles.value.map {
                    "${it.displayName} (${it.fileName})"
                }
            )

            val bytes = json.toByteArray(Charsets.UTF_8)
            val outputStream = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Não foi possível abrir o destino escolhido para salvar o arquivo.")
            outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }

            PrivacyExportSummary(
                byteSize = bytes.size.toLong(),
                totalRecords = inventory.totalLocalRecords,
                exportedAtIso = exportedAtIso
            )
        }
    }

    suspend fun deleteConversationsAndHistory(): Int = withContext(Dispatchers.IO) {
        val count = database.chatMessageDao().getAllMessages().size +
            database.conversationSessionDao().getAllSessions().size +
            database.voiceCommandLogDao().getAllLogs().size +
            database.traceDao().getAllTraces().size
        database.chatMessageDao().clearAll()
        database.conversationSessionDao().clearAll()
        database.voiceCommandLogDao().clearAll()
        database.traceDao().clearAll()
        count
    }

    suspend fun deleteAllMemories(): Int = withContext(Dispatchers.IO) {
        val count = database.memoryDao().getAllMemories().size
        database.memoryDao().clearAll()
        count
    }

    suspend fun deleteAllSecretsAndApiKeys(): Int = withContext(Dispatchers.IO) {
        var cleared = 0
        if (secureTokenStore.hasGitHubToken()) {
            secureTokenStore.clearGitHubToken()
            cleared++
        }
        cleared += externalAiRepository.clearAllData()
        cleared
    }

    suspend fun deleteAllAutomationsAndWhatsApp(): Int = withContext(Dispatchers.IO) {
        automationRepository.clearAllData()
    }

    suspend fun deleteCloudBackupData(): Result<Int> = withContext(Dispatchers.IO) {
        val repo = cloudRepositoryProvider()
            ?: return@withContext Result.failure(IllegalStateException("Backup em nuvem não está conectado."))
        repo.deleteAllUserData()
    }

    suspend fun deleteAllUserData(includeCloudBackup: Boolean): PrivacyDeletionSummary = withContext(Dispatchers.IO) {
        var totalLocal = 0
        totalLocal += deleteConversationsAndHistory()
        totalLocal += deleteAllMemories()
        totalLocal += database.voiceCommandDao().getAllCommands().size
        database.voiceCommandDao().clearAll()
        totalLocal += deleteAllSecretsAndApiKeys()
        totalLocal += deleteAllAutomationsAndWhatsApp()
        totalLocal += extensionsRepository.clearAllCustomData()

        // Delete downloaded offline model files safely
        val downloaded = localModelDownloadManager.downloadedFiles.value.toList()
        downloaded.forEach { file ->
            localModelDownloadManager.deleteDownloadedFile(file.modelId)
            totalLocal++
        }

        // Clear app preferences (DataStore)
        settingsDataStore.clearAllSettings()

        var cloudDeleted = 0
        var cloudError: String? = null
        if (includeCloudBackup) {
            val cloudRes = deleteCloudBackupData()
            cloudRes.onSuccess { cloudDeleted = it }
                .onFailure { cloudError = it.localizedMessage ?: "Falha ao remover dados da nuvem" }
        }

        PrivacyDeletionSummary(
            localItemsCleared = totalLocal,
            cloudDocumentsDeleted = cloudDeleted,
            cloudErrorMessage = cloudError
        )
    }
}
