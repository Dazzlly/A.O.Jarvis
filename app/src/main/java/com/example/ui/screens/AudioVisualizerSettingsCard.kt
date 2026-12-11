package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.JarvisAudioVisualizer
import com.example.voice.AudioVisualizerMode
import com.example.voice.AudioVisualizerSource
import com.example.voice.GlobalformConfig
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import com.example.voice.VisualizerEmotionCue
import kotlinx.coroutines.delay

@Composable
fun AudioVisualizerSettingsCard(
    selectedMode: AudioVisualizerMode,
    globalformConfig: GlobalformConfig = GlobalformConfig.DEFAULT,
    isTtsSpeaking: Boolean = false,
    liveSpeechTelemetry: SpeechVisualizerTelemetry = SpeechVisualizerTelemetry(),
    onSelectMode: (AudioVisualizerMode) -> Unit,
    onSaveGlobalformConfig: (GlobalformConfig, Boolean) -> Unit = { _, _ -> },
    onTestRealTts: () -> Unit = {},
    onStopTts: () -> Unit = {}
) {
    val context = LocalContext.current
    var previewActive by remember { mutableStateOf(false) }
    var showTestLab by remember { mutableStateOf(false) }
    var previewTelemetry by remember { mutableStateOf(SpeechVisualizerTelemetry()) }

    // On-demand interactive preview (OFF by default to save battery/CPU)
    LaunchedEffect(previewActive, selectedMode) {
        if (!previewActive) {
            previewTelemetry = SpeechVisualizerTelemetry()
            return@LaunchedEffect
        }
        val demoPhrase = listOf("Olá!", "Eu", "sou", "o", "Jarvis,", "pronto", "para", "ouvir", "e", "falar", "com", "você!")
        var tick = 0
        for (word in demoPhrase) {
            if (!previewActive) break
            val visemes = PhonemeVisemeEngine.wordToVisemeSequence(word)
            val cue = PhonemeVisemeEngine.inferEmotionCue(word, AudioVisualizerSource.TTS_SPEECH)
            for (v in visemes) {
                if (!previewActive) break
                tick += 1
                val pose = PhonemeVisemeEngine.visemePose(v)
                val energy = (0.35f + pose.energyWeight * 0.62f).coerceIn(0.20f, 1f)
                previewTelemetry = SpeechVisualizerTelemetry(
                    isActive = true,
                    source = AudioVisualizerSource.TTS_SPEECH,
                    energy = energy,
                    currentViseme = v,
                    currentWord = word,
                    emotionCue = cue,
                    waveformSamples = PhonemeVisemeEngine.synthesizeSpeechWaveform(v, energy, tick)
                )
                delay(115L)
            }
        }
        previewTelemetry = SpeechVisualizerTelemetry(
            isActive = true,
            source = AudioVisualizerSource.TTS_SPEECH,
            energy = 0.12f,
            currentViseme = SpeechViseme.SILENCE,
            emotionCue = VisualizerEmotionCue.NEUTRAL
        )
        delay(260L)
        previewActive = false
    }

    if (showTestLab) {
        GlobalformTestLabSheet(
            initialConfig = globalformConfig,
            isTtsSpeaking = isTtsSpeaking,
            liveSpeechTelemetry = liveSpeechTelemetry,
            onTestRealTts = onTestRealTts,
            onStopTts = onStopTts,
            onApplyConfig = { newConfig, activateGlobal ->
                onSaveGlobalformConfig(newConfig, activateGlobal)
                Toast.makeText(
                    context,
                    if (activateGlobal) {
                        "Globalform 3D (${newConfig.code}) ativado!"
                    } else {
                        "Combinação 3D (${newConfig.code}) salva!"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showTestLab = false }
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_visualizer_settings_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Animação de Voz e Áudio",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Animação de Voz & Áudio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Exibida apenas ao ouvir pelo microfone, falar respostas, ler texto em voz alta ou no Gemini Live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AudioVisualizerMode.entries.forEachIndexed { idx, mode ->
                val isSelected = selectedMode == mode
                val icon = when (mode) {
                    AudioVisualizerMode.OFF_COMPATIBLE -> Icons.Rounded.BatterySaver
                    AudioVisualizerMode.WAVEFORM -> Icons.Rounded.Waves
                    AudioVisualizerMode.CIRCLE -> Icons.Rounded.RadioButtonChecked
                    AudioVisualizerMode.GLOBALFORM -> Icons.Rounded.AutoAwesome
                }
                val badgeBg = when (mode.resourceWeight) {
                    0 -> MaterialTheme.colorScheme.tertiaryContainer
                    1 -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                val badgeFg = when (mode.resourceWeight) {
                    0 -> MaterialTheme.colorScheme.onTertiaryContainer
                    1 -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMode(mode) }
                        .testTag("audio_visualizer_option_${mode.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectMode(mode) }
                            )
                            Icon(
                                imageVector = icon,
                                contentDescription = mode.title,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${mode.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeBg
                                    ) {
                                        Text(
                                            text = mode.tierBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (mode == AudioVisualizerMode.GLOBALFORM) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 40.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Globo 3D (${globalformConfig.code}): ${globalformConfig.style.shortLabel.substringAfter("· ")} · ${globalformConfig.engine.shortLabel.substringAfter("· ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons: Interactive 3D Test Lab + Quick Preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        previewActive = false
                        showTestLab = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_globalform_3d_lab_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = "Abrir área de testes 3D",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Área de Testes 3D")
                }

                FilledTonalButton(
                    onClick = { previewActive = !previewActive },
                    modifier = Modifier.testTag("audio_visualizer_preview_btn")
                ) {
                    Icon(
                        imageVector = if (previewActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (previewActive) "Parar prévia" else "Testar prévia",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (previewActive) "Parar" else "Prévia")
                }
            }

            Text(
                text = "Conversas só de texto/imagem não ativam a animação.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnimatedVisibility(visible = previewActive && previewTelemetry.isActive) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JarvisAudioVisualizer(
                            mode = selectedMode,
                            telemetry = previewTelemetry,
                            compact = false,
                            stageSize = 156.dp,
                            globalformConfig = globalformConfig
                        )
                    }
                }
            }
        }
    }
}
