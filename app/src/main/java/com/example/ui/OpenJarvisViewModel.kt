package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.assistant.DefaultAssistantManager
import com.example.assistant.DefaultAssistantStatus
import com.example.automation.AiAutomationRuntimeState
import com.example.automation.AppApiConnector
import com.example.automation.AppApiProvider
import com.example.automation.AutomationFlow
import com.example.automation.AutomationWebhook
import com.example.automation.FlowRunLog
import com.example.automation.ScheduledAiAutomation
import com.example.automation.SmartHomeDevice
import com.example.automation.SmartHomePlatform
import com.example.automation.SmartHomeRoutine
import com.example.automation.WebhookHttpMethod
import com.example.automation.WhatsAppCloudConfig
import com.example.automation.WhatsAppInboxMessage
import com.example.cloud.CloudMemory
import com.example.cloud.CloudSession
import com.example.cloud.CloudSyncSummary
import com.example.cloud.CloudUiState
import com.example.cloud.CloudVoiceCommand
import com.example.cloud.JarvisCloudRepository
import com.example.core.AppDestination
import com.example.core.AppUiCommand
import com.example.core.AppUpdateState
import com.example.core.BatteryOptimizationStatus
import com.example.core.BatteryStatusMonitor
import com.example.core.DeviceControlServiceState
import com.example.core.DeviceSettingsSnapshot
import com.example.core.EvolutionProposal
import com.example.core.FdroidRepoCheckState
import com.example.core.GuidedTourState
import com.example.core.IntegrationResult
import com.example.core.SelfEvolutionState
import com.example.cloud.getFirebaseAuthOrNull
import com.example.vision.ScreenShareState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import com.example.coding.CodingEngineChoice
import com.example.coding.CodingSessionState
import com.example.coding.CodingWorkspaceMode
import com.example.data.AppThemeMode
import com.example.data.ChatMessageEntity
import com.example.data.ConversationSessionEntity
import com.example.data.DEFAULT_SESSION_ID
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.example.data.OfflineVoiceCommandEntity
import com.example.data.RoutingMode
import com.example.data.TraceEntity
import com.example.data.VoiceCommandEntity
import com.example.data.VoiceCommandLogEntity
import com.example.engine.EngineType
import com.example.engine.ExternalAiPlatform
import com.example.engine.ExternalAiProbeResult
import com.example.engine.ExternalAiProviderConfig
import com.example.engine.GeminiApiProbeResult
import com.example.engine.InferenceStreamEvent
import com.example.engine.LiveVoiceState
import com.example.engine.NetworkEngineState
import com.example.engine.OllamaHealthStatus
import com.example.extensions.JarvisAgent
import com.example.extensions.JarvisPlugin
import com.example.extensions.JarvisSkill
import com.example.extensions.PluginExecutionResult
import com.example.extensions.PluginHttpMethod
import com.example.localmodels.ActiveLocalModelDownload
import com.example.localmodels.DeviceRamSnapshot
import com.example.localmodels.DownloadedLocalModelFile
import com.example.localmodels.LocalModelSpec
import com.example.overlay.FloatingHudRuntimeState
import com.example.overlay.HudQuickAction
import com.example.state.AssistantPhase
import com.example.state.AssistantState
import com.example.state.CommandSource
import com.example.engine.DynamicModelCatalog
import com.example.voice.AudioRecordWakeWordDetector
import com.example.voice.JarvisRuntimeCoordinator
import com.example.voice.LanServerState
import com.example.voice.TtsStatus
import com.example.voice.TtsVoiceOption
import com.example.voice.VoiceRuntimeState
import com.example.voice.WakeWordDetectorState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface StreamingUiState {
    data object Idle : StreamingUiState
    data class Streaming(
        val text: String,
        val engineType: EngineType,
        val modelName: String
    ) : StreamingUiState

    data class Error(val message: String) : StreamingUiState
}

data class EverydayToolsUiState(
    val attachedDocument: com.example.engine.AttachedDocumentPayload? = null,
    val isLoadingDocument: Boolean = false,
    val isAnalyzingDocument: Boolean = false,
    val documentResult: com.example.engine.DocumentAnalysisResult? = null,
    val documentError: String? = null,
    val isRunningResearch: Boolean = false,
    val researchProgress: com.example.engine.DeepResearchUpdate.Progress? = null,
    val researchCompleted: com.example.engine.DeepResearchUpdate.Completed? = null,
    val researchError: String? = null,
    val isSearchingPlaces: Boolean = false,
    val placesResult: com.example.engine.PlacesSearchResult? = null,
    val isEvaluatingDecision: Boolean = false,
    val decisionResult: com.example.engine.DecisionEvaluationResult? = null,
    val isRunningSemanticSearch: Boolean = false,
    val semanticSearchResult: com.example.engine.SemanticSearchResult? = null
)

