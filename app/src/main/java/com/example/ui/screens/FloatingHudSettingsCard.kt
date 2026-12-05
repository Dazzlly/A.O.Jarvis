package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DeviceSettingsSnapshot
import com.example.data.AppThemeMode
import com.example.engine.LiveVoiceState
import com.example.overlay.BUBBLE_MAX_SIZE_DP
import com.example.overlay.BUBBLE_MIN_SIZE_DP
import com.example.overlay.DEFAULT_BUBBLE_OPACITY
import com.example.overlay.DEFAULT_BUBBLE_SIZE_DP
import com.example.overlay.FloatingAssistiveBubble
import com.example.overlay.FloatingHudConfigHelper
import com.example.overlay.FloatingHudRuntimeState
import com.example.overlay.FloatingJarvisHudCard
import com.example.overlay.HUD_MAX_QUICK_ACTIONS
import com.example.overlay.HUD_MIN_QUICK_ACTIONS
import com.example.overlay.HudQuickAction
import com.example.ui.theme.LocalAppThemeMode
import com.example.vision.ScreenShareState
import com.example.voice.VoiceRuntimeState
import kotlin.math.roundToInt

/**
 * Seção de configurações do Botão Flutuante & HUD AssistiveTouch:
 * - Ativar/desativar botão flutuante em segundo plano (com checagem de permissão de sobreposição)
 * - Ajuste de transparência em tempo real + prévia fiel ao tema do app
 * - Personalização completa dos 4 a 6 botões superiores (mover, trocar, adicionar e remover)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingHudSettingsCard(
    hudEnabled: Boolean,
    hudOpacity: Float,
    bubbleOpacity: Float = DEFAULT_BUBBLE_OPACITY,
    bubbleSizeDp: Int = DEFAULT_BUBBLE_SIZE_DP,
    quickActionIds: List<String>,
    hasOverlayPermission: Boolean,
    hudState: FloatingHudRuntimeState,
    deviceSnapshot: DeviceSettingsSnapshot,
    onToggleHudEnabled: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenHudNow: () -> Unit,
    onUpdateHudOpacity: (Float) -> Unit,
    onUpdateBubbleOpacity: (Float) -> Unit = {},
    onUpdateBubbleSizeDp: (Int) -> Unit = {},
    onUpdateQuickActions: (List<HudQuickAction>) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalAppThemeMode.current
    val activeActions = remember(quickActionIds) {
        FloatingHudConfigHelper.normalizeQuickActions(quickActionIds)
    }
    val availableToAdd = remember(activeActions) {
        HudQuickAction.entries.filter { it !in activeActions }
    }
    val transparencyPercent = remember(hudOpacity) {
        FloatingHudConfigHelper.transparencyPercent(hudOpacity)
    }
    val bubbleTransparencyPercent = remember(bubbleOpacity) {
        FloatingHudConfigHelper.bubbleTransparencyPercent(bubbleOpacity)
    }
    val bubbleTranslucentPercent = 100 - bubbleTransparencyPercent
    val safeBubbleSize = remember(bubbleSizeDp) {
        FloatingHudConfigHelper.clampBubbleSizeDp(bubbleSizeDp)
    }
    var swapSlotIndex by remember { mutableStateOf<Int?>(null) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (activeTheme == AppThemeMode.TRON) {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_hud_settings_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Botão Flutuante & HUD Rápido",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Acione chat, voz, modo Live, leitura de tela e controles AssistiveTouch sobre qualquer app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 1. Overlay Permission & Master Switch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (hudState.isServiceRunning) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hudState.isServiceRunning) "Botão Flutuante Ativo" else "Ativar Botão Flutuante",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (hasOverlayPermission) {
                                    "Permissão de sobreposição concedida"
                                } else {
                                    "Requer permissão 'Exibir sobre outros apps'"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasOverlayPermission) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        Switch(
                            checked = hudEnabled && hudState.isServiceRunning,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && !hasOverlayPermission) {
                                    onRequestOverlayPermission()
                                } else {
                                    onToggleHudEnabled(wantEnable)
                                }
                            },
                            modifier = Modifier.testTag("floating_hud_master_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasOverlayPermission) {
                            Button(
                                onClick = onRequestOverlayPermission,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("request_overlay_permission_button")
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Permitir sobreposição")
                            }
                        } else if (hudState.isServiceRunning) {
                            FilledTonalButton(
                                onClick = onOpenHudNow,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("expand_floating_hud_now_button")
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Abrir HUD agora")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Floating Disc Logo (Hollow Glow) Size & Transparency
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Transparência do Disco Flutuante",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "$bubbleTransparencyPercent% transp. ($bubbleTranslucentPercent% visível)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = bubbleTransparencyPercent.toFloat(),
                onValueChange = { pct ->
                    onUpdateBubbleOpacity(
                        FloatingHudConfigHelper.bubbleOpacityFromTransparencyPercent(pct.roundToInt())
                    )
                },
                valueRange = 0f..85f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("floating_bubble_transparency_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tamanho do Disco Flutuante",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${safeBubbleSize} dp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = safeBubbleSize.toFloat(),
                onValueChange = { sizeVal ->
                    onUpdateBubbleSizeDp(sizeVal.roundToInt())
                },
                valueRange = BUBBLE_MIN_SIZE_DP.toFloat()..BUBBLE_MAX_SIZE_DP.toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("floating_bubble_size_slider")
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 2B. Expanded HUD Transparency Slider (0% = sólido, 65% = bem translúcido)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Transparência do HUD Expandido",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "$transparencyPercent% transparente",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = transparencyPercent.toFloat(),
                onValueChange = { pct ->
                    onUpdateHudOpacity(
                        FloatingHudConfigHelper.opacityFromTransparencyPercent(pct.roundToInt())
                    )
                },
                valueRange = 0f..65f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_transparency_slider")
            )

            // 3. Live Visual Preview against a subtle themed backdrop so disc hollow center & transparency are clearly visible
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FloatingAssistiveBubble(
                            isListening = false,
                            isLiveActive = false,
                            isScreenSharing = false,
                            opacity = bubbleOpacity,
                            sizeDp = safeBubbleSize,
                            enableGestures = false,
                            onTap = {},
                            onDragDelta = { _, _ -> },
                            onDragFinished = {}
                        )
                        Column {
                            Text(
                                text = "Prévia do Disco Flutuante",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Centro vazado + glow luminoso · padrão 60% transparente",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FloatingJarvisHudCard(
                        quickActions = activeActions,
                        opacity = hudOpacity,
                        deviceSnapshot = deviceSnapshot,
                        voiceState = VoiceRuntimeState(),
                        liveVoiceState = LiveVoiceState.Idle,
                        screenShareState = ScreenShareState(),
                        hudState = FloatingHudRuntimeState(),
                        onQuickActionClick = {},
                        onSendPrompt = {},
                        onMicClick = {},
                        onLiveToggle = {},
                        onScreenShareToggle = {},
                        onAnalyzeScreenNow = {},
                        onOpenFullApp = {},
                        onCollapse = {},
                        onDismissFeedback = {},
                        previewMode = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Customizable Top Row Buttons (4 to 6 slots: Move, Swap, Add, Remove)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Botões Rápidos Superiores (${activeActions.size}/$HUD_MAX_QUICK_ACTIONS)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Mínimo $HUD_MIN_QUICK_ACTIONS e máximo $HUD_MAX_QUICK_ACTIONS botões. Mova, troque, adicione ou remova.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onUpdateQuickActions(HudQuickAction.DEFAULT_ACTIONS) },
                    modifier = Modifier.testTag("reset_hud_actions_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Padrão")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                activeActions.forEachIndexed { index, action ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hud_slot_item_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${index + 1}. ${action.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = action.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateQuickActions(
                                        FloatingHudConfigHelper.moveAction(activeActions, index, -1)
                                    )
                                },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("hud_slot_left_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowBack,
                                    contentDescription = "Mover ${action.label} para a esquerda",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateQuickActions(
                                        FloatingHudConfigHelper.moveAction(activeActions, index, +1)
                                    )
                                },
                                enabled = index < activeActions.lastIndex,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("hud_slot_right_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = "Mover ${action.label} para a direita",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { swapSlotIndex = index },
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("hud_slot_swap_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Trocar ${action.label}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateQuickActions(
                                        FloatingHudConfigHelper.removeAction(activeActions, action)
                                    )
                                },
                                enabled = activeActions.size > HUD_MIN_QUICK_ACTIONS,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("hud_slot_remove_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remover ${action.label}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (activeActions.size < HUD_MAX_QUICK_ACTIONS && availableToAdd.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Adicionar botão ao HUD:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableToAdd.forEach { candidate ->
                        AssistChip(
                            onClick = {
                                onUpdateQuickActions(
                                    FloatingHudConfigHelper.addAction(activeActions, candidate)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(candidate.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("hud_add_action_${candidate.id.lowercase()}")
                        )
                    }
                }
            }
        }
    }

    val activeSwapIndex = swapSlotIndex
    if (activeSwapIndex != null && activeSwapIndex in activeActions.indices) {
        val currentAction = activeActions[activeSwapIndex]
        AlertDialog(
            onDismissRequest = { swapSlotIndex = null },
            title = { Text("Trocar botão ${activeSwapIndex + 1} (${currentAction.label})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudQuickAction.entries.forEach { option ->
                        val alreadyUsed = option in activeActions
                        OutlinedButton(
                            onClick = {
                                onUpdateQuickActions(
                                    FloatingHudConfigHelper.replaceAction(activeActions, activeSwapIndex, option)
                                )
                                swapSlotIndex = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(option.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (alreadyUsed && option != currentAction) {
                                    "${option.label} (inverter posição)"
                                } else {
                                    option.label
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { swapSlotIndex = null }) {
                    Text("Fechar")
                }
            }
        )
    }
}
