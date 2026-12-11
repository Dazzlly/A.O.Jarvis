package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voice.AudioVisualizerMode
import com.example.voice.AudioVisualizerSource
import com.example.voice.GlobalformConfig
import com.example.voice.GlobalformRenderEngine
import com.example.voice.NativeSpeechController
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import com.example.voice.VisualizerEmotionCue
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified 4-mode real-time audio visualizer strictly synced to the active app theme.
 *
 * Activation invariant: renders ONLY when telemetry.isActive && telemetry.source != NONE
 * (microphone capture, TTS response / read-aloud, or Gemini Live audio).
 * Never animates during text-only or image-only interactions.
 */
@Composable
fun JarvisAudioVisualizer(
    mode: AudioVisualizerMode,
    telemetry: SpeechVisualizerTelemetry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    stageSize: Dp = 186.dp,
    compactHeight: Dp = 44.dp,
    isTranslationMode: Boolean = false,
    showVisemeBadge: Boolean = !compact,
    globalformConfig: GlobalformConfig = GlobalformConfig.DEFAULT,
    onGlobalformStats: ((GlobalformRuntimeStats) -> Unit)? = null,
    centerOverlay: (@Composable () -> Unit)? = null
) {
    if (!telemetry.isActive || telemetry.source == AudioVisualizerSource.NONE) return

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    when (mode) {
        AudioVisualizerMode.OFF_COMPATIBLE -> CompatibleStaticAudioIndicator(
            telemetry = telemetry,
            compact = compact,
            stageSize = stageSize,
            isTranslationMode = isTranslationMode,
            centerOverlay = centerOverlay,
            modifier = modifier
        )

        AudioVisualizerMode.WAVEFORM -> WaveformLineAudioVisualizer(
            telemetry = telemetry,
            compact = compact,
            height = if (compact) compactHeight else (stageSize * 0.62f).coerceAtLeast(108.dp),
            primaryColor = primary,
            secondaryColor = secondary,
            tertiaryColor = tertiary,
            modifier = modifier
        )

        AudioVisualizerMode.CIRCLE -> CircularRadialAudioVisualizer(
            telemetry = telemetry,
            size = if (compact) compactHeight.coerceAtLeast(48.dp) else stageSize,
            compact = compact,
            primaryColor = primary,
            secondaryColor = secondary,
            tertiaryColor = tertiary,
            centerOverlay = centerOverlay,
            modifier = modifier
        )

        AudioVisualizerMode.GLOBALFORM -> Globalform3DSpectralGlobeVisualizer(
            config = globalformConfig,
            telemetry = telemetry,
            size = if (compact) compactHeight.coerceAtLeast(52.dp) else stageSize,
            compact = compact,
            showBadge = showVisemeBadge,
            primaryColor = primary,
            secondaryColor = secondary,
            tertiaryColor = tertiary,
            onStatsUpdated = onGlobalformStats,
            modifier = modifier
        )
    }
}

/**
 * Produces non-intrusive live telemetry during Gemini Live / Live Translator audio sessions
 * without opening a competing AudioRecord (preserving exclusive mic access for LiveSession).
 * Runs zero coroutines when inactive or when mode is OFF_COMPATIBLE.
 */
@Composable
fun rememberGeminiLiveTelemetry(
    isActive: Boolean,
    isConnecting: Boolean,
    mode: AudioVisualizerMode,
    isTranslationMode: Boolean = false
): SpeechVisualizerTelemetry {
    if (!isActive && !isConnecting) {
        return SpeechVisualizerTelemetry()
    }
    if (mode == AudioVisualizerMode.OFF_COMPATIBLE) {
        return SpeechVisualizerTelemetry(
            isActive = true,
            source = AudioVisualizerSource.GEMINI_LIVE,
            energy = if (isActive) 0.5f else 0.2f,
            currentViseme = SpeechViseme.SILENCE,
            emotionCue = if (isTranslationMode) VisualizerEmotionCue.CURIOUS else VisualizerEmotionCue.NEUTRAL
        )
    }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isActive, isConnecting) {
        while (isActive || isConnecting) {
            delay(if (isActive) 115L else 220L)
            tick += 1
        }
    }

    val liveVisemePattern = remember {
        listOf(
            SpeechViseme.OH,
            SpeechViseme.AA,
            SpeechViseme.LTS,
            SpeechViseme.EE,
            SpeechViseme.MBP,
            SpeechViseme.II,
            SpeechViseme.FV,
            SpeechViseme.AA,
            SpeechViseme.OO,
            SpeechViseme.SILENCE
        )
    }

    val viseme = if (isActive) {
        liveVisemePattern[tick % liveVisemePattern.size]
    } else {
        SpeechViseme.SILENCE
    }
    val energy = if (isActive) {
        (0.36f + 0.54f * abs(sin(tick * 0.48)) + 0.10f * abs(cos(tick * 0.91))).toFloat().coerceIn(0.22f, 0.96f)
    } else {
        (0.18f + 0.14f * abs(sin(tick * 0.55))).toFloat()
    }
    val samples = PhonemeVisemeEngine.synthesizeSpeechWaveform(
        viseme = viseme,
        energy = energy,
        tickIndex = tick,
        barCount = NativeSpeechController.WAVEFORM_BAR_COUNT
    )

    return SpeechVisualizerTelemetry(
        isActive = true,
        source = AudioVisualizerSource.GEMINI_LIVE,
        energy = energy,
        currentViseme = viseme,
        currentWord = if (isTranslationMode) "Tradução ao vivo" else "Gemini Live",
        emotionCue = when {
            isConnecting -> VisualizerEmotionCue.FOCUSED
            isTranslationMode -> VisualizerEmotionCue.CURIOUS
            else -> VisualizerEmotionCue.ENTHUSIASTIC
        },
        waveformSamples = samples
    )
}

