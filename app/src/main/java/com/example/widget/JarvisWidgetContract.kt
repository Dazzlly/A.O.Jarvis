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
    val description: String
) {
    QUICK_HUB(
        id = "quick_hub",
        title = "Central Rápida (Voz + Live + HUD)",
        sizeBadge = "4×2",
        description = "Painel completo com botões diretos para Chat de Voz, Gemini Live e HUD Flutuante."
    ),
    VOICE_COMPACT(
        id = "voice_compact",
        title = "Chat de Voz Rápido",
        sizeBadge = "3×1",
        description = "Barra compacta para começar a falar com o Jarvis ou abrir o Gemini Live em 1 toque."
    ),
    HUD_COMPACT(
        id = "hud_compact",
        title = "Atalho HUD Flutuante",
        sizeBadge = "3×1",
        description = "Abre, expande ou liga/desliga o HUD AssistiveTouch do Jarvis direto da tela inicial."
    )
}

enum class WidgetLaunchCommand {
    VOICE_CHAT,
    LIVE_VOICE,
    OPEN_HUD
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

    const val EXTRA_WIDGET_COMMAND = "extra_jarvis_widget_command"

    const val REQ_OPEN_APP = 7101
    const val REQ_VOICE_CHAT = 7102
    const val REQ_LIVE_VOICE = 7103
    const val REQ_OPEN_HUD = 7104
    const val REQ_TOGGLE_HUD = 7105

    fun resolveLaunchCommand(action: String?, extraCommand: String? = null): WidgetLaunchCommand? {
        return when (action) {
            ACTION_WIDGET_VOICE_CHAT -> WidgetLaunchCommand.VOICE_CHAT
            ACTION_WIDGET_LIVE_VOICE -> WidgetLaunchCommand.LIVE_VOICE
            ACTION_WIDGET_OPEN_HUD -> WidgetLaunchCommand.OPEN_HUD
            else -> when (extraCommand?.uppercase()) {
                WidgetLaunchCommand.VOICE_CHAT.name -> WidgetLaunchCommand.VOICE_CHAT
                WidgetLaunchCommand.LIVE_VOICE.name -> WidgetLaunchCommand.LIVE_VOICE
                WidgetLaunchCommand.OPEN_HUD.name -> WidgetLaunchCommand.OPEN_HUD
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
