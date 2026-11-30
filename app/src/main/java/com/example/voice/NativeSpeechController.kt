package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "NativeSpeechController"
private const val MAX_TTS_CHUNK_CHARS = 650

sealed interface TtsStatus {
    data object Initializing : TtsStatus
    data class Ready(val localeLabel: String) : TtsStatus
    data class Error(val reason: String) : TtsStatus
}

data class TtsVoiceOption(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val localeDisplayName: String,
    val qualityLabel: String,
    val isNetworkRequired: Boolean
)

data class TtsEngineConfig(
    val voiceName: String = "",
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f
)

private data class PendingSpeech(
    val text: String,
    val localeTag: String,
    val onComplete: (() -> Unit)?
)

/**
 * Controlador unificado de Speech-to-Text (SpeechRecognizer nativo) e Text-to-Speech (TTS).
 *
 * Garantias de ciclo de vida de áudio:
 * - Mantém AudioFocus contínuo durante TODOS os blocos (chunks) de uma resposta completa do assistente.
 * - Rastreia cada bloco enfileirado por geração (`speechGenerationCounter`) e `pendingChunkIds`,
 *   ignorando callbacks obsoletos ou nulos de motores OEM.
 * - Somente após a síntese e reprodução do último bloco (ou parada explícita / watchdog) libera o
 *   AudioFocus, reseta integralmente o estado do SpeechRecognizer e dispara `onComplete`.
 */
