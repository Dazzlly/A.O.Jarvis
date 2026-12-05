package com.example.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DeviceSettingsSnapshot
import com.example.data.AppThemeMode
import com.example.engine.LiveVoiceState
import com.example.ui.theme.LocalAppThemeMode
import com.example.vision.ScreenShareState
import com.example.voice.VoiceRuntimeState

/**
 * Botão flutuante estilo AssistiveTouch que permanece acessível sobre qualquer app
 * quando o A.O.Jarvis está em segundo plano. Arrastável e reativo ao tema e opacidade.
 */
@Composable
fun FloatingAssistiveBubble(
    opacity: Float,
    isListening: Boolean,
    isLiveActive: Boolean,
    isScreenSharing: Boolean,
    onTap: () -> Unit,
    onDragDelta: (dx: Float, dy: Float) -> Unit,
    onDragFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeOpacity = FloatingHudConfigHelper.clampOpacity(opacity)
    val accent = when {
        isListening -> MaterialTheme.colorScheme.error
        isLiveActive -> MaterialTheme.colorScheme.primary
        isScreenSharing -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val bubbleIcon = when {
        isListening -> Icons.Rounded.Mic
        isLiveActive -> Icons.Rounded.GraphicEq
        isScreenSharing -> Icons.Rounded.ScreenShare
        else -> Icons.Rounded.AutoAwesome
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = safeOpacity),
        border = BorderStroke(
            width = if (isListening || isLiveActive || isScreenSharing) 2.dp else 1.4.dp,
            color = accent.copy(alpha = 0.85f)
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .size(56.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { onDragFinished() },
                    onDragCancel = { onDragFinished() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.x, dragAmount.y)
                    }
                )
            }
            .clickable(onClick = onTap)
            .testTag("floating_assistive_bubble")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = bubbleIcon,
                    contentDescription = "Abrir HUD flutuante do A.O.Jarvis",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (isListening || isLiveActive || isScreenSharing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
    }
}

/**
 * Janela HUD agrupada e minimalista do A.O.Jarvis:
 * - Fileira superior com 4 a 6 botões personalizáveis estilo AssistiveTouch
 * - Faixa compacta de resposta / transcrição / status (visível apenas quando ativa)
 * - Barra de chat compacta + Microfone + Modo Live + Compartilhar Tela agrupados
 * Segue o tema do app e o nível de transparência configurado pelo usuário.
 */
