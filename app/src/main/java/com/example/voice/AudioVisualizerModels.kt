package com.example.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Configurable real-time audio visualization modes selectable in Configurações.
 * Default is strictly OFF_COMPATIBLE for maximum compatibility and minimal resource usage.
 */
enum class AudioVisualizerMode(
    val title: String,
    val tierBadge: String,
    val description: String,
    val resourceWeight: Int
) {
    OFF_COMPATIBLE(
        title = "Animações desligadas",
        tierBadge = "Compatível · Leve",
        description = "Padrão. Exibe apenas sinalização estática leve quando ouve ou fala, economizando CPU e bateria.",
        resourceWeight = 0
    ),
    WAVEFORM(
        title = "Animação em Onda",
        tierBadge = "Intermediário",
        description = "Barras harmônicas e linha de onda horizontal reagindo em tempo real à amplitude da voz.",
        resourceWeight = 1
    ),
    CIRCLE(
        title = "Animação em Círculo",
        tierBadge = "Intermediário",
        description = "Espectro radial em 360° e anéis concêntricos pulsantes, visual distinto da onda em linha.",
        resourceWeight = 1
    ),
    GLOBALFORM(
        title = "Animação modo Global (3D)",
        tierBadge = "Pesado · Alto Recurso",
        description = "Globo Espectral 3D geométrico (OpenGL ES/GLSL ou malha 3D em cache) reagindo em tempo real à voz e à fala.",
        resourceWeight = 2
    );

    companion object {
        val DEFAULT: AudioVisualizerMode = OFF_COMPATIBLE

        fun fromNameOrDefault(raw: String?): AudioVisualizerMode {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }
    }
}

enum class AudioVisualizerSource {
    NONE,
    MICROPHONE,
    TTS_SPEECH,
    GEMINI_LIVE
}

/**
 * Axis 1 (1..4): 3D geometric aesthetic of the Globalform Spectral Globe.
 */
