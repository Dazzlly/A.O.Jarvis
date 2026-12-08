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
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BatteryStatusSnapshot
import com.example.data.ConversationSessionEntity
import com.example.data.JarvisSettings
import com.example.data.RoutingMode
import com.example.engine.ExternalAiProviderConfig
import com.example.engine.NetworkEngineState
import com.example.extensions.JarvisAgent
import com.example.vision.ScreenShareState
import com.example.voice.LanServerState
import com.example.voice.VoiceRuntimeState
import com.example.voice.WakeWordDetectorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleControlsSheet(
    sessions: List<ConversationSessionEntity>,
    activeSessionId: String,
    settings: JarvisSettings,
    agents: List<JarvisAgent>,
    externalProviders: List<ExternalAiProviderConfig>,
    activeExternalProviderId: String?,
    networkState: NetworkEngineState,
    lanServerState: LanServerState,
    voiceState: VoiceRuntimeState,
    wakeWordState: WakeWordDetectorState,
    screenShareState: ScreenShareState,
    batteryStatus: BatteryStatusSnapshot,
    selectedConsoleMode: Int,
    onDismiss: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCreateNewSession: () -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearChat: () -> Unit,
    onSelectAgent: (String) -> Unit,
    onSelectRoutingMode: (RoutingMode) -> Unit,
    onSelectGeminiModel: (String) -> Unit = {},
    onSelectExternalProvider: (String) -> Unit,
    onSelectConsoleMode: (Int) -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleBackground: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onAnalyzeScreenNow: () -> Unit,
    onPickScreenshot: () -> Unit,
    onStartGuidedTour: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Central de Controle", style = MaterialTheme.typography.titleLarge)
                Row {
                    TextButton(onClick = {
                        onStartGuidedTour()
                        onDismiss()
                    }) {
                        Text("Auto-Guia")
                    }
                    TextButton(onClick = {
                        onClearChat()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Limpar")
                    }
                }
            }

            // 1. Active Agent
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Agente Ativo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    agents.forEach { agent ->
                        FilterChip(
                            selected = settings.activeAgentId == agent.id,
                            onClick = { onSelectAgent(agent.id) },
                            leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(agent.name) }
                        )
                    }
                }
            }

            // 2. AI Engine & External APIs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Motor de IA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoutingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.routingMode == mode,
                            onClick = { onSelectRoutingMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "gemini-4-hydrogen" to "4 Hydrogen",
                        "gemini-3.5-flash-lite" to "3.5 Flash-Lite",
                        "gemini-3.8-flash" to "3.8 Flash",
                        "gemini-4-argon" to "4 Argon"
                    ).forEach { (modelId, label) ->
                        FilterChip(
                            selected = settings.geminiModel.equals(modelId, ignoreCase = true),
                            onClick = { onSelectGeminiModel(modelId) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("console_gemini_tier_$modelId")
                        )
                    }
                }
                if (externalProviders.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        externalProviders.forEach { prov ->
                            FilterChip(
                                selected = settings.routingMode == RoutingMode.EXTERNAL_API && prov.id == activeExternalProviderId,
                                onClick = {
                                    onSelectExternalProvider(prov.id)
                                    onSelectRoutingMode(RoutingMode.EXTERNAL_API)
                                },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                label = { Text("${prov.name} (${prov.model})") }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 3. Conversations / Sessions
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Conversas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            onCreateNewSession()
                            onDismiss()
                        },
                        leadingIcon = { Icon(Icons.Rounded.AddComment, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Nova conversa") },
                        modifier = Modifier.testTag("new_session_button")
                    )
                    sessions.forEach { session ->
                        FilterChip(
                            selected = session.id == activeSessionId,
                            onClick = {
                                onSelectSession(session.id)
                                onDismiss()
                            },
                            leadingIcon = { Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            trailingIcon = if (session.id != "default") {
                                {
                                    IconButton(
                                        onClick = { onDeleteSession(session.id) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remover", modifier = Modifier.size(14.dp))
                                    }
                                }
                            } else null,
                            label = { Text(session.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("session_chip_${session.id}")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 4. Voice, Vision & Autonomy Controls
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Voz, Visão & Autonomia", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

                SheetToggleRow(
                    icon = Icons.Rounded.Hearing,
                    title = "Detecção \"${settings.wakeWord}\"",
                    subtitle = if (wakeWordState.isMonitoring) "Escutando em standby" else "Pausado",
                    checked = settings.audioRecordWakeWordEnabled,
                    onCheckedChange = { onToggleWakeWord() },
                    testTag = "wake_word_toggle_button"
                )

                SheetToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Escuta em Segundo Plano",
                    subtitle = if (voiceState.isBackgroundRunning) "Serviço ativo (${voiceState.backgroundCommandsHandled} cmd)" else "Desativado",
                    checked = voiceState.isBackgroundRunning,
                    onCheckedChange = { onToggleBackground() },
                    testTag = "background_mode_toggle"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onToggleScreenShare()
                            onDismiss()
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (screenShareState.isSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (screenShareState.isSharing) "Parar Tela" else "Ver Tela") },
                        modifier = Modifier.testTag("toggle_screen_share_button")
                    )
                    if (screenShareState.isSharing) {
                        AssistChip(
                            onClick = {
                                onAnalyzeScreenNow()
                                onDismiss()
                            },
                            label = { Text("Analisar Agora") }
                        )
                    }
                    AssistChip(
                        onClick = {
                            onPickScreenshot()
                            onDismiss()
                        },
                        leadingIcon = { Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Foto/Print") }
                    )
                    AssistChip(
                        onClick = {
                            onSelectConsoleMode(if (selectedConsoleMode == 0) 1 else 0)
                            onDismiss()
                        },
                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (selectedConsoleMode == 0) "Voz Live" else "Chat") }
                    )
                }
            }

            // 5. Compact Telemetry Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = if (networkState.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(networkState.transportLabel, style = MaterialTheme.typography.labelMedium)
                    }
                    if (batteryStatus.isKnown) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = if (batteryStatus.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Text("${batteryStatus.levelPercent}%", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (lanServerState.isRunning) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Lan, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("LAN :${lanServerState.port}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
