package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.voice.JarvisRuntimeCoordinator

/**
 * Builds and refreshes RemoteViews for all three A.O.Jarvis home screen widgets,
 * reflecting live Floating HUD service state in real time.
 */
object JarvisWidgetUpdater {

    fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = runCatching { AppWidgetManager.getInstance(appContext) }.getOrNull() ?: return
        val hudRunning = runCatching {
            JarvisRuntimeCoordinator.getInstance(appContext).floatingHudState.value.isServiceRunning
        }.getOrDefault(false)

        val hubIds = manager.getAppWidgetIds(
            ComponentName(appContext, JarvisQuickHubWidgetProvider::class.java)
        )
        if (hubIds.isNotEmpty()) {
            updateQuickHubWidgets(appContext, manager, hubIds, hudRunning)
        }

        val voiceIds = manager.getAppWidgetIds(
            ComponentName(appContext, JarvisVoiceWidgetProvider::class.java)
        )
        if (voiceIds.isNotEmpty()) {
            updateVoiceWidgets(appContext, manager, voiceIds)
        }

        val hudIds = manager.getAppWidgetIds(
            ComponentName(appContext, JarvisHudWidgetProvider::class.java)
        )
        if (hudIds.isNotEmpty()) {
            updateHudWidgets(appContext, manager, hudIds, hudRunning)
        }
    }

    fun updateQuickHubWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        hudRunning: Boolean = isHudRunning(context)
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_jarvis_quick_hub).apply {
            setTextViewText(
                R.id.widget_hub_subtitle,
                context.getString(
                    if (hudRunning) R.string.widget_hub_subtitle_hud_active
                    else R.string.widget_hub_subtitle_ready
                )
            )
            setTextViewText(
                R.id.widget_hub_status_badge,
                context.getString(
                    if (hudRunning) R.string.widget_status_hud_active
                    else R.string.widget_status_hud_standby
                )
            )
            setTextViewText(
                R.id.widget_btn_open_hud_label,
                context.getString(
                    if (hudRunning) R.string.widget_action_hud_active
                    else R.string.widget_action_hud
                )
            )

            setOnClickPendingIntent(R.id.widget_hub_header, openAppPendingIntent(context))
            setOnClickPendingIntent(R.id.widget_btn_voice_chat, voiceChatPendingIntent(context))
            setOnClickPendingIntent(R.id.widget_btn_live_voice, liveVoicePendingIntent(context))
            setOnClickPendingIntent(R.id.widget_btn_open_hud, openHudPendingIntent(context))
        }

        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    fun updateVoiceWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_jarvis_voice_compact).apply {
            setOnClickPendingIntent(R.id.widget_voice_main_btn, voiceChatPendingIntent(context))
            setOnClickPendingIntent(R.id.widget_voice_live_btn, liveVoicePendingIntent(context))
        }

        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    fun updateHudWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        hudRunning: Boolean = isHudRunning(context)
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_jarvis_hud_compact).apply {
            setTextViewText(
                R.id.widget_hud_status_text,
                context.getString(
                    if (hudRunning) R.string.widget_hud_pill_subtitle_on
                    else R.string.widget_hud_pill_subtitle_off
                )
            )
            setOnClickPendingIntent(R.id.widget_hud_main_btn, openHudPendingIntent(context))
            setOnClickPendingIntent(R.id.widget_hud_toggle_btn, toggleHudPendingIntent(context))
        }

        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun isHudRunning(context: Context): Boolean {
        return runCatching {
            JarvisRuntimeCoordinator.getInstance(context.applicationContext)
                .floatingHudState.value.isServiceRunning
        }.getOrDefault(false)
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
}