enum class GlobalformStyle(
    val index: Int,
    val shortLabel: String,
    val title: String,
    val description: String
) {
    GEODESIC_HOLO(
        index = 1,
        shortLabel = "1 · Geodésica",
        title = "Esfera geodésica 3D holográfica",
        description = "Icosfera wireframe com profundidade Z, nós brilhantes e núcleo volumétrico."
    ),
    LIQUID_PLASMA(
        index = 2,
        shortLabel = "2 · Plasma",
        title = "Esfera líquida de plasma 3D",
        description = "Superfície orgânica ondulante com brilho Fresnel e fluxo luminoso contínuo."
    ),
    JARVIS_PARTICLES(
        index = 3,
        shortLabel = "3 · Partículas",
        title = "Globo de partículas e anéis 3D",
        description = "Nuvem esférica Fibonacci 3D com 3 anéis orbitais giroscópicos estilo JARVIS."
    ),
    CRYSTAL_POLYHEDRON(
        index = 4,
        shortLabel = "4 · Cristal",
        title = "Poliedro cristalino 3D facetado",
        description = "Icosaedro geométrico facetado com iluminação 3D direcional e arestas nítidas."
    );

    companion object {
        val DEFAULT: GlobalformStyle = GEODESIC_HOLO

        fun fromNameOrDefault(raw: String?): GlobalformStyle {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformStyle =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

/**
 * Axis 2 (1..3): 3D rendering backend & caching strategy for Globalform.
 */
enum class GlobalformRenderEngine(
    val index: Int,
    val shortLabel: String,
    val title: String,
    val description: String
) {
    GPU_GLSL_FALLBACK(
        index = 1,
        shortLabel = "1 · GLSL + Cache",
        title = "OpenGL ES + GLSL com fallback 3D em cache",
        description = "Shaders GLSL reais na GPU com fallback instantâneo para malha 3D em cache."
    ),
    CACHED_3D_MESH(
        index = 2,
        shortLabel = "2 · Cache 3D",
        title = "Malha 3D pré-calculada em cache",
        description = "Topologia 3D pré-calculada em memória (zero alocação, máxima compatibilidade)."
    ),
    GPU_GLSL_ADAPTIVE(
        index = 3,
        shortLabel = "3 · GLSL Auto",
        title = "GLSL na GPU com ajuste automático",
        description = "Shaders GLSL monitorando tempo de quadro para ajustar densidade automaticamente."
    );

    companion object {
        val DEFAULT: GlobalformRenderEngine = GPU_GLSL_FALLBACK

        fun fromNameOrDefault(raw: String?): GlobalformRenderEngine {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformRenderEngine =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

/**
 * Axis 3 (1..3): How the 3D Spectral Globe deforms and moves with real/emulated audio.
 */
enum class GlobalformReactivity(
    val index: Int,
    val shortLabel: String,
    val title: String,
    val description: String
) {
    HARMONIC_CADENCE(
        index = 1,
        shortLabel = "1 · Harmônica",
        title = "Deformação harmônica 3D por frequência",
        description = "Harmônicos esféricos 3D modulados pelas bandas de áudio e cadência da fala."
    ),
    RADIAL_SPIKES(
        index = 2,
        shortLabel = "2 · Picos",
        title = "Picos radiais intensos por volume",
        description = "Extrusão radial pronunciada dos vértices e partículas nos picos sonoros."
    ),
    DYNAMIC_WAVES(
        index = 3,
        shortLabel = "3 · Ondas 3D",
        title = "Rotação dinâmica com ondas suaves",
        description = "Rotação giroscópica fluida com frentes de onda suaves percorrendo a esfera."
    );

    companion object {
        val DEFAULT: GlobalformReactivity = HARMONIC_CADENCE

        fun fromNameOrDefault(raw: String?): GlobalformReactivity {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformReactivity =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

data class GlobalformPreset(
    val label: String,
    val config: GlobalformConfig
)

/**
 * Full 3-axis configuration for the 3D Globalform Spectral Globe (4 × 3 × 3 = 36 combinations).
 */
data class GlobalformConfig(
    val style: GlobalformStyle = GlobalformStyle.DEFAULT,
    val engine: GlobalformRenderEngine = GlobalformRenderEngine.DEFAULT,
    val reactivity: GlobalformReactivity = GlobalformReactivity.DEFAULT
) {
    val code: String get() = "${style.index}, ${engine.index}, ${reactivity.index}"
    val compactCode: String get() = "${style.index}·${engine.index}·${reactivity.index}"

    companion object {
        val DEFAULT = GlobalformConfig()

        fun fromIndices(styleIndex: Int, engineIndex: Int, reactivityIndex: Int): GlobalformConfig =
            GlobalformConfig(
                style = GlobalformStyle.fromIndex(styleIndex),
                engine = GlobalformRenderEngine.fromIndex(engineIndex),
                reactivity = GlobalformReactivity.fromIndex(reactivityIndex)
            )

        val QUICK_PRESETS: List<GlobalformPreset> = listOf(
            GlobalformPreset("1·1·1 Geodésico", fromIndices(1, 1, 1)),
            GlobalformPreset("2·1·1 Plasma", fromIndices(2, 1, 1)),
            GlobalformPreset("3·1·1 JARVIS", fromIndices(3, 1, 1)),
            GlobalformPreset("4·1·2 Cristal", fromIndices(4, 1, 2)),
            GlobalformPreset("3·2·3 Leve Cache", fromIndices(3, 2, 3)),
            GlobalformPreset("1·3·2 Auto GPU", fromIndices(1, 3, 2))
        )
    }
}

/**
 * Articulatory viseme classes driving Globalform mouth geometry.
 */
enum class SpeechViseme(val badge: String) {
    SILENCE("—"),
    AA("A"),
    EE("E"),
    II("I"),
    OH("O"),
    OO("U"),
    MBP("M·B·P"),
    FV("F·V"),
    LTS("S·T·L")
}

/**
 * Normalized parametric mouth pose for smooth spring interpolation in Globalform mode.
 */
data class VisemePose(
    val jawOpen: Float,
    val mouthWidth: Float,
    val lipRound: Float,
    val teethHint: Float,
    val tongueHint: Float,
    val energyWeight: Float
)

enum class VisualizerEmotionCue(val label: String) {
    NEUTRAL("Neutro"),
    CURIOUS("Curioso"),
    ENTHUSIASTIC("Animado"),
    FOCUSED("Ouvindo")
}

/**
 * Real-time audio & speech telemetry pushed by NativeSpeechController (TTS + STT)
 * and consumed by ConsoleScreen, GeminiLiveVoicePanel, and JarvisFloatingHudService.
 */
data class SpeechVisualizerTelemetry(
    val isActive: Boolean = false,
    val source: AudioVisualizerSource = AudioVisualizerSource.NONE,
    val energy: Float = 0f,
    val currentViseme: SpeechViseme = SpeechViseme.SILENCE,
    val currentWord: String = "",
    val emotionCue: VisualizerEmotionCue = VisualizerEmotionCue.NEUTRAL,
    val waveformSamples: List<Float> = List(NativeSpeechController.WAVEFORM_BAR_COUNT) { 0.08f }
)

/**
 * Lightweight, deterministic PT-BR / EN grapheme-to-phoneme-to-viseme engine.
 * Converts spoken words from Android TTS onRangeStart (or live STT partial transcripts)
 * into articulatory viseme sequences and expressive emotion cues.
 */
object PhonemeVisemeEngine {

    /**
     * Strict activation rule: audio visualizer is ONLY active when microphone capture
     * or spoken audio output (TTS response, read-aloud, Gemini Live) is running.
     * Text-only or image-only interactions always return false.
     */
    fun isVisualizerAllowed(
        isListening: Boolean,
        isTtsSpeaking: Boolean,
        isLiveAudioActive: Boolean
    ): Boolean = isListening || isTtsSpeaking || isLiveAudioActive

    fun resolveActiveSource(
        isListening: Boolean,
        isTtsSpeaking: Boolean,
        isLiveAudioActive: Boolean
    ): AudioVisualizerSource = when {
        isLiveAudioActive -> AudioVisualizerSource.GEMINI_LIVE
        isTtsSpeaking -> AudioVisualizerSource.TTS_SPEECH
        isListening -> AudioVisualizerSource.MICROPHONE
        else -> AudioVisualizerSource.NONE
    }

    fun visemePose(viseme: SpeechViseme): VisemePose = when (viseme) {
        SpeechViseme.SILENCE -> VisemePose(
            jawOpen = 0.05f,
            mouthWidth = 0.52f,
            lipRound = 0.15f,
            teethHint = 0.0f,
            tongueHint = 0.0f,
            energyWeight = 0.10f
        )
        SpeechViseme.AA -> VisemePose(
            jawOpen = 0.94f,
            mouthWidth = 0.72f,
            lipRound = 0.28f,
            teethHint = 0.35f,
            tongueHint = 0.48f,
            energyWeight = 0.95f
        )
        SpeechViseme.EE -> VisemePose(
            jawOpen = 0.56f,
            mouthWidth = 0.92f,
            lipRound = 0.10f,
            teethHint = 0.72f,
            tongueHint = 0.25f,
            energyWeight = 0.78f
        )
        SpeechViseme.II -> VisemePose(
            jawOpen = 0.34f,
            mouthWidth = 0.96f,
            lipRound = 0.05f,
            teethHint = 0.85f,
            tongueHint = 0.15f,
            energyWeight = 0.68f
        )
        SpeechViseme.OH -> VisemePose(
            jawOpen = 0.74f,
            mouthWidth = 0.46f,
            lipRound = 0.84f,
            teethHint = 0.18f,
            tongueHint = 0.22f,
            energyWeight = 0.86f
        )
        SpeechViseme.OO -> VisemePose(
            jawOpen = 0.44f,
            mouthWidth = 0.32f,
            lipRound = 0.96f,
            teethHint = 0.06f,
            tongueHint = 0.12f,
            energyWeight = 0.72f
        )
        SpeechViseme.MBP -> VisemePose(
            jawOpen = 0.04f,
            mouthWidth = 0.60f,
            lipRound = 0.22f,
            teethHint = 0.0f,
            tongueHint = 0.0f,
            energyWeight = 0.32f
        )
        SpeechViseme.FV -> VisemePose(
            jawOpen = 0.22f,
            mouthWidth = 0.68f,
            lipRound = 0.14f,
            teethHint = 0.90f,
            tongueHint = 0.05f,
            energyWeight = 0.52f
        )
        SpeechViseme.LTS -> VisemePose(
            jawOpen = 0.30f,
            mouthWidth = 0.74f,
            lipRound = 0.12f,
            teethHint = 0.62f,
            tongueHint = 0.78f,
            energyWeight = 0.58f
        )
    }

    /**
     * Converts a spoken word into an ordered sequence of distinct visemes for smooth lip-sync.
     */
    fun wordToVisemeSequence(word: String): List<SpeechViseme> {
        val cleaned = word.trim().lowercase()
        if (cleaned.isEmpty()) return listOf(SpeechViseme.SILENCE)

        val result = ArrayList<SpeechViseme>(cleaned.length)
        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            val next = cleaned.getOrNull(i + 1)

            // Handle common PT-BR / EN digraphs first
            val digraphViseme: SpeechViseme? = when {
                (ch == 'c' && next == 'h') || (ch == 's' && next == 'h') -> SpeechViseme.OO
                (ch == 'n' && next == 'h') || (ch == 'l' && next == 'h') || (ch == 't' && next == 'h') -> SpeechViseme.LTS
                ch == 'q' && next == 'u' -> SpeechViseme.OO
                ch == 'p' && next == 'h' -> SpeechViseme.FV
                else -> null
            }

            val mapped = if (digraphViseme != null) {
                i += 2
                digraphViseme
            } else {
                i += 1
                when (ch) {
                    'a', 'á', 'à', 'â', 'ã', 'ä' -> SpeechViseme.AA
                    'e', 'é', 'ê', 'è', 'ë' -> SpeechViseme.EE
                    'i', 'í', 'î', 'ì', 'ï', 'y' -> SpeechViseme.II
                    'o', 'ó', 'ô', 'õ', 'ò', 'ö' -> SpeechViseme.OH
                    'u', 'ú', 'û', 'ù', 'ü', 'w' -> SpeechViseme.OO
                    'm', 'b', 'p' -> SpeechViseme.MBP
                    'f', 'v' -> SpeechViseme.FV
                    'l', 't', 'd', 's', 'z', 'c', 'ç', 'n', 'r', 'j', 'g', 'k', 'x' -> SpeechViseme.LTS
                    else -> null
                }
            }

            if (mapped != null && result.lastOrNull() != mapped) {
                result.add(mapped)
            }
        }
        return if (result.isEmpty()) listOf(SpeechViseme.SILENCE) else result.take(6)
    }

    fun primaryVisemeForWord(word: String): SpeechViseme {
        val seq = wordToVisemeSequence(word)
        // Prefer the strongest vowel viseme in the word if present, else first consonant viseme
        return seq.firstOrNull {
            it == SpeechViseme.AA || it == SpeechViseme.OH || it == SpeechViseme.EE ||
                it == SpeechViseme.OO || it == SpeechViseme.II
        } ?: seq.firstOrNull() ?: SpeechViseme.SILENCE
    }

    fun inferEmotionCue(
        text: String,
        source: AudioVisualizerSource
    ): VisualizerEmotionCue {
        if (source == AudioVisualizerSource.MICROPHONE) return VisualizerEmotionCue.FOCUSED
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return VisualizerEmotionCue.NEUTRAL
        val lower = trimmed.lowercase()
        return when {
            trimmed.contains("?") ||
                lower.startsWith("como ") ||
                lower.startsWith("qual ") ||
                lower.startsWith("onde ") ||
                lower.startsWith("você ") -> VisualizerEmotionCue.CURIOUS

            trimmed.contains("!") ||
                lower.contains("pronto") ||
                lower.contains("sucesso") ||
                lower.contains("excelente") ||
                lower.contains("ótima") ||
                lower.contains("perfeito") -> VisualizerEmotionCue.ENTHUSIASTIC

            else -> VisualizerEmotionCue.NEUTRAL
        }
    }

    /**
     * Generates a smooth, natural vocal envelope across N spectrum bars driven by the
     * active articulatory viseme and energy level (used during TTS & Gemini Live playback).
     */
    fun synthesizeSpeechWaveform(
        viseme: SpeechViseme,
        energy: Float,
        tickIndex: Int,
        barCount: Int = NativeSpeechController.WAVEFORM_BAR_COUNT
    ): List<Float> {
        val pose = visemePose(viseme)
        val clampedEnergy = (energy * 0.65f + pose.energyWeight * 0.35f).coerceIn(0.08f, 1f)
        val phase = tickIndex * 0.55f
        val safeBars = barCount.coerceIn(12, 40)
        return List(safeBars) { idx ->
            val ratio = idx.toFloat() / (safeBars - 1).coerceAtLeast(1)
            val bell = 0.35f + 0.65f * sin(ratio * PI).toFloat()
            val formantBias = when (viseme) {
                SpeechViseme.AA, SpeechViseme.OH -> 0.55f + 0.45f * abs(sin(phase + idx * 0.32f))
                SpeechViseme.EE, SpeechViseme.II -> 0.45f + 0.55f * abs(sin(phase * 1.3f + idx * 0.58f))
                SpeechViseme.MBP -> 0.18f + 0.20f * abs(sin(phase + idx * 0.25f))
                SpeechViseme.SILENCE -> 0.08f
                else -> 0.42f + 0.48f * abs(sin(phase * 1.15f + idx * 0.45f))
            }
            (clampedEnergy * bell * formantBias).coerceIn(0.06f, 1f)
        }
    }
}
