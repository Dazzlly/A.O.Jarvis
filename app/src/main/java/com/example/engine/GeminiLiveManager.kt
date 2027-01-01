package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.example.vision.ScreenVisionManager
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiLiveManager"
private const val LIVE_MODEL_NAME = "gemini-2.5-flash-native-audio-preview-12-2025"
private const val LIVE_SCREEN_FRAME_INTERVAL_MS = 1_400L

val LIVE_TRANSLATION_LANGUAGES: List<String> = listOf(
    "Português (Brasil)",
    "Inglês",
    "Espanhol",
    "Francês",
    "Alemão",
    "Italiano",
    "Japonês",
    "Mandarim"
)

sealed interface LiveVoiceState {
    data object Idle : LiveVoiceState
    data object Connecting : LiveVoiceState
    data class Active(
        val voiceName: String,
        val startedAt: Long,
        val lastToolAction: String = "",
        val isStreamingScreen: Boolean = false,
        val screenFramesSent: Int = 0,
        val isTranslationMode: Boolean = false,
        val sourceLanguage: String = "Português (Brasil)",
        val targetLanguage: String = "Inglês"
    ) : LiveVoiceState
    data class Error(val message: String) : LiveVoiceState
}

@OptIn(PublicPreviewAPI::class)
class GeminiLiveManager(
    private val appContext: Context? = null,
    private val screenVisionManager: ScreenVisionManager? = null,
    private val toolBridge: GeminiLiveToolBridge? = null
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var liveSession: LiveSession? = null
    private var sessionJob: Job? = null
    private var screenStreamJob: Job? = null

    private val _state = MutableStateFlow<LiveVoiceState>(LiveVoiceState.Idle)
    val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startTranslationSession(
        settings: JarvisSettings,
        sourceLanguage: String,
        targetLanguage: String,
        onSessionEnded: (durationMs: Long, error: String?) -> Unit = { _, _ -> }
    ) {
        if (_state.value is LiveVoiceState.Connecting || _state.value is LiveVoiceState.Active) {
            return
        }
        if (appContext != null && !com.example.cloud.FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            val msg = "Firebase não inicializado neste APK. Importe google-services.json na aba Motores."
            _state.value = LiveVoiceState.Error(msg)
            onSessionEnded(0L, msg)
            return
        }

        val cleanSource = sourceLanguage.trim().ifBlank { "Português (Brasil)" }
        val cleanTarget = targetLanguage.trim().ifBlank { "Inglês" }
        val voiceName = settings.liveVoiceName.ifBlank { "CHARON" }
        _state.value = LiveVoiceState.Connecting
        val startMs = System.currentTimeMillis()

        sessionJob = scope.launch {
            try {
                val liveConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice(voiceName))
                }
                val interpreterPrompt = buildString {
                    append("Você é um intérprete simultâneo profissional em tempo real entre $cleanSource e $cleanTarget.\n")
                    append("REGRAS ESTRITAS:\n")
                    append("1. Se a pessoa falar em $cleanSource, traduza imediata e fielmente para $cleanTarget em voz natural.\n")
                    append("2. Se a pessoa falar em $cleanTarget, traduza imediata e fielmente para $cleanSource em voz natural.\n")
                    append("3. Fale APENAS a tradução — nunca adicione comentários, explicações, cumprimentos extras ou meta-frases como 'ele disse'.\n")
                    append("4. Preserve o tom, emoção, formalidade e clareza do falante original.")
                }

                // Pure speech-to-speech interpreter: tools = null for minimum audio latency
                val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                    modelName = LIVE_MODEL_NAME,
                    generationConfig = liveConfig,
                    tools = null,
                    systemInstruction = content { text(interpreterPrompt) }
                )

                val session = withTimeout(30_000L) { liveModel.connect() }
                liveSession = session
                _state.value = LiveVoiceState.Active(
                    voiceName = voiceName,
                    startedAt = System.currentTimeMillis(),
                    lastToolAction = "Intérprete: $cleanSource ⇄ $cleanTarget",
                    isStreamingScreen = false,
                    screenFramesSent = 0,
                    isTranslationMode = true,
                    sourceLanguage = cleanSource,
                    targetLanguage = cleanTarget
                )

                session.startAudioConversation()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Live translation connection timed out", e)
                val msg = "Tempo limite excedido ao conectar o tradutor ao vivo."
                _state.value = LiveVoiceState.Error(msg)
                onSessionEnded(System.currentTimeMillis() - startMs, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live translation error", e)
                com.example.cloud.CrashlyticsLogger.recordNonFatal(
                    tag = "GeminiLive.Translation",
                    throwable = e,
                    metadata = mapOf("pair" to "$cleanSource->$cleanTarget")
                )
                val msg = e.localizedMessage
                    ?: "Não foi possível iniciar o tradutor de voz ao vivo."
                _state.value = LiveVoiceState.Error(msg)
                onSessionEnded(System.currentTimeMillis() - startMs, msg)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startSession(
        settings: JarvisSettings,
        memories: List<MemoryEntity>,
        selfAwarenessContext: String = "",
        onSessionEnded: (durationMs: Long, error: String?) -> Unit = { _, _ -> }
    ) {
        if (_state.value is LiveVoiceState.Connecting || _state.value is LiveVoiceState.Active) {
            return
        }

        if (appContext != null && !com.example.cloud.FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            val msg = "Firebase não inicializado neste APK. Importe google-services.json na aba Configurações."
            _state.value = LiveVoiceState.Error(msg)
            onSessionEnded(0L, msg)
            return
        }

        val voiceName = settings.liveVoiceName.ifBlank { "CHARON" }
        _state.value = LiveVoiceState.Connecting
        val startMs = System.currentTimeMillis()

        sessionJob = scope.launch {
            try {
                val memoryContext = if (memories.isNotEmpty()) {
                    "\nContexto salvo do usuário:\n" +
                        memories.take(10).joinToString("\n") { "- ${it.key}: ${it.content}" }
                } else ""

                val liveToolsInstruction = buildString {
                    append("\n\nMODO ASSISTENTE ANDROID EM TEMPO REAL (FERRAMENTAS REAIS ATIVAS):\n")
                    append("- Você tem controle real do dispositivo Android por meio de Function Calling.\n")
                    append("- NUNCA diga que não consegue ver a bateria, mudar brilho, desligar Bluetooth ou ler a tela — SEMPRE chame a função correspondente imediatamente!\n")
                    append("- Para bateria, carga, temperatura, brilho atual, volume, Wi-Fi ou Bluetooth atual: chame get_device_and_battery_status.\n")
                    append("- Para aumentar/diminuir/ajustar brilho, volume, ligar/desligar Bluetooth, Wi-Fi, lanterna, Não Perturbe ou modo silencioso: chame control_device_setting.\n")
                    append("- Para ler/analisar a tela compartilhada ou ajudar com o que aparece na tela: chame read_shared_screen (ou descreva diretamente os quadros recebidos em tempo real). Para iniciar/parar compartilhamento de tela: chame toggle_screen_share.\n")
                    append("- Para abrir apps, ligar/mandar WhatsApp/SMS, criar alarme/timer, tocar música, navegar no Maps, ler agenda/GPS, pesquisar na web em tempo real ou acionar casa inteligente/automações/memórias: chame a função correspondente.\n")
                    append("- NÃO pronuncie nem emita tags [[ACTION:...]] por voz; use exclusivamente as ferramentas declaradas e confirme a ação em português do Brasil natural, direto e amigável.")
                }

                val liveConfig = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice(voiceName))
                }

                val liveTools = toolBridge?.let {
                    listOf(Tool.functionDeclarations(it.buildLiveToolDeclarations()))
                }

                val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                    modelName = LIVE_MODEL_NAME,
                    generationConfig = liveConfig,
                    tools = liveTools,
                    systemInstruction = content {
                        text(
                            "${settings.systemPrompt}\nResponda de forma natural, conversacional e objetiva por voz em português do Brasil.$liveToolsInstruction$selfAwarenessContext$memoryContext"
                        )
                    }
                )

                val session = withTimeout(30_000L) {
                    liveModel.connect()
                }
                liveSession = session
                val sharingActiveNow = screenVisionManager?.state?.value?.isSharing == true
                _state.value = LiveVoiceState.Active(
                    voiceName = voiceName,
                    startedAt = System.currentTimeMillis(),
                    isStreamingScreen = sharingActiveNow,
                    screenFramesSent = 0
                )

                // Stream shared screen frames into LiveSession in real time whenever screen sharing is active
                startRealtimeScreenFramePump(session)

                // Starts duplex microphone streaming, real-time audio playback AND real Android Function Calling
                if (toolBridge != null) {
                    session.startAudioConversation(
                        functionCallHandler = { functionCall ->
                            val result = toolBridge.executeToolCall(
                                call = functionCall,
                                pushScreenFrameNow = { pushImmediateScreenFrame(session) }
                            )
                            updateActiveState { current ->
                                current.copy(lastToolAction = result.badgeMessage)
                            }
                            result.responsePart
                        }
                    )
                } else {
                    session.startAudioConversation()
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini Live connection timed out", e)
                screenStreamJob?.cancel()
                val msg = "Tempo limite excedido ao conectar com o Gemini Live."
                _state.value = LiveVoiceState.Error(msg)
                onSessionEnded(System.currentTimeMillis() - startMs, msg)
            } catch (e: CancellationException) {
                screenStreamJob?.cancel()
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live session error", e)
                screenStreamJob?.cancel()
                com.example.cloud.CrashlyticsLogger.recordNonFatal(
                    tag = "GeminiLive.Session",
                    throwable = e,
                    metadata = mapOf("voice" to voiceName)
                )
                val msg = e.localizedMessage
                    ?: "Não foi possível iniciar a conversa ao vivo com Gemini Live."
                _state.value = LiveVoiceState.Error(msg)
                onSessionEnded(System.currentTimeMillis() - startMs, msg)
            }
        }
    }

    private fun startRealtimeScreenFramePump(session: LiveSession) {
        val vision = screenVisionManager ?: return
        screenStreamJob?.cancel()
        screenStreamJob = scope.launch {
            var lastSentCaptureCount = -1
            var lastPushMs = 0L
            while (isActive && liveSession === session && !session.isClosed()) {
                val screenState = vision.state.value
                val shouldStream = screenState.isSharing && screenState.hasFrame
                updateActiveState { current ->
                    if (current.isStreamingScreen != screenState.isSharing) {
                        current.copy(isStreamingScreen = screenState.isSharing)
                    } else {
                        current
                    }
                }

                if (shouldStream) {
                    val now = System.currentTimeMillis()
                    val hasNewFrame = screenState.captureCount != lastSentCaptureCount
                    val periodicRefresh = (now - lastPushMs) >= 4_000L
                    if ((hasNewFrame && (now - lastPushMs) >= LIVE_SCREEN_FRAME_INTERVAL_MS) || periodicRefresh) {
                        val jpeg = vision.getLatestFrameJpegBytes(maxDimension = 720, quality = 68)
                        if (jpeg != null && jpeg.isNotEmpty()) {
                            val sentOk = runCatching {
                                session.sendVideoRealtime(InlineData(jpeg, "image/jpeg"))
                                true
                            }.getOrElse { err ->
                                Log.w(TAG, "Failed sending live screen frame: ${err.message}")
                                false
                            }
                            if (sentOk) {
                                lastSentCaptureCount = screenState.captureCount
                                lastPushMs = now
                                updateActiveState { current ->
                                    current.copy(
                                        isStreamingScreen = true,
                                        screenFramesSent = current.screenFramesSent + 1
                                    )
                                }
                            }
                        }
                    }
                }
                delay(450L)
            }
        }
    }

    private fun pushImmediateScreenFrame(session: LiveSession): Boolean {
        val vision = screenVisionManager ?: return false
        if (session.isClosed()) return false
        val jpeg = vision.getLatestFrameJpegBytes(maxDimension = 840, quality = 75) ?: return false
        if (jpeg.isEmpty()) return false
        return runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeout(3_000L) {
                    session.sendVideoRealtime(InlineData(jpeg, "image/jpeg"))
                }
            }
            updateActiveState { current ->
                current.copy(
                    isStreamingScreen = vision.state.value.isSharing,
                    screenFramesSent = current.screenFramesSent + 1
                )
            }
            true
        }.getOrElse { err ->
            Log.w(TAG, "Immediate screen frame push failed: ${err.message}")
            false
        }
    }

    private fun updateActiveState(transform: (LiveVoiceState.Active) -> LiveVoiceState.Active) {
        val cur = _state.value
        if (cur is LiveVoiceState.Active) {
            _state.value = transform(cur)
        }
    }

    fun stopSession(onClosed: (durationMs: Long) -> Unit = {}) {
        val startedAt = (_state.value as? LiveVoiceState.Active)?.startedAt
        screenStreamJob?.cancel()
        screenStreamJob = null
        sessionJob?.cancel()
        sessionJob = null

        val sessionToClose = liveSession
        liveSession = null
        _state.value = LiveVoiceState.Idle

        if (sessionToClose != null) {
            scope.launch {
                runCatching {
                    sessionToClose.stopAudioConversation()
                    sessionToClose.close()
                }.onFailure {
                    Log.w(TAG, "Error closing LiveSession", it)
                }
            }
        }
        if (startedAt != null) {
            onClosed((System.currentTimeMillis() - startedAt).coerceAtLeast(1L))
        }
    }

    fun clearError() {
        if (_state.value is LiveVoiceState.Error) {
            _state.value = LiveVoiceState.Idle
        }
    }
}
