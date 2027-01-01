package com.example.voice

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.automation.AutomationEngine
import com.example.automation.AutomationRepository
import com.example.core.AppIntegrationManager
import com.example.core.AppSelfController
import com.example.core.AppUpdateManager
import com.example.core.BatteryOptimizationManager
import com.example.core.BatteryStatusMonitor
import com.example.core.BatteryStatusSnapshot
import com.example.core.DeviceControlForegroundService
import com.example.core.DeviceControlServiceState
import com.example.core.DeviceSettingsController
import com.example.core.DeviceSettingsSnapshot
import com.example.core.SecureTokenStore
import com.example.core.SelfEvolutionManager
import com.example.coding.CodingAgentEngine
import com.example.data.JarvisDatabase
import com.example.data.OfflineVoiceCommandRepository
import com.example.data.SettingsDataStore
import com.example.data.VoiceCommandHistoryRepository
import com.example.engine.ExternalAiInferenceEngine
import com.example.engine.ExternalAiRepository
import com.example.engine.GeminiInferenceEngine
import com.example.engine.GeminiLiveManager
import com.example.engine.NetworkEngineManager
import com.example.engine.OfflineCommandEngine
import com.example.engine.OllamaInferenceEngine
import com.example.engine.OpenJarvisOrchestrator
import com.example.extensions.ExtensionsRepository
import com.example.localmodels.LocalModelDownloadManager
import com.example.state.ConversationStateManager
import com.example.vision.ScreenVisionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VoiceRuntimeState(
    val isBackgroundRunning: Boolean = false,
    val isBackgroundPaused: Boolean = false,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isProcessingVoice: Boolean = false,
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val waveformSamples: List<Float> = List(NativeSpeechController.WAVEFORM_BAR_COUNT) { 0.08f },
    val lastSttConfidence: Float = -1f,
    val backgroundCommandsHandled: Int = 0,
    val statusText: String = "Pronto para escutar",
    val awaitingFollowUpCommand: Boolean = false,
    val errorMessage: String? = null
)

class JarvisRuntimeCoordinator private constructor(appContext: Context) {

    private val _voiceState = MutableStateFlow(VoiceRuntimeState())
    val voiceState: StateFlow<VoiceRuntimeState> = _voiceState.asStateFlow()

    private val _lanServerState = MutableStateFlow(LanServerState())
    val lanServerState: StateFlow<LanServerState> = _lanServerState.asStateFlow()

    private val _floatingHudState = MutableStateFlow(com.example.overlay.FloatingHudRuntimeState())
    val floatingHudState: StateFlow<com.example.overlay.FloatingHudRuntimeState> = _floatingHudState.asStateFlow()

    val desktopBridgeSecurityManager: DesktopBridgeSecurityManager = DesktopBridgeSecurityManager()

