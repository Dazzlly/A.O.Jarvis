package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.AppThemeMode
import com.example.data.RoutingMode
import com.example.widget.JarvisWidgetPinHelper
import com.example.widget.JarvisWidgetType
import com.example.widget.WidgetPreferences
import com.example.widget.WidgetQuickAction

@Composable
fun HomeWidgetsPinCard(
    themeMode: AppThemeMode = AppThemeMode.TRON,
    customAccentColor: Long = 0xFF00F0FFL,
    routingMode: RoutingMode = RoutingMode.AUTO,
    hudRunning: Boolean = false,
    widgetPreferences: WidgetPreferences = WidgetPreferences(),
    hudQuickActionIds: List<String> = emptyList(),
    onUpdateWidgetAppearance: (
        framelessMode: Boolean,
        backgroundOpacity: Float,
        buttonOpacity: Float,
        cornerRadiusDp: Int,
        showHeader: Boolean,
        showLabels: Boolean,
        showStatusInfo: Boolean,
        showBorder: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onUpdateWidgetQuickActions: (List<WidgetQuickAction>) -> Unit = {},
    onSyncWidgetFavoritesToHud: () -> Unit = {},
    onImportHudFavoritesToWidget: () -> Unit = {},
    onResetWidgetDefaults: () -> Unit = {}
) {
    val context = LocalContext.current
    val pinSupported = remember(context) { JarvisWidgetPinHelper.isPinningSupported(context) }
    var lastStatusMessage by remember { mutableStateOf<String?>(null) }
    var showCustomizer by remember { mutableStateOf(true) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_widgets_pin_card"),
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
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = "Widgets da tela inicial",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Widgets na Tela Inicial",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Redimensionáveis (1×1 até 4×3), sincronizados ao tema ativo, com fundo transparente e botões personalizáveis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            JarvisWidgetType.entries.forEach { widgetType ->
                val icon = when (widgetType) {
                    JarvisWidgetType.QUICK_HUB -> Icons.Rounded.GraphicEq
                    JarvisWidgetType.VOICE_COMPACT -> Icons.Rounded.Mic
                    JarvisWidgetType.HUD_COMPACT -> Icons.Rounded.RadioButtonChecked
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = widgetType.title,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = widgetType.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = widgetType.sizeBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = widgetType.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val result = JarvisWidgetPinHelper.requestPinWidget(context, widgetType)
                                lastStatusMessage = result.message
                                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("pin_widget_${widgetType.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddToHomeScreen,
                                contentDescription = "Fixar ${widgetType.title}",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (pinSupported) "Fixar" else "Como usar")
                        }
                    }
                }
            }

            if (lastStatusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = lastStatusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            OutlinedButton(
                onClick = { showCustomizer = !showCustomizer },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_widget_customizer_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (showCustomizer) "Ocultar Personalização de Widgets" else "Personalizar Aparência e Botões",
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (showCustomizer) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (showCustomizer) {
                WidgetCustomizationContent(
                    themeMode = themeMode,
                    customAccentColor = customAccentColor,
                    routingMode = routingMode,
                    hudRunning = hudRunning,
                    widgetPreferences = widgetPreferences,
                    hudQuickActionIds = hudQuickActionIds,
                    onUpdateAppearance = onUpdateWidgetAppearance,
                    onUpdateQuickActions = onUpdateWidgetQuickActions,
                    onSyncWidgetFavoritesToHud = onSyncWidgetFavoritesToHud,
                    onImportHudFavoritesToWidget = onImportHudFavoritesToWidget,
                    onResetToDefaults = onResetWidgetDefaults
                )
            }
        }
    }
}