class OpenJarvisViewModel(
    application: Application,
    private val currentUserId: String?,
    private val cloudRepository: JarvisCloudRepository?,
    private val firestoreInitError: String? = null
) : AndroidViewModel(application) {

    private val isUserAuthenticated: Boolean
        get() = !currentUserId.isNullOrBlank()

    private val isCloudAuthenticated: Boolean
        get() = isUserAuthenticated && cloudRepository != null

    private val coordinator = JarvisRuntimeCoordinator.getInstance(application.applicationContext)
    private val database = coordinator.database
    private val offlineVoiceCommandRepository = coordinator.offlineVoiceCommandRepository
    private val voiceCommandHistoryRepository = coordinator.voiceCommandHistoryRepository
    private val settingsDataStore = coordinator.settingsDataStore
    private val orchestrator = coordinator.orchestrator
    private val networkEngineManager = coordinator.networkEngineManager
    private val conversationStateManager = coordinator.conversationStateManager
    private val appSelfController = coordinator.appSelfController
    private val speechController = coordinator.speechController
    private val appUpdateManager = coordinator.appUpdateManager
    private val deviceSettingsController = coordinator.deviceSettingsController
    private val screenVisionManager = coordinator.screenVisionManager
    private val selfEvolutionManager = coordinator.selfEvolutionManager
    private val externalAiRepository = coordinator.externalAiRepository
    private val externalAiEngine = coordinator.externalAiEngine
    private val extensionsRepository = coordinator.extensionsRepository
    private val codingAgentEngine = coordinator.codingAgentEngine
    private val automationRepository = coordinator.automationRepository
    private val automationEngine = coordinator.automationEngine
    private val localModelDownloadManager = coordinator.localModelDownloadManager
    private val documentAnalyzerEngine = coordinator.documentAnalyzerEngine
    private val everydayIntelligenceEngine = coordinator.everydayIntelligenceEngine
    private val batteryOptimizationManager = coordinator.batteryOptimizationManager
    private val wakeWordDetector = coordinator.wakeWordDetector
    private val defaultAssistantManager = DefaultAssistantManager(application.applicationContext)
    private val privacyDataManager = com.example.core.PrivacyDataManager(
        context = application.applicationContext,
        database = database,
        settingsDataStore = settingsDataStore,
        secureTokenStore = coordinator.secureTokenStore,
        externalAiRepository = externalAiRepository,
        extensionsRepository = extensionsRepository,
        automationRepository = automationRepository,
        localModelDownloadManager = localModelDownloadManager,
        cloudRepositoryProvider = { cloudRepository }
    )

    private val _privacyInventory = MutableStateFlow(com.example.core.PrivacyDataInventory())
    val privacyInventory: StateFlow<com.example.core.PrivacyDataInventory> = _privacyInventory.asStateFlow()

    private val _isPrivacyBusy = MutableStateFlow(false)
    val isPrivacyBusy: StateFlow<Boolean> = _isPrivacyBusy.asStateFlow()

    private val _privacyStatusBanner = MutableStateFlow<String?>(null)
    val privacyStatusBanner: StateFlow<String?> = _privacyStatusBanner.asStateFlow()

    val customLocalModels: StateFlow<List<LocalModelSpec>> = localModelDownloadManager.customModels
    val downloadedLocalModelFiles: StateFlow<List<DownloadedLocalModelFile>> = localModelDownloadManager.downloadedFiles
    val activeLocalModelDownload: StateFlow<ActiveLocalModelDownload?> = localModelDownloadManager.activeDownload
    val pendingDefaultLocalModelPrompt: StateFlow<LocalModelSpec?> = localModelDownloadManager.pendingDefaultModelPrompt
    val localModelStatusBanner: StateFlow<String?> = localModelDownloadManager.statusBanner
    val deviceRamSnapshot: StateFlow<DeviceRamSnapshot> = localModelDownloadManager.deviceRam
    val freeLocalStorageBytes: StateFlow<Long> = localModelDownloadManager.freeStorageBytes

    val smartHomeDevices: StateFlow<List<SmartHomeDevice>> = automationRepository.smartHomeDevices
    val smartHomeRoutines: StateFlow<List<SmartHomeRoutine>> = automationRepository.routines
    val scheduledAiAutomations: StateFlow<List<ScheduledAiAutomation>> = automationRepository.aiAutomations
    val aiAutomationRuntimeState: StateFlow<AiAutomationRuntimeState> = automationEngine.aiRuntimeState
    val automationWebhooks: StateFlow<List<AutomationWebhook>> = automationRepository.webhooks
    val automationFlows: StateFlow<List<AutomationFlow>> = automationRepository.flows
    val automationFlowRunLogs: StateFlow<List<FlowRunLog>> = automationRepository.flowRunLogs
    val isExecutingAutomationFlow: StateFlow<Boolean> = automationEngine.isExecutingFlow
    val whatsAppCloudConfig: StateFlow<WhatsAppCloudConfig> = automationRepository.whatsAppConfig
    val whatsAppInboxMessages: StateFlow<List<WhatsAppInboxMessage>> = automationRepository.whatsAppMessages
    val appApiConnectors: StateFlow<List<AppApiConnector>> = automationRepository.appApiConnectors

    private val _lastAutomationActionBanner = MutableStateFlow<String?>(null)
    val lastAutomationActionBanner: StateFlow<String?> = _lastAutomationActionBanner.asStateFlow()

    private val _defaultAssistantStatus = MutableStateFlow(defaultAssistantManager.readStatus())
    val defaultAssistantStatus: StateFlow<DefaultAssistantStatus> = _defaultAssistantStatus.asStateFlow()

    private val _batteryOptimizationStatus = MutableStateFlow(batteryOptimizationManager.readStatus())
    val batteryOptimizationStatus: StateFlow<BatteryOptimizationStatus> = _batteryOptimizationStatus.asStateFlow()

    private val _isCloudSyncing = MutableStateFlow(false)
    private val _cloudStatusMessage = MutableStateFlow(
        when {
            isCloudAuthenticated -> "Sincronização Firestore ativa em tempo real"
            isUserAuthenticated -> "Conta Google conectada (Firestore indisponível nesta sessão)"
            else -> "Modo local ativo (sem conta conectada)"
        }
    )

    // Two-tier Flow error unwrapping: only attach Firestore listeners when authenticated with Google
    val cloudMemoriesState: StateFlow<CloudUiState<List<CloudMemory>>> =
        if (currentUserId != null && cloudRepository != null) {
            cloudRepository
                .observeMemories(currentUserId)
                .map<List<CloudMemory>, CloudUiState<List<CloudMemory>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("OpenJarvisVM", "Error observing cloud memories", rootError)
                    emit(CloudUiState.Error(rootError.message ?: "Falha ao sincronizar memórias na nuvem."))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = CloudUiState.Loading
                )
        } else {
            MutableStateFlow<CloudUiState<List<CloudMemory>>>(CloudUiState.Success(emptyList())).asStateFlow()
        }

    val cloudCommandsState: StateFlow<CloudUiState<List<CloudVoiceCommand>>> =
        if (currentUserId != null && cloudRepository != null) {
            cloudRepository
                .observeVoiceCommands(currentUserId)
                .map<List<CloudVoiceCommand>, CloudUiState<List<CloudVoiceCommand>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("OpenJarvisVM", "Error observing cloud voice commands", rootError)
                    emit(CloudUiState.Error(rootError.message ?: "Falha ao sincronizar comandos na nuvem."))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = CloudUiState.Loading
                )
        } else {
            MutableStateFlow<CloudUiState<List<CloudVoiceCommand>>>(CloudUiState.Success(emptyList())).asStateFlow()
        }

    val cloudSessionsState: StateFlow<CloudUiState<List<CloudSession>>> =
        if (currentUserId != null && cloudRepository != null) {
            cloudRepository
                .observeSessions(currentUserId)
                .map<List<CloudSession>, CloudUiState<List<CloudSession>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("OpenJarvisVM", "Error observing cloud sessions", rootError)
                    emit(CloudUiState.Error(rootError.message ?: "Falha ao sincronizar sessões na nuvem."))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000L),
                    initialValue = CloudUiState.Loading
                )
        } else {
            MutableStateFlow<CloudUiState<List<CloudSession>>>(CloudUiState.Success(emptyList())).asStateFlow()
        }

    val cloudSyncSummary: StateFlow<CloudSyncSummary> = combine(
        cloudMemoriesState,
        cloudCommandsState,
        cloudSessionsState,
        _isCloudSyncing,
        _cloudStatusMessage
    ) { memState, cmdState, sessState, syncing, statusMsg ->
        if (!isUserAuthenticated) {
            CloudSyncSummary(
                isAuthenticated = false,
                userId = "",
                displayName = "Modo Local (Sem Conta)",
                email = "Sincronização em nuvem desativada",
                memoriesCount = 0,
                commandsCount = 0,
                sessionsCount = 0,
                isSyncing = false,
                lastSyncMessage = "Conecte sua conta Google para habilitar backup e sincronização no Firestore.",
                errorMessage = null
            )
        } else {
            val user = getFirebaseAuthOrNull(getApplication())?.currentUser
            val memCount = (memState as? CloudUiState.Success)?.data?.size ?: 0
            val cmdCount = (cmdState as? CloudUiState.Success)?.data?.size ?: 0
            val sessCount = (sessState as? CloudUiState.Success)?.data?.size ?: 0
            val firstError = firestoreInitError
                ?: (memState as? CloudUiState.Error)?.message
                ?: (cmdState as? CloudUiState.Error)?.message
                ?: (sessState as? CloudUiState.Error)?.message
            CloudSyncSummary(
                isAuthenticated = true,
                userId = currentUserId.orEmpty(),
                displayName = user?.displayName.orEmpty().ifBlank { "Conta Google Conectada" },
                email = user?.email.orEmpty().ifBlank { "UID: ${currentUserId.orEmpty().take(10)}…" },
                memoriesCount = memCount,
                commandsCount = cmdCount,
                sessionsCount = sessCount,
                isSyncing = syncing,
                lastSyncMessage = statusMsg,
                errorMessage = firstError
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = CloudSyncSummary(
            isAuthenticated = isUserAuthenticated,
            userId = currentUserId.orEmpty(),
            displayName = if (isUserAuthenticated) {
                getFirebaseAuthOrNull(getApplication())?.currentUser?.displayName.orEmpty()
                    .ifBlank { "Conta Google Conectada" }
            } else {
                "Modo Local (Sem Conta)"
            },
            email = if (isUserAuthenticated) {
                getFirebaseAuthOrNull(getApplication())?.currentUser?.email.orEmpty()
            } else {
                "Sincronização em nuvem desativada"
            },
            errorMessage = firestoreInitError
        )
    )

    init {
        viewModelScope.launch {
            runCatching {
                conversationStateManager.ensureDefaultSessionExists()
                offlineVoiceCommandRepository.ensureDefaultCommandsSeeded()
                if (isCloudAuthenticated) {
                    getFirebaseAuthOrNull(getApplication())?.currentUser?.let { user ->
                        cloudRepository?.upsertUserProfile(user)
                    }
                }
            }.onFailure { err ->
                Log.w("OpenJarvisVM", "Startup initialization warning: ${err.message}")
            }
        }
        // Catálogo dinâmico de modelos (ponto 4): atualiza ao abrir o app.
        refreshModelCatalogs()
        viewModelScope.launch {
            speechController.waveformSamples.collect { samples ->
                coordinator.updateVoiceState { it.copy(waveformSamples = samples) }
            }
        }
    }

    val settings: StateFlow<JarvisSettings> = settingsDataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JarvisSettings()
    )

    private val _geminiModelCatalog = MutableStateFlow(
        DynamicModelCatalog.CatalogResult(
            DynamicModelCatalog.GEMINI_FALLBACK_MODELS, fromApi = false, fetchedAt = 0L
        )
    )
    val geminiModelCatalog: StateFlow<DynamicModelCatalog.CatalogResult> =
        _geminiModelCatalog.asStateFlow()

    private val _externalModelCatalogs =
        MutableStateFlow<Map<String, DynamicModelCatalog.CatalogResult>>(emptyMap())
    val externalModelCatalogs: StateFlow<Map<String, DynamicModelCatalog.CatalogResult>> =
        _externalModelCatalogs.asStateFlow()

    /**
     * Puxa os nomes reais dos modelos das APIs com as chaves do usuário
     * (Gemini quando houver chave; provedores externos cadastrados).
     * Chamado ao abrir o app e ao abrir o seletor de modelo.
     */
    fun refreshModelCatalogs(force: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                val app = getApplication<android.app.Application>()
                DynamicModelCatalog.cachedModels(app, "gemini")?.let {
                    _geminiModelCatalog.value = it
                }
                _geminiModelCatalog.value =
                    DynamicModelCatalog.refreshGeminiModels(app, apiKey = com.example.cloud.GeminiAccess.ownApiKey(app), force = force)
                val catalogs = _externalModelCatalogs.value.toMutableMap()
                externalAiRepository.providers.value.forEach { provider ->
                    catalogs[provider.id] = DynamicModelCatalog.refreshExternalModels(
                        app, provider, externalAiRepository.getApiKey(provider.id), force
                    )
                }
                _externalModelCatalogs.value = catalogs
            }.onFailure { err ->
                Log.w("OpenJarvisVM", "refreshModelCatalogs: ${err.message}")
            }
        }
    }

    val floatingHudState: StateFlow<FloatingHudRuntimeState> = coordinator.floatingHudState

    val speechVisualizerTelemetry: StateFlow<com.example.voice.SpeechVisualizerTelemetry> =
        speechController.visualizerTelemetry

    val sessions: StateFlow<List<ConversationSessionEntity>> = conversationStateManager.sessions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val activeSessionId: StateFlow<String> = conversationStateManager.activeSessionId

    val messages: StateFlow<List<ChatMessageEntity>> = conversationStateManager.activeMessages.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val memories: StateFlow<List<MemoryEntity>> = database.memoryDao().observeMemories().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val voiceCommands: StateFlow<List<VoiceCommandEntity>> = database.voiceCommandDao().observeCommands().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val offlineVoiceCommands: StateFlow<List<OfflineVoiceCommandEntity>> =
        offlineVoiceCommandRepository.observeCommands().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val traces: StateFlow<List<TraceEntity>> = database.traceDao().observeTraces().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val voiceCommandLogs: StateFlow<List<VoiceCommandLogEntity>> =
        voiceCommandHistoryRepository.observeRecentLogs(limit = 200).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val assistantState: StateFlow<AssistantState> = conversationStateManager.assistantState
    val networkState: StateFlow<NetworkEngineState> = networkEngineManager.state
    val lanServerState: StateFlow<LanServerState> = coordinator.lanServerState
    val voiceState: StateFlow<VoiceRuntimeState> = coordinator.voiceState
    val wakeWordState: StateFlow<WakeWordDetectorState> = coordinator.wakeWordState
    val liveVoiceState: StateFlow<LiveVoiceState> = coordinator.geminiLiveManager.state
    val ttsStatus: StateFlow<TtsStatus> = speechController.ttsStatus
    val availableTtsVoices: StateFlow<List<TtsVoiceOption>> = speechController.availableVoices
    val activeTtsVoiceName: StateFlow<String> = speechController.activeVoiceName
    val isTtsSpeaking: StateFlow<Boolean> = speechController.isSpeaking
    val guidedTour: StateFlow<GuidedTourState> = appSelfController.guidedTour
    val uiCommands: SharedFlow<AppUiCommand> = appSelfController.uiCommands
    val updateState: StateFlow<AppUpdateState> = appUpdateManager.state
    val fdroidRepoStatus: StateFlow<FdroidRepoCheckState> = appUpdateManager.fdroidStatus
    val currentVersionLabel: String =
        "v${appUpdateManager.currentVersionName} (build ${appUpdateManager.currentVersionCode})"
    val screenShareState: StateFlow<ScreenShareState> = screenVisionManager.state
    val deviceControlServiceState: StateFlow<DeviceControlServiceState> = coordinator.deviceControlServiceState
    val selfEvolutionState: StateFlow<SelfEvolutionState> = selfEvolutionManager.state
    val hasGitHubToken: StateFlow<Boolean> = selfEvolutionManager.hasToken

    // External AI Providers (Claude, OpenAI, DeepSeek, OpenRouter, Groq, Custom)
    val externalProviders: StateFlow<List<ExternalAiProviderConfig>> = externalAiRepository.providers
    val activeExternalProviderId: StateFlow<String?> = externalAiRepository.activeProviderId
    private val _externalProbeResult = MutableStateFlow<ExternalAiProbeResult?>(null)
    val externalProbeResult: StateFlow<ExternalAiProbeResult?> = _externalProbeResult.asStateFlow()
    private val _probingExternalProviderId = MutableStateFlow<String?>(null)
    val probingExternalProviderId: StateFlow<String?> = _probingExternalProviderId.asStateFlow()

    // Skills, Plugins & Agents
    val agents: StateFlow<List<JarvisAgent>> = extensionsRepository.agents
    val skills: StateFlow<List<JarvisSkill>> = extensionsRepository.skills
    val plugins: StateFlow<List<JarvisPlugin>> = extensionsRepository.plugins
    private val _lastPluginTestResult = MutableStateFlow<PluginExecutionResult?>(null)
    val lastPluginTestResult: StateFlow<PluginExecutionResult?> = _lastPluginTestResult.asStateFlow()

    // ClaudeCode / Codex Autonomous Coding Studio
    val codingState: StateFlow<CodingSessionState> = codingAgentEngine.state

    // Local Model Verification & Diagnostics
    val lastLocalModelTestResult: StateFlow<com.example.engine.OllamaModelTestResult?> =
        localModelDownloadManager.lastModelTestResult
    val isTestingLocalModel: StateFlow<Boolean> = localModelDownloadManager.isTestingModel

    // Everyday AI Intelligence Suite (Docs, Deep Research, Maps Grounding, Decide, Semantic Match)
    private val _everydayToolsState = MutableStateFlow(EverydayToolsUiState())
    val everydayToolsState: StateFlow<EverydayToolsUiState> = _everydayToolsState.asStateFlow()
    private var deepResearchJob: Job? = null

    val deviceSettingsSnapshot: StateFlow<DeviceSettingsSnapshot> = deviceControlServiceState
        .map { it.snapshot }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = deviceSettingsController.readSnapshot()
        )

    val ollamaHealth: StateFlow<OllamaHealthStatus?> = networkState
        .map { it.ollamaHealth }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    private val _streamingState = MutableStateFlow<StreamingUiState>(StreamingUiState.Idle)
    val streamingState: StateFlow<StreamingUiState> = _streamingState.asStateFlow()

    private val _isProbingOllama = MutableStateFlow(false)
    val isProbingOllama: StateFlow<Boolean> = _isProbingOllama.asStateFlow()

    private val _geminiProbeResult = MutableStateFlow<GeminiApiProbeResult?>(null)
    val geminiProbeResult: StateFlow<GeminiApiProbeResult?> = _geminiProbeResult.asStateFlow()

    private val _isProbingGemini = MutableStateFlow(false)
    val isProbingGemini: StateFlow<Boolean> = _isProbingGemini.asStateFlow()

    private var promptJob: Job? = null
    private var foregroundWakeResumeJob: Job? = null
    private var isAppInForeground: Boolean = true
    private var isNativeConsoleActive: Boolean = true
    private var isVerifyingForegroundWakeWord: Boolean = false

    fun sendPrompt(
        prompt: String,
        sourceTag: String = "TEXT",
        speakReply: Boolean? = null,
        sttConfidence: Float = -1f
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return

        val commandSource = when (sourceTag) {
            CommandSource.VOICE_STT.tag -> CommandSource.VOICE_STT
            CommandSource.VOICE_BG.tag -> CommandSource.VOICE_BG
            CommandSource.LAN_TRIGGER.tag -> CommandSource.LAN_TRIGGER
            CommandSource.SCREEN_VISION.tag -> CommandSource.SCREEN_VISION
            CommandSource.TOOL_TEST.tag -> CommandSource.TOOL_TEST
            else -> CommandSource.TEXT
        }

        // Stop any currently playing TTS before processing a new turn
        speechController.stopSpeaking()

        promptJob?.cancel()
        promptJob = viewModelScope.launch {
            val currentSettings = settings.value
            val shouldSpeak = speakReply ?: currentSettings.autoSpeakResponses
            val isVoiceInitiated = commandSource == CommandSource.VOICE_STT || commandSource == CommandSource.VOICE_BG
            var didTriggerSpeech = false
            val initialEngine = when (currentSettings.routingMode) {
                RoutingMode.OLLAMA -> EngineType.OLLAMA
                RoutingMode.EXTERNAL_API -> EngineType.EXTERNAL_API
                RoutingMode.OFFLINE -> EngineType.OFFLINE
                else -> EngineType.GEMINI
            }
            val initialModel = when (initialEngine) {
                EngineType.OLLAMA -> currentSettings.ollamaModel
                EngineType.EXTERNAL_API -> externalAiRepository.getActiveProvider()?.model ?: "API Externa"
                else -> currentSettings.geminiModel
            }
            _streamingState.value = StreamingUiState.Streaming(
                text = "",
                engineType = initialEngine,
                modelName = initialModel
            )

            try {
                conversationStateManager.executeCommand(
                    prompt = clean,
                    source = commandSource,
                    sttConfidence = sttConfidence
                ).collect { event ->
                    when (event) {
                        is InferenceStreamEvent.Chunk -> {
                            _streamingState.value = StreamingUiState.Streaming(
                                text = event.accumulatedText,
                                engineType = event.engineType,
                                modelName = event.modelName
                            )
                        }

                        is InferenceStreamEvent.Completed -> {
                            _streamingState.value = StreamingUiState.Idle
                            if (shouldSpeak && event.fullText.isNotBlank()) {
                                didTriggerSpeech = true
                                speakText(event.fullText)
                            }
                        }

                        is InferenceStreamEvent.Error -> {
                            _streamingState.value = StreamingUiState.Error(event.message)
                            if (shouldSpeak && isVoiceInitiated && event.message.isNotBlank()) {
                                didTriggerSpeech = true
                                speakText(event.message)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                _streamingState.value = StreamingUiState.Idle
                throw e
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "Erro inesperado ao processar solicitação."
                _streamingState.value = StreamingUiState.Error(errMsg)
                if (shouldSpeak && isVoiceInitiated) {
                    didTriggerSpeech = true
                    speakText(errMsg)
                }
            } finally {
                if (_streamingState.value is StreamingUiState.Streaming) {
                    _streamingState.value = StreamingUiState.Idle
                }
                if (!didTriggerSpeech &&
                    !voiceState.value.isSpeaking &&
                    !isTtsSpeaking.value &&
                    !voiceState.value.isListening
                ) {
                    coordinator.updateVoiceState {
                        it.copy(statusText = "Pronto para escutar")
                    }
                    scheduleForegroundWakeWordResume(delayMs = 550L)
                }
            }
        }
    }

    fun speakText(text: String, onFinished: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onFinished?.invoke()
            return
        }
        pauseForegroundWakeWord("A.O.Jarvis falando…")
        conversationStateManager.updatePhase(AssistantPhase.Speaking(text.take(60)))
        coordinator.updateVoiceState {
            it.copy(isListening = false, isSpeaking = true, statusText = "A.O.Jarvis falando…")
        }
        speechController.speak(text) {
            conversationStateManager.updatePhase(AssistantPhase.Idle)
            coordinator.updateVoiceState {
                it.copy(isSpeaking = false, statusText = "Pronto para escutar")
            }
            if (onFinished != null) {
                onFinished()
            } else {
                scheduleForegroundWakeWordResume(delayMs = 550L)
            }
        }
    }

    fun stopSpeaking() {
        speechController.stopSpeaking()
        conversationStateManager.updatePhase(AssistantPhase.Idle)
        coordinator.updateVoiceState {
            it.copy(isSpeaking = false, statusText = "Pronto para escutar")
        }
        scheduleForegroundWakeWordResume(delayMs = 350L)
    }

    fun testTtsVoice() {
        speakText("Olá! Aqui é o A.O.Jarvis. A síntese de voz está funcionando perfeitamente.")
    }

    fun previewTtsSample(
        sampleText: String,
        voiceNameOverride: String? = null
    ) {
        val textToSpeak = sampleText.trim().ifBlank {
            "Olá! Aqui é o A.O.Jarvis. Esta é uma prévia da minha voz configurada."
        }
        val current = settings.value
        pauseForegroundWakeWord("Testando voz TTS…")
        conversationStateManager.updatePhase(AssistantPhase.Speaking(textToSpeak.take(60)))
        coordinator.updateVoiceState {
            it.copy(isListening = false, isSpeaking = true, statusText = "Testando voz TTS…")
        }
        speechController.previewVoice(
            text = textToSpeak,
            voiceNameOverride = voiceNameOverride ?: current.ttsVoiceName,
            speechRateOverride = current.ttsSpeechRate,
            pitchOverride = current.ttsPitch
        ) {
            conversationStateManager.updatePhase(AssistantPhase.Idle)
            coordinator.updateVoiceState {
                it.copy(isSpeaking = false, statusText = "Pronto para escutar")
            }
            scheduleForegroundWakeWordResume(delayMs = 550L)
        }
    }

    fun reinitializeTts() {
        speechController.reinitializeTts()
    }

    fun refreshTtsVoices() {
        speechController.refreshVoices()
    }

    fun updateTtsVoiceName(voiceName: String) = viewModelScope.launch {
        settingsDataStore.updateTtsVoiceName(voiceName)
    }

    fun updateTtsSpeechRate(rate: Float) = viewModelScope.launch {
        settingsDataStore.updateTtsSpeechRate(rate)
    }

    fun updateTtsPitch(pitch: Float) = viewModelScope.launch {
        settingsDataStore.updateTtsPitch(pitch)
    }

    fun resetTtsSettings() = viewModelScope.launch {
        settingsDataStore.resetTtsSettings()
    }

    fun openSystemTtsSettings(): IntegrationResult {
        val app = getApplication<Application>()
        return runCatching {
            val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
            IntegrationResult(
                success = true,
                message = "Configurações de TTS do Android abertas.",
                toolName = "system_tts_settings"
            )
        }.getOrElse {
            IntegrationResult(
                success = false,
                message = "Não foi possível abrir as configurações de TTS do sistema.",
                toolName = "system_tts_settings"
            )
        }
    }

    // Battery Optimization Check & Exemption Request
    fun refreshBatteryOptimizationStatus() {
        _batteryOptimizationStatus.value = batteryOptimizationManager.readStatus()
    }

    fun createBatteryOptimizationRequestIntent(): Intent {
        return batteryOptimizationManager.createBestExemptionIntent()
    }

    fun openBatteryOptimizationSettings(): IntegrationResult {
        return batteryOptimizationManager.openBatteryOptimizationSettings().also {
            refreshBatteryOptimizationStatus()
        }
    }

    // Self-navigation & Guided Tour
    fun reportCurrentDestination(destination: AppDestination) {
        appSelfController.reportCurrentDestination(destination)
    }

    fun startGuidedTour() {
        val step = appSelfController.startGuidedTour()
        if (settings.value.autoSpeakResponses) {
            speakText(step.narration)
        }
    }

    fun nextTourStep() {
        val step = appSelfController.nextTourStep()
        if (step != null && settings.value.autoSpeakResponses) {
            speakText(step.narration)
        } else if (step == null) {
            stopSpeaking()
        }
    }

    fun stopGuidedTour() {
        appSelfController.stopGuidedTour()
        stopSpeaking()
    }

    fun syncForegroundWakeWordMonitoring(
        appInForeground: Boolean,
        isNativeConsoleMode: Boolean
    ) {
        isAppInForeground = appInForeground
        isNativeConsoleActive = isNativeConsoleMode
        evaluateForegroundWakeWordState()
    }

    private fun pauseForegroundWakeWord(reason: String? = null) {
        foregroundWakeResumeJob?.cancel()
        isVerifyingForegroundWakeWord = false
        if (!voiceState.value.isBackgroundRunning) {
            wakeWordDetector.stopMonitoring(reason)
        }
    }

    private fun scheduleForegroundWakeWordResume(delayMs: Long = 400L) {
        foregroundWakeResumeJob?.cancel()
        foregroundWakeResumeJob = viewModelScope.launch {
            delay(delayMs)
            evaluateForegroundWakeWordState()
        }
    }

    private fun evaluateForegroundWakeWordState() {
        val currentSettings = settings.value
        val vState = voiceState.value
        val liveState = liveVoiceState.value
        val shouldMonitor = isAppInForeground &&
            isNativeConsoleActive &&
            currentSettings.audioRecordWakeWordEnabled &&
            !com.example.core.PrivacyActionPolicy.isMicPaused(getApplication()) &&
            !vState.isBackgroundRunning &&
            !vState.isListening &&
            !vState.isSpeaking &&
            !vState.isProcessingVoice &&
            !isTtsSpeaking.value &&
            !isVerifyingForegroundWakeWord &&
            liveState !is LiveVoiceState.Active &&
            liveState !is LiveVoiceState.Connecting

        if (shouldMonitor) {
            wakeWordDetector.startMonitoring(
                phrase = currentSettings.wakeWord,
                sensitivityLevel = currentSettings.wakeWordSensitivity,
                onCandidateDetected = {
                    viewModelScope.launch {
                        handleForegroundWakeWordCandidate()
                    }
                }
            )
        } else if (!vState.isBackgroundRunning && !isVerifyingForegroundWakeWord) {
            val reason = when {
                com.example.core.PrivacyActionPolicy.isMicPaused(getApplication()) ->
                    "Microfone pausado por você (Privacidade e Segurança)"
                !currentSettings.audioRecordWakeWordEnabled -> "Detecção \"Hey Jarvis\" desativada"
                vState.isListening -> "Ouvindo comando…"
                vState.isSpeaking || isTtsSpeaking.value -> "A.O.Jarvis falando…"
                else -> "Standby AudioRecord pausado"
            }
            wakeWordDetector.stopMonitoring(reason)
        }
    }

    private fun handleForegroundWakeWordCandidate() {
        val currentSettings = settings.value
        if (!isAppInForeground ||
            !isNativeConsoleActive ||
            !currentSettings.audioRecordWakeWordEnabled ||
            voiceState.value.isBackgroundRunning ||
            voiceState.value.isListening ||
            voiceState.value.isSpeaking ||
            isTtsSpeaking.value
        ) {
            wakeWordDetector.setVerifyingPhrase(false)
            return
        }

        isVerifyingForegroundWakeWord = true
        wakeWordDetector.setVerifyingPhrase(true, "Hey Jarvis ativado — ouvindo…")
        speechController.playActivationChime()
        conversationStateManager.updatePhase(AssistantPhase.ListeningCommand(isFollowUp = true))
        coordinator.updateVoiceState {
            it.copy(
                isListening = true,
                isSpeaking = false,
                errorMessage = null,
                partialTranscript = "",
                statusText = "Hey Jarvis ativado — pode falar!"
            )
        }

        var capturedConfidence = -1f
        speechController.startListening(
            preferOffline = currentSettings.preferOfflineStt,
            interruptSpeaking = false,
            onReady = {
                coordinator.updateVoiceState {
                    it.copy(isListening = true, statusText = "Hey Jarvis ativado — pode falar!")
                }
            },
            onPartial = { partial ->
                coordinator.updateVoiceState { it.copy(partialTranscript = partial) }
            },
            onFinal = { transcript ->
                isVerifyingForegroundWakeWord = false
                coordinator.updateVoiceState {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        partialTranscript = "",
                        lastSttConfidence = capturedConfidence,
                        statusText = "Processando comando…"
                    )
                }

                val match = AudioRecordWakeWordDetector.matchWakePhrase(transcript, currentSettings.wakeWord)
                when {
                    match.matched && match.inlineCommand.isNotBlank() -> {
                        onForegroundWakeWordConfirmed(
                            rawTranscript = transcript,
                            inlineCommand = match.inlineCommand,
                            confidence = capturedConfidence
                        )
                    }

                    match.matched && match.inlineCommand.isBlank() -> {
                        // User spoke only "Hey Jarvis" -> confirm by voice and then open command mic
                        onForegroundWakeWordConfirmed(
                            rawTranscript = transcript,
                            inlineCommand = "",
                            confidence = capturedConfidence
                        )
                    }

                    else -> {
                        // AudioRecord already consumed the initial "Hey Jarvis" burst before SpeechRecognizer
                        // opened, so this transcript IS the user's command — execute it instead of dropping it!
                        wakeWordDetector.recordSuccessfulDetection(transcript)
                        sendPrompt(
                            prompt = transcript,
                            sourceTag = CommandSource.VOICE_STT.tag,
                            speakReply = currentSettings.autoSpeakResponses,
                            sttConfidence = capturedConfidence
                        )
                    }
                }
            },
            onRms = { rms ->
                coordinator.updateVoiceState { it.copy(rmsDb = rms) }
            },
            onConfidence = { conf ->
                capturedConfidence = conf
            },
            onError = { code, msg ->
                isVerifyingForegroundWakeWord = false
                wakeWordDetector.setVerifyingPhrase(false)
                val displayError = if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    null
                } else {
                    msg
                }
                conversationStateManager.updatePhase(
                    if (displayError != null) AssistantPhase.Error(displayError) else AssistantPhase.Idle
                )
                coordinator.updateVoiceState {
                    it.copy(
                        isListening = false,
                        rmsDb = 0f,
                        partialTranscript = "",
                        statusText = "Pronto para escutar",
                        errorMessage = displayError
                    )
                }
                scheduleForegroundWakeWordResume(delayMs = 500L)
            }
        )
    }

    private fun onForegroundWakeWordConfirmed(
        rawTranscript: String,
        inlineCommand: String,
        confidence: Float
    ) {
        isVerifyingForegroundWakeWord = false
        wakeWordDetector.recordSuccessfulDetection(rawTranscript)
        val currentSettings = settings.value

        if (inlineCommand.isNotBlank()) {
            sendPrompt(
                prompt = inlineCommand,
                sourceTag = CommandSource.VOICE_STT.tag,
                speakReply = currentSettings.autoSpeakResponses,
                sttConfidence = confidence
            )
        } else if (currentSettings.autoSpeakResponses) {
            speakText("Sim, pode falar.") {
                viewModelScope.launch {
                    delay(240L)
                    startDirectVoiceListening(triggeredByWakeWord = true)
                }
            }
        } else {
            viewModelScope.launch {
                delay(200L)
                startDirectVoiceListening(triggeredByWakeWord = true)
            }
        }
    }

    fun onMicButtonClicked() {
        val vState = voiceState.value
        if (vState.isBackgroundRunning) {
            coordinator.togglePauseBackgroundService(getApplication())
            return
        }

        if (vState.isListening) {
            val capturedPartial = vState.partialTranscript.trim()
            speechController.stopListening()
            conversationStateManager.updatePhase(AssistantPhase.Idle)
            coordinator.updateVoiceState {
                it.copy(
                    isListening = false,
                    rmsDb = 0f,
                    partialTranscript = "",
                    statusText = if (capturedPartial.isNotBlank()) "Processando comando de voz…" else "Escuta parada"
                )
            }
            if (capturedPartial.isNotBlank()) {
                sendPrompt(
                    prompt = capturedPartial,
                    sourceTag = CommandSource.VOICE_STT.tag,
                    speakReply = settings.value.autoSpeakResponses
                )
            } else {
                scheduleForegroundWakeWordResume(delayMs = 450L)
            }
            return
        }

        startDirectVoiceListening(triggeredByWakeWord = false)
    }

    private fun startDirectVoiceListening(triggeredByWakeWord: Boolean) {
        val wasMonitoringWake = wakeWordDetector.state.value.isMonitoring
        pauseForegroundWakeWord(if (triggeredByWakeWord) "Ativado por \"Hey Jarvis\"" else "Microfone manual ativo")
        stopLiveSession()
        speechController.stopSpeaking()
        val currentSettings = settings.value
        conversationStateManager.updatePhase(AssistantPhase.ListeningCommand(isFollowUp = triggeredByWakeWord))
        coordinator.updateVoiceState {
            it.copy(
                isListening = true,
                isSpeaking = false,
                errorMessage = null,
                partialTranscript = "",
                statusText = when {
                    triggeredByWakeWord -> "Hey Jarvis ativado — pode falar!"
                    currentSettings.preferOfflineStt -> "Ouvindo (STT Offline pref.)…"
                    else -> "Ouvindo (STT Nativo)…"
                }
            )
        }

        viewModelScope.launch {
            // Ensure AudioRecord HAL has released the mic before SpeechRecognizer binds
            if (wasMonitoringWake) {
                delay(180L)
            }
            if (!voiceState.value.isListening) return@launch

            var capturedConfidence = -1f
            speechController.startListening(
                preferOffline = currentSettings.preferOfflineStt,
                onReady = {
                    coordinator.updateVoiceState { it.copy(isListening = true) }
                },
                onPartial = { partial ->
                    coordinator.updateVoiceState { it.copy(partialTranscript = partial) }
                },
                onFinal = { transcript ->
                    coordinator.updateVoiceState {
                        it.copy(
                            isListening = false,
                            rmsDb = 0f,
                            partialTranscript = "",
                            lastSttConfidence = capturedConfidence,
                            statusText = "Processando comando…"
                        )
                    }
                    sendPrompt(
                        prompt = transcript,
                        sourceTag = CommandSource.VOICE_STT.tag,
                        speakReply = currentSettings.autoSpeakResponses,
                        sttConfidence = capturedConfidence
                    )
                },
                onRms = { rms ->
                    coordinator.updateVoiceState { it.copy(rmsDb = rms) }
                },
                onConfidence = { confidence ->
                    capturedConfidence = confidence
                },
                onError = { code, msg ->
                    val displayError = if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        null
                    } else {
                        msg
                    }
                    conversationStateManager.updatePhase(
                        if (displayError != null) AssistantPhase.Error(displayError) else AssistantPhase.Idle
                    )
                    coordinator.updateVoiceState {
                        it.copy(
                            isListening = false,
                            rmsDb = 0f,
                            partialTranscript = "",
                            statusText = "Pronto para escutar",
                            errorMessage = displayError
                        )
                    }
                    scheduleForegroundWakeWordResume(delayMs = 500L)
                }
            )
        }
    }

    fun toggleBackgroundService() {
        if (voiceState.value.isBackgroundRunning) {
            coordinator.stopBackgroundService(getApplication())
            scheduleForegroundWakeWordResume(delayMs = 600L)
        } else {
            pauseForegroundWakeWord("Transferindo escuta para serviço em 2º plano")
            stopLiveSession()
            speechController.stopListening()
            speechController.stopSpeaking()
            coordinator.startBackgroundService(getApplication())
        }
    }

    fun startBackgroundServiceExplicitly() {
        if (!voiceState.value.isBackgroundRunning) {
            pauseForegroundWakeWord("Transferindo escuta para serviço em 2º plano")
            stopLiveSession()
            speechController.stopListening()
            speechController.stopSpeaking()
            coordinator.startBackgroundService(getApplication())
        }
    }

    fun stopBackgroundServiceExplicitly() {
        if (voiceState.value.isBackgroundRunning) {
            coordinator.stopBackgroundService(getApplication())
            scheduleForegroundWakeWordResume(delayMs = 600L)
        }
    }

    fun startLiveSession() {
        pauseForegroundWakeWord("Gemini Live ativo")
        if (voiceState.value.isBackgroundRunning) {
            coordinator.stopBackgroundService(getApplication())
        }
        speechController.stopListening()
        speechController.stopSpeaking()

        val currentSettings = settings.value
        val unifiedSelfAwareness = orchestrator.buildUnifiedSelfAwarenessContext(currentSettings)
        coordinator.geminiLiveManager.startSession(
            settings = currentSettings,
            memories = memories.value,
            selfAwarenessContext = unifiedSelfAwareness,
            onSessionEnded = { durationMs, error ->
                viewModelScope.launch {
                    orchestrator.recordLiveTrace(durationMs, currentSettings.liveVoiceName, error)
                }
                scheduleForegroundWakeWordResume(delayMs = 500L)
            }
        )
    }

    fun startLiveTranslationSession(sourceLanguage: String, targetLanguage: String) {
        pauseForegroundWakeWord("Tradutor ao vivo ativo")
        if (voiceState.value.isBackgroundRunning) {
            coordinator.stopBackgroundService(getApplication())
        }
        speechController.stopListening()
        speechController.stopSpeaking()

        val currentSettings = settings.value
        coordinator.geminiLiveManager.startTranslationSession(
            settings = currentSettings,
            sourceLanguage = sourceLanguage,
            targetLanguage = targetLanguage,
            onSessionEnded = { durationMs, error ->
                viewModelScope.launch {
                    orchestrator.recordLiveTrace(durationMs, "${currentSettings.liveVoiceName} (Tradutor)", error)
                }
                scheduleForegroundWakeWordResume(delayMs = 500L)
            }
        )
    }

    fun stopLiveSession() {
        val currentVoice = settings.value.liveVoiceName
        coordinator.geminiLiveManager.stopSession { durationMs ->
            viewModelScope.launch {
                orchestrator.recordLiveTrace(durationMs, currentVoice, null)
            }
        }
    }

    fun probeOllama(urlOverride: String? = null) {
        viewModelScope.launch {
            _isProbingOllama.value = true
            val targetUrl = urlOverride ?: settings.value.ollamaBaseUrl
            networkEngineManager.probeOllama(targetUrl)
            _isProbingOllama.value = false
        }
    }

    fun probeGeminiApi(modelOverride: String? = null) {
        viewModelScope.launch {
            _isProbingGemini.value = true
            val targetModel = modelOverride ?: settings.value.geminiModel
            _geminiProbeResult.value = coordinator.geminiEngine.probeConnectivity(targetModel)
            _isProbingGemini.value = false
        }
    }

    fun refreshNetworkState() {
        networkEngineManager.refreshNetworkState()
    }

    // Session & History management (Local Room + Firestore Cloud Sync when signed in)
    fun createNewSession() = viewModelScope.launch {
        val newId = conversationStateManager.createNewSession()
        cloudRepository?.upsertSession(sessionId = newId, title = "Nova Conversa", messageCount = 0L)
    }

    fun switchSession(sessionId: String) = viewModelScope.launch {
        conversationStateManager.switchSession(sessionId)
    }

    fun deleteSession(sessionId: String) = viewModelScope.launch {
        if (sessionId == DEFAULT_SESSION_ID) {
            conversationStateManager.clearActiveSession()
        } else {
            conversationStateManager.deleteSession(sessionId)
            cloudRepository?.deleteSession(sessionId)
        }
    }

    fun clearChat() = viewModelScope.launch {
        conversationStateManager.clearActiveSession()
    }

    fun dismissStreamError() {
        if (_streamingState.value is StreamingUiState.Error) {
            _streamingState.value = StreamingUiState.Idle
        }
    }

    fun clearVoiceError() {
        coordinator.updateVoiceState { it.copy(errorMessage = null) }
    }

    fun clearLiveError() {
        coordinator.geminiLiveManager.clearError()
    }

    fun clearTraces() = viewModelScope.launch { database.traceDao().clearAll() }

    fun deleteVoiceCommandLog(id: Long) = viewModelScope.launch {
        voiceCommandHistoryRepository.deleteLog(id)
    }

    fun clearVoiceCommandLogs() = viewModelScope.launch {
        voiceCommandHistoryRepository.clearAll()
    }

    fun addVoiceCommand(trigger: String, actionType: String, payload: String) = viewModelScope.launch {
        val cleanTrigger = trigger.trim()
        val cleanPayload = payload.trim()
        if (cleanTrigger.isEmpty() || cleanPayload.isEmpty()) return@launch
        val localId = database.voiceCommandDao().insertCommand(
            VoiceCommandEntity(
                triggerPhrase = cleanTrigger,
                actionType = actionType,
                actionPayload = cleanPayload,
                enabled = true
            )
        )
        cloudRepository?.addVoiceCommand(
            triggerPhrase = cleanTrigger,
            actionType = actionType,
            actionPayload = cleanPayload,
            enabled = true,
            docIdOverride = "cmd_$localId"
        )
    }

    fun toggleVoiceCommand(command: VoiceCommandEntity) = viewModelScope.launch {
        val nextEnabled = !command.enabled
        database.voiceCommandDao().updateCommand(command.copy(enabled = nextEnabled))
        cloudRepository?.addVoiceCommand(
            triggerPhrase = command.triggerPhrase,
            actionType = command.actionType,
            actionPayload = command.actionPayload,
            enabled = nextEnabled,
            docIdOverride = "cmd_${command.id}"
        )
    }

    fun deleteVoiceCommand(id: Long) = viewModelScope.launch {
        database.voiceCommandDao().deleteCommand(id)
        cloudRepository?.deleteVoiceCommand("cmd_$id")
    }

    // Essential Offline Voice Commands (Local Room Table)
    fun addOfflineVoiceCommand(
        triggerPhrase: String,
        aliases: String,
        actionKey: String,
        actionArgument: String,
        description: String
    ) = viewModelScope.launch {
        if (triggerPhrase.isBlank() || actionKey.isBlank()) return@launch
        offlineVoiceCommandRepository.addCommand(
            triggerPhrase = triggerPhrase,
            aliases = aliases,
            actionKey = actionKey,
            actionArgument = actionArgument,
            description = description
        )
    }

    fun toggleOfflineVoiceCommand(command: OfflineVoiceCommandEntity) = viewModelScope.launch {
        offlineVoiceCommandRepository.toggleCommand(command)
    }

    fun deleteOfflineVoiceCommand(id: Long) = viewModelScope.launch {
        offlineVoiceCommandRepository.deleteCommand(id)
    }

    fun addMemory(key: String, content: String, category: String) = viewModelScope.launch {
        val cleanKey = key.trim()
        val cleanContent = content.trim()
        val cleanCategory = category.trim().ifBlank { "Geral" }
        if (cleanKey.isEmpty() || cleanContent.isEmpty()) return@launch
        val localId = database.memoryDao().insertMemory(
            MemoryEntity(
                key = cleanKey,
                content = cleanContent,
                category = cleanCategory
            )
        )
        cloudRepository?.addMemory(
            key = cleanKey,
            content = cleanContent,
            category = cleanCategory,
            docIdOverride = "mem_$localId"
        )
    }

    fun deleteMemory(id: Long) = viewModelScope.launch {
        database.memoryDao().deleteMemory(id)
        cloudRepository?.deleteMemory("mem_$id")
    }

    fun updateSkipAccountSignIn(skipped: Boolean) = viewModelScope.launch {
        settingsDataStore.updateSkipAccountSignIn(skipped)
    }

    fun syncAllToCloud() = viewModelScope.launch {
        val repo = cloudRepository
        if (!isCloudAuthenticated || repo == null) {
            _cloudStatusMessage.value = "Conecte sua conta Google para sincronizar com o Firestore."
            return@launch
        }
        _isCloudSyncing.value = true
        _cloudStatusMessage.value = "Sincronizando dados com o Firebase Firestore…"
        var syncedCount = 0
        var hadError = false
        try {
            getFirebaseAuthOrNull(getApplication())?.currentUser?.let { user ->
                if (repo.upsertUserProfile(user).isFailure) hadError = true
            }
            val localMemories = database.memoryDao().getAllMemories()
            localMemories.forEach { mem ->
                val res = repo.addMemory(
                    key = mem.key,
                    content = mem.content,
                    category = mem.category,
                    docIdOverride = "mem_${mem.id}"
                )
                if (res.isSuccess) syncedCount++ else hadError = true
            }
            val localCommands = voiceCommands.value
            localCommands.forEach { cmd ->
                val res = repo.addVoiceCommand(
                    triggerPhrase = cmd.triggerPhrase,
                    actionType = cmd.actionType,
                    actionPayload = cmd.actionPayload,
                    enabled = cmd.enabled,
                    docIdOverride = "cmd_${cmd.id}"
                )
                if (res.isSuccess) syncedCount++ else hadError = true
            }
            val localSessions = sessions.value
            localSessions.forEach { sess ->
                val count = database.chatMessageDao().countMessagesInSession(sess.id).toLong()
                val res = repo.upsertSession(
                    sessionId = sess.id,
                    title = sess.title,
                    messageCount = count
                )
                if (res.isSuccess) syncedCount++ else hadError = true
            }
            _cloudStatusMessage.value = if (hadError) {
                "Sincronização parcial ($syncedCount itens enviados)."
            } else {
                "Tudo sincronizado no Firestore ($syncedCount itens)."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _cloudStatusMessage.value = e.localizedMessage ?: "Falha ao sincronizar com o Firestore."
        } finally {
            _isCloudSyncing.value = false
        }
    }

    // Default Digital Assistant Configuration
    fun refreshDefaultAssistantStatus() {
        _defaultAssistantStatus.value = defaultAssistantManager.readStatus()
    }

    fun createDefaultAssistantRoleIntent(): Intent? {
        return defaultAssistantManager.createRequestDefaultAssistantRoleIntent()
    }

    fun openDefaultAssistantSettings(): IntegrationResult {
        return defaultAssistantManager.openSystemAssistantSettings().also {
            refreshDefaultAssistantStatus()
        }
    }

    // Settings updates
    fun updateRoutingMode(mode: RoutingMode) = viewModelScope.launch {
        settingsDataStore.updateRoutingMode(mode)
    }

    fun updateGeminiModel(model: String) = viewModelScope.launch {
        settingsDataStore.updateGeminiModel(model)
    }

    fun updateLiveVoice(voice: String) = viewModelScope.launch {
        settingsDataStore.updateLiveVoice(voice)
    }

    fun updateOllamaConfig(baseUrl: String, model: String) = viewModelScope.launch {
        settingsDataStore.updateOllamaConfig(baseUrl, model)
    }

    fun updateTemperature(temp: Float) = viewModelScope.launch {
        settingsDataStore.updateTemperature(temp)
    }

    fun updateSystemPrompt(prompt: String) = viewModelScope.launch {
        settingsDataStore.updateSystemPrompt(prompt)
    }

    fun updateVoicePreferences(
        wakeWordEnabled: Boolean,
        wakeWord: String,
        preferOfflineStt: Boolean,
        autoSpeakResponses: Boolean
    ) = viewModelScope.launch {
        settingsDataStore.updateVoicePreferences(
            wakeWordEnabled = wakeWordEnabled,
            wakeWord = wakeWord,
            preferOfflineStt = preferOfflineStt,
            autoSpeakResponses = autoSpeakResponses
        )
        wakeWordDetector.updateParameters(wakeWord, settings.value.wakeWordSensitivity)
    }

    fun updateAudioRecordWakeWordConfig(
        enabled: Boolean,
        sensitivity: Float
    ) = viewModelScope.launch {
        settingsDataStore.updateAudioRecordWakeWordConfig(
            enabled = enabled,
            sensitivity = sensitivity
        )
        wakeWordDetector.updateParameters(settings.value.wakeWord, sensitivity)
        if (!enabled && !voiceState.value.isBackgroundRunning) {
            wakeWordDetector.stopMonitoring("Detecção \"Hey Jarvis\" desativada")
        } else {
            scheduleForegroundWakeWordResume(delayMs = 200L)
        }
    }

    fun toggleAudioRecordWakeWord() {
        val current = settings.value
        updateAudioRecordWakeWordConfig(
            enabled = !current.audioRecordWakeWordEnabled,
            sensitivity = current.wakeWordSensitivity
        )
    }

    fun updateBackgroundModePreferences(
        voiceListeningInBgEnabled: Boolean,
        continuousConversationMode: Boolean
    ) = viewModelScope.launch {
        settingsDataStore.updateBackgroundModePreferences(
            voiceListeningInBgEnabled = voiceListeningInBgEnabled,
            continuousConversationMode = continuousConversationMode
        )
    }

    fun updateLanTriggerConfig(enabled: Boolean, port: Int) = viewModelScope.launch {
        settingsDataStore.updateLanTriggerConfig(enabled = enabled, port = port)
    }

    fun regenerateLanTriggerToken() = viewModelScope.launch {
        settingsDataStore.regenerateLanTriggerToken()
    }

    fun sendDesktopBridgeCommand(
        action: String,
        message: String,
        targetDeviceId: String? = null
    ): String {
        val payload = org.json.JSONObject()
            .put("message", message)
            .put("sent_at_ms", System.currentTimeMillis())
        val cmd = coordinator.enqueueCommandForDesktop(
            action = action,
            payload = payload,
            targetDeviceId = targetDeviceId,
            source = "android_ui"
        )
        return cmd.id
    }

    fun updateThemeMode(mode: AppThemeMode) = viewModelScope.launch {
        settingsDataStore.updateThemeMode(mode)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun updateCustomAccentColor(argb: Long) = viewModelScope.launch {
        settingsDataStore.updateCustomAccentColor(argb)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun updateDarkTheme(enabled: Boolean) = viewModelScope.launch {
        settingsDataStore.updateDarkTheme(enabled)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun updateAudioVisualizerMode(mode: com.example.voice.AudioVisualizerMode) = viewModelScope.launch {
        settingsDataStore.updateAudioVisualizerMode(mode)
    }

    fun updateGlobalformConfig(
        config: com.example.voice.GlobalformConfig,
        activateGlobalformMode: Boolean = false
    ) = viewModelScope.launch {
        settingsDataStore.updateGlobalformConfig(
            config = config,
            alsoActivateGlobalformMode = activateGlobalformMode
        )
    }

    // Remote Updates (GitHub Releases & F-Droid)
    fun updateRemoteUpdateConfig(
        githubRepo: String,
        fdroidRepoUrl: String,
        autoCheckUpdates: Boolean
    ) = viewModelScope.launch {
        val normalizedRepo = appUpdateManager.normalizeGitHubRepo(githubRepo)
        settingsDataStore.updateRemoteUpdateConfig(
            githubRepo = normalizedRepo,
            fdroidRepoUrl = fdroidRepoUrl.trim(),
            autoCheckUpdates = autoCheckUpdates
        )
    }

    fun checkForUpdates(repoOverride: String? = null) {
        viewModelScope.launch {
            val targetRepo = repoOverride ?: settings.value.githubRepo
            appUpdateManager.checkForUpdates(targetRepo)
        }
    }

    fun buildRawFdroidUrl(githubRepo: String): String {
        return appUpdateManager.buildRawGitHubFdroidUrl(githubRepo)
    }

    fun buildDefaultFdroidUrl(githubRepo: String): String {
        return appUpdateManager.buildDefaultFdroidPagesUrl(githubRepo)
    }

    fun verifyFdroidRepo(url: String) {
        viewModelScope.launch {
            appUpdateManager.verifyFdroidRepo(url)
        }
    }

    fun openGitHubRelease(url: String): Result<String> {
        return appUpdateManager.openGitHubRelease(url)
    }

    fun openInFdroid(url: String): Result<String> {
        return appUpdateManager.openInFdroid(url)
    }

    // Real-Time Screen Sharing & Visual Identification
    fun createScreenCaptureIntent(): Intent {
        return screenVisionManager.createScreenCaptureIntent(getApplication())
    }

    fun startScreenShare(resultCode: Int, data: Intent) {
        screenVisionManager.startScreenShareService(getApplication(), resultCode, data)
    }

    fun stopScreenShare() {
        screenVisionManager.stopScreenShareService(getApplication())
    }

    fun clearScreenShareError() {
        screenVisionManager.clearError()
    }

    fun analyzeCurrentScreenNow(
        question: String = "Identifique e descreva de forma clara o que estou visualizando na tela agora."
    ) {
        if (screenShareState.value.isSharing) {
            screenVisionManager.requestOnDemandScreenAnalysis(getApplication(), question)
        } else {
            sendPrompt(question, sourceTag = CommandSource.SCREEN_VISION.tag)
        }
    }

    fun analyzePickedImageUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(resolver, uri)
                        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                            decoder.isMutableRequired = false
                        }
                    } else {
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }
                }.getOrNull()
            }
            if (bitmap != null) {
                screenVisionManager.attachManualScreenshot(bitmap)
                sendPrompt(
                    prompt = "Identifique e explique o que aparece nesta imagem/captura de tela.",
                    sourceTag = CommandSource.SCREEN_VISION.tag
                )
            }
        }
    }

    // Device Settings Control & Dedicated Foreground Service
    fun refreshDeviceSettings() {
        coordinator.updateDeviceControlServiceState(
            snapshot = deviceSettingsController.readSnapshot(),
            batteryStatus = BatteryStatusMonitor.readSnapshot(getApplication())
        )
    }

    fun applyPowerSavingProfile(): IntegrationResult =
        deviceSettingsController.applyPowerSavingActions(openBatteryPanelIfNeeded = true).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                batteryStatus = BatteryStatusMonitor.readSnapshot(getApplication()),
                lastActionMessage = it.message
            )
        }

    fun startDeviceControlService() {
        coordinator.startDeviceControlService(getApplication())
    }

    fun stopDeviceControlService() {
        coordinator.stopDeviceControlService(getApplication())
    }

    fun toggleDeviceControlService() {
        if (deviceControlServiceState.value.isRunning) {
            stopDeviceControlService()
        } else {
            startDeviceControlService()
        }
    }

    fun openWriteSettingsPermission(): IntegrationResult =
        deviceSettingsController.openWriteSettingsPermission().also { refreshDeviceSettings() }

    fun openDndAccessPermission(): IntegrationResult =
        deviceSettingsController.openDndAccessPermission().also { refreshDeviceSettings() }

    fun setDeviceBrightness(percent: Int): IntegrationResult =
        deviceSettingsController.setBrightnessPercent(percent).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun setDeviceVolume(percent: Int): IntegrationResult =
        deviceSettingsController.setMediaVolumePercent(percent).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun toggleDeviceWifi(enabled: Boolean): IntegrationResult =
        deviceSettingsController.toggleWifi(enabled).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun toggleDeviceBluetooth(enabled: Boolean): IntegrationResult =
        deviceSettingsController.toggleBluetooth(enabled).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun toggleDeviceTorch(enabled: Boolean): IntegrationResult =
        deviceSettingsController.setTorchEnabled(enabled).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun toggleDeviceAutoRotate(enabled: Boolean): IntegrationResult =
        deviceSettingsController.setAutoRotate(enabled).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun toggleDeviceDnd(enabled: Boolean): IntegrationResult =
        deviceSettingsController.setDoNotDisturb(enabled).also {
            coordinator.updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                lastActionMessage = it.message
            )
        }

    fun openDeviceSystemPanel(target: String): IntegrationResult =
        deviceSettingsController.openSystemPanelOrSettings(target)

    // Safe GitHub Self-Evolution (PR Auto-Development)
    fun saveGitHubDevToken(token: String): Boolean = selfEvolutionManager.saveGitHubToken(token)

    fun clearGitHubDevToken() = selfEvolutionManager.clearGitHubToken()

    fun generateSelfEvolutionProposal(request: String) {
        viewModelScope.launch {
            selfEvolutionManager.generateEvolutionProposal(
                rawGitHubRepo = settings.value.githubRepo,
                userRequest = request
            )
        }
    }

    fun approveSelfEvolutionProposal(proposal: EvolutionProposal) {
        viewModelScope.launch {
            selfEvolutionManager.approveAndCreatePullRequest(proposal)
        }
    }

    fun resetSelfEvolution() {
        selfEvolutionManager.resetState()
    }

    // External AI Providers (Claude, OpenAI, DeepSeek, OpenRouter, Groq, Custom)
    fun saveExternalProvider(
        id: String?,
        name: String,
        platform: ExternalAiPlatform,
        baseUrl: String,
        model: String,
        apiKeyInput: String?,
        setAsActive: Boolean
    ) {
        externalAiRepository.saveProvider(
            id = id,
            name = name,
            platform = platform,
            baseUrl = baseUrl,
            model = model,
            apiKeyInput = apiKeyInput,
            enabled = true,
            setAsActive = setAsActive
        )
    }

    fun selectActiveExternalProvider(providerId: String) {
        externalAiRepository.setActiveProvider(providerId)
    }

    fun deleteExternalProvider(providerId: String) {
        externalAiRepository.deleteProvider(providerId)
        if (_externalProbeResult.value?.providerId == providerId) {
            _externalProbeResult.value = null
        }
    }

    fun probeExternalProvider(providerId: String) {
        val provider = externalAiRepository.getProviderById(providerId) ?: return
        val key = externalAiRepository.getApiKey(providerId).orEmpty()
        viewModelScope.launch {
            _probingExternalProviderId.value = providerId
            _externalProbeResult.value = externalAiEngine.probeConnectivity(provider, key)
            _probingExternalProviderId.value = null
        }
    }

    // Skills, Plugins & Agents
    fun selectActiveAgent(agentId: String) = viewModelScope.launch {
        settingsDataStore.updateActiveAgentId(agentId)
    }

    fun saveAgent(
        id: String?,
        name: String,
        role: String,
        systemPrompt: String,
        preferredRoutingMode: RoutingMode?,
        preferredExternalProviderId: String?,
        preferredModel: String,
        temperature: Float,
        skillIds: List<String>,
        pluginIds: List<String>,
        isCodingAgent: Boolean
    ) {
        val saved = extensionsRepository.saveAgent(
            id = id,
            name = name,
            role = role,
            systemPrompt = systemPrompt,
            preferredRoutingMode = preferredRoutingMode,
            preferredExternalProviderId = preferredExternalProviderId,
            preferredModel = preferredModel,
            temperature = temperature,
            skillIds = skillIds,
            pluginIds = pluginIds,
            isCodingAgent = isCodingAgent
        )
        selectActiveAgent(saved.id)
    }

    fun deleteAgent(agentId: String) {
        extensionsRepository.deleteAgent(agentId)
        if (settings.value.activeAgentId == agentId) {
            selectActiveAgent("agent_default")
        }
    }

    fun saveSkill(
        id: String?,
        name: String,
        description: String,
        triggerCommand: String,
        instructions: String,
        category: String
    ) {
        extensionsRepository.saveSkill(
            id = id,
            name = name,
            description = description,
            triggerCommand = triggerCommand,
            instructions = instructions,
            category = category,
            enabled = true
        )
    }

    fun toggleSkill(skillId: String) = extensionsRepository.toggleSkill(skillId)
    fun deleteSkill(skillId: String) = extensionsRepository.deleteSkill(skillId)

    fun savePlugin(
        id: String?,
        name: String,
        description: String,
        triggerKey: String,
        endpointUrl: String,
        httpMethod: PluginHttpMethod,
        authHeaderName: String,
        authTokenInput: String?,
        bodyTemplate: String
    ) {
        extensionsRepository.savePlugin(
            id = id,
            name = name,
            description = description,
            triggerKey = triggerKey,
            endpointUrl = endpointUrl,
            httpMethod = httpMethod,
            authHeaderName = authHeaderName,
            authTokenInput = authTokenInput,
            bodyTemplate = bodyTemplate,
            enabled = true
        )
    }

    fun togglePlugin(pluginId: String) = extensionsRepository.togglePlugin(pluginId)
    fun deletePlugin(pluginId: String) = extensionsRepository.deletePlugin(pluginId)

    fun testPlugin(pluginId: String, sampleInput: String) {
        viewModelScope.launch {
            _lastPluginTestResult.value = extensionsRepository.executePlugin(pluginId, sampleInput)
        }
    }

    // ClaudeCode / Codex Autonomous Coding Studio
    fun setCodingWorkspaceMode(mode: CodingWorkspaceMode) {
        codingAgentEngine.setWorkspaceMode(mode)
        if (mode == CodingWorkspaceMode.GITHUB && settings.value.githubRepo.isNotBlank()) {
            refreshCodingGitHubFiles()
        }
    }

    fun setCodingEngineChoice(choice: CodingEngineChoice) = codingAgentEngine.setEngineChoice(choice)
    fun setCodingAutoApply(enabled: Boolean) = codingAgentEngine.setAutoApply(enabled)
    fun selectCodingLocalProject(name: String) = codingAgentEngine.createOrSelectLocalProject(name)
    fun openCodingLocalFile(path: String) = codingAgentEngine.openLocalFile(path)
    fun createCodingLocalFile(path: String, content: String) = codingAgentEngine.createOrUpdateLocalFile(path, content)
    fun clearCodingSession() = codingAgentEngine.clearSession()
    fun applyCodingLocalPatches() = codingAgentEngine.applyPendingLocalPatches()
    fun undoCodingLocalApply() = codingAgentEngine.undoLastLocalApply()

    fun refreshCodingGitHubFiles() {
        viewModelScope.launch {
            codingAgentEngine.refreshGitHubWorkspace(settings.value.githubRepo)
        }
    }

    fun runCodingTask(task: String) {
        viewModelScope.launch {
            codingAgentEngine.runCodingTask(task, settings.value)
        }
    }

    fun publishCodingPatchesAsPr(prTitle: String) {
        viewModelScope.launch {
            codingAgentEngine.publishPendingPatchesAsGitHubPr(settings.value.githubRepo, prTitle)
        }
    }

    // Floating Assistive Button & Minimalist Overlay HUD
    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(getApplication())

    fun createOverlayPermissionIntent(): Intent {
        val pkg = getApplication<Application>().packageName
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$pkg")
        )
    }

    fun setFloatingHudEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.updateFloatingHudEnabled(enabled)
            val app = getApplication<Application>()
            if (enabled) {
                if (Settings.canDrawOverlays(app)) {
                    coordinator.startFloatingHudService(app, expandImmediately = false)
                }
            } else {
                coordinator.stopFloatingHudService(app)
            }
            com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(app)
        }
    }

    fun expandFloatingHudNow() {
        val app = getApplication<Application>()
        if (Settings.canDrawOverlays(app)) {
            coordinator.startFloatingHudService(app, expandImmediately = true)
        }
    }

    fun updateFloatingHudOpacity(opacity: Float) = viewModelScope.launch {
        settingsDataStore.updateFloatingHudOpacity(opacity)
    }

    fun updateFloatingBubbleOpacity(opacity: Float) = viewModelScope.launch {
        settingsDataStore.updateFloatingBubbleOpacity(opacity)
    }

    fun updateFloatingBubbleSizeDp(sizeDp: Int) = viewModelScope.launch {
        settingsDataStore.updateFloatingBubbleSizeDp(sizeDp)
    }

    fun updateFloatingHudQuickActions(actions: List<HudQuickAction>) = viewModelScope.launch {
        settingsDataStore.updateFloatingHudQuickActions(actions)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun updateWidgetAppearance(
        framelessMode: Boolean,
        backgroundOpacity: Float,
        buttonOpacity: Float,
        cornerRadiusDp: Int,
        showHeader: Boolean,
        showLabels: Boolean,
        showStatusInfo: Boolean,
        showBorder: Boolean
    ) = viewModelScope.launch {
        settingsDataStore.updateWidgetAppearance(
            framelessMode = framelessMode,
            backgroundOpacity = backgroundOpacity,
            buttonOpacity = buttonOpacity,
            cornerRadiusDp = cornerRadiusDp,
            showHeader = showHeader,
            showLabels = showLabels,
            showStatusInfo = showStatusInfo,
            showBorder = showBorder
        )
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun updateWidgetQuickActions(actions: List<com.example.widget.WidgetQuickAction>) = viewModelScope.launch {
        settingsDataStore.updateWidgetQuickActions(actions)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun syncWidgetFavoritesToHud() = viewModelScope.launch {
        val currentSettings = settings.value
        val currentHud = com.example.overlay.FloatingHudConfigHelper.normalizeQuickActions(
            currentSettings.floatingHudQuickActionIds
        )
        val syncedHud = com.example.widget.WidgetConfigHelper.deriveSyncedHudActions(
            widgetActions = currentSettings.widgetPreferences.resolvedActions,
            currentHudActions = currentHud
        )
        settingsDataStore.updateFloatingHudQuickActions(syncedHud)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun importHudFavoritesToWidget() = viewModelScope.launch {
        val currentSettings = settings.value
        val currentHud = com.example.overlay.FloatingHudConfigHelper.normalizeQuickActions(
            currentSettings.floatingHudQuickActionIds
        )
        val mappedFromHud = currentHud.mapNotNull { hudAct ->
            com.example.widget.WidgetQuickAction.entries.firstOrNull { it.linkedHudAction == hudAct }
        }
        val merged = (
            listOf(
                com.example.widget.WidgetQuickAction.VOICE_CHAT,
                com.example.widget.WidgetQuickAction.OPEN_HUD
            ) + mappedFromHud
            ).distinct().take(com.example.widget.WIDGET_MAX_ACTIONS)
        settingsDataStore.updateWidgetQuickActions(merged)
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    fun resetWidgetPreferencesToDefault() = viewModelScope.launch {
        settingsDataStore.resetWidgetPreferencesToDefault()
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(getApplication())
    }

    // -----------------------------------------------------------------------
    // Automações: Smart Home, Rotinas, IA Contínua, Webhooks, n8n, Meta WhatsApp & APIs
    // -----------------------------------------------------------------------

    fun dismissAutomationActionBanner() {
        _lastAutomationActionBanner.value = null
    }

    fun saveSmartHomeDevice(
        id: String?,
        name: String,
        room: String,
        platform: SmartHomePlatform,
        endpointUrl: String,
        entityId: String,
        onPayload: String,
        offPayload: String,
        appPackageName: String,
        authHeaderName: String,
        authTokenInput: String?
    ) {
        automationRepository.saveSmartHomeDevice(
            id = id,
            name = name,
            room = room,
            platform = platform,
            endpointUrl = endpointUrl,
            entityId = entityId,
            onPayload = onPayload,
            offPayload = offPayload,
            appPackageName = appPackageName,
            authHeaderName = authHeaderName,
            authTokenInput = authTokenInput
        )
        _lastAutomationActionBanner.value = "Dispositivo '$name' salvo."
    }

    fun controlSmartHomeDevice(deviceId: String, turnOn: Boolean?) = viewModelScope.launch {
        val res = automationEngine.controlSmartHomeDevice(deviceId, turnOn)
        _lastAutomationActionBanner.value = res.message
    }

    fun deleteSmartHomeDevice(deviceId: String) {
        automationRepository.deleteSmartHomeDevice(deviceId)
    }

    fun saveSmartHomeRoutine(routine: SmartHomeRoutine) {
        automationRepository.saveRoutine(routine)
        _lastAutomationActionBanner.value = "Rotina '${routine.name}' salva."
    }

    fun runSmartHomeRoutine(routineId: String) = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Executando rotina…"
        val res = automationEngine.runRoutine(routineId)
        _lastAutomationActionBanner.value = res.message
    }

    fun deleteSmartHomeRoutine(routineId: String) {
        automationRepository.deleteRoutine(routineId)
    }

    fun saveScheduledAiAutomation(automation: ScheduledAiAutomation) {
        automationRepository.saveAiAutomation(automation)
        _lastAutomationActionBanner.value = "Automação de IA '${automation.name}' salva."
    }

    fun startScheduledAiAutomation(automationId: String) {
        automationEngine.startAiAutomation(automationId)
    }

    fun stopScheduledAiAutomation(automationId: String) {
        automationEngine.stopAiAutomation(automationId)
    }

    fun stopAllScheduledAiAutomations() {
        automationEngine.stopAllAiAutomations()
    }

    fun runScheduledAiAutomationOnce(automationId: String) = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Executando prompt de IA…"
        val res = automationEngine.runAiAutomationOnce(automationId)
        _lastAutomationActionBanner.value = res.output.ifBlank { res.message }.take(220)
    }

    fun deleteScheduledAiAutomation(automationId: String) {
        automationEngine.stopAiAutomation(automationId)
        automationRepository.deleteAiAutomation(automationId)
    }

    fun saveAutomationWebhook(
        id: String?,
        name: String,
        url: String,
        method: WebhookHttpMethod,
        headersJson: String,
        bodyTemplate: String,
        authHeaderName: String,
        authTokenInput: String?
    ) {
        automationRepository.saveWebhook(
            id = id,
            name = name,
            url = url,
            method = method,
            headersJson = headersJson,
            bodyTemplate = bodyTemplate,
            authHeaderName = authHeaderName,
            authTokenInput = authTokenInput
        )
        _lastAutomationActionBanner.value = "Webhook '$name' salvo."
    }

    fun triggerAutomationWebhook(webhookId: String, inputValue: String) = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Disparando webhook…"
        val res = automationEngine.triggerWebhook(webhookId, inputValue)
        _lastAutomationActionBanner.value = "${res.message}${if (res.output.isNotBlank()) " · ${res.output.take(120)}" else ""}"
    }

    fun deleteAutomationWebhook(webhookId: String) {
        automationRepository.deleteWebhook(webhookId)
    }

    fun saveAutomationFlow(flow: AutomationFlow) {
        automationRepository.saveFlow(flow)
        _lastAutomationActionBanner.value = "Fluxo '${flow.name}' salvo."
    }

    fun toggleAutomationFlowEnabled(flowId: String) {
        automationRepository.toggleFlowEnabled(flowId)
    }

    fun runAutomationFlow(flowId: String, initialInput: String) = viewModelScope.launch {
        val log = automationEngine.runFlow(flowId, initialInput)
        _lastAutomationActionBanner.value = log.summary
    }

    fun deleteAutomationFlow(flowId: String) {
        automationRepository.deleteFlow(flowId)
    }

    fun saveWhatsAppCloudConfig(
        phoneNumberId: String,
        wabaId: String,
        verifyToken: String,
        relayInboxUrl: String,
        accessTokenInput: String?,
        enabled: Boolean,
        autoTriggerFlows: Boolean
    ) {
        automationRepository.saveWhatsAppConfig(
            phoneNumberId = phoneNumberId,
            wabaId = wabaId,
            verifyToken = verifyToken,
            relayInboxUrl = relayInboxUrl,
            accessTokenInput = accessTokenInput,
            enabled = enabled,
            autoTriggerFlows = autoTriggerFlows
        )
    }

    fun verifyWhatsAppConnection() = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Verificando Meta WhatsApp Cloud API…"
        val res = automationEngine.verifyWhatsAppConnection()
        _lastAutomationActionBanner.value = res.message
    }

    fun sendWhatsAppMessage(toPhone: String, body: String) = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Enviando WhatsApp via Meta Cloud API…"
        val res = automationEngine.sendWhatsAppTextMessage(toPhone, body)
        _lastAutomationActionBanner.value = res.message
    }

    fun syncWhatsAppInbox() = viewModelScope.launch {
        val res = automationEngine.syncWhatsAppInboxFromRelay()
        _lastAutomationActionBanner.value = res.message
    }

    fun summarizeWhatsAppInbox() = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Resumindo mensagens do WhatsApp com IA…"
        val res = automationEngine.summarizeWhatsAppInboxWithAi()
        _lastAutomationActionBanner.value = res.output.ifBlank { res.message }.take(260)
    }

    fun clearWhatsAppMessages() {
        automationRepository.clearWhatsAppMessages()
    }

    fun saveAppApiConnector(
        id: String?,
        name: String,
        provider: AppApiProvider,
        baseUrl: String,
        authHeaderName: String,
        authPrefix: String,
        testPath: String,
        apiKeyInput: String?
    ) {
        automationRepository.saveAppApiConnector(
            id = id,
            name = name,
            provider = provider,
            baseUrl = baseUrl,
            authHeaderName = authHeaderName,
            authPrefix = authPrefix,
            testPath = testPath,
            apiKeyInput = apiKeyInput
        )
        _lastAutomationActionBanner.value = "API '$name' salva com chave criptografada."
    }

    fun probeAppApiConnector(connectorId: String) = viewModelScope.launch {
        _lastAutomationActionBanner.value = "Testando conexão da API…"
        val res = automationEngine.probeAppApiConnector(connectorId)
        _lastAutomationActionBanner.value = res.message
    }

    fun deleteAppApiConnector(connectorId: String) {
        automationRepository.deleteAppApiConnector(connectorId)
    }

    // -----------------------------------------------------------------------
    // Modelos Locais & Downloads Offline (Ollama Pull + Pesos Diretos)
    // -----------------------------------------------------------------------

    fun dismissLocalModelStatusBanner() = localModelDownloadManager.dismissStatusBanner()
    fun dismissPendingDefaultLocalModelPrompt() = localModelDownloadManager.dismissDefaultPrompt()

    fun pullOllamaLocalModel(model: LocalModelSpec, ollamaUrl: String) {
        val targetUrl = ollamaUrl.trim().ifBlank { settings.value.ollamaBaseUrl }
        localModelDownloadManager.startOllamaPull(model, targetUrl)
    }

    fun downloadDirectLocalModelFile(model: LocalModelSpec, overrideUrl: String?) {
        localModelDownloadManager.startDirectFileDownload(model, overrideUrl)
    }

    fun cancelActiveLocalModelDownload() = localModelDownloadManager.cancelActiveDownload()

    fun deleteDownloadedLocalModelFile(modelId: String) = localModelDownloadManager.deleteDownloadedFile(modelId)

    fun deleteOllamaLocalModel(ollamaUrl: String, modelTag: String) = viewModelScope.launch {
        val targetUrl = ollamaUrl.trim().ifBlank { settings.value.ollamaBaseUrl }
        localModelDownloadManager.deleteFromOllama(targetUrl, modelTag)
    }

    fun addCustomLocalModel(
        displayName: String,
        ollamaTag: String,
        directDownloadUrl: String,
        sizeLabel: String,
        supportsAudio: Boolean,
        supportsVision: Boolean,
        supportsVideo: Boolean,
        downloadNow: Boolean
    ) {
        val spec = localModelDownloadManager.addCustomModel(
            displayName = displayName,
            ollamaTag = ollamaTag,
            directDownloadUrl = directDownloadUrl,
            sizeLabel = sizeLabel,
            supportsAudio = supportsAudio,
            supportsVision = supportsVision,
            supportsVideo = supportsVideo
        )
        if (downloadNow) {
            if (directDownloadUrl.isNotBlank() && ollamaTag.isBlank()) {
                localModelDownloadManager.startDirectFileDownload(spec, directDownloadUrl)
            } else {
                localModelDownloadManager.startOllamaPull(spec, settings.value.ollamaBaseUrl)
            }
        }
    }

    fun deleteLocalModelAndFreeSpace(
        model: LocalModelSpec,
        ollamaUrl: String,
        installedOllamaName: String?,
        installedOllamaSizeBytes: Long,
        removeCustomSpec: Boolean
    ) = viewModelScope.launch {
        val targetUrl = ollamaUrl.trim().ifBlank { settings.value.ollamaBaseUrl }
        localModelDownloadManager.deleteModelAndFreeSpace(
            model = model,
            ollamaBaseUrl = targetUrl,
            installedOllamaName = installedOllamaName,
            installedOllamaSizeBytes = installedOllamaSizeBytes,
            removeCustomSpec = removeCustomSpec
        )
    }

    fun deleteCustomLocalModel(modelId: String) = localModelDownloadManager.deleteCustomModel(modelId)

    fun setLocalModelAsDefault(
        model: LocalModelSpec,
        ollamaUrl: String = settings.value.ollamaBaseUrl,
        alsoSwitchRoutingToOllama: Boolean,
        exactInstalledTag: String? = null
    ) = viewModelScope.launch {
        val current = settings.value
        val targetUrl = ollamaUrl.trim().ifBlank { current.ollamaBaseUrl }
        val resolvedTag = exactInstalledTag?.takeIf { it.isNotBlank() } ?: model.ollamaTag
        settingsDataStore.updateOllamaConfig(
            baseUrl = targetUrl,
            model = resolvedTag
        )
        if (alsoSwitchRoutingToOllama) {
            settingsDataStore.updateRoutingMode(RoutingMode.OLLAMA)
        }
    }

    fun testSelectedLocalModel(ollamaUrlOverride: String? = null, modelTagOverride: String? = null) =
        viewModelScope.launch {
            val current = settings.value
            val targetUrl = ollamaUrlOverride?.trim()?.takeIf { it.isNotBlank() } ?: current.ollamaBaseUrl
            val targetModel = modelTagOverride?.trim()?.takeIf { it.isNotBlank() } ?: current.ollamaModel
            localModelDownloadManager.testSelectedModel(targetUrl, targetModel)
        }

    fun autoDetectOllamaServer() = viewModelScope.launch {
        _isProbingOllama.value = true
        try {
            val found = localModelDownloadManager.autoDetectReachableServer(settings.value.ollamaBaseUrl)
            if (found != null) {
                val (detectedUrl, health) = found
                val currentModel = settings.value.ollamaModel
                val matchedExisting = health.models.firstOrNull {
                    it.name.equals(currentModel, ignoreCase = true) ||
                        it.name.removeSuffix(":latest").equals(currentModel.removeSuffix(":latest"), ignoreCase = true)
                }?.name
                val resolvedModel = matchedExisting ?: health.models.firstOrNull()?.name ?: currentModel
                settingsDataStore.updateOllamaConfig(detectedUrl, resolvedModel)
            }
        } finally {
            _isProbingOllama.value = false
        }
    }

    fun importDownloadedGgufIntoOllama(
        model: LocalModelSpec,
        downloadedFile: DownloadedLocalModelFile,
        ollamaUrl: String
    ) {
        val targetUrl = ollamaUrl.trim().ifBlank { settings.value.ollamaBaseUrl }
        localModelDownloadManager.importDownloadedGgufIntoOllama(model, downloadedFile, targetUrl)
    }

    fun setLocalModelTag(modelTag: String) = viewModelScope.launch {
        val clean = modelTag.trim()
        if (clean.isBlank()) return@launch
        settingsDataStore.updateOllamaConfig(
            baseUrl = settings.value.ollamaBaseUrl,
            model = clean
        )
    }

    // -----------------------------------------------------------------------
    // Inteligência Cotidiana (Documentos, Pesquisa Profunda, Mapas, Decidir, Busca Semântica)
    // -----------------------------------------------------------------------

    fun loadDocumentFromUri(uri: Uri) = viewModelScope.launch {
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isLoadingDocument = true,
            documentError = null,
            documentResult = null
        )
        documentAnalyzerEngine.loadDocumentFromUri(uri).fold(
            onSuccess = { payload ->
                _everydayToolsState.value = _everydayToolsState.value.copy(
                    attachedDocument = payload,
                    isLoadingDocument = false,
                    documentError = null
                )
            },
            onFailure = { err ->
                _everydayToolsState.value = _everydayToolsState.value.copy(
                    isLoadingDocument = false,
                    documentError = err.localizedMessage ?: "Não foi possível ler o arquivo selecionado."
                )
            }
        )
    }

    fun clearAttachedDocument() {
        _everydayToolsState.value = _everydayToolsState.value.copy(
            attachedDocument = null,
            documentResult = null,
            documentError = null
        )
    }

    fun analyzeAttachedDocument(
        mode: com.example.engine.DocumentAnalysisMode,
        question: String = ""
    ) = viewModelScope.launch {
        val doc = _everydayToolsState.value.attachedDocument ?: return@launch
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isAnalyzingDocument = true,
            documentError = null
        )
        val result = documentAnalyzerEngine.analyzeDocument(
            document = doc,
            mode = mode,
            userQuestion = question,
            preferredModel = settings.value.geminiModel
        )
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isAnalyzingDocument = false,
            documentResult = result,
            documentError = if (result.isSuccess) null else result.errorMessage
        )
    }

    fun runDeepResearch(topic: String) {
        deepResearchJob?.cancel()
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isRunningResearch = true,
            researchProgress = com.example.engine.DeepResearchUpdate.Progress(1, 4, "Iniciando pesquisa profunda…"),
            researchCompleted = null,
            researchError = null
        )
        deepResearchJob = viewModelScope.launch {
            everydayIntelligenceEngine.runDeepResearch(
                topic = topic,
                preferredModel = settings.value.geminiModel
            ).collect { update ->
                when (update) {
                    is com.example.engine.DeepResearchUpdate.Progress -> {
                        _everydayToolsState.value = _everydayToolsState.value.copy(
                            isRunningResearch = true,
                            researchProgress = update
                        )
                    }
                    is com.example.engine.DeepResearchUpdate.Completed -> {
                        _everydayToolsState.value = _everydayToolsState.value.copy(
                            isRunningResearch = false,
                            researchProgress = null,
                            researchCompleted = update,
                            researchError = null
                        )
                    }
                    is com.example.engine.DeepResearchUpdate.Failed -> {
                        _everydayToolsState.value = _everydayToolsState.value.copy(
                            isRunningResearch = false,
                            researchProgress = null,
                            researchError = update.message
                        )
                    }
                }
            }
        }
    }

    fun cancelDeepResearch() {
        deepResearchJob?.cancel()
        deepResearchJob = null
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isRunningResearch = false,
            researchProgress = null
        )
    }

    fun searchPlacesGrounded(query: String) = viewModelScope.launch {
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isSearchingPlaces = true,
            placesResult = null
        )
        val res = everydayIntelligenceEngine.searchPlacesGrounded(
            query = query,
            preferredModel = settings.value.geminiModel
        )
        _everydayToolsState.value = _everydayToolsState.value.copy(
            isSearchingPlaces = false,
            placesResult = res
        )
    }

    fun openMapsDestination(destinationOrUrl: String): IntegrationResult {
        val clean = destinationOrUrl.trim()
        return if (clean.startsWith("http://") || clean.startsWith("https://")) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                getApplication<Application>().startActivity(intent)
                IntegrationResult(true, "Abrindo local no Google Maps.", "maps_grounded")
            }.getOrElse {
                coordinator.integrationManager.navigateWithMaps(clean)
            }
        } else {
            coordinator.integrationManager.navigateWithMaps(clean)
        }
    }

    fun evaluateDecision(scenario: String, criteriaHint: String = "", useDeepModel: Boolean = false) =
        viewModelScope.launch {
            _everydayToolsState.value = _everydayToolsState.value.copy(
                isEvaluatingDecision = true,
                decisionResult = null
            )
            val res = everydayIntelligenceEngine.evaluateDecision(
                scenario = scenario,
                criteriaHint = criteriaHint,
                useDeepModel = useDeepModel
            )
            _everydayToolsState.value = _everydayToolsState.value.copy(
                isEvaluatingDecision = false,
                decisionResult = res
            )
        }

    fun runSemanticSearch(query: String, scopeIndex: Int, customItemsText: String = "") =
        viewModelScope.launch {
            _everydayToolsState.value = _everydayToolsState.value.copy(
                isRunningSemanticSearch = true,
                semanticSearchResult = null
            )
            val candidates = when (scopeIndex) {
                0 -> memories.value.map { mem ->
                    com.example.engine.SemanticCandidateItem(
                        id = "mem_${mem.id}",
                        title = mem.key,
                        body = mem.content,
                        sourceLabel = "Memória · ${mem.category}"
                    )
                }
                1 -> messages.value.takeLast(80).map { msg ->
                    com.example.engine.SemanticCandidateItem(
                        id = "msg_${msg.id}",
                        title = if (msg.role == "USER") "Você" else "A.O.Jarvis",
                        body = msg.content,
                        sourceLabel = "Conversa Atual"
                    )
                }
                else -> customItemsText.lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, line ->
                        com.example.engine.SemanticCandidateItem(
                            id = "custom_$idx",
                            title = "Item ${idx + 1}",
                            body = line,
                            sourceLabel = "Lista Personalizada"
                        )
                    }
            }
            val result = everydayIntelligenceEngine.smartSearchAndMatch(
                query = query,
                candidates = candidates
            )
            _everydayToolsState.value = _everydayToolsState.value.copy(
                isRunningSemanticSearch = false,
                semanticSearchResult = result
            )
        }

    fun postEverydayToolResultToChat(title: String, body: String) = viewModelScope.launch {
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return@launch
        val sessionId = activeSessionId.value
        database.chatMessageDao().insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = "ASSISTANT",
                content = "$title\n\n$cleanBody",
                engineType = EngineType.GEMINI.name,
                modelName = settings.value.geminiModel
            )
        )
    }

    fun selectActiveAgentByQuery(query: String) = viewModelScope.launch {
        val clean = query.trim()
        if (clean.isBlank()) return@launch
        val matched = extensionsRepository.agents.value.firstOrNull {
            it.id.equals(clean, ignoreCase = true) ||
                it.name.equals(clean, ignoreCase = true) ||
                it.name.contains(clean, ignoreCase = true)
        }
        if (matched != null) {
            settingsDataStore.updateActiveAgentId(matched.id)
        }
    }

    // -----------------------------------------------------------------------
    // Privacidade, Segurança & LGPD (Inventário, Exportação SAF e Eliminação)
    // -----------------------------------------------------------------------

    fun dismissPrivacyStatusBanner() {
        _privacyStatusBanner.value = null
    }

    fun refreshPrivacyInventory() = viewModelScope.launch {
        val email = com.example.cloud.getFirebaseAuthOrNull(getApplication())?.currentUser?.email
        _privacyInventory.value = privacyDataManager.collectInventory(
            isCloudSignedIn = isCloudAuthenticated,
            cloudAccountEmail = email
        )
    }

    fun exportUserDataToUri(destinationUri: android.net.Uri) = viewModelScope.launch {
        _isPrivacyBusy.value = true
        val email = com.example.cloud.getFirebaseAuthOrNull(getApplication())?.currentUser?.email
        val res = privacyDataManager.exportAllUserDataToUri(
            destinationUri = destinationUri,
            isCloudSignedIn = isCloudAuthenticated,
            cloudAccountEmail = email
        )
        _isPrivacyBusy.value = false
        res.onSuccess { summary ->
            val kb = (summary.byteSize / 1024L).coerceAtLeast(1L)
            _privacyStatusBanner.value = "Dados exportados com sucesso (${summary.totalRecords} registros · ${kb} KB em JSON). Segredos/API keys foram omitidos por segurança."
        }.onFailure { err ->
            _privacyStatusBanner.value = "Falha ao exportar dados: ${err.localizedMessage ?: "erro ao gravar arquivo"}"
        }
    }

    fun deletePrivacyConversationsAndHistory() = viewModelScope.launch {
        _isPrivacyBusy.value = true
        val removed = privacyDataManager.deleteConversationsAndHistory()
        createNewSession()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        _privacyStatusBanner.value = "$removed registro(s) de conversas, histórico de voz e telemetria apagados."
    }

    fun deletePrivacyMemories() = viewModelScope.launch {
        _isPrivacyBusy.value = true
        val removed = privacyDataManager.deleteAllMemories()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        _privacyStatusBanner.value = "$removed memória(s) local(is) apagada(s)."
    }

    fun deletePrivacySecretsAndKeys() = viewModelScope.launch {
        _isPrivacyBusy.value = true
        val removed = privacyDataManager.deleteAllSecretsAndApiKeys()
        selfEvolutionManager.clearGitHubToken()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        _privacyStatusBanner.value = "$removed credencial(is) e chave(s) criptografada(s) removida(s) do Android Keystore."
    }

    fun deletePrivacyAutomations() = viewModelScope.launch {
        _isPrivacyBusy.value = true
        automationEngine.stopAllAiAutomations()
        val removed = privacyDataManager.deleteAllAutomationsAndWhatsApp()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        _privacyStatusBanner.value = "$removed registro(s) de automações, Casa Inteligente e WhatsApp removidos."
    }

    fun deletePrivacyCloudBackup() = viewModelScope.launch {
        _isPrivacyBusy.value = true
        val res = privacyDataManager.deleteCloudBackupData()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        res.onSuccess { deleted ->
            _privacyStatusBanner.value = "Backup em nuvem apagado permanentemente ($deleted documento(s) no Cloud Firestore)."
        }.onFailure { err ->
            _privacyStatusBanner.value = "Não foi possível apagar na nuvem: ${err.localizedMessage ?: "verifique sua conexão"}."
        }
    }

    fun deleteAllPrivacyUserData(includeCloudBackup: Boolean) = viewModelScope.launch {
        _isPrivacyBusy.value = true
        automationEngine.stopAllAiAutomations()
        val summary = privacyDataManager.deleteAllUserData(includeCloudBackup = includeCloudBackup)
        selfEvolutionManager.clearGitHubToken()
        createNewSession()
        refreshPrivacyInventory()
        _isPrivacyBusy.value = false
        _privacyStatusBanner.value = buildString {
            append("Eliminação concluída (LGPD Art. 18, VI): ${summary.localItemsCleared} itens locais removidos")
            if (includeCloudBackup) {
                if (summary.cloudErrorMessage == null) {
                    append(" e ${summary.cloudDocumentsDeleted} documento(s) apagados no Firestore.")
                } else {
                    append(". Aviso nuvem: ${summary.cloudErrorMessage}")
                }
            } else {
                append(".")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        foregroundWakeResumeJob?.cancel()
        if (!voiceState.value.isBackgroundRunning) {
            wakeWordDetector.stopMonitoring()
            speechController.stopListening()
        }
        speechController.stopSpeaking()
        coordinator.geminiLiveManager.stopSession()
    }
}