/**
 * Mode 1 (DEFAULT): Animações desligadas (Modo Compatível/Leve).
 * Zero InfiniteTransition, zero Canvas redraw loops.
 */
@Composable
private fun CompatibleStaticAudioIndicator(
    telemetry: SpeechVisualizerTelemetry,
    compact: Boolean,
    stageSize: Dp,
    isTranslationMode: Boolean,
    centerOverlay: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val icon = when (telemetry.source) {
        AudioVisualizerSource.MICROPHONE -> Icons.Rounded.Mic
        AudioVisualizerSource.TTS_SPEECH -> Icons.Rounded.RecordVoiceOver
        AudioVisualizerSource.GEMINI_LIVE -> if (isTranslationMode) Icons.Rounded.Translate else Icons.Rounded.GraphicEq
        AudioVisualizerSource.NONE -> Icons.Rounded.GraphicEq
    }
    val label = when (telemetry.source) {
        AudioVisualizerSource.MICROPHONE -> "Microfone ativo (Modo Compatível)"
        AudioVisualizerSource.TTS_SPEECH -> "Falando resposta (Modo Compatível)"
        AudioVisualizerSource.GEMINI_LIVE -> if (isTranslationMode) "Tradutor Live ativo" else "Gemini Live ativo"
        AudioVisualizerSource.NONE -> ""
    }

    if (compact) {
        Surface(
            modifier = modifier.testTag("audio_visualizer_compatible_compact"),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else {
        Surface(
            modifier = modifier
                .size(stageSize * 0.72f)
                .testTag("audio_visualizer_compatible_stage"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (centerOverlay != null) {
                    centerOverlay()
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }
    }
}

/**
 * Mode 2: Animação em Onda (Modo Intermediário).
 * Horizontal mirrored acoustic waveform + harmonic glowing carrier wave.
 */
@Composable
private fun WaveformLineAudioVisualizer(
    telemetry: SpeechVisualizerTelemetry,
    compact: Boolean,
    height: Dp,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_waveform_phase")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveform_phase"
    )
    val smoothEnergy by animateFloatAsState(
        targetValue = telemetry.energy.coerceIn(0.10f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "waveform_energy"
    )

    val desc = when (telemetry.source) {
        AudioVisualizerSource.MICROPHONE -> "Animação em onda reagindo ao microfone"
        AudioVisualizerSource.TTS_SPEECH -> "Animação em onda reagindo à fala do Jarvis"
        AudioVisualizerSource.GEMINI_LIVE -> "Animação em onda do Gemini Live"
        AudioVisualizerSource.NONE -> ""
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("audio_visualizer_waveform")
            .semantics { contentDescription = desc }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val centerY = h / 2f
        val samples = telemetry.waveformSamples
        val barCount = if (compact) samples.size.coerceIn(18, 28) else samples.size.coerceIn(24, 36)
        val slotWidth = w / barCount.toFloat()
        val barWidth = (slotWidth * 0.52f).coerceIn(2.dp.toPx(), 6.dp.toPx())
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val maxHalfHeight = (h * 0.44f).coerceAtLeast(4.dp.toPx())

        drawLine(
            brush = Brush.horizontalGradient(
                listOf(
                    Color.Transparent,
                    primaryColor.copy(alpha = 0.45f),
                    secondaryColor.copy(alpha = 0.45f),
                    Color.Transparent
                )
            ),
            start = Offset(0f, centerY),
            end = Offset(w, centerY),
            strokeWidth = 1.dp.toPx()
        )

        val barBrush = Brush.verticalGradient(
            colors = listOf(primaryColor, secondaryColor, primaryColor),
            startY = centerY - maxHalfHeight,
            endY = centerY + maxHalfHeight
        )

        for (i in 0 until barCount) {
            val sample = samples.getOrElse(i % samples.size.coerceAtLeast(1)) { smoothEnergy }.coerceIn(0.06f, 1f)
            val ratio = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = 0.40f + 0.60f * sin(ratio * PI).toFloat()
            val motion = (sample * 0.72f + smoothEnergy * 0.28f + 0.08f * abs(sin(wavePhase + i * 0.5f)))
                .coerceIn(0.08f, 1f)
            val halfH = (maxHalfHeight * motion * envelope).coerceAtLeast(2.dp.toPx())
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, centerY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = cornerRadius,
                alpha = (0.45f + 0.55f * motion).coerceIn(0.45f, 1f)
            )
        }

        val wavePath = Path()
        val steps = 48
        val amp = maxHalfHeight * (0.28f + smoothEnergy * 0.62f)
        for (step in 0..steps) {
            val t = step.toFloat() / steps.toFloat()
            val x = t * w
            val edgeFade = sin(t * PI).toFloat()
            val sampleIdx = (t * (samples.size - 1)).toInt().coerceIn(0, (samples.size - 1).coerceAtLeast(0))
            val local = samples.getOrElse(sampleIdx) { smoothEnergy }
            val y = centerY + sin(t * PI * 4.0 + wavePhase).toFloat() * amp * edgeFade * (0.55f + local * 0.60f)
            if (step == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }

        drawPath(
            path = wavePath,
            color = tertiaryColor.copy(alpha = 0.26f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = wavePath,
            brush = Brush.horizontalGradient(
                listOf(
                    primaryColor.copy(alpha = 0.25f),
                    tertiaryColor.copy(alpha = 0.95f),
                    primaryColor.copy(alpha = 0.95f),
                    secondaryColor.copy(alpha = 0.25f)
                )
            ),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Mode 3: Animação em Círculo (Modo Intermediário — distinto da linha em onda).
 * 360° polar frequency spokes, dual counter-rotating harmonic rings, and reactive core.
 */
@Composable
private fun CircularRadialAudioVisualizer(
    telemetry: SpeechVisualizerTelemetry,
    size: Dp,
    compact: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    centerOverlay: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_circle_phase")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "circle_rotation"
    )
    val smoothEnergy by animateFloatAsState(
        targetValue = telemetry.energy.coerceIn(0.12f, 1f),
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 360f),
        label = "circle_energy"
    )

    val desc = when (telemetry.source) {
        AudioVisualizerSource.MICROPHONE -> "Animação em círculo reagindo ao microfone"
        AudioVisualizerSource.TTS_SPEECH -> "Animação em círculo reagindo à fala do Jarvis"
        AudioVisualizerSource.GEMINI_LIVE -> "Animação em círculo do Gemini Live"
        AudioVisualizerSource.NONE -> ""
    }

    Box(
        modifier = modifier
            .size(size)
            .testTag("audio_visualizer_circle")
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val maxR = this.size.minDimension / 2f
            if (maxR <= 2f) return@Canvas
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f + smoothEnergy * 0.16f),
                        secondaryColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // 360° Polar acoustic frequency spokes (distinct from horizontal line wave)
            val spokeCount = if (compact) 24 else 36
            val baseR = maxR * 0.50f
            val maxSpokeLen = maxR * 0.36f
            val samples = telemetry.waveformSamples
            val strokeW = if (compact) 2.dp.toPx() else 2.6.dp.toPx()

            for (i in 0 until spokeCount) {
                val angle = rotation * 0.55f + (i.toFloat() / spokeCount) * (PI * 2.0).toFloat()
                val sample = samples.getOrElse(i % samples.size.coerceAtLeast(1)) { smoothEnergy }
                val waveMod = 0.55f + 0.45f * abs(sin(rotation * 2f + i * 0.52f))
                val spokeLen = (maxSpokeLen * (0.22f + (sample * 0.58f + smoothEnergy * 0.28f) * waveMod))
                    .coerceIn(3.dp.toPx(), maxSpokeLen)

                val start = Offset(
                    x = center.x + cos(angle) * baseR,
                    y = center.y + sin(angle) * baseR
                )
                val end = Offset(
                    x = center.x + cos(angle) * (baseR + spokeLen),
                    y = center.y + sin(angle) * (baseR + spokeLen)
                )
                val color = when {
                    i % 3 == 0 -> primaryColor
                    i % 3 == 1 -> secondaryColor
                    else -> tertiaryColor
                }
                drawLine(
                    color = color.copy(alpha = (0.45f + sample * 0.55f).coerceIn(0.45f, 1f)),
                    start = start,
                    end = end,
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }

            // Inner pulsing ring + outer counter-rotating ring
            val innerRingR = (baseR * (0.94f + smoothEnergy * 0.08f)).coerceAtLeast(2f)
            drawCircle(
                color = primaryColor.copy(alpha = 0.78f),
                radius = innerRingR,
                center = center,
                style = Stroke(width = if (compact) 1.6.dp.toPx() else 2.2.dp.toPx())
            )
            drawCircle(
                color = secondaryColor.copy(alpha = 0.38f),
                radius = (maxR * (0.86f + smoothEnergy * 0.08f)).coerceAtMost(maxR - 1.dp.toPx()),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Glowing inner acoustic core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.35f + smoothEnergy * 0.25f),
                        primaryColor.copy(alpha = 0.06f)
                    ),
                    center = center,
                    radius = innerRingR * 0.85f
                ),
                radius = innerRingR * 0.85f,
                center = center
            )
        }

        if (centerOverlay != null) {
            centerOverlay()
        }
    }
}

/**
 * Mode 4: Animação modo Global (Globalform 3D — Globo Espectral Neural-Atômico em Tempo Real).
 *
 * Supports all 5 render engines:
 * - Engine 1 & 3: GPU OpenGL ES 2.0 Raymarching GLSL Shader + fallback
 * - Engine 2: Cache 3D Vetorial (Canvas HD)
 * - Engine 4: GPU OpenGL ES 2.0 Vetorial (GL_LINES + GL_POINTS) + fallback
 * - Engine 5: Cache de Movimento Pré-Gravado (180 keyframes em RAM)
 */
@Composable
private fun Globalform3DSpectralGlobeVisualizer(
    config: GlobalformConfig,
    telemetry: SpeechVisualizerTelemetry,
    size: Dp,
    compact: Boolean,
    showBadge: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    onStatsUpdated: ((GlobalformRuntimeStats) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var gpuFallbackTriggered by remember(config.engine) { mutableStateOf(false) }
    val useGpuVector = !compact &&
        !gpuFallbackTriggered &&
        config.engine == GlobalformRenderEngine.GPU_OPENGL_VECTOR
    val useGpuGlsl = !compact &&
        !gpuFallbackTriggered &&
        (config.engine == GlobalformRenderEngine.GPU_GLSL_FALLBACK ||
            config.engine == GlobalformRenderEngine.GPU_GLSL_ADAPTIVE)
    val usePreBakedCache = config.engine == GlobalformRenderEngine.PRE_BAKED_MOTION_CACHE

    val desc = "Globo Espectral 3D Globalform (${config.code}) — ${config.style.title}"

    Column(
        modifier = modifier
            .testTag("audio_visualizer_globalform")
            .semantics { contentDescription = desc },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                useGpuVector -> {
                    GlobalformVectorGlTextureView(
                        config = config,
                        telemetry = telemetry,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        tertiaryColor = tertiaryColor,
                        onStatsUpdated = onStatsUpdated,
                        onFallbackToCache = {
                            gpuFallbackTriggered = true
                            onStatsUpdated?.invoke(
                                GlobalformRuntimeStats(
                                    activeBackendLabel = "Cache 3D (Fallback)",
                                    isGpuGlslActive = false,
                                    fps = 60,
                                    qualityTier = "Compatível"
                                )
                            )
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }

                useGpuGlsl -> {
                    GlobalformGlslTextureView(
                        config = config,
                        telemetry = telemetry,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        tertiaryColor = tertiaryColor,
                        onStatsUpdated = onStatsUpdated,
                        onFallbackToCache = {
                            gpuFallbackTriggered = true
                            onStatsUpdated?.invoke(
                                GlobalformRuntimeStats(
                                    activeBackendLabel = "Cache 3D (Fallback)",
                                    isGpuGlslActive = false,
                                    fps = 60,
                                    qualityTier = "Compatível"
                                )
                            )
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }

                else -> {
                    GlobalformCached3DCanvas(
                        config = config,
                        telemetry = telemetry,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        tertiaryColor = tertiaryColor,
                        compact = compact,
                        usePreBakedMotionCache = usePreBakedCache,
                        onFpsUpdated = { fps ->
                            val backendLabel = when {
                                gpuFallbackTriggered -> "Cache 3D (Fallback)"
                                usePreBakedCache -> "Pré-Gravado 3D"
                                else -> "Cache 3D HD"
                            }
                            val tierLabel = when {
                                compact -> "Compacto"
                                usePreBakedCache -> "180 Keyframes"
                                else -> "Vetorial HD"
                            }
                            onStatsUpdated?.invoke(
                                GlobalformRuntimeStats(
                                    activeBackendLabel = backendLabel,
                                    isGpuGlslActive = false,
                                    fps = fps,
                                    qualityTier = tierLabel
                                )
                            )
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        }

        if (showBadge) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            ) {
                val wordSuffix = telemetry.currentWord.take(18).takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                Text(
                    text = "Globalform 3D (${config.compactCode}) · ${config.style.shortLabel.substringAfter("· ")}$wordSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

