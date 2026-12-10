package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.core.BatteryStatusMonitor
import com.example.data.JarvisSettings
import com.example.data.RoutingMode
import com.example.voice.JarvisRuntimeCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Builds and refreshes proportionally adaptive, theme-synchronized RemoteViews for all
 * A.O.Jarvis home screen widgets.
 *
 * Adapts automatically to launcher resize dimensions (1×1 -> 4×3), active app theme
 * (TRON, OBSIDIAN, DAYLIGHT, CUSTOM + customAccentColor), frameless vs card surface,
 * independent background & button opacity, corner radius, borders, header, labels,
 * live status info, and user-customized favorite buttons.
 */
object JarvisWidgetUpdater {

    private data class SlotViewIds(
        val containerId: Int,
        val bgId: Int,
        val iconId: Int,
        val labelId: Int
    )

    private val ROW1_SLOTS = listOf(
        SlotViewIds(R.id.widget_slot_0, R.id.widget_slot_0_bg, R.id.widget_slot_0_icon, R.id.widget_slot_0_label),
        SlotViewIds(R.id.widget_slot_1, R.id.widget_slot_1_bg, R.id.widget_slot_1_icon, R.id.widget_slot_1_label),
        SlotViewIds(R.id.widget_slot_2, R.id.widget_slot_2_bg, R.id.widget_slot_2_icon, R.id.widget_slot_2_label),
        SlotViewIds(R.id.widget_slot_3, R.id.widget_slot_3_bg, R.id.widget_slot_3_icon, R.id.widget_slot_3_label)
    )

    private val ROW2_SLOTS = listOf(
        SlotViewIds(R.id.widget_slot_4, R.id.widget_slot_4_bg, R.id.widget_slot_4_icon, R.id.widget_slot_4_label),
        SlotViewIds(R.id.widget_slot_5, R.id.widget_slot_5_bg, R.id.widget_slot_5_icon, R.id.widget_slot_5_label),
        SlotViewIds(R.id.widget_slot_6, R.id.widget_slot_6_bg, R.id.widget_slot_6_icon, R.id.widget_slot_6_label)
    )

