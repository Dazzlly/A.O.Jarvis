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
 * Axis 1 (1..5): 3D geometric aesthetic of the Globalform Spectral Globe.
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
    ),
    NEURAL_ATOM(
        index = 5,
        shortLabel = "5 · Neural ⚛",
        title = "Rede Neural & Átomo 3D em movimento",
        description = "Sinapses cerebrais com impulsos elétricos, pontos saltando como linhas nos picos e órbitas atômicas com elétrons."
    );

    companion object {
        val DEFAULT: GlobalformStyle = NEURAL_ATOM

        fun fromNameOrDefault(raw: String?): GlobalformStyle {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformStyle =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

/**
 * Axis 2 (1..5): 3D rendering backend & caching strategy for Globalform.
 */
enum class GlobalformRenderEngine(
    val index: Int,
    val shortLabel: String,
    val title: String,
    val description: String
) {
    GPU_GLSL_FALLBACK(
        index = 1,
        shortLabel = "1 · GLSL Shader",
        title = "OpenGL ES Shader volumétrico + fallback 3D",
        description = "Raymarching GLSL suave na GPU (ótimo para Plasma/Cristal) com fallback automático para Cache 3D."
    ),
    CACHED_3D_MESH(
        index = 2,
        shortLabel = "2 · Cache 3D",
        title = "Cache 3D Vetorial (Canvas HD)",
        description = "Malha, sinapses e partículas pré-calculadas em RAM com altíssima nitidez visual e 100% de compatibilidade."
    ),
    GPU_GLSL_ADAPTIVE(
        index = 3,
        shortLabel = "3 · GLSL Auto",
        title = "GLSL Shader na GPU com ajuste de FPS",
        description = "Shader volumétrico monitorando o tempo de quadro para ajustar densidade automaticamente."
    ),
    GPU_OPENGL_VECTOR(
        index = 4,
        shortLabel = "4 · GPU Vetor",
        title = "GPU OpenGL ES Vetorial (Linhas & Pontos 3D)",
        description = "Renderiza sinapses, raios saltando, órbitas e partículas direto na GPU (GL_LINES + GL_POINTS) com nitidez cristalina e fallback 3D."
    ),
    PRE_BAKED_MOTION_CACHE(
        index = 5,
        shortLabel = "5 · Pré-Gravado",
        title = "Cache de Movimento Pré-Gravado (Keyframes 3D)",
        description = "180 quadros-chave de rotação 3D, órbitas de elétrons e fases sinápticas pré-calculados para uso mínimo de CPU."
    );

    companion object {
        val DEFAULT: GlobalformRenderEngine = CACHED_3D_MESH

        fun fromNameOrDefault(raw: String?): GlobalformRenderEngine {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformRenderEngine =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

/**
 * Axis 3 (1..4): How the 3D Spectral Globe deforms and moves with real/emulated audio.
 * All modes obey the Silence Gate: zero spikes during silence, smooth continuous 3D rotation only.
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
        description = "No silêncio gira suave; na fala aplica harmônicos esféricos 3D por bandas de frequência."
    ),
    RADIAL_SPIKES(
        index = 2,
        shortLabel = "2 · Picos",
        title = "Picos radiais intensos por volume",
        description = "No silêncio circula calmo; na voz extruda vértices e linhas radiais acompanhando cada pico."
    ),
    DYNAMIC_WAVES(
        index = 3,
        shortLabel = "3 · Ondas 3D",
        title = "Rotação dinâmica com ondas suaves",
        description = "Rotação giroscópica fluida contínua com frentes de onda suaves percorrendo a esfera ao falar."
    ),
    NEURAL_SPIKE_RAYS(
        index = 4,
        shortLabel = "4 · Impulsos+Raios",
        title = "Impulsos neurais e pontos saltando como linhas",
        description = "No silêncio gira como átomo calmo; na fala dispara raios-linha dos nós ativos e acelera impulsos pelas sinapses."
    );

    companion object {
        val DEFAULT: GlobalformReactivity = NEURAL_SPIKE_RAYS

        fun fromNameOrDefault(raw: String?): GlobalformReactivity {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }

        fun fromIndex(index: Int): GlobalformReactivity =
            entries.firstOrNull { it.index == index } ?: DEFAULT
    }
}

/**
 * Composable layer mixer allowing the user to blend Neural Synapses, Jumping Spike-Lines,
 * Atomic Orbits + Electrons, Geodesic Wireframe, Fibonacci Particles, and Core Glow freely
 * on top of any base 3D style.
 */
data class GlobalformMixLayers(
    val showNeuralSynapses: Boolean = true,
    val showSpikeLines: Boolean = true,
    val showAtomicOrbits: Boolean = true,
    val showGeodesicMesh: Boolean = false,
    val showFibonacciParticles: Boolean = true,
    val showCoreGlow: Boolean = true,
    val rayIntensity: Float = 1.0f,
    val orbitSpeed: Float = 1.0f,
    val synapseDensity: Float = 0.72f
) {
    fun clamped(): GlobalformMixLayers = copy(
        rayIntensity = rayIntensity.coerceIn(0.3f, 1.8f),
        orbitSpeed = orbitSpeed.coerceIn(0.3f, 2.0f),
        synapseDensity = synapseDensity.coerceIn(0.2f, 1.0f)
    )

    fun serialize(): String {
        val c = clamped()
        val flags = listOf(
            if (c.showNeuralSynapses) "1" else "0",
            if (c.showSpikeLines) "1" else "0",
            if (c.showAtomicOrbits) "1" else "0",
            if (c.showGeodesicMesh) "1" else "0",
            if (c.showFibonacciParticles) "1" else "0",
            if (c.showCoreGlow) "1" else "0"
        ).joinToString(",")
        return "$flags|${"%.2f".format(java.util.Locale.US, c.rayIntensity)}|${"%.2f".format(java.util.Locale.US, c.orbitSpeed)}|${"%.2f".format(java.util.Locale.US, c.synapseDensity)}"
    }

    companion object {
        fun defaultFor(
            style: GlobalformStyle,
            reactivity: GlobalformReactivity = GlobalformReactivity.NEURAL_SPIKE_RAYS
        ): GlobalformMixLayers {
            val spikeDefault = reactivity == GlobalformReactivity.RADIAL_SPIKES ||
                reactivity == GlobalformReactivity.NEURAL_SPIKE_RAYS
            return when (style) {
                GlobalformStyle.GEODESIC_HOLO -> GlobalformMixLayers(
                    showNeuralSynapses = false,
                    showSpikeLines = spikeDefault,
                    showAtomicOrbits = false,
                    showGeodesicMesh = true,
                    showFibonacciParticles = false,
                    showCoreGlow = true,
                    rayIntensity = 0.95f,
                    orbitSpeed = 1.0f,
                    synapseDensity = 0.55f
                )
                GlobalformStyle.LIQUID_PLASMA -> GlobalformMixLayers(
                    showNeuralSynapses = false,
                    showSpikeLines = false,
                    showAtomicOrbits = false,
                    showGeodesicMesh = false,
                    showFibonacciParticles = false,
                    showCoreGlow = true,
                    rayIntensity = 0.85f,
                    orbitSpeed = 0.95f,
                    synapseDensity = 0.50f
                )
                GlobalformStyle.JARVIS_PARTICLES -> GlobalformMixLayers(
                    showNeuralSynapses = false,
                    showSpikeLines = spikeDefault,
                    showAtomicOrbits = true,
                    showGeodesicMesh = false,
                    showFibonacciParticles = true,
                    showCoreGlow = true,
                    rayIntensity = 1.10f,
                    orbitSpeed = 1.05f,
                    synapseDensity = 0.65f
                )
                GlobalformStyle.CRYSTAL_POLYHEDRON -> GlobalformMixLayers(
                    showNeuralSynapses = false,
                    showSpikeLines = false,
                    showAtomicOrbits = false,
                    showGeodesicMesh = true,
                    showFibonacciParticles = false,
                    showCoreGlow = true,
                    rayIntensity = 0.90f,
                    orbitSpeed = 0.95f,
                    synapseDensity = 0.50f
                )
                GlobalformStyle.NEURAL_ATOM -> GlobalformMixLayers(
                    showNeuralSynapses = true,
                    showSpikeLines = true,
                    showAtomicOrbits = true,
                    showGeodesicMesh = false,
                    showFibonacciParticles = true,
                    showCoreGlow = true,
                    rayIntensity = 1.15f,
                    orbitSpeed = 1.0f,
                    synapseDensity = 0.78f
                )
            }
        }

        fun deserialize(raw: String?, fallback: GlobalformMixLayers): GlobalformMixLayers {
            if (raw.isNullOrBlank()) return fallback
            return runCatching {
                val parts = raw.split("|")
                val flags = parts.getOrNull(0)?.split(",") ?: return fallback
                if (flags.size < 6) return fallback
                GlobalformMixLayers(
                    showNeuralSynapses = flags[0] == "1",
                    showSpikeLines = flags[1] == "1",
                    showAtomicOrbits = flags[2] == "1",
                    showGeodesicMesh = flags[3] == "1",
                    showFibonacciParticles = flags[4] == "1",
                    showCoreGlow = flags[5] == "1",
                    rayIntensity = parts.getOrNull(1)?.toFloatOrNull() ?: fallback.rayIntensity,
                    orbitSpeed = parts.getOrNull(2)?.toFloatOrNull() ?: fallback.orbitSpeed,
                    synapseDensity = parts.getOrNull(3)?.toFloatOrNull() ?: fallback.synapseDensity
                ).clamped()
            }.getOrDefault(fallback)
        }
    }
}

data class GlobalformPreset(
    val label: String,
    val config: GlobalformConfig
)

/**
 * Full 3-axis + Layer Mixer configuration for the 3D Globalform Spectral Globe
 * (5 Styles × 5 Render Engines × 4 Reactivity modes = 100 base combinations + custom layer mixing).
 */
data class GlobalformConfig(
    val style: GlobalformStyle = GlobalformStyle.DEFAULT,
    val engine: GlobalformRenderEngine = GlobalformRenderEngine.DEFAULT,
    val reactivity: GlobalformReactivity = GlobalformReactivity.DEFAULT,
    val layers: GlobalformMixLayers = GlobalformMixLayers.defaultFor(style, reactivity)
) {
    val isCustomMix: Boolean
        get() = layers != GlobalformMixLayers.defaultFor(style, reactivity)

    val code: String
        get() = if (isCustomMix) "${style.index}, ${engine.index}, ${reactivity.index} + Mix"
        else "${style.index}, ${engine.index}, ${reactivity.index}"

    val compactCode: String
        get() = if (isCustomMix) "${style.index}·${engine.index}·${reactivity.index}+M"
        else "${style.index}·${engine.index}·${reactivity.index}"

    fun withStyleResetLayers(newStyle: GlobalformStyle): GlobalformConfig = copy(
        style = newStyle,
        layers = GlobalformMixLayers.defaultFor(newStyle, reactivity)
    )

    companion object {
        val DEFAULT = GlobalformConfig()

        fun fromIndices(
            styleIndex: Int,
            engineIndex: Int,
            reactivityIndex: Int,
            layersOverride: GlobalformMixLayers? = null
        ): GlobalformConfig {
            val s = GlobalformStyle.fromIndex(styleIndex)
            val e = GlobalformRenderEngine.fromIndex(engineIndex)
            val r = GlobalformReactivity.fromIndex(reactivityIndex)
            return GlobalformConfig(
                style = s,
                engine = e,
                reactivity = r,
                layers = layersOverride ?: GlobalformMixLayers.defaultFor(s, r)
            )
        }

        val QUICK_PRESETS: List<GlobalformPreset> = listOf(
            GlobalformPreset("5·4·4 Neural Átomo (GPU Vetor)", fromIndices(5, 4, 4)),
            GlobalformPreset("5·2·4 Neural Átomo (Cache HD)", fromIndices(5, 2, 4)),
            GlobalformPreset("5·5·4 Neural Pré-Gravado", fromIndices(5, 5, 4)),
            GlobalformPreset("3·2·2 JARVIS Picos", fromIndices(3, 2, 2)),
            GlobalformPreset(
                "Híbrido 3+1+5 (Rede+Geo+Raios)",
                fromIndices(
                    5, 2, 4,
                    layersOverride = GlobalformMixLayers(
                        showNeuralSynapses = true,
                        showSpikeLines = true,
                        showAtomicOrbits = true,
                        showGeodesicMesh = true,
                        showFibonacciParticles = true,
                        showCoreGlow = true,
                        rayIntensity = 1.25f,
                        orbitSpeed = 1.05f,
                        synapseDensity = 0.80f
                    )
                )
            ),
            GlobalformPreset("1·2·2 Geodésico Picos", fromIndices(1, 2, 2))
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
