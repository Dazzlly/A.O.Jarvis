package com.example.overlay

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.data.JarvisSettings
import com.example.engine.InferenceStreamEvent
import com.example.engine.LiveVoiceState
import com.example.state.CommandSource
import com.example.ui.theme.OpenJarvisTheme
import com.example.vision.ScreenShareService
import com.example.voice.JarvisRuntimeCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val HUD_TAG = "JarvisFloatingHudSvc"
private const val HUD_CHANNEL_ID = "openjarvis_floating_hud_channel"
private const val HUD_NOTIFICATION_ID = 4096

/**
 * Foreground Service dedicado para o Botão Flutuante + HUD AssistiveTouch do A.O.Jarvis.
 * Renderiza Compose nativamente sobre qualquer aplicativo usando o tema e opacidade do app.
 */
class JarvisFloatingHudService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private lateinit var coordinator: JarvisRuntimeCoordinator
    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var promptJob: Job? = null

    private val isExpandedFlow = MutableStateFlow(false)
    private var bubbleX: Int = 24
    private var bubbleY: Int = 260

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        coordinator = JarvisRuntimeCoordinator.getInstance(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                teardownOverlay()
                coordinator.updateFloatingHudState { it.copy(isServiceRunning = false, isExpanded = false) }
                com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_EXPAND -> {
                if (!ensureOverlayPermissionAndForeground()) return START_NOT_STICKY
                ensureOverlayAttached()
                setExpanded(true)
                return START_STICKY
            }

            ACTION_COLLAPSE -> {
                setExpanded(false)
                return START_STICKY
            }

            else -> {
                if (!ensureOverlayPermissionAndForeground()) return START_NOT_STICKY
                ensureOverlayAttached()
                return START_STICKY
            }
        }
    }

    private fun ensureOverlayPermissionAndForeground(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            coordinator.updateFloatingHudState {
                it.copy(
                    isServiceRunning = false,
                    isExpanded = false,
                    errorMessage = "Conceda permissão 'Exibir sobre outros apps' para usar o HUD flutuante."
                )
            }
            stopSelf()
            return false
        }
        startForegroundCompat()
        coordinator.updateFloatingHudState {
            it.copy(isServiceRunning = true, errorMessage = null)
        }
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
        return true
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val metrics = resources.displayMetrics
        bubbleX = (metrics.widthPixels - (68 * metrics.density).roundToInt()).coerceAtLeast(16)
        bubbleY = (metrics.heightPixels * 0.34f).roundToInt()

        val params = createOverlayParams(expanded = false).apply {
            x = bubbleX
            y = bubbleY
        }
        layoutParams = params

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@JarvisFloatingHudService)
            setViewTreeViewModelStoreOwner(this@JarvisFloatingHudService)
            setViewTreeSavedStateRegistryOwner(this@JarvisFloatingHudService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

            setOnTouchListener { _, event ->
                if (isExpandedFlow.value && event.action == MotionEvent.ACTION_OUTSIDE) {
                    setExpanded(false)
                    true
                } else {
                    false
                }
            }

            setContent {
                val settings by coordinator.settingsDataStore.settingsFlow
                    .collectAsState(initial = JarvisSettings())
                val voiceState by coordinator.voiceState.collectAsState()
                val liveVoiceState by coordinator.geminiLiveManager.state.collectAsState()
                val screenShareState by coordinator.screenVisionManager.state.collectAsState()
                val deviceControlState by coordinator.deviceControlServiceState.collectAsState()
                val hudState by coordinator.floatingHudState.collectAsState()
                val isTtsSpeaking by coordinator.speechController.isSpeaking.collectAsState()
                val visualizerTelemetry by coordinator.speechController.visualizerTelemetry.collectAsState()
                val expanded by isExpandedFlow.collectAsState()

                val quickActions = FloatingHudConfigHelper.normalizeQuickActions(settings.floatingHudQuickActionIds)

                OpenJarvisTheme(
                    themeMode = settings.themeMode,
                    customAccentArgb = settings.customAccentColor
                ) {
                    if (!expanded) {
                        Box(modifier = Modifier.padding(2.dp)) {
                            FloatingAssistiveBubble(
                                opacity = settings.floatingBubbleOpacity,
                                sizeDp = settings.floatingBubbleSizeDp,
                                isListening = voiceState.isListening,
                                isLiveActive = liveVoiceState is LiveVoiceState.Active ||
                                    liveVoiceState is LiveVoiceState.Connecting,
                                isScreenSharing = screenShareState.isSharing,
                                onTap = { setExpanded(true) },
                                onDragDelta = { dx, dy -> moveBubbleBy(dx, dy) },
                                onDragFinished = { snapBubbleToNearestEdge() }
                            )
                        }
                    } else {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            FloatingJarvisHudCard(
                                quickActions = quickActions,
                                opacity = settings.floatingHudOpacity,
                                deviceSnapshot = deviceControlState.snapshot,
                                voiceState = voiceState,
                                liveVoiceState = liveVoiceState,
                                screenShareState = screenShareState,
                                hudState = hudState,
                                audioVisualizerMode = settings.audioVisualizerMode,
                                globalformConfig = settings.globalformConfig,
                                isTtsSpeaking = isTtsSpeaking,
                                visualizerTelemetry = visualizerTelemetry,
                                onQuickActionClick = { action -> handleQuickAction(action) },
                                onSendPrompt = { prompt -> sendHudPrompt(prompt) },
                                onMicClick = { toggleHudMic() },
                                onLiveToggle = { toggleHudLive() },
                                onScreenShareToggle = { toggleHudScreenShare() },
                                onAnalyzeScreenNow = { analyzeScreenFromHud() },
                                onOpenFullApp = { openMainAppFromHud() },
                                onCollapse = { setExpanded(false) },
                                onDismissFeedback = {
                                    coordinator.updateFloatingHudState {
                                        it.copy(
                                            lastReplyPreview = "",
                                            lastActionFeedback = null,
                                            errorMessage = null
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        runCatching {
            windowManager.addView(composeView, params)
            overlayView = composeView
        }.onFailure { err ->
            Log.e(HUD_TAG, "Failed to attach floating HUD overlay: ${err.message}", err)
            coordinator.updateFloatingHudState {
                it.copy(
                    isServiceRunning = false,
                    errorMessage = "Erro ao abrir janela flutuante: ${err.localizedMessage}"
                )
            }
            stopSelf()
        }
    }

    private fun createOverlayParams(expanded: Boolean): WindowManager.LayoutParams {
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val flags = if (expanded) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        val width = if (expanded) {
            WindowManager.LayoutParams.MATCH_PARENT
        } else {
            WindowManager.LayoutParams.WRAP_CONTENT
        }

        return WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = if (expanded) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        }
    }

    private fun setExpanded(expanded: Boolean) {
        if (isExpandedFlow.value == expanded && overlayView != null) return
        isExpandedFlow.value = expanded
        coordinator.updateFloatingHudState { it.copy(isExpanded = expanded) }
        coordinator.updateDeviceControlServiceState(
            snapshot = coordinator.deviceSettingsController.readSnapshot()
        )
        val view = overlayView ?: return
        val newParams = createOverlayParams(expanded).apply {
            if (expanded) {
                x = 0
                y = (resources.displayMetrics.heightPixels * 0.14f).roundToInt()
            } else {
                x = bubbleX
                y = bubbleY
            }
        }
        layoutParams = newParams
        runCatching { windowManager.updateViewLayout(view, newParams) }
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        if (isExpandedFlow.value) return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - view.width.coerceAtLeast(120)).coerceAtLeast(0)
        val maxY = (dm.heightPixels - view.height.coerceAtLeast(120)).coerceAtLeast(0)
        bubbleX = (bubbleX + dx.roundToInt()).coerceIn(0, maxX)
        bubbleY = (bubbleY + dy.roundToInt()).coerceIn(48, maxY)
        params.x = bubbleX
        params.y = bubbleY
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun snapBubbleToNearestEdge() {
        if (isExpandedFlow.value) return
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val dm = resources.displayMetrics
        val viewW = view.width.coerceAtLeast((60 * dm.density).roundToInt())
        val margin = (10 * dm.density).roundToInt()
        bubbleX = if (bubbleX + viewW / 2 < dm.widthPixels / 2) {
            margin
        } else {
            (dm.widthPixels - viewW - margin).coerceAtLeast(margin)
        }
        params.x = bubbleX
        params.y = bubbleY
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun handleQuickAction(action: HudQuickAction) {
        val result = coordinator.executeHudQuickAction(this, action)
        if (action == HudQuickAction.OPEN_JARVIS || action == HudQuickAction.HOME) {
            setExpanded(false)
        } else if (!result.success) {
            Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendHudPrompt(prompt: String, source: CommandSource = CommandSource.TEXT) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        promptJob?.cancel()
        promptJob = serviceScope.launch {
            coordinator.updateFloatingHudState {
                it.copy(
                    isProcessingPrompt = true,
                    lastReplyPreview = "",
                    lastActionFeedback = null,
                    errorMessage = null
                )
            }
            val settings = coordinator.settingsDataStore.settingsFlow.first()
            val screenFrame = if (coordinator.screenVisionManager.state.value.isSharing) {
                coordinator.screenVisionManager.getLatestFrameCopy()
            } else {
                null
            }
            coordinator.conversationStateManager.executeCommand(
                prompt = clean,
                source = source,
                attachedBitmap = screenFrame
            ).collect { event ->
                when (event) {
                    is InferenceStreamEvent.Chunk -> {
                        coordinator.updateFloatingHudState {
                            it.copy(
                                isProcessingPrompt = true,
                                lastReplyPreview = event.accumulatedText
                            )
                        }
                    }

                    is InferenceStreamEvent.Completed -> {
                        coordinator.updateFloatingHudState {
                            it.copy(
                                isProcessingPrompt = false,
                                lastReplyPreview = event.fullText,
                                errorMessage = null
                            )
                        }
                        if (settings.autoSpeakResponses) {
                            coordinator.speechController.speak(event.fullText)
                        }
                    }

                    is InferenceStreamEvent.Error -> {
                        coordinator.updateFloatingHudState {
                            it.copy(
                                isProcessingPrompt = false,
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    private fun toggleHudMic() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            coordinator.updateFloatingHudState {
                it.copy(errorMessage = "Permissão de microfone necessária. Abra o A.O.Jarvis para conceder.")
            }
            return
        }

        if (coordinator.voiceState.value.isListening) {
            val capturedPartial = coordinator.voiceState.value.partialTranscript.trim()
            coordinator.speechController.stopListening()
            coordinator.updateVoiceState {
                it.copy(
                    isListening = false,
                    rmsDb = 0f,
                    partialTranscript = "",
                    statusText = if (capturedPartial.isNotBlank()) "Processando comando…" else "Escuta parada"
                )
            }
            if (capturedPartial.isNotBlank()) {
                sendHudPrompt(capturedPartial, source = CommandSource.VOICE_STT)
            }
            return
        }

        coordinator.geminiLiveManager.stopSession()
        coordinator.speechController.stopSpeaking()
        serviceScope.launch {
            val settings = coordinator.settingsDataStore.settingsFlow.first()
            coordinator.updateVoiceState {
                it.copy(
                    isListening = true,
                    partialTranscript = "",
                    errorMessage = null,
                    statusText = "Ouvindo no HUD…"
                )
            }
            coordinator.speechController.startListening(
                preferOffline = settings.preferOfflineStt,
                onReady = {
                    coordinator.updateVoiceState { it.copy(isListening = true) }
                },
                onPartial = { partial ->
                    coordinator.updateVoiceState { it.copy(partialTranscript = partial) }
                },
                onFinal = { transcript ->
                    coordinator.updateVoiceState {
                        it.copy(isListening = false, rmsDb = 0f, partialTranscript = "")
                    }
                    sendHudPrompt(transcript, source = CommandSource.VOICE_STT)
                },
                onRms = { rms ->
                    coordinator.updateVoiceState { it.copy(rmsDb = rms) }
                },
                onError = { code, msg ->
                    val displayError = if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        null
                    } else {
                        msg
                    }
                    coordinator.updateVoiceState {
                        it.copy(isListening = false, rmsDb = 0f, partialTranscript = "")
                    }
                    if (displayError != null) {
                        coordinator.updateFloatingHudState { it.copy(errorMessage = displayError) }
                    }
                }
            )
        }
    }

    private fun toggleHudLive() {
        val currentLive = coordinator.geminiLiveManager.state.value
        if (currentLive is LiveVoiceState.Active || currentLive is LiveVoiceState.Connecting) {
            coordinator.geminiLiveManager.stopSession()
            coordinator.updateFloatingHudState { it.copy(lastActionFeedback = "Modo Live encerrado") }
            return
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            coordinator.updateFloatingHudState {
                it.copy(errorMessage = "Permissão de microfone necessária para o Modo Live.")
            }
            return
        }

        coordinator.speechController.stopListening()
        coordinator.speechController.stopSpeaking()
        serviceScope.launch {
            val settings = coordinator.settingsDataStore.settingsFlow.first()
            val memories = coordinator.database.memoryDao().getAllMemories()
            val selfAwareness = coordinator.orchestrator.buildUnifiedSelfAwarenessContext(settings)
            coordinator.geminiLiveManager.startSession(
                settings = settings,
                memories = memories,
                selfAwarenessContext = selfAwareness,
                onSessionEnded = { durationMs, error ->
                    serviceScope.launch {
                        coordinator.orchestrator.recordLiveTrace(durationMs, settings.liveVoiceName, error)
                    }
                    if (!error.isNullOrBlank()) {
                        coordinator.updateFloatingHudState { it.copy(errorMessage = error) }
                    }
                }
            )
        }
    }

    private fun toggleHudScreenShare() {
        if (coordinator.screenVisionManager.state.value.isSharing) {
            val stopIntent = Intent(this, ScreenShareService::class.java).apply {
                action = ScreenShareService.ACTION_STOP
            }
            runCatching { startService(stopIntent) }
            coordinator.screenVisionManager.markServiceStopped()
            coordinator.updateFloatingHudState {
                it.copy(lastActionFeedback = "Compartilhamento de tela encerrado.")
            }
        } else {
            // MediaProjection consent requires an Activity; MainActivity launches the OS prompt and returns to background.
            setExpanded(false)
            val intent = Intent(this, MainActivity::class.java).apply {
                action = ACTION_REQUEST_SCREEN_SHARE_FROM_HUD
                putExtra(EXTRA_REQUEST_SCREEN_SHARE_FROM_HUD, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(intent) }
        }
    }

    private fun analyzeScreenFromHud() {
        val intent = Intent(this, ScreenShareService::class.java).apply {
            action = ScreenShareService.ACTION_CAPTURE_AND_ANALYZE
            putExtra(
                ScreenShareService.EXTRA_ANALYSIS_PROMPT,
                "Analise o que está visível na minha tela agora e me dê um resumo claro e útil."
            )
        }
        runCatching { startService(intent) }
        coordinator.updateFloatingHudState {
            it.copy(lastActionFeedback = "Lendo contexto da tela atual…")
        }
    }

    private fun openMainAppFromHud() {
        setExpanded(false)
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun teardownOverlay() {
        promptJob?.cancel()
        overlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        overlayView = null
        layoutParams = null
        isExpandedFlow.value = false
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                HUD_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(HUD_NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            31,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val expandIntent = PendingIntent.getService(
            this,
            32,
            Intent(this, JarvisFloatingHudService::class.java).apply { action = ACTION_EXPAND },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            33,
            Intent(this, JarvisFloatingHudService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, HUD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Botão Flutuante A.O.Jarvis ativo")
            .setContentText("Toque no botão flutuante para abrir o HUD rápido em qualquer app.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, "Abrir HUD", expandIntent)
            .addAction(0, "Desativar", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                HUD_CHANNEL_ID,
                "Botão Flutuante & HUD A.O.Jarvis",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o botão flutuante AssistiveTouch e o HUD rápido do A.O.Jarvis acessíveis em segundo plano."
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        teardownOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
        coordinator.updateFloatingHudState { it.copy(isServiceRunning = false, isExpanded = false) }
        com.example.widget.JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.overlay.ACTION_START_HUD"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP_HUD"
        const val ACTION_EXPAND = "com.example.overlay.ACTION_EXPAND_HUD"
        const val ACTION_COLLAPSE = "com.example.overlay.ACTION_COLLAPSE_HUD"
        const val ACTION_REQUEST_SCREEN_SHARE_FROM_HUD = "com.example.overlay.ACTION_REQUEST_SCREEN_SHARE_FROM_HUD"
        const val EXTRA_REQUEST_SCREEN_SHARE_FROM_HUD = "extra_request_screen_share_from_hud"
    }
}
