package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

enum class JarvisWidgetType(
    val id: String,
    val title: String,
    val sizeBadge: String,
    val description: String,
    val defaultWidthDp: Int,
    val defaultHeightDp: Int
) {
    QUICK_HUB(
        id = "quick_hub",
        title = "Central Adaptativa (Favoritos + Info)",
        sizeBadge = "1×1 → 4×3",
        description = "Redimensionável: adapta de 1 até 6 botões favoritos, cabeçalho e status ao vivo conforme a proporção.",
        defaultWidthDp = 280,
        defaultHeightDp = 132
    ),
    VOICE_COMPACT(
        id = "voice_compact",
        title = "Chat de Voz Rápido",
        sizeBadge = "1×1 → 4×3",
        description = "Prioriza Chat de Voz e Gemini Live; ao redimensionar, expande automaticamente para seus favoritos.",
        defaultWidthDp = 210,
        defaultHeightDp = 64
    ),
    HUD_COMPACT(
        id = "hud_compact",
        title = "Atalho HUD Flutuante",
        sizeBadge = "1×1 → 4×3",
        description = "Prioriza Abrir e Ligar/Desligar HUD; ao redimensionar, exibe status e seus controles rápidos.",
        defaultWidthDp = 210,
        defaultHeightDp = 64
    )
}

enum class WidgetLaunchCommand {
    VOICE_CHAT,
    LIVE_VOICE,
    OPEN_HUD,
    EVERYDAY_TOOLS,
    SCREEN_SHARE
}

data class WidgetPinResult(
    val supported: Boolean,
    val requested: Boolean,
    val message: String
)

/**
 * Pure contract and intent routing helpers for A.O.Jarvis home screen widgets.
 */
object JarvisWidgetContract {
    const val ACTION_WIDGET_OPEN_APP = "com.example.widget.ACTION_WIDGET_OPEN_APP"
    const val ACTION_WIDGET_VOICE_CHAT = "com.example.widget.ACTION_WIDGET_VOICE_CHAT"
    const val ACTION_WIDGET_LIVE_VOICE = "com.example.widget.ACTION_WIDGET_LIVE_VOICE"
    const val ACTION_WIDGET_OPEN_HUD = "com.example.widget.ACTION_WIDGET_OPEN_HUD"
    const val ACTION_WIDGET_TOGGLE_HUD = "com.example.widget.ACTION_WIDGET_TOGGLE_HUD"
    const val ACTION_WIDGET_EVERYDAY_TOOLS = "com.example.widget.ACTION_WIDGET_EVERYDAY_TOOLS"
    const val ACTION_WIDGET_SCREEN_SHARE = "com.example.widget.ACTION_WIDGET_SCREEN_SHARE"
    const val ACTION_WIDGET_EXEC_QUICK_ACTION = "com.example.widget.ACTION_WIDGET_EXEC_QUICK_ACTION"

    const val EXTRA_WIDGET_COMMAND = "extra_jarvis_widget_command"
    const val EXTRA_WIDGET_QUICK_ACTION_ID = "extra_jarvis_widget_quick_action_id"

    const val REQ_OPEN_APP = 7101
    const val REQ_VOICE_CHAT = 7102
    const val REQ_LIVE_VOICE = 7103
    const val REQ_OPEN_HUD = 7104
    const val REQ_TOGGLE_HUD = 7105
    const val REQ_EVERYDAY_TOOLS = 7106
    const val REQ_SCREEN_SHARE = 7107
    const val REQ_CONFIGURE_BASE = 7200
    const val REQ_QUICK_ACTION_BASE = 7300

    fun requestCodeForAction(action: WidgetQuickAction): Int =
        REQ_QUICK_ACTION_BASE + action.ordinal

    fun resolveLaunchCommand(action: String?, extraCommand: String? = null): WidgetLaunchCommand? {
        return when (action) {
            ACTION_WIDGET_VOICE_CHAT -> WidgetLaunchCommand.VOICE_CHAT
            ACTION_WIDGET_LIVE_VOICE -> WidgetLaunchCommand.LIVE_VOICE
            ACTION_WIDGET_OPEN_HUD -> WidgetLaunchCommand.OPEN_HUD
            ACTION_WIDGET_EVERYDAY_TOOLS -> WidgetLaunchCommand.EVERYDAY_TOOLS
            ACTION_WIDGET_SCREEN_SHARE -> WidgetLaunchCommand.SCREEN_SHARE
            else -> when (extraCommand?.uppercase()) {
                WidgetLaunchCommand.VOICE_CHAT.name -> WidgetLaunchCommand.VOICE_CHAT
                WidgetLaunchCommand.LIVE_VOICE.name -> WidgetLaunchCommand.LIVE_VOICE
                WidgetLaunchCommand.OPEN_HUD.name -> WidgetLaunchCommand.OPEN_HUD
                WidgetLaunchCommand.EVERYDAY_TOOLS.name -> WidgetLaunchCommand.EVERYDAY_TOOLS
                WidgetLaunchCommand.SCREEN_SHARE.name -> WidgetLaunchCommand.SCREEN_SHARE
                else -> null
            }
        }
    }

    fun providerClassFor(type: JarvisWidgetType): Class<*> = when (type) {
        JarvisWidgetType.QUICK_HUB -> JarvisQuickHubWidgetProvider::class.java
        JarvisWidgetType.VOICE_COMPACT -> JarvisVoiceWidgetProvider::class.java
        JarvisWidgetType.HUD_COMPACT -> JarvisHudWidgetProvider::class.java
    }

    fun buildMainActivityIntent(
        context: Context,
        action: String,
        command: WidgetLaunchCommand? = null
    ): Intent {
        return Intent(context, com.example.MainActivity::class.java).apply {
            this.action = action
            if (command != null) {
                putExtra(EXTRA_WIDGET_COMMAND, command.name)
            }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }
}

/**
 * Uses Android's official AppWidgetManager.requestPinAppWidget (API 26+) so users can pin
 * any A.O.Jarvis widget directly from inside the app settings.
 */
object JarvisWidgetPinHelper {

    fun isPinningSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
        }.getOrDefault(false)
    }

    fun requestPinWidget(context: Context, type: JarvisWidgetType): WidgetPinResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return WidgetPinResult(
                supported = false,
                requested = false,
                message = "Neste Android, segure a tela inicial > Widgets > A.O.Jarvis para adicionar \"${type.title}\"."
            )
        }
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) {
            return WidgetPinResult(
                supported = false,
                requested = false,
                message = "Seu launcher não suporta fixação direta. Segure a tela inicial > Widgets > A.O.Jarvis."
            )
        }
        val provider = ComponentName(context, JarvisWidgetContract.providerClassFor(type))
        val requested = runCatching {
            manager.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)

        return if (requested) {
            WidgetPinResult(
                supported = true,
                requested = true,
                message = "Solicitação enviada! Confirme na tela do Android para fixar \"${type.title}\"."
            )
        } else {
            WidgetPinResult(
                supported = true,
                requested = false,
                message = "Não foi possível fixar automaticamente. Adicione via Tela Inicial > Widgets > A.O.Jarvis."
            )
        }
    }
}
