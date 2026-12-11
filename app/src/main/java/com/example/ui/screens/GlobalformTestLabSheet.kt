package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlobalformRuntimeStats
import com.example.ui.components.JarvisAudioVisualizer
import com.example.voice.AudioVisualizerMode
import com.example.voice.AudioVisualizerSource
import com.example.voice.GlobalformConfig
import com.example.voice.GlobalformMixLayers
import com.example.voice.GlobalformReactivity
import com.example.voice.GlobalformRenderEngine
import com.example.voice.GlobalformStyle
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import com.example.voice.VisualizerEmotionCue
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class LabAudioSimMode(val label: String) {
    SPEECH_CADENCE("Fala + Pausas"),
    SILENCE_ORBIT("Silêncio (Só Giro)"),
    BASS_PEAKS("Picos & Raios"),
    SMOOTH_FLOW("Onda Suave"),
    REAL_TTS("Voz Real (TTS)")
}

/**
 * Interactive 3D Globalform Test Lab allowing the user to preview, compare, and blend all
 * 100 base combinations (5 3D Styles × 5 Render Engines × 4 Audio Reactivity modes) plus
 * a live 6-layer 3D Mixer (Neural Synapses, Points Jumping as Lines, Atomic Orbits + Electrons,
 * Geodesic Wireframe, Fibonacci Particles, Core Glow) and Silence vs Voice testing.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GlobalformTestLabSheet(
    initialConfig: GlobalformConfig,
    isTtsSpeaking: Boolean,
    liveSpeechTelemetry: SpeechVisualizerTelemetry,
    onTestRealTts: () -> Unit,
    onStopTts: () -> Unit,
    onApplyConfig: (GlobalformConfig, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftConfig by remember(initialConfig) { mutableStateOf(initialConfig) }
    var simMode by remember { mutableStateOf(LabAudioSimMode.SPEECH_CADENCE) }
    var simTelemetry by remember {
        mutableStateOf(
            SpeechVisualizerTelemetry(
                isActive = true,
                source = AudioVisualizerSource.TTS_SPEECH,
                energy = 0.55f,
                currentViseme = SpeechViseme.OH
            )
        )
    }
    var runtimeStats by remember { mutableStateOf(GlobalformRuntimeStats()) }

    // Continuous live audio / silence simulator while the Test Lab sheet is open
    LaunchedEffect(simMode) {
        if (simMode == LabAudioSimMode.REAL_TTS) return@LaunchedEffect
        val phrase = listOf("Rede", "neural", "atômica", "do", "Jarvis", "reagindo", "à", "sua", "voz!")
        var tick = 0
        var wordIdx = 0
        while (true) {
            tick++
            when (simMode) {
                LabAudioSimMode.SILENCE_ORBIT -> {
                    simTelemetry = SpeechVisualizerTelemetry(
                        isActive = true,
                        source = AudioVisualizerSource.MICROPHONE,
                        energy = 0.04f,
                        currentViseme = SpeechViseme.SILENCE,
                        currentWord = "Silêncio · só giro 3D",
                        emotionCue = VisualizerEmotionCue.NEUTRAL,
                        waveformSamples = List(24) { 0.04f }
                    )
                    delay(140L)
                }

                LabAudioSimMode.SPEECH_CADENCE -> {
                    // Natural speech burst followed by brief silence gap so user sees rays retract cleanly
                    val inPause = (tick % 18) >= 13
                    if (inPause) {
                        simTelemetry = SpeechVisualizerTelemetry(
                            isActive = true,
                            source = AudioVisualizerSource.TTS_SPEECH,
                            energy = 0.06f,
                            currentViseme = SpeechViseme.SILENCE,
                            currentWord = "(pausa silenciosa)",
                            emotionCue = VisualizerEmotionCue.NEUTRAL,
                            waveformSamples = List(24) { 0.05f }
                        )
                        delay(130L)
                    } else {
                        val word = phrase[wordIdx % phrase.size]
                        val visemes = PhonemeVisemeEngine.wordToVisemeSequence(word)
                        val v = visemes[tick % visemes.size]
                        val pose = PhonemeVisemeEngine.visemePose(v)
                        val energy = (0.38f + pose.energyWeight * 0.58f).coerceIn(0.24f, 1f)
                        simTelemetry = SpeechVisualizerTelemetry(
                            isActive = true,
                            source = AudioVisualizerSource.TTS_SPEECH,
                            energy = energy,
                            currentViseme = v,
                            currentWord = word,
                            emotionCue = VisualizerEmotionCue.NEUTRAL,
                            waveformSamples = PhonemeVisemeEngine.synthesizeSpeechWaveform(v, energy, tick)
                        )
                        if (tick % 3 == 0) wordIdx++
                        delay(110L)
                    }
                }

                LabAudioSimMode.BASS_PEAKS -> {
                    val beat = (tick % 7 == 0 || tick % 7 == 1)
                    val silenceGap = (tick % 7 == 5 || tick % 7 == 6)
                    val energy = when {
                        beat -> 0.98f
                        silenceGap -> 0.08f
                        else -> (0.36f + 0.24f * abs(sin(tick * 0.9f)))
                    }
                    val v = when {
                        beat -> SpeechViseme.AA
                        silenceGap -> SpeechViseme.SILENCE
                        else -> SpeechViseme.OH
                    }
                    val bars = List(24) { idx ->
                        val lowBoost = if (idx < 8) 1.0f else if (idx < 16) 0.78f else 0.64f
                        (energy * lowBoost * (0.55f + 0.45f * abs(sin(tick * 0.75f + idx * 0.4f)))).coerceIn(0.05f, 1f)
                    }
                    simTelemetry = SpeechVisualizerTelemetry(
                        isActive = true,
                        source = AudioVisualizerSource.MICROPHONE,
                        energy = energy,
                        currentViseme = v,
                        currentWord = when {
                            beat -> "PICO · RAIOS"
                            silenceGap -> "silêncio"
                            else -> "pulso"
                        },
                        emotionCue = VisualizerEmotionCue.ENTHUSIASTIC,
                        waveformSamples = bars
                    )
                    delay(95L)
                }

                LabAudioSimMode.SMOOTH_FLOW -> {
                    val phase = tick * 0.22f
                    val energy = (0.48f + 0.34f * sin(phase)).coerceIn(0.22f, 0.92f)
                    val bars = List(24) { idx ->
                        (0.32f + 0.52f * abs(sin(phase + idx * 0.24f)) * energy).coerceIn(0.10f, 1f)
                    }
                    simTelemetry = SpeechVisualizerTelemetry(
                        isActive = true,
                        source = AudioVisualizerSource.GEMINI_LIVE,
                        energy = energy,
                        currentViseme = SpeechViseme.OH,
                        currentWord = "fluxo contínuo",
                        emotionCue = VisualizerEmotionCue.NEUTRAL,
                        waveformSamples = bars
                    )
                    delay(85L)
                }

                LabAudioSimMode.REAL_TTS -> delay(120L)
            }
        }
    }

    val activeTelemetry = if (simMode == LabAudioSimMode.REAL_TTS && isTtsSpeaking && liveSpeechTelemetry.isActive) {
        liveSpeechTelemetry
    } else if (simMode == LabAudioSimMode.REAL_TTS && !isTtsSpeaking) {
        SpeechVisualizerTelemetry(
            isActive = true,
            source = AudioVisualizerSource.TTS_SPEECH,
            energy = 0.04f,
            currentViseme = SpeechViseme.SILENCE,
            currentWord = "Em silêncio · toque Falar"
        )
    } else {
        simTelemetry
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
                .testTag("globalform_test_lab_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Laboratório 3D · Globalform",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Teste Estilo (1–5), Motores GPU/Cache (1–5), Reação (1–4) e Mixer de Camadas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar laboratório 3D")
                }
            }

            // Live 3D Spectral Globe Stage
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Combo: ${draftConfig.code}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("globalform_lab_combo_code")
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${runtimeStats.activeBackendLabel} · ${runtimeStats.fps} FPS · ${runtimeStats.qualityTier}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    JarvisAudioVisualizer(
                        mode = AudioVisualizerMode.GLOBALFORM,
                        telemetry = activeTelemetry,
                        compact = false,
                        stageSize = 224.dp,
                        showVisemeBadge = true,
                        globalformConfig = draftConfig,
                        onGlobalformStats = { runtimeStats = it }
                    )

                    // Audio signal & Silence Gate simulator selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LabAudioSimMode.entries.forEach { modeOption ->
                            FilterChip(
                                selected = simMode == modeOption,
                                onClick = {
                                    simMode = modeOption
                                    if (modeOption == LabAudioSimMode.REAL_TTS && !isTtsSpeaking) {
                                        onTestRealTts()
                                    }
                                },
                                label = { Text(modeOption.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("globalform_sim_${modeOption.name.lowercase()}")
                            )
                        }
                    }

                    if (simMode == LabAudioSimMode.REAL_TTS) {
                        OutlinedButton(
                            onClick = { if (isTtsSpeaking) onStopTts() else onTestRealTts() },
                            modifier = Modifier.testTag("globalform_lab_tts_trigger_btn")
                        ) {
                            Icon(
                                imageVector = if (isTtsSpeaking) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTtsSpeaking) "Parar Voz TTS" else "Falar Amostra com TTS Real")
                        }
                    }
                }
            }

            // Quick Presets Row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Combinações Rápidas (Exemplos & Híbridos)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlobalformConfig.QUICK_PRESETS.forEach { preset ->
                        val isMatch = draftConfig == preset.config
                        FilterChip(
                            selected = isMatch,
                            onClick = { draftConfig = preset.config },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("globalform_preset_${preset.config.compactCode}")
                        )
                    }
                }
            }

            // Axis 1: Style (1..5)
            AxisSelectorBlock(
                title = "1. Estilo 3D Base (1 a 5)",
                selectedDescription = "${draftConfig.style.index}. ${draftConfig.style.title} — ${draftConfig.style.description}"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlobalformStyle.entries.forEach { style ->
                        FilterChip(
                            selected = draftConfig.style == style,
                            onClick = { draftConfig = draftConfig.withStyleResetLayers(style) },
                            label = { Text(style.shortLabel) },
                            modifier = Modifier.testTag("globalform_style_${style.index}")
                        )
                    }
                }
            }

            // Axis 2: Render Engine (1..5)
            AxisSelectorBlock(
                title = "2. Motor de Renderização & Cache (1 a 5)",
                selectedDescription = "${draftConfig.engine.index}. ${draftConfig.engine.title} — ${draftConfig.engine.description}"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlobalformRenderEngine.entries.forEach { engine ->
                        FilterChip(
                            selected = draftConfig.engine == engine,
                            onClick = { draftConfig = draftConfig.copy(engine = engine) },
                            label = { Text(engine.shortLabel) },
                            modifier = Modifier.testTag("globalform_engine_${engine.index}")
                        )
                    }
                }
            }

            // Axis 3: Audio Reactivity (1..4)
            AxisSelectorBlock(
                title = "3. Reação ao Som & Silêncio (1 a 4)",
                selectedDescription = "${draftConfig.reactivity.index}. ${draftConfig.reactivity.title} — ${draftConfig.reactivity.description}"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlobalformReactivity.entries.forEach { react ->
                        FilterChip(
                            selected = draftConfig.reactivity == react,
                            onClick = { draftConfig = draftConfig.copy(reactivity = react) },
                            label = { Text(react.shortLabel) },
                            modifier = Modifier.testTag("globalform_reactivity_${react.index}")
                        )
                    }
                }
            }

            // Interactive 3D Layer Mixer (Blend Neural + Jumping Lines + Atom Orbits + Geodesic + Particles)
            LayerMixerCard(
                layers = draftConfig.layers,
                isCustomMix = draftConfig.isCustomMix,
                isRaymarchEngine = draftConfig.engine == GlobalformRenderEngine.GPU_GLSL_FALLBACK ||
                    draftConfig.engine == GlobalformRenderEngine.GPU_GLSL_ADAPTIVE,
                onLayersChange = { newLayers ->
                    draftConfig = draftConfig.copy(layers = newLayers.clamped())
                },
                onResetLayers = {
                    draftConfig = draftConfig.copy(
                        layers = GlobalformMixLayers.defaultFor(draftConfig.style, draftConfig.reactivity)
                    )
                }
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Save & Apply Actions
            Button(
                onClick = {
                    onApplyConfig(draftConfig, true)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("globalform_lab_apply_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Aplicar e Ativar Globalform (${draftConfig.code})")
            }
            OutlinedButton(
                onClick = {
                    onApplyConfig(draftConfig, false)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("globalform_lab_save_only_button")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Salvar Combinação sem Trocar Modo Atual")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerMixerCard(
    layers: GlobalformMixLayers,
    isCustomMix: Boolean,
    isRaymarchEngine: Boolean,
    onLayersChange: (GlobalformMixLayers) -> Unit,
    onResetLayers: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("globalform_layer_mixer_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isCustomMix) 1.4.dp else 1.dp,
            color = if (isCustomMix) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "4. Mixer de Camadas 3D",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isCustomMix) {
                    TextButton(
                        onClick = onResetLayers,
                        modifier = Modifier.testTag("globalform_mixer_reset_btn")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restaurar", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text(
                text = if (isRaymarchEngine) {
                    "Dica: os motores 2 (Cache 3D), 4 (GPU Vetor) e 5 (Pré-Gravado) exibem todas as camadas abaixo com nitidez máxima."
                } else {
                    "Ligue e misture livremente rede neural, pontos saltando como linhas, órbitas de átomo e malha geodésica:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = layers.showNeuralSynapses,
                    onClick = { onLayersChange(layers.copy(showNeuralSynapses = !layers.showNeuralSynapses)) },
                    label = { Text("Rede Neural", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_neural")
                )
                FilterChip(
                    selected = layers.showSpikeLines,
                    onClick = { onLayersChange(layers.copy(showSpikeLines = !layers.showSpikeLines)) },
                    label = { Text("Pontos → Linhas", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_spikes")
                )
                FilterChip(
                    selected = layers.showAtomicOrbits,
                    onClick = { onLayersChange(layers.copy(showAtomicOrbits = !layers.showAtomicOrbits)) },
                    label = { Text("Órbitas Átomo ⚛", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_orbits")
                )
                FilterChip(
                    selected = layers.showGeodesicMesh,
                    onClick = { onLayersChange(layers.copy(showGeodesicMesh = !layers.showGeodesicMesh)) },
                    label = { Text("Malha Geodésica", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_geodesic")
                )
                FilterChip(
                    selected = layers.showFibonacciParticles,
                    onClick = { onLayersChange(layers.copy(showFibonacciParticles = !layers.showFibonacciParticles)) },
                    label = { Text("Partículas 3D", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_particles")
                )
                FilterChip(
                    selected = layers.showCoreGlow,
                    onClick = { onLayersChange(layers.copy(showCoreGlow = !layers.showCoreGlow)) },
                    label = { Text("Núcleo", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("globalform_layer_core")
                )
            }

            // Slider 1: Jumping Spike-Ray Length
            MixerSliderRow(
                label = "Tamanho dos Raios (Pontos → Linhas)",
                valueLabel = "${(layers.rayIntensity * 100f).roundToInt()}%",
                value = layers.rayIntensity,
                range = 0.3f..1.8f,
                testTag = "globalform_slider_ray_intensity",
                onValueChange = { onLayersChange(layers.copy(rayIntensity = it)) }
            )

            // Slider 2: 3D Orbital Rotation Speed (active in silence & speech)
            MixerSliderRow(
                label = "Velocidade do Giro 3D (Silêncio & Fala)",
                valueLabel = "${String.format(java.util.Locale.US, "%.1f", layers.orbitSpeed)}x",
                value = layers.orbitSpeed,
                range = 0.3f..2.0f,
                testTag = "globalform_slider_orbit_speed",
                onValueChange = { onLayersChange(layers.copy(orbitSpeed = it)) }
            )

            // Slider 3: Neural Synapse Density
            MixerSliderRow(
                label = "Densidade da Rede Neural (Sinapses)",
                valueLabel = "${(layers.synapseDensity * 100f).roundToInt()}%",
                value = layers.synapseDensity,
                range = 0.2f..1.0f,
                testTag = "globalform_slider_synapse_density",
                onValueChange = { onLayersChange(layers.copy(synapseDensity = it)) }
            )
        }
    }
}

@Composable
private fun MixerSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun AxisSelectorBlock(
    title: String,
    selectedDescription: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            content()
            Text(
                text = selectedDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