@Composable
fun FloatingJarvisHudCard(
    quickActions: List<HudQuickAction>,
    opacity: Float,
    deviceSnapshot: DeviceSettingsSnapshot,
    voiceState: VoiceRuntimeState,
    liveVoiceState: LiveVoiceState,
    screenShareState: ScreenShareState,
    hudState: FloatingHudRuntimeState,
    onQuickActionClick: (HudQuickAction) -> Unit,
    onSendPrompt: (String) -> Unit,
    onMicClick: () -> Unit,
    onLiveToggle: () -> Unit,
    onScreenShareToggle: () -> Unit,
    onAnalyzeScreenNow: () -> Unit,
    onOpenFullApp: () -> Unit,
    onCollapse: () -> Unit,
    onDismissFeedback: () -> Unit,
    previewMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalAppThemeMode.current
    val safeOpacity = FloatingHudConfigHelper.clampOpacity(opacity)
    val actions = remember(quickActions) {
        FloatingHudConfigHelper.normalizeQuickActions(quickActions.map { it.id })
    }
    var chatDraft by remember { mutableStateOf("") }

    val isLiveActive = liveVoiceState is LiveVoiceState.Active || liveVoiceState is LiveVoiceState.Connecting
    val borderColor = if (activeTheme == AppThemeMode.TRON || activeTheme == AppThemeMode.CUSTOM) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    val statusText = when {
        hudState.errorMessage != null -> hudState.errorMessage
        voiceState.isListening -> voiceState.partialTranscript.ifBlank { "Ouvindo você…" }
        liveVoiceState is LiveVoiceState.Connecting -> "Conectando Gemini Live…"
        liveVoiceState is LiveVoiceState.Active -> "Gemini Live ativo — pode falar"
        hudState.isProcessingPrompt -> hudState.lastReplyPreview.ifBlank { "A.O.Jarvis pensando…" }
        hudState.lastReplyPreview.isNotBlank() -> hudState.lastReplyPreview
        hudState.lastActionFeedback != null -> hudState.lastActionFeedback
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = safeOpacity),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.2.dp, borderColor),
        shadowElevation = if (previewMode) 2.dp else 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 368.dp)
            .testTag("floating_jarvis_hud_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Minimalist Header Strip (Brand dot + Screen Vision indicator + Open App + Collapse)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    voiceState.isListening -> MaterialTheme.colorScheme.error
                                    isLiveActive -> MaterialTheme.colorScheme.primary
                                    screenShareState.isSharing -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                    )
                    Text(
                        text = "A.O.Jarvis HUD",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (screenShareState.isSharing) {
                        Surface(
                            onClick = { if (!previewMode) onAnalyzeScreenNow() },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = "Ler tela agora",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Ler tela",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { if (!previewMode) onOpenFullApp() },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("hud_open_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Abrir aplicativo completo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (!previewMode) onCollapse() },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("hud_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Recolher HUD",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 2. Top Row: 4 to 6 Customizable AssistiveTouch Quick Device Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_quick_actions_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions.forEach { action ->
                    val isToggleActive = isQuickActionActive(action, deviceSnapshot)
                    HudQuickActionTile(
                        action = action,
                        isActive = isToggleActive,
                        tileAlpha = (safeOpacity + 0.06f).coerceAtMost(1f),
                        onClick = { if (!previewMode) onQuickActionClick(action) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            // 3. Transient Reply / Voice / Status Preview Strip (only visible when active)
            AnimatedVisibility(
                visible = statusText != null && !previewMode,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                if (statusText != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hudState.errorMessage != null) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (hudState.isProcessingPrompt || liveVoiceState is LiveVoiceState.Connecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hudState.errorMessage != null) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissFeedback,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Limpar mensagem do HUD",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Compact Chat Bar + Grouped Action Controls (Mic, Live, Screen Share)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = (safeOpacity + 0.08f).coerceAtMost(1f)),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (voiceState.isListening) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 34.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (chatDraft.isEmpty()) {
                            Text(
                                text = if (screenShareState.isSharing) {
                                    "Pergunte sobre a tela…"
                                } else {
                                    "Mensagem ao Jarvis…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = chatDraft,
                            onValueChange = { if (!previewMode) chatDraft = it },
                            enabled = !previewMode,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val clean = chatDraft.trim()
                                    if (clean.isNotEmpty() && !previewMode) {
                                        chatDraft = ""
                                        onSendPrompt(clean)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hud_chat_input")
                        )
                    }

                    if (chatDraft.isNotBlank() && !previewMode) {
                        Surface(
                            onClick = {
                                val clean = chatDraft.trim()
                                if (clean.isNotEmpty()) {
                                    chatDraft = ""
                                    onSendPrompt(clean)
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("hud_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Enviar mensagem",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Core Jarvis Mode Row: Microfone, Modo Live, Compartilhar Tela
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudCoreControlChip(
                    label = if (voiceState.isListening) "Parar" else "Mic",
                    icon = if (voiceState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    active = voiceState.isListening,
                    activeColor = MaterialTheme.colorScheme.error,
                    onClick = { if (!previewMode) onMicClick() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_mic_button")
                )

                HudCoreControlChip(
                    label = if (isLiveActive) "Live ON" else "Live",
                    icon = Icons.Rounded.GraphicEq,
                    active = isLiveActive,
                    activeColor = MaterialTheme.colorScheme.primary,
                    onClick = { if (!previewMode) onLiveToggle() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_live_button")
                )

                HudCoreControlChip(
                    label = if (screenShareState.isSharing) "Tela ON" else "Ver Tela",
                    icon = if (screenShareState.isSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                    active = screenShareState.isSharing,
                    activeColor = MaterialTheme.colorScheme.tertiary,
                    onClick = { if (!previewMode) onScreenShareToggle() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hud_screen_share_button")
                )
            }
        }
    }
}

@Composable
private fun HudQuickActionTile(
    action: HudQuickAction,
    isActive: Boolean,
    tileAlpha: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = tileAlpha)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (tileAlpha * 0.85f).coerceIn(0.25f, 1f))
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.7.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = modifier
            .height(48.dp)
            .testTag("hud_quick_action_${action.id.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = action.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                color = if (isActive) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HudCoreControlChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (active) {
        activeColor.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val fgColor = if (active) activeColor else MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (active) 1.2.dp else 0.8.dp,
            color = if (active) activeColor.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = modifier.height(38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun isQuickActionActive(
    action: HudQuickAction,
    snapshot: DeviceSettingsSnapshot
): Boolean = when (action) {
    HudQuickAction.TORCH -> snapshot.isTorchOn
    HudQuickAction.WIFI -> snapshot.isWifiEnabled
    HudQuickAction.BLUETOOTH -> snapshot.isBluetoothEnabled
    HudQuickAction.AUTO_ROTATE -> snapshot.isAutoRotate
    HudQuickAction.DND -> snapshot.isDndEnabled
    HudQuickAction.MUTE_TOGGLE -> snapshot.ringerModeLabel != "Normal"
    else -> false
}
