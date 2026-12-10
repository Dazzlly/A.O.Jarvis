package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.JarvisSettings
import com.example.overlay.FloatingHudConfigHelper
import com.example.ui.screens.WidgetCustomizationContent
import com.example.ui.theme.OpenJarvisTheme
import com.example.voice.JarvisRuntimeCoordinator
import kotlinx.coroutines.launch

/**
 * Reconfigurable AppWidget configuration screen opened directly from Android's Home Screen
 * widget settings menu or the gear button inside any A.O.Jarvis widget.
 */
class JarvisWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        // Default to RESULT_CANCELED in case user backs out during initial add
        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        val coordinator = JarvisRuntimeCoordinator.getInstance(applicationContext)
        val settingsDataStore = coordinator.settingsDataStore

        setContent {
            val settings by settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = JarvisSettings())
            val hudState by coordinator.floatingHudState.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            OpenJarvisTheme(
                themeMode = settings.themeMode,
                customAccentArgb = settings.customAccentColor
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Personalizar Widget") },
                            navigationIcon = {
                                IconButton(
                                    onClick = { finishWithApply(settings) },
                                    modifier = Modifier.testTag("widget_config_close_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Fechar"
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { finishWithApply(settings) },
                                    modifier = Modifier.testTag("widget_config_apply_icon_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Salvar e aplicar"
                                    )
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            WidgetCustomizationContent(
                                themeMode = settings.themeMode,
                                customAccentColor = settings.customAccentColor,
                                routingMode = settings.routingMode,
                                hudRunning = hudState.isServiceRunning,
                                widgetPreferences = settings.widgetPreferences,
                                hudQuickActionIds = settings.floatingHudQuickActionIds,
                                onUpdateAppearance = { frameless, bgOp, btnOp, radius, header, labels, status, border ->
                                    scope.launch {
                                        settingsDataStore.updateWidgetAppearance(
                                            framelessMode = frameless,
                                            backgroundOpacity = bgOp,
                                            buttonOpacity = btnOp,
                                            cornerRadiusDp = radius,
                                            showHeader = header,
                                            showLabels = labels,
                                            showStatusInfo = status,
                                            showBorder = border
                                        )
                                        JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                                    }
                                },
                                onUpdateQuickActions = { nextActions ->
                                    scope.launch {
                                        settingsDataStore.updateWidgetQuickActions(nextActions)
                                        JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                                    }
                                },
                                onSyncWidgetFavoritesToHud = {
                                    scope.launch {
                                        val currentHud = FloatingHudConfigHelper.normalizeQuickActions(
                                            settings.floatingHudQuickActionIds
                                        )
                                        val syncedHud = WidgetConfigHelper.deriveSyncedHudActions(
                                            widgetActions = settings.widgetPreferences.resolvedActions,
                                            currentHudActions = currentHud
                                        )
                                        settingsDataStore.updateFloatingHudQuickActions(syncedHud)
                                        JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                                    }
                                },
                                onImportHudFavoritesToWidget = {
                                    scope.launch {
                                        val currentHud = FloatingHudConfigHelper.normalizeQuickActions(
                                            settings.floatingHudQuickActionIds
                                        )
                                        val mappedFromHud = currentHud.mapNotNull { hudAct ->
                                            WidgetQuickAction.entries.firstOrNull { it.linkedHudAction == hudAct }
                                        }
                                        val merged = (
                                            listOf(WidgetQuickAction.VOICE_CHAT, WidgetQuickAction.OPEN_HUD) +
                                                mappedFromHud
                                            ).distinct().take(WIDGET_MAX_ACTIONS)
                                        settingsDataStore.updateWidgetQuickActions(merged)
                                        JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                                    }
                                },
                                onResetToDefaults = {
                                    scope.launch {
                                        settingsDataStore.resetWidgetPreferencesToDefault()
                                        JarvisWidgetUpdater.refreshAllWidgets(applicationContext)
                                    }
                                }
                            )

                            Button(
                                onClick = { finishWithApply(settings) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("widget_config_apply_btn")
                            ) {
                                Text(
                                    text = "Aplicar nos Widgets da Tela Inicial",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }

    private fun finishWithApply(settings: JarvisSettings) {
        JarvisWidgetUpdater.refreshAllWidgets(applicationContext, settingsOverride = settings)
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}