class NativeSpeechController(private val context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = runCatching {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()

    private val listeningSessionCounter = AtomicLong(0L)
    private val speechGenerationCounter = AtomicLong(0L)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeLocale: Locale = Locale.forLanguageTag("pt-BR")

    private var pendingSpeech: PendingSpeech? = null
    private var activeSpeechGeneration: Long = 0L
    private var activeFinalUtteranceId: String? = null
    private val pendingChunkIds = linkedSetOf<String>()
    private var onTtsComplete: (() -> Unit)? = null
    private var ttsWatchdogRunnable: Runnable? = null

    private var audioFocusRequest: AudioFocusRequest? = null
    private var ttsConfig: TtsEngineConfig = TtsEngineConfig()
    private var systemVoiceMap: Map<String, Voice> = emptyMap()

    private val ttsAudioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                Log.i(TAG, "Permanent audio focus loss during TTS; stopping playback cleanly.")
                mainHandler.post {
                    if (_isSpeaking.value) {
                        val gen = activeSpeechGeneration
                        runCatching { tts?.stop() }
                        finishSpeakingCallback(expectedGeneration = gen)
                    } else {
                        abandonTtsAudioFocus()
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(TAG, "Transient audio focus loss during TTS.")
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(TAG, "Audio focus duck requested during TTS; keeping session active.")
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(TAG, "Audio focus regained.")
            }
        }
    }

    private val _ttsStatus = MutableStateFlow<TtsStatus>(TtsStatus.Initializing)
    val ttsStatus: StateFlow<TtsStatus> = _ttsStatus.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceOption>> = _availableVoices.asStateFlow()

    private val _activeVoiceName = MutableStateFlow("")
    val activeVoiceName: StateFlow<String> = _activeVoiceName.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isTtsAudioFocusHeld = MutableStateFlow(false)
    val isTtsAudioFocusHeld: StateFlow<Boolean> = _isTtsAudioFocusHeld.asStateFlow()

    private val _isRecognizerActive = MutableStateFlow(false)
    val isRecognizerActive: StateFlow<Boolean> = _isRecognizerActive.asStateFlow()

    private val _waveformSamples = MutableStateFlow(List(WAVEFORM_BAR_COUNT) { 0.08f })
    val waveformSamples: StateFlow<List<Float>> = _waveformSamples.asStateFlow()

    private val _lastConfidence = MutableStateFlow(-1f)
    val lastConfidence: StateFlow<Float> = _lastConfidence.asStateFlow()

    val isSpeechRecognitionAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    init {
        initTtsEngine()
    }

    private fun pushRmsToWaveform(rmsdB: Float) {
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.06f, 1f)
        val current = _waveformSamples.value
        val updated = if (current.size >= WAVEFORM_BAR_COUNT) {
            current.drop(1) + normalized
        } else {
            current + normalized
        }
        _waveformSamples.value = updated
    }

    fun resetWaveform() {
        _waveformSamples.value = List(WAVEFORM_BAR_COUNT) { 0.08f }
    }

    fun playActivationChime() {
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 95)
            mainHandler.postDelayed({ runCatching { toneGen.release() } }, 180L)
        }
    }

    fun reinitializeTts() {
        mainHandler.post {
            val pending = pendingSpeech
            stopSpeakingInternal(invokeCallback = false)
            pendingSpeech = pending
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady = false
            _ttsStatus.value = TtsStatus.Initializing
            initTtsEngine()
        }
    }

    fun applyTtsConfig(
        voiceName: String,
        speechRate: Float,
        pitch: Float
    ) {
        val nextConfig = TtsEngineConfig(
            voiceName = voiceName.trim(),
            speechRate = speechRate.coerceIn(0.5f, 2.0f),
            pitch = pitch.coerceIn(0.5f, 2.0f)
        )
        ttsConfig = nextConfig
        mainHandler.post {
            val engine = tts
            if (ttsReady && engine != null && !_isSpeaking.value) {
                configureTtsAudioAndLocale(engine, "pt-BR")
                _ttsStatus.value = TtsStatus.Ready(buildReadyStatusLabel(engine))
            }
        }
    }

    fun refreshVoices() {
        mainHandler.post {
            val engine = tts
            if (ttsReady && engine != null) {
                loadAvailableVoices(engine)
                if (!_isSpeaking.value) {
                    configureTtsAudioAndLocale(engine, "pt-BR")
                }
                _ttsStatus.value = TtsStatus.Ready(buildReadyStatusLabel(engine))
            } else {
                reinitializeTts()
            }
        }
    }

    fun previewVoice(
        text: String,
        voiceNameOverride: String? = null,
        speechRateOverride: Float? = null,
        pitchOverride: Float? = null,
        onComplete: (() -> Unit)? = null
    ) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.let { mainHandler.post(it) }
            return
        }
        _isSpeaking.value = true
        mainHandler.post {
            val engine = tts
            if (!ttsReady || engine == null) {
                speak(cleanText, onComplete = onComplete)
                return@post
            }
            val effectiveVoice = voiceNameOverride ?: ttsConfig.voiceName
            val effectiveRate = (speechRateOverride ?: ttsConfig.speechRate).coerceIn(0.5f, 2.0f)
            val effectivePitch = (pitchOverride ?: ttsConfig.pitch).coerceIn(0.5f, 2.0f)
            applyParametersToEngine(engine, effectiveVoice, effectiveRate, effectivePitch, "pt-BR")
            speakInternal(
                cleanText = cleanText,
                localeTag = "pt-BR",
                onComplete = onComplete,
                skipConfigure = true
            )
        }
    }

    private fun initTtsEngine() {
        tts = runCatching {
            TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts ?: return@post
                        runCatching { loadAvailableVoices(engine) }
                        runCatching { configureTtsAudioAndLocale(engine, "pt-BR") }
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    if (utteranceId != null && pendingChunkIds.contains(utteranceId)) {
                                        _isSpeaking.value = true
                                    }
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                handleUtteranceTerminalEvent(utteranceId, isError = false, detail = "done")
                            }

                            @Deprecated("Deprecated in Android API")
                            override fun onError(utteranceId: String?) {
                                handleUtteranceTerminalEvent(utteranceId, isError = true, detail = "error")
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                Log.w(TAG, "TTS utterance error utteranceId=$utteranceId code=$errorCode")
                                handleUtteranceTerminalEvent(utteranceId, isError = true, detail = "error:$errorCode")
                            }

                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                Log.d(TAG, "TTS utterance stopped utteranceId=$utteranceId interrupted=$interrupted")
                                handleUtteranceTerminalEvent(utteranceId, isError = interrupted, detail = "stop:$interrupted")
                            }
                        })
                        ttsReady = true
                        _ttsStatus.value = TtsStatus.Ready(buildReadyStatusLabel(engine))

                        // Flush any speech queued while TTS was booting
                        val queued = pendingSpeech
                        pendingSpeech = null
                        if (queued != null) {
                            speakInternal(queued.text, queued.localeTag, queued.onComplete)
                        }
                    } else {
                        ttsReady = false
                        _availableVoices.value = emptyList()
                        systemVoiceMap = emptyMap()
                        _ttsStatus.value = TtsStatus.Error("Motor TTS do sistema indisponível (código $status)")
                        Log.w(TAG, "TextToSpeech init failed with status=$status")
                        val queued = pendingSpeech
                        pendingSpeech = null
                        abandonTtsAudioFocus()
                        resetSpeechRecognizerStateInternal()
                        _isSpeaking.value = false
                        queued?.onComplete?.invoke()
                    }
                }
            }
        }.onFailure { err ->
            ttsReady = false
            abandonTtsAudioFocus()
            resetSpeechRecognizerStateInternal()
            _isSpeaking.value = false
            _ttsStatus.value = TtsStatus.Error("Motor TTS indisponível: ${err.localizedMessage ?: err.javaClass.simpleName}")
            Log.w(TAG, "Failed to construct TextToSpeech", err)
        }.getOrNull()
    }

    /**
     * Processa eventos terminais (`onDone`, `onError`, `onStop`) de cada bloco de síntese na Main thread.
     * Ignora estritamente IDs nulos ou de gerações antigas (já substituídas) para impedir liberação
     * prematura de AudioFocus ou reset antecipado do SpeechRecognizer durante respostas em múltiplos blocos.
     */
    private fun handleUtteranceTerminalEvent(
        utteranceId: String?,
        isError: Boolean,
        detail: String
    ) {
        if (utteranceId.isNullOrBlank()) return
        mainHandler.post {
            val expectedGen = activeSpeechGeneration
            if (expectedGen == 0L || !pendingChunkIds.remove(utteranceId)) {
                // Stale callback from a previous or interrupted generation — ignore safely.
                return@post
            }

            val isFinalChunk = utteranceId == activeFinalUtteranceId
            val allChunksCompleted = pendingChunkIds.isEmpty()

            if (isFinalChunk || allChunksCompleted) {
                Log.d(TAG, "TTS response complete (gen=$expectedGen, detail=$detail, error=$isError)")
                finishSpeakingCallback(expectedGeneration = expectedGen)
            } else {
                // Intermediate chunk finished: KEEP audio focus held & keep SpeechRecognizer paused
                // until the final chunk finishes playing!
                Log.d(TAG, "TTS intermediate chunk finished ($utteranceId); ${pendingChunkIds.size} chunk(s) remaining.")
            }
        }
    }

    private fun loadAvailableVoices(engine: TextToSpeech) {
        val rawVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val installed = rawVoices.filter { voice ->
            val features = runCatching { voice.features }.getOrNull().orEmpty()
            !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }
        systemVoiceMap = installed.associateBy { it.name }

        val deviceLocale = Locale.getDefault()
        val options = installed.map { voice ->
            val locale = voice.locale ?: deviceLocale
            val localeTag = locale.toLanguageTag()
            val localeDisplay = locale.getDisplayName(Locale("pt", "BR"))
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "BR")) else it.toString() }
            TtsVoiceOption(
                name = voice.name,
                displayName = formatVoiceDisplayName(voice, localeDisplay),
                localeTag = localeTag,
                localeDisplayName = localeDisplay,
                qualityLabel = mapVoiceQuality(voice.quality),
                isNetworkRequired = voice.isNetworkConnectionRequired
            )
        }.sortedWith(
            compareBy<TtsVoiceOption>(
                { voiceLocalePriority(it.localeTag, deviceLocale.toLanguageTag()) },
                { it.isNetworkRequired },
                { it.localeDisplayName.lowercase(Locale.ROOT) },
                { it.displayName.lowercase(Locale.ROOT) }
            )
        )
        _availableVoices.value = options
    }

    private fun voiceLocalePriority(localeTag: String, deviceTag: String): Int {
        val lower = localeTag.lowercase(Locale.ROOT)
        return when {
            lower == "pt-br" -> 0
            lower.startsWith("pt") -> 1
            lower.equals(deviceTag, ignoreCase = true) -> 2
            lower.startsWith("en-us") -> 3
            lower.startsWith("en") -> 4
            lower.startsWith("es") -> 5
            else -> 6
        }
    }

    private fun formatVoiceDisplayName(voice: Voice, localeDisplay: String): String {
        val shortCode = voice.name
            .substringAfterLast("#", voice.name)
            .substringAfterLast("-", voice.name)
            .replace("_", " ")
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "BR")) else it.toString() }
        return if (shortCode.isNotBlank() && shortCode.length <= 24) {
            "$localeDisplay · $shortCode"
        } else {
            "$localeDisplay (${voice.name.take(18)})"
        }
    }

    private fun mapVoiceQuality(quality: Int): String = when {
        quality >= Voice.QUALITY_VERY_HIGH -> "Ultra"
        quality >= Voice.QUALITY_HIGH -> "Alta"
        quality >= Voice.QUALITY_NORMAL -> "Normal"
        else -> "Compacta"
    }

    private fun buildReadyStatusLabel(engine: TextToSpeech): String {
        val currentVoice = runCatching { engine.voice }.getOrNull()
        val localeLabel = (currentVoice?.locale ?: activeLocale).getDisplayName(Locale("pt", "BR"))
        return if (ttsConfig.voiceName.isNotBlank() && currentVoice != null) {
            formatVoiceDisplayName(currentVoice, localeLabel)
        } else {
            localeLabel
        }
    }

    private fun configureTtsAudioAndLocale(engine: TextToSpeech, preferredTag: String) {
        applyParametersToEngine(
            engine = engine,
            voiceName = ttsConfig.voiceName,
            speechRate = ttsConfig.speechRate,
            pitch = ttsConfig.pitch,
            preferredTag = preferredTag
        )
    }

    private fun applyParametersToEngine(
        engine: TextToSpeech,
        voiceName: String,
        speechRate: Float,
        pitch: Float,
        preferredTag: String
    ) {
        // Use USAGE_MEDIA + CONTENT_TYPE_SPEECH so TTS reliably outputs on the user-controlled
        // media stream on Samsung One UI / Android 14-16 instead of a muted assistant stream.
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        runCatching { engine.setAudioAttributes(audioAttrs) }
        runCatching {
            engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
            engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        }

        if (voiceName.isNotBlank()) {
            val requestedVoice = systemVoiceMap[voiceName]
                ?: runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
            if (requestedVoice != null) {
                val res = runCatching { engine.setVoice(requestedVoice) }.getOrDefault(TextToSpeech.ERROR)
                if (res == TextToSpeech.SUCCESS) {
                    activeLocale = requestedVoice.locale ?: Locale.getDefault()
                    _activeVoiceName.value = requestedVoice.name
                    return
                }
            }
        }

        val candidates = listOf(
            Locale.forLanguageTag(preferredTag),
            Locale("pt", "BR"),
            Locale("pt"),
            Locale.getDefault(),
            Locale.US
        )

        for (candidate in candidates) {
            val result = runCatching { engine.setLanguage(candidate) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                activeLocale = candidate
                _activeVoiceName.value = runCatching { engine.voice?.name.orEmpty() }.getOrDefault("")
                return
            }
        }
        activeLocale = Locale.getDefault()
        _activeVoiceName.value = runCatching { engine.voice?.name.orEmpty() }.getOrDefault("")
    }

    private fun requestTtsAudioFocus() {
        val am = audioManager ?: return
        if (_isTtsAudioFocusHeld.value && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || audioFocusRequest != null)) {
            return
        }
        // Release any stale token before requesting a fresh one to avoid focus leaks
        if (audioFocusRequest != null) {
            abandonTtsAudioFocus()
        }
        runCatching {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(ttsAudioFocusListener, mainHandler)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    ttsAudioFocusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
            _isTtsAudioFocusHeld.value = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
                result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        }.onFailure { err ->
            Log.w(TAG, "requestTtsAudioFocus failed: ${err.message}")
            _isTtsAudioFocusHeld.value = false
        }
    }

    private fun abandonTtsAudioFocus() {
        val am = audioManager
        if (am != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                    audioFocusRequest = null
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(ttsAudioFocusListener)
                }
            }.onFailure { err ->
                Log.w(TAG, "abandonTtsAudioFocus failed: ${err.message}")
            }
        } else {
            audioFocusRequest = null
        }
        _isTtsAudioFocusHeld.value = false
    }

    private fun clearTtsWatchdog() {
        ttsWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        ttsWatchdogRunnable = null
    }

    /**
     * Executa estritamente após o último bloco da resposta do assistente ser sintetizado e reproduzido:
     * 1) Cancela o watchdog e limpa o rastreamento da geração atual.
     * 2) Libera o AudioFocus de TTS.
     * 3) Reseta completamente o estado do SpeechRecognizer (instância, sessão, waveform e confiança).
     * 4) Notifica o callback `onComplete` para que o app/serviço retome o ciclo de escuta.
     */
    private fun finishSpeakingCallback(expectedGeneration: Long) {
        if (expectedGeneration == 0L || expectedGeneration != activeSpeechGeneration) {
            return
        }
        clearTtsWatchdog()
        activeSpeechGeneration = 0L
        activeFinalUtteranceId = null
        pendingChunkIds.clear()

        // 1. Release audio focus ONLY after the full assistant response finished playing
        abandonTtsAudioFocus()

        // 2. Reset SpeechRecognizer state cleanly before handing control back to voice loops
        resetSpeechRecognizerStateInternal()

        _isSpeaking.value = false

        val cb = onTtsComplete
        onTtsComplete = null
        cb?.invoke()
    }

    fun startListening(
        preferOffline: Boolean = false,
        localeTag: String = "pt-BR",
        interruptSpeaking: Boolean = true,
        onReady: () -> Unit = {},
        onPartial: (String) -> Unit = {},
        onFinal: (String) -> Unit,
        onRms: (Float) -> Unit = {},
        onConfidence: (Float) -> Unit = {},
        onError: (Int, String) -> Unit = { _, _ -> }
    ) {
        if (!interruptSpeaking && _isSpeaking.value) {
            Log.d(TAG, "Ignoring startListening request while TTS playback is active (interruptSpeaking=false)")
            return
        }
        val sessionId = listeningSessionCounter.incrementAndGet()
        startListeningInternal(
            sessionId = sessionId,
            preferOffline = preferOffline,
            allowOnlineFallback = preferOffline,
            localeTag = localeTag,
            interruptSpeaking = interruptSpeaking,
            onReady = onReady,
            onPartial = onPartial,
            onFinal = onFinal,
            onRms = onRms,
            onConfidence = onConfidence,
            onError = onError
        )
    }

    private fun startListeningInternal(
        sessionId: Long,
        preferOffline: Boolean,
        allowOnlineFallback: Boolean,
        localeTag: String,
        interruptSpeaking: Boolean,
        onReady: () -> Unit,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onRms: (Float) -> Unit,
        onConfidence: (Float) -> Unit,
        onError: (Int, String) -> Unit
    ) {
        mainHandler.post {
            if (sessionId != listeningSessionCounter.get()) return@post

            if (!interruptSpeaking && _isSpeaking.value) {
                Log.d(TAG, "Deferred startListeningInternal skipped because TTS is still speaking.")
                return@post
            }

            if (!isSpeechRecognitionAvailable) {
                onError(
                    SpeechRecognizer.ERROR_SERVER,
                    "Reconhecimento de voz nativo indisponível neste dispositivo."
                )
                return@post
            }

            if (interruptSpeaking && (_isSpeaking.value || _isTtsAudioFocusHeld.value)) {
                stopSpeakingInternal(invokeCallback = false)
            }
            destroyRecognizerInternal()
            resetWaveform()
            _lastConfidence.value = -1f

            val recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }.getOrElse { err ->
                Log.e(TAG, "Failed to create SpeechRecognizer", err)
                _isRecognizerActive.value = false
                onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    err.localizedMessage ?: "Não foi possível criar o reconhecedor de voz."
                )
                return@post
            }
            speechRecognizer = recognizer
            _isRecognizerActive.value = true

            var lastPartialTranscript = ""
            var delivered = false

            recognizer.setRecognitionListener(object : RecognitionListener {
                private fun isCurrentSession(): Boolean =
                    !delivered && sessionId == listeningSessionCounter.get()

                override fun onReadyForSpeech(params: Bundle?) {
                    if (!isCurrentSession()) return
                    onReady()
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    if (!isCurrentSession()) return
                    pushRmsToWaveform(rmsdB)
                    onRms(rmsdB)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (!isCurrentSession()) return
                    resetWaveform()
                    onRms(0f)
                }

                override fun onError(error: Int) {
                    if (!isCurrentSession()) return
                    resetWaveform()
                    onRms(0f)

                    // If Samsung/Android STT already delivered valid partial speech before timing out
                    // or reporting NO_MATCH, recover that transcript instead of silently dropping it!
                    if (lastPartialTranscript.isNotBlank() &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    ) {
                        delivered = true
                        _isRecognizerActive.value = false
                        Log.i(TAG, "Recovered partial transcript on STT error $error: \"$lastPartialTranscript\"")
                        onConfidence(-1f)
                        onFinal(lastPartialTranscript)
                        return
                    }

                    // If offline STT failed because offline language pack is missing, retry once online
                    if (allowOnlineFallback &&
                        (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_NETWORK)
                    ) {
                        Log.w(TAG, "Offline STT unavailable (code=$error); retrying with online STT")
                        startListeningInternal(
                            sessionId = sessionId,
                            preferOffline = false,
                            allowOnlineFallback = false,
                            localeTag = localeTag,
                            interruptSpeaking = interruptSpeaking,
                            onReady = onReady,
                            onPartial = onPartial,
                            onFinal = onFinal,
                            onRms = onRms,
                            onConfidence = onConfidence,
                            onError = onError
                        )
                        return
                    }

                    delivered = true
                    _isRecognizerActive.value = false
                    onError(error, mapSpeechError(error))
                }

                override fun onResults(results: Bundle?) {
                    if (!isCurrentSession()) return
                    delivered = true
                    _isRecognizerActive.value = false
                    resetWaveform()
                    onRms(0f)
                    val transcript = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        ?.trim()
                        .orEmpty()
                        .ifBlank { lastPartialTranscript }
                    val confidence = results
                        ?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        ?.firstOrNull()
                        ?.takeIf { it in 0f..1f }
                        ?: -1f
                    _lastConfidence.value = confidence
                    if (transcript.isNotBlank()) {
                        onConfidence(confidence)
                        onFinal(transcript)
                    } else {
                        onError(SpeechRecognizer.ERROR_NO_MATCH, "Nenhuma fala reconhecida.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!isCurrentSession()) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        lastPartialTranscript = partial
                        onPartial(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
            }

            try {
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                _isRecognizerActive.value = false
                if (sessionId == listeningSessionCounter.get() && !delivered) {
                    delivered = true
                    onError(
                        SpeechRecognizer.ERROR_CLIENT,
                        e.localizedMessage ?: "Erro ao iniciar o microfone nativo."
                    )
                }
            }
        }
    }

    fun stopListening() {
        listeningSessionCounter.incrementAndGet()
        mainHandler.post {
            resetSpeechRecognizerStateInternal()
        }
    }

    fun speak(
        text: String,
        localeTag: String = "pt-BR",
        onComplete: (() -> Unit)? = null
    ) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.let { mainHandler.post(it) }
            return
        }

        // Synchronously flag speaking before posting to mainHandler so wake-word resume logic
        // never races ahead and re-opens the microphone while TTS is queued.
        _isSpeaking.value = true

        mainHandler.post {
            if (!ttsReady) {
                if (_ttsStatus.value is TtsStatus.Error || tts == null) {
                    pendingSpeech = PendingSpeech(cleanText, localeTag, onComplete)
                    reinitializeTts()
                } else {
                    pendingSpeech = PendingSpeech(cleanText, localeTag, onComplete)
                }
                return@post
            }
            speakInternal(cleanText, localeTag, onComplete)
        }
    }

    private fun speakInternal(
        cleanText: String,
        localeTag: String,
        onComplete: (() -> Unit)?,
        skipConfigure: Boolean = false
    ) {
        val engine = tts
        if (engine == null) {
            abandonTtsAudioFocus()
            resetSpeechRecognizerStateInternal()
            _isSpeaking.value = false
            onComplete?.invoke()
            return
        }

        // Pause & destroy any active recognizer so the microphone never captures TTS output
        // (full recognizer state reset will run again strictly after the final chunk completes)
        listeningSessionCounter.incrementAndGet()
        destroyRecognizerInternal()

        if (!skipConfigure) {
            configureTtsAudioAndLocale(engine, localeTag)
        }
        val chunks = splitIntoSpeechChunks(cleanText)
        if (chunks.isEmpty()) {
            abandonTtsAudioFocus()
            resetSpeechRecognizerStateInternal()
            _isSpeaking.value = false
            onComplete?.invoke()
            return
        }

        // Start a brand-new tracked generation so any stale callbacks from a prior utterance are ignored
        clearTtsWatchdog()
        val generation = speechGenerationCounter.incrementAndGet()
        activeSpeechGeneration = generation
        pendingChunkIds.clear()
        activeFinalUtteranceId = null
        onTtsComplete = onComplete
        _isSpeaking.value = true

        // Acquire ONE continuous AudioFocus session for the entire multi-chunk assistant response
        requestTtsAudioFocus()

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }

        var lastEnqueuedId: String? = null
        chunks.forEachIndexed { idx, chunk ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = "jarvis_tts_${generation}_$idx"
            // Register chunk ID BEFORE invoking engine.speak so synchronous callbacks never miss it
            pendingChunkIds.add(utteranceId)
            val result = runCatching {
                engine.speak(chunk, queueMode, params, utteranceId)
            }.getOrDefault(TextToSpeech.ERROR)
            if (result == TextToSpeech.SUCCESS) {
                lastEnqueuedId = utteranceId
            } else {
                pendingChunkIds.remove(utteranceId)
                Log.w(TAG, "TTS speak failed on chunk $idx with code=$result")
            }
        }

        if (lastEnqueuedId == null) {
            finishSpeakingCallback(expectedGeneration = generation)
            return
        }

        activeFinalUtteranceId = lastEnqueuedId

        // Watchdog ensures AudioFocus & SpeechRecognizer state are always released even if an OEM engine drops onDone
        val rateDivisor = ttsConfig.speechRate.coerceIn(0.5f, 2.0f)
        val timeoutMs = ((cleanText.length * 140f / rateDivisor).toLong()).coerceIn(8_000L, 90_000L)
        val watchdog = Runnable {
            if (activeSpeechGeneration == generation) {
                Log.w(TAG, "TTS watchdog triggered after ${timeoutMs}ms (gen=$generation); releasing audio focus & recognizer state")
                runCatching { tts?.stop() }
                finishSpeakingCallback(expectedGeneration = generation)
            }
        }
        ttsWatchdogRunnable = watchdog
        mainHandler.postDelayed(watchdog, timeoutMs)
    }

    fun stopSpeaking() {
        mainHandler.post { stopSpeakingInternal(invokeCallback = false) }
    }

    fun destroy() {
        listeningSessionCounter.incrementAndGet()
        mainHandler.post {
            stopSpeakingInternal(invokeCallback = false)
            resetSpeechRecognizerStateInternal()
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady = false
        }
    }

    private fun stopSpeakingInternal(invokeCallback: Boolean) {
        clearTtsWatchdog()
        speechGenerationCounter.incrementAndGet()
        activeSpeechGeneration = 0L
        pendingSpeech = null
        activeFinalUtteranceId = null
        pendingChunkIds.clear()
        val cb = onTtsComplete
        onTtsComplete = null
        runCatching { tts?.stop() }
        abandonTtsAudioFocus()
        resetSpeechRecognizerStateInternal()
        _isSpeaking.value = false
        if (invokeCallback) {
            cb?.invoke()
        }
    }

    private fun resetSpeechRecognizerStateInternal() {
        listeningSessionCounter.incrementAndGet()
        destroyRecognizerInternal()
        resetWaveform()
        _lastConfidence.value = -1f
    }

    private fun destroyRecognizerInternal() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        _isRecognizerActive.value = false
    }

    /**
     * Internal test helpers for Robolectric unit tests verifying multi-chunk TTS audio focus
     * retention and SpeechRecognizer reset ordering without requiring a live system TTS service.
     */
    internal fun beginTrackedSpeechForTest(
        chunkCount: Int,
        onComplete: () -> Unit
    ): List<String> {
        require(chunkCount >= 1)
        clearTtsWatchdog()
        val generation = speechGenerationCounter.incrementAndGet()
        activeSpeechGeneration = generation
        pendingChunkIds.clear()
        onTtsComplete = onComplete
        _isSpeaking.value = true
        _isRecognizerActive.value = true
        requestTtsAudioFocus()
        val ids = (0 until chunkCount).map { idx -> "jarvis_tts_${generation}_$idx" }
        pendingChunkIds.addAll(ids)
        activeFinalUtteranceId = ids.last()
        return ids
    }

    internal fun simulateUtteranceDoneForTest(utteranceId: String?) {
        handleUtteranceTerminalEvent(utteranceId, isError = false, detail = "test_done")
    }

    internal fun splitSpeechChunksForTest(text: String): List<String> =
        splitIntoSpeechChunks(sanitizeForSpeech(text))

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace(Regex("\\[\\[ACTION:[^\\]]+\\]\\]"), " ")
            .replace(Regex("```[\\s\\S]*?```"), " bloco de código ")
            .replace(Regex("https?://\\S+"), " link ")
            .replace(Regex("[*_`#>•|\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun splitIntoSpeechChunks(text: String): List<String> {
        if (text.length <= MAX_TTS_CHUNK_CHARS) return listOf(text)
        val sentences = text.split(Regex("(?<=[.!?;:\\n])\\s+"))
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            val clean = sentence.trim()
            if (clean.isEmpty()) continue
            if (clean.length > MAX_TTS_CHUNK_CHARS) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
                clean.chunked(MAX_TTS_CHUNK_CHARS).forEach { part -> chunks.add(part.trim()) }
            } else if (current.length + clean.length + 1 > MAX_TTS_CHUNK_CHARS) {
                chunks.add(current.toString().trim())
                current.clear()
                current.append(clean)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(clean)
            }
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    private fun mapSpeechError(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Erro ao capturar áudio."
        SpeechRecognizer.ERROR_CLIENT -> "Escuta cancelada."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone necessária."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Sem rede para STT online; habilite idioma offline nas configurações do Android."
        SpeechRecognizer.ERROR_NO_MATCH -> "Nenhuma fala reconhecida."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Reconhecedor de voz ocupado."
        SpeechRecognizer.ERROR_SERVER -> "Serviço de reconhecimento indisponível."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nenhuma entrada de fala detectada."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Pacote de idioma offline não instalado."
        else -> "Erro STT ($errorCode)."
    }

    companion object {
        const val WAVEFORM_BAR_COUNT = 32
    }
}
