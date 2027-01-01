package com.example.core

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtMs: Long
)

/**
 * Listener de notificações (Acesso especial > Acessar notificações).
 * Guarda as últimas notificações em memória para a IA resumir/agir.
 * Nada é enviado para fora do aparelho por este serviço.
 */
class JarvisNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // DECIDIDO 12: interruptor + lista de apps permitidos (Privacidade e Segurança).
        if (!PrivacyActionPolicy.notificationAllowed(this, sbn?.packageName.orEmpty())) return
        val notification = sbn?.notification ?: return
        val extras = notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        JarvisNotificationStore.add(
            CapturedNotification(
                packageName = sbn.packageName.orEmpty(),
                title = title,
                text = text,
                postedAtMs = sbn.postTime
            )
        )
    }

    override fun onListenerConnected() {
        JarvisNotificationStore.setConnected(true)
        runCatching {
            activeNotifications?.forEach { onNotificationPosted(it) }
        }
    }

    override fun onListenerDisconnected() {
        JarvisNotificationStore.setConnected(false)
    }
}

object JarvisNotificationStore {
    private const val MAX_ITEMS = 50

    private val _items = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val items: StateFlow<List<CapturedNotification>> = _items.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    fun clear() {
        _items.value = emptyList()
    }

    fun setConnected(value: Boolean) {
        _connected.value = value
    }

    fun add(item: CapturedNotification) {
        _items.value = (listOf(item) + _items.value)
            .distinctBy { Triple(it.packageName, it.title, it.postedAtMs) }
            .take(MAX_ITEMS)
    }

    fun summarizeForPrompt(limit: Int = 10): String {
        val recent = _items.value.take(limit)
        if (recent.isEmpty()) {
            return if (_connected.value) {
                "Nenhuma notificação recente capturada."
            } else {
                "Acesso a notificações não concedido (Configurações > Acesso especial > Acessar notificações)."
            }
        }
        return recent.joinToString("\n") { "- [${it.packageName}] ${it.title}: ${it.text}" }
    }
}