    fun refreshAllWidgets(
        context: Context,
        settingsOverride: JarvisSettings? = null
    ) {
        val appContext = context.applicationContext
        val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
        val settings = settingsOverride ?: loadCurrentSettings(appContext)
        val hudRunning = isHudRunning(appContext)

        JarvisWidgetType.entries.forEach { type ->
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, JarvisWidgetContract.providerClassFor(type))
            )
            ids.forEach { widgetId ->
                val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
                updateSingleWidget(
                    context = appContext,
                    appWidgetManager = manager,
                    appWidgetId = widgetId,
                    options = options,
                    type = type,
                    settings = settings,
                    hudRunning = hudRunning
                )
            }
        }
    }

    fun updateQuickHubWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        hudRunning: Boolean = isHudRunning(context)
    ) {
        val settings = loadCurrentSettings(context)
        appWidgetIds.forEach { widgetId ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }.getOrNull()
            updateSingleWidget(
                context = context.applicationContext,
                appWidgetManager = appWidgetManager,
                appWidgetId = widgetId,
                options = options,
                type = JarvisWidgetType.QUICK_HUB,
                settings = settings,
                hudRunning = hudRunning
            )
        }
    }

    fun updateVoiceWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val settings = loadCurrentSettings(context)
        val hudRunning = isHudRunning(context)
        appWidgetIds.forEach { widgetId ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }.getOrNull()
            updateSingleWidget(
                context = context.applicationContext,
                appWidgetManager = appWidgetManager,
                appWidgetId = widgetId,
                options = options,
                type = JarvisWidgetType.VOICE_COMPACT,
                settings = settings,
                hudRunning = hudRunning
            )
        }
    }

    fun updateHudWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        hudRunning: Boolean = isHudRunning(context)
    ) {
        val settings = loadCurrentSettings(context)
        appWidgetIds.forEach { widgetId ->
            val options = runCatching { appWidgetManager.getAppWidgetOptions(widgetId) }.getOrNull()
            updateSingleWidget(
                context = context.applicationContext,
                appWidgetManager = appWidgetManager,
                appWidgetId = widgetId,
                options = options,
                type = JarvisWidgetType.HUD_COMPACT,
                settings = settings,
                hudRunning = hudRunning
            )
        }
    }

    fun updateWidgetForType(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        options: Bundle?,
        type: JarvisWidgetType,
        settingsOverride: JarvisSettings? = null
    ) {
        val appContext = context.applicationContext
        val settings = settingsOverride ?: loadCurrentSettings(appContext)
        updateSingleWidget(
            context = appContext,
            appWidgetManager = appWidgetManager,
            appWidgetId = appWidgetId,
            options = options,
            type = type,
            settings = settings,
            hudRunning = isHudRunning(appContext)
        )
    }

    private fun updateSingleWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        options: Bundle?,
        type: JarvisWidgetType,
        settings: JarvisSettings,
        hudRunning: Boolean
    ) {
        val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val widthDp = if (minWidth > 0) minWidth else type.defaultWidthDp
        val heightDp = if (minHeight > 0) minHeight else type.defaultHeightDp

        val prefs = settings.widgetPreferences
        val tier = WidgetConfigHelper.resolveLayoutTier(widthDp, heightDp)
        val palette = WidgetConfigHelper.resolveThemePalette(settings.themeMode, settings.customAccentColor)
        val orderedActions = resolveOrderedActionsForType(type, prefs.resolvedActions)
        val visibleActions = orderedActions.take(tier.maxButtons)

        val views = RemoteViews(context.packageName, R.layout.widget_jarvis_adaptive)

        // 1) Root Card Surface vs Frameless Mode
        if (prefs.framelessMode) {
            views.setViewVisibility(R.id.widget_bg_surface, View.GONE)
        } else {
            val fillArgb = WidgetConfigHelper.applyAlpha(palette.cardBgRgb, prefs.backgroundOpacity)
            val strokeArgb = if (prefs.showBorder) {
                WidgetConfigHelper.applyAlpha(
                    palette.cardBorderRgb,
                    (prefs.backgroundOpacity * 0.65f).coerceIn(0.22f, 0.72f)
                )
            } else {
                null
            }
            val bgBitmap = WidgetSurfaceRenderer.createRoundedSurfaceBitmap(
                widthDp = widthDp,
                heightDp = heightDp,
                fillArgb = fillArgb,
                strokeArgb = strokeArgb,
                cornerRadiusDp = prefs.cornerRadiusDp,
                strokeWidthDp = 1.3f
            )
            views.setViewVisibility(R.id.widget_bg_surface, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_bg_surface, bgBitmap)
        }

        // 2) Adaptive Header (Title, Subtitle, HUD Badge, Settings Shortcut)
        val showHeaderNow = tier.supportsHeader && prefs.showHeader
        views.setViewVisibility(R.id.widget_header_row, if (showHeaderNow) View.VISIBLE else View.GONE)
        if (showHeaderNow) {
            val primaryTextArgb = WidgetConfigHelper.applyAlpha(palette.primaryTextRgb, 1f)
            val secondaryTextArgb = WidgetConfigHelper.applyAlpha(palette.secondaryTextRgb, 0.95f)
            val accentArgb = WidgetConfigHelper.applyAlpha(palette.accentRgb, 1f)

            views.setTextColor(R.id.widget_header_title, primaryTextArgb)
            views.setTextColor(R.id.widget_header_subtitle, secondaryTextArgb)
            views.setTextViewText(
                R.id.widget_header_subtitle,
                context.getString(
                    if (hudRunning) R.string.widget_hub_subtitle_hud_active
                    else R.string.widget_hub_subtitle_ready
                )
            )
            views.setOnClickPendingIntent(R.id.widget_header_open_app, openAppPendingIntent(context))

            // Settings gear button -> opens in-widget config screen directly
            views.setInt(R.id.widget_header_settings_btn, "setColorFilter", secondaryTextArgb)
            views.setOnClickPendingIntent(
                R.id.widget_header_settings_btn,
                configureWidgetPendingIntent(context, appWidgetId)
            )

            // Live status badge
            if (prefs.showStatusInfo && widthDp >= 200) {
                views.setViewVisibility(R.id.widget_status_badge_container, View.VISIBLE)
                val badgeFill = WidgetConfigHelper.applyAlpha(
                    if (hudRunning) palette.tertiaryTileBgRgb else palette.badgeBgRgb,
                    if (prefs.framelessMode) prefs.buttonOpacity.coerceAtLeast(0.55f) else 0.92f
                )
                val badgeBorder = if (prefs.showBorder) {
                    WidgetConfigHelper.applyAlpha(
                        if (hudRunning) palette.tertiaryAccentRgb else palette.accentRgb,
                        0.55f
                    )
                } else {
                    null
                }
                val badgeBitmap = WidgetSurfaceRenderer.createRoundedSurfaceBitmap(
                    widthDp = 84,
                    heightDp = 24,
                    fillArgb = badgeFill,
                    strokeArgb = badgeBorder,
                    cornerRadiusDp = 12,
                    strokeWidthDp = 1.0f
                )
                views.setImageViewBitmap(R.id.widget_status_badge_bg, badgeBitmap)
                views.setTextViewText(
                    R.id.widget_status_badge_text,
                    context.getString(
                        if (hudRunning) R.string.widget_status_hud_active
                        else R.string.widget_status_hud_standby
                    )
                )
                views.setTextColor(
                    R.id.widget_status_badge_text,
                    if (hudRunning) WidgetConfigHelper.applyAlpha(palette.tertiaryAccentRgb, 1f)
                    else accentArgb
                )
            } else {
                views.setViewVisibility(R.id.widget_status_badge_container, View.GONE)
            }
        }

        // 3) Extended Live Telemetry Strip (Tall / Expanded tiers when showStatusInfo=true)
        val showInfoStrip = tier.supportsExtendedInfo && prefs.showStatusInfo
        views.setViewVisibility(R.id.widget_info_strip, if (showInfoStrip) View.VISIBLE else View.GONE)
        if (showInfoStrip) {
            views.setTextColor(
                R.id.widget_info_strip,
                WidgetConfigHelper.applyAlpha(palette.secondaryTextRgb, 0.95f)
            )
            views.setTextViewText(
                R.id.widget_info_strip,
                buildTelemetryLine(context, settings, hudRunning)
            )
        }

        // 4) Action Grid (1 / 2 / 3 / 4 single-row OR symmetric 3×2 on EXPANDED_GRID)
        val useTwoRows = tier.supportsTwoRows && visibleActions.size > 4
        val row1Actions = if (useTwoRows) visibleActions.take(3) else visibleActions.take(4)
        val row2Actions = if (useTwoRows) visibleActions.drop(3).take(3) else emptyList()

        val showLabelsNow = prefs.showLabels && (tier != WidgetLayoutTier.MICRO_1X1 || heightDp >= 78)
        val tileCornerDp = (prefs.cornerRadiusDp - 5).coerceIn(8, 22)
        val tileW = (widthDp / row1Actions.size.coerceAtLeast(1)).coerceIn(56, 160)
        val tileH = if (useTwoRows) (heightDp / 3).coerceIn(48, 110) else (heightDp / 2).coerceIn(48, 120)

        ROW1_SLOTS.forEachIndexed { idx, slotIds ->
            val action = row1Actions.getOrNull(idx)
            if (action != null) {
                bindActionSlot(
                    context = context,
                    views = views,
                    slotIds = slotIds,
                    action = action,
                    palette = palette,
                    prefs = prefs,
                    hudRunning = hudRunning,
                    showLabel = showLabelsNow,
                    tileW = tileW,
                    tileH = tileH,
                    tileCornerDp = tileCornerDp
                )
            } else {
                views.setViewVisibility(slotIds.containerId, View.GONE)
            }
        }

        if (useTwoRows && row2Actions.isNotEmpty()) {
            views.setViewVisibility(R.id.widget_row_2, View.VISIBLE)
            ROW2_SLOTS.forEachIndexed { idx, slotIds ->
                val action = row2Actions.getOrNull(idx)
                if (action != null) {
                    bindActionSlot(
                        context = context,
                        views = views,
                        slotIds = slotIds,
                        action = action,
                        palette = palette,
                        prefs = prefs,
                        hudRunning = hudRunning,
                        showLabel = showLabelsNow,
                        tileW = tileW,
                        tileH = tileH,
                        tileCornerDp = tileCornerDp
                    )
                } else {
                    views.setViewVisibility(slotIds.containerId, View.GONE)
                }
            }
        } else {
            views.setViewVisibility(R.id.widget_row_2, View.GONE)
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun bindActionSlot(
        context: Context,
        views: RemoteViews,
        slotIds: SlotViewIds,
        action: WidgetQuickAction,
        palette: WidgetThemePalette,
        prefs: WidgetPreferences,
        hudRunning: Boolean,
        showLabel: Boolean,
        tileW: Int,
        tileH: Int,
        tileCornerDp: Int
    ) {
        views.setViewVisibility(slotIds.containerId, View.VISIBLE)

        val (tileBgRgb, iconRgb) = resolveColorsForAction(action, palette)
        if (prefs.buttonOpacity <= 0.02f) {
            views.setViewVisibility(slotIds.bgId, View.GONE)
        } else {
            val fillArgb = WidgetConfigHelper.applyAlpha(tileBgRgb, prefs.buttonOpacity)
            val borderArgb = if (prefs.showBorder) {
                WidgetConfigHelper.applyAlpha(iconRgb, (prefs.buttonOpacity * 0.55f).coerceIn(0.18f, 0.55f))
            } else {
                null
            }
            val tileBitmap = WidgetSurfaceRenderer.createRoundedSurfaceBitmap(
                widthDp = tileW,
                heightDp = tileH,
                fillArgb = fillArgb,
                strokeArgb = borderArgb,
                cornerRadiusDp = tileCornerDp,
                strokeWidthDp = 1.1f
            )
            views.setViewVisibility(slotIds.bgId, View.VISIBLE)
            views.setImageViewBitmap(slotIds.bgId, tileBitmap)
        }

        val iconArgb = WidgetConfigHelper.applyAlpha(iconRgb, 1f)
        views.setImageViewResource(slotIds.iconId, action.drawableRes)
        views.setInt(slotIds.iconId, "setColorFilter", iconArgb)

        val labelText = when {
            action == WidgetQuickAction.OPEN_HUD && hudRunning ->
                context.getString(R.string.widget_action_hud_active)
            action == WidgetQuickAction.TOGGLE_HUD && hudRunning ->
                "HUD ON"
            else -> action.shortLabel
        }
        views.setViewVisibility(slotIds.labelId, if (showLabel) View.VISIBLE else View.GONE)
        if (showLabel) {
            views.setTextViewText(slotIds.labelId, labelText)
            views.setTextColor(
                slotIds.labelId,
                WidgetConfigHelper.applyAlpha(palette.primaryTextRgb, 0.98f)
            )
        }

        views.setContentDescription(slotIds.containerId, action.label)
        views.setOnClickPendingIntent(slotIds.containerId, pendingIntentForAction(context, action))
    }

    internal fun resolveOrderedActionsForType(
        type: JarvisWidgetType,
        userFavorites: List<WidgetQuickAction>
    ): List<WidgetQuickAction> {
        val base = WidgetConfigHelper.normalizeActions(userFavorites.map { it.id })
        val priorityPrefix = when (type) {
            JarvisWidgetType.QUICK_HUB -> emptyList()
            JarvisWidgetType.VOICE_COMPACT -> listOf(
                WidgetQuickAction.VOICE_CHAT,
                WidgetQuickAction.LIVE_VOICE
            )
            JarvisWidgetType.HUD_COMPACT -> listOf(
                WidgetQuickAction.OPEN_HUD,
                WidgetQuickAction.TOGGLE_HUD
            )
        }
        return (priorityPrefix + base).distinct().take(WIDGET_MAX_ACTIONS)
    }

    private fun resolveColorsForAction(
        action: WidgetQuickAction,
        palette: WidgetThemePalette
    ): Pair<Int, Int> {
        return when (action) {
            WidgetQuickAction.VOICE_CHAT,
            WidgetQuickAction.OPEN_APP -> palette.primaryTileBgRgb to palette.accentRgb

            WidgetQuickAction.LIVE_VOICE,
            WidgetQuickAction.EVERYDAY_TOOLS,
            WidgetQuickAction.SCREEN_SHARE -> palette.secondaryTileBgRgb to palette.secondaryAccentRgb

            WidgetQuickAction.OPEN_HUD,
            WidgetQuickAction.TOGGLE_HUD -> palette.tertiaryTileBgRgb to palette.tertiaryAccentRgb

            else -> palette.neutralTileBgRgb to palette.accentRgb
        }
    }

    private fun buildTelemetryLine(
        context: Context,
        settings: JarvisSettings,
        hudRunning: Boolean
    ): String {
        val engineLabel = when (settings.routingMode) {
            RoutingMode.AUTO -> "Auto"
            RoutingMode.GEMINI -> "Gemini"
            RoutingMode.OLLAMA -> "Ollama"
            RoutingMode.EXTERNAL_API -> "API Externa"
            RoutingMode.OFFLINE -> "Offline"
        }
        val hudLabel = if (hudRunning) "HUD Ativo" else "HUD Espera"
        val battery = runCatching { BatteryStatusMonitor.readSnapshot(context) }.getOrNull()
        val batteryPart = if (battery != null && battery.isKnown) {
            val bolt = if (battery.isCharging) "⚡" else ""
            " • ${battery.levelPercent}%$bolt"
        } else {
            ""
        }
        return "Motor: $engineLabel • $hudLabel$batteryPart"
    }

    private fun loadCurrentSettings(context: Context): JarvisSettings {
        return runCatching {
            val coordinator = JarvisRuntimeCoordinator.getInstance(context.applicationContext)
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1200L) {
                    coordinator.settingsDataStore.settingsFlow.first()
                }
            }
        }.getOrNull() ?: JarvisSettings()
    }

    private fun isHudRunning(context: Context): Boolean {
        return runCatching {
            JarvisRuntimeCoordinator.getInstance(context.applicationContext)
                .floatingHudState.value.isServiceRunning
        }.getOrDefault(false)
    }

    private fun pendingIntentForAction(context: Context, action: WidgetQuickAction): PendingIntent {
        return when (action) {
            WidgetQuickAction.VOICE_CHAT -> voiceChatPendingIntent(context)
            WidgetQuickAction.LIVE_VOICE -> liveVoicePendingIntent(context)
            WidgetQuickAction.OPEN_HUD -> openHudPendingIntent(context)
            WidgetQuickAction.TOGGLE_HUD -> toggleHudPendingIntent(context)
            WidgetQuickAction.EVERYDAY_TOOLS -> everydayToolsPendingIntent(context)
            WidgetQuickAction.SCREEN_SHARE -> screenSharePendingIntent(context)
            WidgetQuickAction.OPEN_APP -> openAppPendingIntent(context)
            else -> quickHardwareActionPendingIntent(context, action)
        }
    }

    private fun configureWidgetPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, JarvisWidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_CONFIGURE_BASE + (appWidgetId % 500),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = JarvisWidgetContract.buildMainActivityIntent(
            context = context,
            action = JarvisWidgetContract.ACTION_WIDGET_OPEN_APP
        )
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun voiceChatPendingIntent(context: Context): PendingIntent {
        val intent = JarvisWidgetContract.buildMainActivityIntent(
            context = context,
            action = JarvisWidgetContract.ACTION_WIDGET_VOICE_CHAT,
            command = WidgetLaunchCommand.VOICE_CHAT
        )
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_VOICE_CHAT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun liveVoicePendingIntent(context: Context): PendingIntent {
        val intent = JarvisWidgetContract.buildMainActivityIntent(
            context = context,
            action = JarvisWidgetContract.ACTION_WIDGET_LIVE_VOICE,
            command = WidgetLaunchCommand.LIVE_VOICE
        )
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_LIVE_VOICE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun everydayToolsPendingIntent(context: Context): PendingIntent {
        val intent = JarvisWidgetContract.buildMainActivityIntent(
            context = context,
            action = JarvisWidgetContract.ACTION_WIDGET_EVERYDAY_TOOLS,
            command = WidgetLaunchCommand.EVERYDAY_TOOLS
        )
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_EVERYDAY_TOOLS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun screenSharePendingIntent(context: Context): PendingIntent {
        val intent = JarvisWidgetContract.buildMainActivityIntent(
            context = context,
            action = JarvisWidgetContract.ACTION_WIDGET_SCREEN_SHARE,
            command = WidgetLaunchCommand.SCREEN_SHARE
        )
        return PendingIntent.getActivity(
            context,
            JarvisWidgetContract.REQ_SCREEN_SHARE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openHudPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, JarvisWidgetActionReceiver::class.java).apply {
            action = JarvisWidgetContract.ACTION_WIDGET_OPEN_HUD
        }
        return PendingIntent.getBroadcast(
            context,
            JarvisWidgetContract.REQ_OPEN_HUD,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun toggleHudPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, JarvisWidgetActionReceiver::class.java).apply {
            action = JarvisWidgetContract.ACTION_WIDGET_TOGGLE_HUD
        }
        return PendingIntent.getBroadcast(
            context,
            JarvisWidgetContract.REQ_TOGGLE_HUD,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun quickHardwareActionPendingIntent(
        context: Context,
        action: WidgetQuickAction
    ): PendingIntent {
        val intent = Intent(context, JarvisWidgetActionReceiver::class.java).apply {
            this.action = JarvisWidgetContract.ACTION_WIDGET_EXEC_QUICK_ACTION
            putExtra(JarvisWidgetContract.EXTRA_WIDGET_QUICK_ACTION_ID, action.id)
        }
        return PendingIntent.getBroadcast(
            context,
            JarvisWidgetContract.requestCodeForAction(action),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
