package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.overlay.JarvisFloatingHudService
import com.example.voice.JarvisRuntimeCoordinator

private const val WIDGET_RECEIVER_TAG = "JarvisWidgetReceiver"

/**
 * Handles direct HUD launch, HUD toggle, and hardware quick actions (Torch, Wi-Fi, Bluetooth,
 * Volume, Mute, Brightness, DND, Home, Settings) from home screen widgets without forcing the
 * full app open.
 */
class JarvisWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            JarvisWidgetContract.ACTION_WIDGET_OPEN_HUD -> {
                if (!Settings.canDrawOverlays(appContext)) {
                    launchMainForHudFallback(appContext)
                    return
                }
                startHudServiceOrFallback(appContext, JarvisFloatingHudService.ACTION_EXPAND)
            }

            JarvisWidgetContract.ACTION_WIDGET_TOGGLE_HUD -> {
                val coordinator = JarvisRuntimeCoordinator.getInstance(appContext)
                val isRunning = coordinator.floatingHudState.value.isServiceRunning
                if (isRunning) {
                    val stopIntent = Intent(appContext, JarvisFloatingHudService::class.java).apply {
                        this.action = JarvisFloatingHudService.ACTION_STOP
                    }
                    runCatching { appContext.startService(stopIntent) }
                        .onFailure { Log.w(WIDGET_RECEIVER_TAG, "Failed to stop HUD from widget: ${it.message}") }
                    JarvisWidgetUpdater.refreshAllWidgets(appContext)
                } else {
                    if (!Settings.canDrawOverlays(appContext)) {
                        launchMainForHudFallback(appContext)
                        return
                    }
                    startHudServiceOrFallback(appContext, JarvisFloatingHudService.ACTION_EXPAND)
                }
            }

            JarvisWidgetContract.ACTION_WIDGET_EXEC_QUICK_ACTION -> {
                val actionId = intent.getStringExtra(JarvisWidgetContract.EXTRA_WIDGET_QUICK_ACTION_ID) ?: return
                val quickAction = WidgetQuickAction.fromId(actionId) ?: return
                val hudAction = quickAction.linkedHudAction ?: return

                val coordinator = JarvisRuntimeCoordinator.getInstance(appContext)
                val result = runCatching {
                    coordinator.executeHudQuickAction(appContext, hudAction)
                }.onFailure { err ->
                    Log.w(WIDGET_RECEIVER_TAG, "Widget quick action ${quickAction.id} failed: ${err.message}")
                }.getOrNull()

                if (result != null && result.message.isNotBlank()) {
                    runCatching {
                        Toast.makeText(appContext, result.message, Toast.LENGTH_SHORT).show()
                    }
                }
                JarvisWidgetUpdater.refreshAllWidgets(appContext)
            }
        }
    }

    private fun startHudServiceOrFallback(appContext: Context, serviceAction: String) {
        val hudIntent = Intent(appContext, JarvisFloatingHudService::class.java).apply {
            action = serviceAction
        }
        val started = runCatching {
            ContextCompat.startForegroundService(appContext, hudIntent)
            true
        }.onFailure { err ->
            Log.w(WIDGET_RECEIVER_TAG, "Direct FGS HUD launch blocked (${err.message}); falling back to MainActivity")
        }.getOrDefault(false)

        if (!started) {
            launchMainForHudFallback(appContext)
        } else {
            JarvisWidgetUpdater.refreshAllWidgets(appContext)
        }
    }

    private fun launchMainForHudFallback(appContext: Context) {
        val fallbackIntent = JarvisWidgetContract.buildMainActivityIntent(
            context = appContext,
            action = JarvisWidgetContract.ACTION_WIDGET_OPEN_HUD,
            command = WidgetLaunchCommand.OPEN_HUD
        )
        runCatching { appContext.startActivity(fallbackIntent) }
            .onFailure { Log.e(WIDGET_RECEIVER_TAG, "Fallback launch to MainActivity failed", it) }
    }
}