    val database: JarvisDatabase = JarvisDatabase.getInstance(appContext)
    val offlineVoiceCommandRepository: OfflineVoiceCommandRepository =
        OfflineVoiceCommandRepository(database.offlineVoiceCommandDao())
    val voiceCommandHistoryRepository: VoiceCommandHistoryRepository =
        VoiceCommandHistoryRepository(database.voiceCommandLogDao(), appContext)
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)
    val speechController: NativeSpeechController = NativeSpeechController(appContext)
    val wakeWordDetector: AudioRecordWakeWordDetector = AudioRecordWakeWordDetector(appContext)
    val wakeWordState: StateFlow<WakeWordDetectorState> = wakeWordDetector.state
    val batteryOptimizationManager: BatteryOptimizationManager = BatteryOptimizationManager(appContext)
    val integrationManager: AppIntegrationManager = AppIntegrationManager(appContext)
    val appSelfController: AppSelfController = AppSelfController(appContext)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(appContext)
    val secureTokenStore: SecureTokenStore = SecureTokenStore(appContext)
    val deviceSettingsController: DeviceSettingsController = DeviceSettingsController(appContext)

    init {
        coordinatorScope.launch {
            settingsDataStore.settingsFlow
                .map { Triple(it.ttsVoiceName, it.ttsSpeechRate, it.ttsPitch) }
                .distinctUntilChanged()
                .collect { (voiceName, speechRate, pitch) ->
                    speechController.applyTtsConfig(
                        voiceName = voiceName,
                        speechRate = speechRate,
                        pitch = pitch
                    )
                }
        }
        coordinatorScope.launch {
            speechController.waveformSamples.collect { samples ->
                _voiceState.update { current ->
                    if (current.isListening) current.copy(waveformSamples = samples) else current
                }
            }
        }
        coordinatorScope.launch {
            speechController.isSpeaking.collect { speaking ->
                _voiceState.update { current ->
                    if (current.isSpeaking != speaking) current.copy(isSpeaking = speaking) else current
                }
            }
        }
    }
    private val _deviceControlServiceState = MutableStateFlow(
        DeviceControlServiceState(
            isRunning = false,
            snapshot = deviceSettingsController.readSnapshot(),
            batteryStatus = BatteryStatusMonitor.readSnapshot(appContext),
            lastUpdatedAt = System.currentTimeMillis()
        )
    )
    val deviceControlServiceState: StateFlow<DeviceControlServiceState> = _deviceControlServiceState.asStateFlow()
    val screenVisionManager: ScreenVisionManager = ScreenVisionManager()
    val selfEvolutionManager: SelfEvolutionManager = SelfEvolutionManager(
        tokenStore = secureTokenStore,
        appUpdateManager = appUpdateManager
    )

    val geminiEngine: GeminiInferenceEngine = GeminiInferenceEngine(appContext)
    val ollamaEngine: OllamaInferenceEngine = OllamaInferenceEngine()
    val externalAiRepository: ExternalAiRepository = ExternalAiRepository(appContext)
    val externalAiEngine: ExternalAiInferenceEngine = ExternalAiInferenceEngine()
    val extensionsRepository: ExtensionsRepository = ExtensionsRepository(appContext)
    val codingAgentEngine: CodingAgentEngine = CodingAgentEngine(
        context = appContext,
        externalAiRepository = externalAiRepository,
        externalAiEngine = externalAiEngine,
        geminiEngine = geminiEngine,
        ollamaEngine = ollamaEngine,
        tokenStore = secureTokenStore,
        appUpdateManager = appUpdateManager,
        selfEvolutionManager = selfEvolutionManager
    )
    val networkEngineManager: NetworkEngineManager = NetworkEngineManager(
        context = appContext,
        geminiEngine = geminiEngine,
        ollamaEngine = ollamaEngine,
        externalAiEngine = externalAiEngine,
        externalAiRepository = externalAiRepository
    )
    val offlineEngine: OfflineCommandEngine = OfflineCommandEngine(
        context = appContext,
        memoryDao = database.memoryDao(),
        voiceCommandDao = database.voiceCommandDao(),
        offlineVoiceCommandRepository = offlineVoiceCommandRepository,
        settingsDataStore = settingsDataStore,
        ollamaEngine = ollamaEngine,
        integrationManager = integrationManager,
        appSelfController = appSelfController,
        deviceSettingsController = deviceSettingsController,
        screenVisionManager = screenVisionManager,
        batteryStatusProvider = {
            BatteryStatusMonitor.readSnapshot(appContext)
        }
    )
    val webResearchEngine: com.example.engine.WebResearchEngine = com.example.engine.WebResearchEngine()
    val orchestrator: OpenJarvisOrchestrator = OpenJarvisOrchestrator(
        database = database,
        settingsDataStore = settingsDataStore,
        networkEngineManager = networkEngineManager,
        offlineEngine = offlineEngine,
        appSelfController = appSelfController,
        integrationManager = integrationManager,
        deviceSettingsController = deviceSettingsController,
        screenVisionManager = screenVisionManager,
        extensionsRepository = extensionsRepository,
        webResearchEngine = webResearchEngine,
        externalAiRepository = externalAiRepository,
        localModelDownloadManagerProvider = { localModelDownloadManager },
        onDeviceModelEngineProvider = { onDeviceModelEngine },
        automationRepoProvider = { automationRepository },
        automationEngineProvider = { automationEngine },
        isBackgroundRunningProvider = { _voiceState.value.isBackgroundRunning },
        batteryStatusProvider = {
            BatteryStatusMonitor.readSnapshot(appContext)
        }
    )
    val conversationStateManager: ConversationStateManager = ConversationStateManager(
        database = database,
        orchestrator = orchestrator,
        voiceCommandHistoryRepository = voiceCommandHistoryRepository
    )
    val geminiLiveToolBridge: com.example.engine.GeminiLiveToolBridge = com.example.engine.GeminiLiveToolBridge(
        appContext = appContext,
        deviceSettingsController = deviceSettingsController,
        integrationManager = integrationManager,
        appSelfController = appSelfController,
        screenVisionManager = screenVisionManager,
        webResearchEngine = webResearchEngine,
        database = database,
        networkEngineManager = networkEngineManager,
        automationRepoProvider = { automationRepository },
        automationEngineProvider = { automationEngine },
        onDeviceSnapshotChanged = {
            updateDeviceControlServiceState(
                snapshot = deviceSettingsController.readSnapshot(),
                batteryStatus = BatteryStatusMonitor.readSnapshot(appContext)
            )
        }
    )
    val geminiLiveManager: GeminiLiveManager = GeminiLiveManager(
        appContext = appContext,
        screenVisionManager = screenVisionManager,
        toolBridge = geminiLiveToolBridge
    )
    val automationRepository: AutomationRepository = AutomationRepository(appContext)
    val automationEngine: AutomationEngine = AutomationEngine(
        context = appContext,
        repository = automationRepository,
        conversationStateManager = conversationStateManager,
        deviceSettingsController = deviceSettingsController,
        networkEngineManager = networkEngineManager,
        speechController = speechController,
        database = database
    )
    val localModelDownloadManager: LocalModelDownloadManager = LocalModelDownloadManager(
        context = appContext,
        ollamaEngine = ollamaEngine,
        networkEngineManager = networkEngineManager
    )
    /** LLM offline no próprio aparelho (MediaPipe), sem depender de Ollama/PC. */
    val onDeviceModelEngine: com.example.localmodels.OnDeviceModelEngine =
        com.example.localmodels.OnDeviceModelEngine(appContext)
    val documentAnalyzerEngine: com.example.engine.DocumentAnalyzerEngine =
        com.example.engine.DocumentAnalyzerEngine(appContext)
    val everydayIntelligenceEngine: com.example.engine.EverydayIntelligenceEngine =
        com.example.engine.EverydayIntelligenceEngine(
            appContext = appContext,
            webResearchEngine = webResearchEngine
        )

    fun updateVoiceState(transform: (VoiceRuntimeState) -> VoiceRuntimeState) {
        _voiceState.update(transform)
    }

    fun updateLanServerState(state: LanServerState) {
        _lanServerState.value = state
    }

    fun enqueueCommandForDesktop(
        action: String,
        payload: org.json.JSONObject,
        targetDeviceId: String? = null,
        source: String = "android_app"
    ): DesktopOutboxCommand {
        val cmd = desktopBridgeSecurityManager.enqueueCommandForDesktop(
            action = action,
            payload = payload,
            targetDeviceId = targetDeviceId,
            source = source
        )
        _lanServerState.update {
            it.copy(pendingOutboxCount = desktopBridgeSecurityManager.pendingOutboxCount())
        }
        return cmd
    }

    fun startBackgroundService(context: Context) {
        val intent = Intent(context, JarvisBackgroundService::class.java).apply {
            action = JarvisBackgroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopBackgroundService(context: Context) {
        val intent = Intent(context, JarvisBackgroundService::class.java).apply {
            action = JarvisBackgroundService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun togglePauseBackgroundService(context: Context) {
        val paused = _voiceState.value.isBackgroundPaused
        val intent = Intent(context, JarvisBackgroundService::class.java).apply {
            action = if (paused) JarvisBackgroundService.ACTION_RESUME else JarvisBackgroundService.ACTION_PAUSE
        }
        context.startService(intent)
    }

    fun startDeviceControlService(context: Context) {
        val intent = Intent(context, DeviceControlForegroundService::class.java).apply {
            action = DeviceControlForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopDeviceControlService(context: Context) {
        val intent = Intent(context, DeviceControlForegroundService::class.java).apply {
            action = DeviceControlForegroundService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun executeDeviceSettingViaService(context: Context, settingSpec: String) {
        val intent = Intent(context, DeviceControlForegroundService::class.java).apply {
            action = DeviceControlForegroundService.ACTION_EXECUTE_SETTING
            putExtra(DeviceControlForegroundService.EXTRA_SETTING_SPEC, settingSpec)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun updateDeviceControlServiceState(
        isRunning: Boolean? = null,
        snapshot: DeviceSettingsSnapshot? = null,
        batteryStatus: BatteryStatusSnapshot? = null,
        lastActionMessage: String? = null
    ) {
        _deviceControlServiceState.update { current ->
            current.copy(
                isRunning = isRunning ?: current.isRunning,
                snapshot = snapshot ?: deviceSettingsController.readSnapshot(),
                batteryStatus = batteryStatus ?: current.batteryStatus,
                lastActionMessage = lastActionMessage ?: current.lastActionMessage,
                lastUpdatedAt = System.currentTimeMillis()
            )
        }
    }

    fun updateFloatingHudState(
        transform: (com.example.overlay.FloatingHudRuntimeState) -> com.example.overlay.FloatingHudRuntimeState
    ) {
        _floatingHudState.update(transform)
    }

    fun startFloatingHudService(context: Context, expandImmediately: Boolean = false) {
        val intent = Intent(context, com.example.overlay.JarvisFloatingHudService::class.java).apply {
            action = if (expandImmediately) {
                com.example.overlay.JarvisFloatingHudService.ACTION_EXPAND
            } else {
                com.example.overlay.JarvisFloatingHudService.ACTION_START
            }
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopFloatingHudService(context: Context) {
        val intent = Intent(context, com.example.overlay.JarvisFloatingHudService::class.java).apply {
            action = com.example.overlay.JarvisFloatingHudService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
        _floatingHudState.update { it.copy(isServiceRunning = false, isExpanded = false) }
    }

    fun executeHudQuickAction(
        context: Context,
        action: com.example.overlay.HudQuickAction
    ): com.example.core.IntegrationResult {
        val snapshot = deviceSettingsController.readSnapshot()
        val result = when (action) {
            com.example.overlay.HudQuickAction.HOME -> {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val ok = runCatching { context.startActivity(homeIntent); true }.getOrDefault(false)
                com.example.core.IntegrationResult(
                    success = ok,
                    message = if (ok) "Tela Inicial" else "Não foi possível ir para a Tela Inicial.",
                    toolName = "hud:home"
                )
            }
            com.example.overlay.HudQuickAction.TORCH ->
                deviceSettingsController.setTorchEnabled(!snapshot.isTorchOn)
            com.example.overlay.HudQuickAction.WIFI ->
                deviceSettingsController.toggleWifi(!snapshot.isWifiEnabled)
            com.example.overlay.HudQuickAction.BLUETOOTH ->
                deviceSettingsController.toggleBluetooth(!snapshot.isBluetoothEnabled)
            com.example.overlay.HudQuickAction.VOLUME_UP ->
                deviceSettingsController.adjustMediaVolume(2)
            com.example.overlay.HudQuickAction.VOLUME_DOWN ->
                deviceSettingsController.adjustMediaVolume(-2)
            com.example.overlay.HudQuickAction.MUTE_TOGGLE -> {
                val nextMode = if (snapshot.ringerModeLabel == "Normal") "vibrar" else "normal"
                deviceSettingsController.setRingerMode(nextMode)
            }
            com.example.overlay.HudQuickAction.BRIGHTNESS_UP ->
                deviceSettingsController.adjustBrightness(20)
            com.example.overlay.HudQuickAction.BRIGHTNESS_DOWN ->
                deviceSettingsController.adjustBrightness(-20)
            com.example.overlay.HudQuickAction.AUTO_ROTATE ->
                deviceSettingsController.setAutoRotate(!snapshot.isAutoRotate)
            com.example.overlay.HudQuickAction.DND ->
                deviceSettingsController.setDoNotDisturb(!snapshot.isDndEnabled)
            com.example.overlay.HudQuickAction.POWER_SAVE ->
                deviceSettingsController.applyPowerSavingActions(openBatteryPanelIfNeeded = true)
            com.example.overlay.HudQuickAction.SETTINGS ->
                deviceSettingsController.openSystemPanelOrSettings("settings")
            com.example.overlay.HudQuickAction.OPEN_JARVIS -> {
                val launch = Intent(context, com.example.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val ok = runCatching { context.startActivity(launch); true }.getOrDefault(false)
                com.example.core.IntegrationResult(
                    success = ok,
                    message = if (ok) "A.O.Jarvis aberto" else "Erro ao abrir o app.",
                    toolName = "hud:open_app"
                )
            }
        }
        updateDeviceControlServiceState(
            snapshot = deviceSettingsController.readSnapshot(),
            lastActionMessage = result.message
        )
        updateFloatingHudState { it.copy(lastActionFeedback = result.message) }
        return result
    }

    companion object {
        @Volatile
        private var INSTANCE: JarvisRuntimeCoordinator? = null

        fun getInstance(context: Context): JarvisRuntimeCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisRuntimeCoordinator(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
