package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.RecordVoiceOver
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.voice.GlobalformReactivity
import com.example.voice.GlobalformRenderEngine
import com.example.voice.GlobalformStyle
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import com.example.voice.VisualizerEmotionCue
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

private enum class LabAudioSimMode(val label: String) {
    SPEECH_CADENCE("Fala Natural"),
    BASS_PEAKS("Graves & Picos"),
    SMOOTH_FLOW("Onda Suave"),
    REAL_TTS("Voz Real (TTS)")
}

/**
 * Interactive 3D Globalform Test Lab allowing the user to preview and compare all
 * 36 combinations (4 3D Styles × 3 Render Engines × 3 Audio Reactivity behaviors),
 * including quick presets like (3, 1, 1), and apply their favorite choice to the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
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

    // Continuous live audio signal simulator while the Test Lab sheet is open
    LaunchedEffect(simMode) {
        if (simMode == LabAudioSimMode.REAL_TTS) return@LaunchedEffect
        val phrase = listOf("Olá,", "este", "é", "o", "globo", "espectral", "3D", "do", "Jarvis", "em", "tempo", "real!")
        var tick = 0
        var wordIdx = 0
        while (true) {
            tick++
            when (simMode) {
                LabAudioSimMode.SPEECH_CADENCE -> {
                    val word = phrase[wordIdx % phrase.size]
                    val visemes = PhonemeVisemeEngine.wordToVisemeSequence(word)
                    val v = visemes[tick % visemes.size]
                    val pose = PhonemeVisemeEngine.visemePose(v)
                    val energy = (0.34f + pose.energyWeight * 0.60f).coerceIn(0.18f, 1f)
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

                LabAudioSimMode.BASS_PEAKS -> {
                    val beat = (tick % 6 == 0 || tick % 6 == 1)
                    val energy = if (beat) 0.96f else (0.28f + 0.18f * abs(sin(tick * 0.9f)))
                    val v = if (beat) SpeechViseme.AA else SpeechViseme.MBP
                    val bars = List(24) { idx ->
                        val lowBoost = if (idx < 8) 1.0f else if (idx < 16) 0.72f else 0.55f
                        (energy * lowBoost * (0.55f + 0.45f * abs(sin(tick * 0.75f + idx * 0.4f)))).coerceIn(0.08f, 1f)
                    }
                    simTelemetry = SpeechVisualizerTelemetry(
                        isActive = true,
                        source = AudioVisualizerSource.MICROPHONE,
                        energy = energy,
                        currentViseme = v,
                        currentWord = if (beat) "PICO" else "pulso",
                        emotionCue = VisualizerEmotionCue.ENTHUSIASTIC,
                        waveformSamples = bars
                    )
                    delay(95L)
                }

                LabAudioSimMode.SMOOTH_FLOW -> {
                    val phase = tick * 0.22f
                    val energy = (0.45f + 0.32f * sin(phase)).coerceIn(0.18f, 0.92f)
                    val bars = List(24) { idx ->
                        (0.32f + 0.52f * abs(sin(phase + idx * 0.24f)) * energy).coerceIn(0.10f, 1f)
                    }
                    simTelemetry = SpeechVisualizerTelemetry(
                        isActive = true,
                        source = AudioVisualizerSource.GEMINI_LIVE,
                        energy = energy,
                        currentViseme = SpeechViseme.OH,
                        currentWord = "fluxo",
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
            energy = 0.20f,
            currentViseme = SpeechViseme.SILENCE,
            currentWord = "Toque em Falar"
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
                            text = "Área de Testes 3D · Globalform",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Combine Estilo (1–4), Motor (1–3) e Reação (1–3) ao vivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar área de testes")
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
                    // Telemetry header pills: Current Combo Code + Live Backend/FPS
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
                                text = "Combinação: ${draftConfig.code}",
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
                        stageSize = 216.dp,
                        showVisemeBadge = true,
                        globalformConfig = draftConfig,
                        onGlobalformStats = { runtimeStats = it }
                    )

                    // Audio signal test selector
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

            // Quick Presets Row (e.g., 1·1·1, 2·1·1, 3·1·1 JARVIS, 4·1·2 Cristal...)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Combinações Rápidas (Exemplos Prontos)",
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

            // Axis 1: Style (1..4)
            AxisSelectorBlock(
                title = "1. Estilo 3D (1 a 4)",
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
                            onClick = { draftConfig = draftConfig.copy(style = style) },
                            label = { Text(style.shortLabel) },
                            modifier = Modifier.testTag("globalform_style_${style.index}")
                        )
                    }
                }
            }

            // Axis 2: Render Engine (1..3)
            AxisSelectorBlock(
                title = "2. Motor de Renderização & Cache (1 a 3)",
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

            // Axis 3: Audio Reactivity (1..3)
            AxisSelectorBlock(
                title = "3. Reação ao Som & Fala (1 a 3)",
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
