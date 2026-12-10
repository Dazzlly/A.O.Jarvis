package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppThemeMode
import com.example.data.RoutingMode
import com.example.overlay.FloatingHudConfigHelper
import com.example.overlay.HudQuickAction
import com.example.widget.WIDGET_MAX_ACTIONS
import com.example.widget.WIDGET_MAX_CORNER_DP
import com.example.widget.WIDGET_MIN_ACTIONS
import com.example.widget.WIDGET_MIN_BG_OPACITY
import com.example.widget.WIDGET_MIN_BTN_OPACITY
import com.example.widget.WIDGET_MIN_CORNER_DP
import com.example.widget.WidgetConfigHelper
import com.example.widget.WidgetLayoutTier
import com.example.widget.WidgetPreferences
import com.example.widget.WidgetQuickAction
import com.example.widget.WidgetThemePalette
import kotlin.math.roundToInt

private enum class WidgetPreviewPreset(
    val label: String,
    val widthDp: Int,
    val heightDp: Int
) {
    MICRO_1X1("1×1", 72, 72),
    BAR_3X1("3×1", 220, 74),
    CARD_4X2("4×2", 290, 140),
    GRID_4X3("4×3", 310, 210)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetCustomizationContent(
    themeMode: AppThemeMode,
    customAccentColor: Long,
    routingMode: RoutingMode,
    hudRunning: Boolean,
    widgetPreferences: WidgetPreferences,
    hudQuickActionIds: List<String>,
    onUpdateAppearance: (
        framelessMode: Boolean,
        backgroundOpacity: Float,
        buttonOpacity: Float,
        cornerRadiusDp: Int,
        showHeader: Boolean,
        showLabels: Boolean,
        showStatusInfo: Boolean,
        showBorder: Boolean
    ) -> Unit,
    onUpdateQuickActions: (List<WidgetQuickAction>) -> Unit,
    onSyncWidgetFavoritesToHud: () -> Unit,
    onImportHudFavoritesToWidget: () -> Unit,
    onResetToDefaults: () -> Unit
) {
    val context = LocalContext.current
    val palette = remember(themeMode, customAccentColor) {
        WidgetConfigHelper.resolveThemePalette(themeMode, customAccentColor)
    }
    val actions = remember(widgetPreferences.actionIds) { widgetPreferences.resolvedActions }
    val hudActions = remember(hudQuickActionIds) { FloatingHudConfigHelper.normalizeQuickActions(hudQuickActionIds) }

    var previewPreset by remember { mutableStateOf(WidgetPreviewPreset.CARD_4X2) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    val themeName = when (themeMode) {
        AppThemeMode.TRON -> "TRON Cyber"
        AppThemeMode.OBSIDIAN -> "Obsidian"
        AppThemeMode.DAYLIGHT -> "Daylight"
        AppThemeMode.CUSTOM -> "Personalizado"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active theme sync pill
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Tema ativo sincronizado",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Sincronizado automaticamente com o tema ativo: $themeName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Proportion selector + live adaptive preview
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Prévia Adaptativa (Simule o tamanho)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = previewPreset.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WidgetPreviewPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = previewPreset == preset,
                        onClick = { previewPreset = preset },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("widget_preview_preset_${preset.name.lowercase()}")
                    )
                }
            }

            WidgetLivePreviewBox(
                preset = previewPreset,
                prefs = widgetPreferences,
                palette = palette,
                routingMode = routingMode,
                hudRunning = hudRunning
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Background mode: Com Fundo vs Sem Fundo
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Estilo do Fundo",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !widgetPreferences.framelessMode,
                    onClick = {
                        onUpdateAppearance(
                            false,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ViewQuilt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Com Fundo") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("widget_mode_card_chip")
                )
                FilterChip(
                    selected = widgetPreferences.framelessMode,
                    onClick = {
                        onUpdateAppearance(
                            true,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.LayersClear,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Sem Fundo") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("widget_mode_frameless_chip")
                )
            }
        }

        // Transparency & Corner Radius Sliders
        val bgTransparencyPct = WidgetConfigHelper.transparencyPercentFromOpacity(widgetPreferences.backgroundOpacity)
        val btnTransparencyPct = WidgetConfigHelper.transparencyPercentFromOpacity(widgetPreferences.buttonOpacity)

        if (!widgetPreferences.framelessMode) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Transparência do Fundo",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "$bgTransparencyPct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = bgTransparencyPct.toFloat(),
                    onValueChange = { pct ->
                        val nextOpacity = WidgetConfigHelper.opacityFromTransparencyPercent(
                            percent = pct.roundToInt(),
                            minOpacity = WIDGET_MIN_BG_OPACITY
                        )
                        onUpdateAppearance(
                            widgetPreferences.framelessMode,
                            nextOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    valueRange = 0f..95f,
                    modifier = Modifier.testTag("widget_bg_transparency_slider")
                )
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Transparência dos Botões",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (btnTransparencyPct >= 98) "100% (Só Ícones)" else "$btnTransparencyPct%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = btnTransparencyPct.toFloat(),
                onValueChange = { pct ->
                    val nextOpacity = WidgetConfigHelper.opacityFromTransparencyPercent(
                        percent = pct.roundToInt(),
                        minOpacity = WIDGET_MIN_BTN_OPACITY
                    )
                    onUpdateAppearance(
                        widgetPreferences.framelessMode,
                        widgetPreferences.backgroundOpacity,
                        nextOpacity,
                        widgetPreferences.cornerRadiusDp,
                        widgetPreferences.showHeader,
                        widgetPreferences.showLabels,
                        widgetPreferences.showStatusInfo,
                        widgetPreferences.showBorder
                    )
                },
                valueRange = 0f..100f,
                modifier = Modifier.testTag("widget_btn_transparency_slider")
            )
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Arredondamento dos Cantos",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${widgetPreferences.cornerRadiusDp} dp",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = widgetPreferences.cornerRadiusDp.toFloat(),
                onValueChange = { radius ->
                    onUpdateAppearance(
                        widgetPreferences.framelessMode,
                        widgetPreferences.backgroundOpacity,
                        widgetPreferences.buttonOpacity,
                        radius.roundToInt(),
                        widgetPreferences.showHeader,
                        widgetPreferences.showLabels,
                        widgetPreferences.showStatusInfo,
                        widgetPreferences.showBorder
                    )
                },
                valueRange = WIDGET_MIN_CORNER_DP.toFloat()..WIDGET_MAX_CORNER_DP.toFloat(),
                modifier = Modifier.testTag("widget_corner_radius_slider")
            )
        }

        // Standard Widget Display Options
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Elementos Exibidos",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = widgetPreferences.showHeader,
                    onClick = {
                        onUpdateAppearance(
                            widgetPreferences.framelessMode,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            !widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    label = { Text("Cabeçalho") },
                    modifier = Modifier.testTag("widget_toggle_header")
                )
                FilterChip(
                    selected = widgetPreferences.showLabels,
                    onClick = {
                        onUpdateAppearance(
                            widgetPreferences.framelessMode,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            !widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    label = { Text("Legendas") },
                    modifier = Modifier.testTag("widget_toggle_labels")
                )
                FilterChip(
                    selected = widgetPreferences.showStatusInfo,
                    onClick = {
                        onUpdateAppearance(
                            widgetPreferences.framelessMode,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            !widgetPreferences.showStatusInfo,
                            widgetPreferences.showBorder
                        )
                    },
                    label = { Text("Info ao Vivo") },
                    modifier = Modifier.testTag("widget_toggle_status")
                )
                FilterChip(
                    selected = widgetPreferences.showBorder,
                    onClick = {
                        onUpdateAppearance(
                            widgetPreferences.framelessMode,
                            widgetPreferences.backgroundOpacity,
                            widgetPreferences.buttonOpacity,
                            widgetPreferences.cornerRadiusDp,
                            widgetPreferences.showHeader,
                            widgetPreferences.showLabels,
                            widgetPreferences.showStatusInfo,
                            !widgetPreferences.showBorder
                        )
                    },
                    label = { Text("Contorno Tema") },
                    modifier = Modifier.testTag("widget_toggle_border")
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Customizable Favorite Buttons (2..6)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Botões Favoritos (${actions.size}/$WIDGET_MAX_ACTIONS)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Toque para trocar ou reordenar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            actions.forEachIndexed { index, action ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingSlotIndex = index }
                        .testTag("widget_action_slot_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.label,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. ${action.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = action.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onUpdateQuickActions(WidgetConfigHelper.moveAction(actions, index, -1)) },
                            enabled = index > 0,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Mover antes",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onUpdateQuickActions(WidgetConfigHelper.moveAction(actions, index, +1)) },
                            enabled = index < actions.lastIndex,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Mover depois",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { editingSlotIndex = index },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Trocar botão",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (actions.size > WIDGET_MIN_ACTIONS) {
                            IconButton(
                                onClick = { onUpdateQuickActions(WidgetConfigHelper.removeAction(actions, action)) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remover botão",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Add chips when fewer than 6 buttons
            if (actions.size < WIDGET_MAX_ACTIONS) {
                val availableToAdd = WidgetQuickAction.entries.filter { it !in actions }
                Text(
                    text = "Adicionar botão favorito:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableToAdd.take(8).forEach { candidate ->
                        FilterChip(
                            selected = false,
                            onClick = { onUpdateQuickActions(WidgetConfigHelper.addAction(actions, candidate)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(candidate.shortLabel) }
                        )
                    }
                }
            }

            // Favorites Sync (Widget <-> Floating HUD) & Restore Default
            Text(
                text = "Favoritos Compartilhados (Widget ↔ HUD Flutuante)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSyncWidgetFavoritesToHud()
                        Toast.makeText(
                            context,
                            "Favoritos compatíveis enviados ao HUD Flutuante!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("widget_sync_to_hud_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Aplicar no HUD")
                }

                OutlinedButton(
                    onClick = {
                        onImportHudFavoritesToWidget()
                        Toast.makeText(
                            context,
                            "Favoritos do HUD (${hudActions.size}) importados no Widget!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("widget_import_from_hud_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Usar Favoritos do HUD")
                }

                TextButton(
                    onClick = {
                        onResetToDefaults()
                        Toast.makeText(
                            context,
                            "Widgets restaurados para o padrão do A.O.Jarvis.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("widget_reset_defaults_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Padrão")
                }
            }
        }
    }

    // Slot swap picker dialog
    val targetIndex = editingSlotIndex
    if (targetIndex != null && targetIndex in actions.indices) {
        AlertDialog(
            onDismissRequest = { editingSlotIndex = null },
            title = { Text("Escolher função do Botão #${targetIndex + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetQuickAction.entries.forEach { candidate ->
                            val isCurrent = actions[targetIndex] == candidate
                            FilterChip(
                                selected = isCurrent,
                                onClick = {
                                    onUpdateQuickActions(
                                        WidgetConfigHelper.replaceAction(actions, targetIndex, candidate)
                                    )
                                    editingSlotIndex = null
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = candidate.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(candidate.label, maxLines = 1) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingSlotIndex = null }) {
                    Text("Fechar")
                }
            }
        )
    }
}

@Composable
private fun WidgetLivePreviewBox(
    preset: WidgetPreviewPreset,
    prefs: WidgetPreferences,
    palette: WidgetThemePalette,
    routingMode: RoutingMode,
    hudRunning: Boolean
) {
    val tier = remember(preset) { WidgetConfigHelper.resolveLayoutTier(preset.widthDp, preset.heightDp) }
    val actions = remember(prefs.actionIds, tier) { prefs.resolvedActions.take(tier.maxButtons) }
    val useTwoRows = tier.supportsTwoRows && actions.size > 4
    val row1 = if (useTwoRows) actions.take(3) else actions.take(4)
    val row2 = if (useTwoRows) actions.drop(3).take(3) else emptyList()

    val wallpaperBrush = Brush.linearGradient(
        colors = if (palette.isDark) {
            listOf(Color(0xFF0A1628), Color(0xFF1A2540), Color(0xFF102A3A))
        } else {
            listOf(Color(0xFFCBD9EC), Color(0xFFDDE7F4), Color(0xFFC3D7EB))
        }
    )

    val cardShape = RoundedCornerShape(prefs.cornerRadiusDp.dp)
    val cardBgColor = if (prefs.framelessMode) {
        Color.Transparent
    } else {
        Color(WidgetConfigHelper.applyAlpha(palette.cardBgRgb, prefs.backgroundOpacity))
    }
    val cardBorder = if (!prefs.framelessMode && prefs.showBorder) {
        BorderStroke(
            width = 1.2.dp,
            color = Color(
                WidgetConfigHelper.applyAlpha(
                    palette.cardBorderRgb,
                    (prefs.backgroundOpacity * 0.65f).coerceIn(0.22f, 0.72f)
                )
            )
        )
    } else {
        null
    }

    val primaryText = Color(WidgetConfigHelper.applyAlpha(palette.primaryTextRgb, 1f))
    val secondaryText = Color(WidgetConfigHelper.applyAlpha(palette.secondaryTextRgb, 0.95f))
    val accent = Color(WidgetConfigHelper.applyAlpha(palette.accentRgb, 1f))
    val tileRadius = (prefs.cornerRadiusDp - 5).coerceIn(8, 22).dp
    val showLabelsNow = prefs.showLabels && (tier != WidgetLayoutTier.MICRO_1X1 || preset.heightDp >= 78)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(wallpaperBrush)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        val boxWidthModifier = when (preset) {
            WidgetPreviewPreset.MICRO_1X1 -> Modifier.width(86.dp)
            WidgetPreviewPreset.BAR_3X1 -> Modifier.fillMaxWidth(0.86f)
            WidgetPreviewPreset.CARD_4X2, WidgetPreviewPreset.GRID_4X3 -> Modifier.fillMaxWidth()
        }

        Surface(
            modifier = boxWidthModifier,
            shape = cardShape,
            color = cardBgColor,
            border = cardBorder
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (tier.supportsHeader && prefs.showHeader) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.22f))
                                .border(1.dp, accent, CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "A.O.Jarvis",
                                color = primaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = if (hudRunning) "HUD ativo • Voz pronta" else "Pronto para ouvir",
                                color = secondaryText,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                        if (prefs.showStatusInfo) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(
                                    WidgetConfigHelper.applyAlpha(
                                        if (hudRunning) palette.tertiaryTileBgRgb else palette.badgeBgRgb,
                                        0.9f
                                    )
                                )
                            ) {
                                Text(
                                    text = if (hudRunning) "HUD ON" else "HUD OFF",
                                    color = if (hudRunning) {
                                        Color(WidgetConfigHelper.applyAlpha(palette.tertiaryAccentRgb, 1f))
                                    } else {
                                        accent
                                    },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (tier.supportsExtendedInfo && prefs.showStatusInfo) {
                    val engineText = when (routingMode) {
                        RoutingMode.AUTO -> "Auto"
                        RoutingMode.GEMINI -> "Gemini"
                        RoutingMode.OLLAMA -> "Ollama"
                        RoutingMode.EXTERNAL_API -> "API Externa"
                        RoutingMode.OFFLINE -> "Offline"
                    }
                    Text(
                        text = "Motor: $engineText • ${if (hudRunning) "HUD Ativo" else "HUD Espera"} • Bateria OK",
                        color = secondaryText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                PreviewActionRow(
                    actions = row1,
                    palette = palette,
                    prefs = prefs,
                    primaryText = primaryText,
                    tileRadius = tileRadius,
                    showLabels = showLabelsNow
                )

                if (useTwoRows && row2.isNotEmpty()) {
                    PreviewActionRow(
                        actions = row2,
                        palette = palette,
                        prefs = prefs,
                        primaryText = primaryText,
                        tileRadius = tileRadius,
                        showLabels = showLabelsNow
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewActionRow(
    actions: List<WidgetQuickAction>,
    palette: WidgetThemePalette,
    prefs: WidgetPreferences,
    primaryText: Color,
    tileRadius: androidx.compose.ui.unit.Dp,
    showLabels: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        actions.forEach { action ->
            val (bgRgb, iconRgb) = when (action) {
                WidgetQuickAction.VOICE_CHAT,
                WidgetQuickAction.OPEN_APP -> palette.primaryTileBgRgb to palette.accentRgb
                WidgetQuickAction.LIVE_VOICE,
                WidgetQuickAction.EVERYDAY_TOOLS,
                WidgetQuickAction.SCREEN_SHARE -> palette.secondaryTileBgRgb to palette.secondaryAccentRgb
                WidgetQuickAction.OPEN_HUD,
                WidgetQuickAction.TOGGLE_HUD -> palette.tertiaryTileBgRgb to palette.tertiaryAccentRgb
                else -> palette.neutralTileBgRgb to palette.accentRgb
            }
            val tileBg = if (prefs.buttonOpacity <= 0.02f) {
                Color.Transparent
            } else {
                Color(WidgetConfigHelper.applyAlpha(bgRgb, prefs.buttonOpacity))
            }
            val iconColor = Color(WidgetConfigHelper.applyAlpha(iconRgb, 1f))
            val tileBorder = if (prefs.showBorder && prefs.buttonOpacity > 0.02f) {
                BorderStroke(
                    width = 1.dp,
                    color = Color(
                        WidgetConfigHelper.applyAlpha(
                            iconRgb,
                            (prefs.buttonOpacity * 0.55f).coerceIn(0.18f, 0.55f)
                        )
                    )
                )
            } else {
                null
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(if (showLabels) 56.dp else 46.dp),
                shape = RoundedCornerShape(tileRadius),
                color = tileBg,
                border = tileBorder
            ) {
                Column(
                    modifier = Modifier.padding(4.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = action.label,
                        tint = iconColor,
                        modifier = Modifier.size(20.dp)
                    )
                    if (showLabels) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = action.shortLabel,
                            color = primaryText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
