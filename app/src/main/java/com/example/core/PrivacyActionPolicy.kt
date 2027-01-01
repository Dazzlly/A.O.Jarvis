package com.example.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * DECIDIDO 12 (Lucas, 2027-01-01): confirmação configurável por tipo de ação
 * na aba Privacidade e Segurança — sempre perguntar / permitir direto /
 * negar — com histórico auditável e sugestão negociável de liberação após
 * acertos confirmados. Interruptores separados de wake word e de leitura de
 * notificações; pausa temporária do microfone; apps permitidos p/ notificações.
 */

enum class ActionKind(val label: String, val description: String) {
    SEND_MESSAGE("Enviar mensagem", "SMS e WhatsApp preparados pela IA"),
    CALL("Ligar", "Abrir discador / ligar para contato ou número"),
    DELETE_DATA("Apagar dados", "Excluir conversas, memórias, chaves e automações"),
    SHELL("Comando shell/root", "Executar comando no aparelho"),
    LOCK_SCREEN("Bloquear tela", "Bloqueio via administrador do aparelho"),
    AUTOMATION("Automação externa", "Tasker e disparos para fora do app")
}

enum class ConfirmationMode(val label: String) {
    ASK("Sempre perguntar"),
    ALLOW("Permitir direto"),
    DENY("Negar")
}

data class AuditEntry(
    val timestampMs: Long,
    val kind: String,
    val detail: String,
    val result: String
)

data class PendingAction(
    val kind: ActionKind,
    val detail: String,
    val requestedAtMs: Long = System.currentTimeMillis()
)

object PrivacyActionPolicy {
    private const val PREFS = "privacy_action_policy"
    const val SUGGEST_AFTER_CONFIRMED = 5
    private const val MAX_AUDIT = 200

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _pending = MutableStateFlow<PendingAction?>(null)
    val pending: StateFlow<PendingAction?> = _pending.asStateFlow()

    private var pendingBlock: (suspend () -> String)? = null

    private val _audit = MutableStateFlow<List<AuditEntry>>(emptyList())
    val audit: StateFlow<List<AuditEntry>> = _audit.asStateFlow()

    private val _revision = MutableStateFlow(0)
    /** Sobe a cada mudança de configuração, para a UI reler as preferências. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun bump() { _revision.value += 1 }

    // ---- Matriz de confirmação -------------------------------------------

    fun modeFor(context: Context, kind: ActionKind): ConfirmationMode {
        val raw = prefs(context).getString("mode_${kind.name}", null)
        return ConfirmationMode.entries.firstOrNull { it.name == raw } ?: ConfirmationMode.ASK
    }

    fun setMode(context: Context, kind: ActionKind, mode: ConfirmationMode) {
        prefs(context).edit()
            .putString("mode_${kind.name}", mode.name)
            .putBoolean("suggest_dismissed_${kind.name}", false)
            .apply()
        bump()
    }

    fun confirmedCount(context: Context, kind: ActionKind): Int =
        prefs(context).getInt("confirmed_${kind.name}", 0)

    /** Sugestão negociável: nunca libera sozinho, só sugere após acertos. */
    fun shouldSuggestAllow(context: Context, kind: ActionKind): Boolean =
        modeFor(context, kind) == ConfirmationMode.ASK &&
            confirmedCount(context, kind) >= SUGGEST_AFTER_CONFIRMED &&
            !prefs(context).getBoolean("suggest_dismissed_${kind.name}", false)

    fun dismissSuggestion(context: Context, kind: ActionKind) {
        prefs(context).edit().putBoolean("suggest_dismissed_${kind.name}", true).apply()
        bump()
    }

    // ---- Interruptores ----------------------------------------------------

    fun notificationReadingEnabled(context: Context): Boolean =
        prefs(context).getBoolean("notification_reading_enabled", true)

    fun setNotificationReadingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("notification_reading_enabled", enabled).apply()
        if (!enabled) JarvisNotificationStore.clear()
        bump()
    }

    /**
     * null = todos os apps (nunca configurado / "ativar tudo").
     * Conjunto explícito, mesmo vazio ("desativar tudo"), = só aqueles apps.
     * Cada app também pode ser ligado/desligado individualmente.
     */
    fun allowedNotificationApps(context: Context): Set<String>? {
        val prefs = prefs(context)
        if (!prefs.contains("notification_allowed_apps")) return null
        return prefs.getStringSet("notification_allowed_apps", emptySet()) ?: emptySet()
    }

    fun allowAllNotificationApps(context: Context) {
        prefs(context).edit().remove("notification_allowed_apps").apply()
        bump()
    }

    fun denyAllNotificationApps(context: Context) {
        prefs(context).edit()
            .putStringSet("notification_allowed_apps", emptySet())
            .apply()
        bump()
    }

    fun setNotificationAppAllowed(
        context: Context,
        packageName: String,
        allowed: Boolean,
        knownPackages: Collection<String>
    ) {
        val current = allowedNotificationApps(context) ?: knownPackages.toSet()
        setAllowedNotificationApps(
            context,
            if (allowed) current + packageName else current - packageName
        )
    }

    fun setAllowedNotificationApps(context: Context, apps: Set<String>) {
        prefs(context).edit().putStringSet("notification_allowed_apps", apps).apply()
        bump()
    }

    fun notificationAllowed(context: Context, packageName: String): Boolean {
        if (!notificationReadingEnabled(context)) return false
        val allowed = allowedNotificationApps(context) ?: return true
        return packageName in allowed
    }

    /** Pausa temporária do microfone ("silêncio por 1h"). */
    fun micPausedUntilMs(context: Context): Long =
        prefs(context).getLong("mic_paused_until_ms", 0L)

    fun isMicPaused(context: Context): Boolean =
        System.currentTimeMillis() < micPausedUntilMs(context)

    fun pauseMic(context: Context, durationMs: Long) {
        prefs(context).edit()
            .putLong("mic_paused_until_ms", System.currentTimeMillis() + durationMs)
            .apply()
        bump()
    }

    fun resumeMic(context: Context) {
        prefs(context).edit().putLong("mic_paused_until_ms", 0L).apply()
        bump()
    }

    // ---- Histórico auditável ----------------------------------------------

    private fun auditFile(context: Context) =
        File(context.applicationContext.filesDir, "privacy_audit_log.json")

    fun recordAudit(context: Context, kind: String, detail: String, result: String) {
        val entry = AuditEntry(System.currentTimeMillis(), kind, detail, result)
        _audit.value = (listOf(entry) + _audit.value).take(MAX_AUDIT)
        scope.launch {
            runCatching {
                val array = JSONArray()
                _audit.value.forEach {
                    array.put(
                        JSONObject()
                            .put("ts", it.timestampMs)
                            .put("kind", it.kind)
                            .put("detail", it.detail)
                            .put("result", it.result)
                    )
                }
                auditFile(context).writeText(array.toString())
            }
        }
    }

    fun loadAudit(context: Context) {
        scope.launch {
            runCatching {
                val file = auditFile(context)
                if (!file.exists()) return@runCatching
                val array = JSONArray(file.readText())
                _audit.value = (0 until array.length()).map { i ->
                    val obj = array.getJSONObject(i)
                    AuditEntry(
                        timestampMs = obj.optLong("ts"),
                        kind = obj.optString("kind"),
                        detail = obj.optString("detail"),
                        result = obj.optString("result")
                    )
                }
            }
        }
    }

    fun clearAudit(context: Context) {
        _audit.value = emptyList()
        scope.launch { runCatching { auditFile(context).delete() } }
    }

    // ---- Portão de ação ----------------------------------------------------

    /**
     * Aplica a matriz antes de uma ação externa/destrutiva.
     * ALLOW executa; DENY bloqueia; ASK guarda a ação como pendente para o
     * usuário confirmar na aba Privacidade e Segurança (nunca executa sem ele).
     */
    suspend fun gate(
        context: Context,
        kind: ActionKind,
        detail: String,
        block: suspend () -> String
    ): String = when (modeFor(context, kind)) {
        ConfirmationMode.ALLOW -> {
            val result = runCatching { block() }.getOrElse { "Falha: ${it.message}" }
            recordAudit(context, kind.label, detail, result)
            result
        }
        ConfirmationMode.DENY -> {
            val result = "Bloqueado pela sua configuração de Privacidade e Segurança (${kind.label}: negar)."
            recordAudit(context, kind.label, detail, result)
            result
        }
        ConfirmationMode.ASK -> {
            pendingBlock = block
            _pending.value = PendingAction(kind, detail)
            recordAudit(context, kind.label, detail, "Aguardando confirmação do usuário.")
            "Confirmação pendente: abra Privacidade e Segurança para confirmar ou cancelar " +
                "(${kind.label} — $detail)."
        }
    }

    /** Versão síncrona do portão, para ferramentas que devolvem String. */
    fun gateSync(
        context: Context,
        kind: ActionKind,
        detail: String,
        block: () -> String
    ): String = when (modeFor(context, kind)) {
        ConfirmationMode.ALLOW -> {
            val result = runCatching { block() }.getOrElse { "Falha: ${it.message}" }
            recordAudit(context, kind.label, detail, result)
            result
        }
        ConfirmationMode.DENY -> {
            val result = "Bloqueado pela sua configuração de Privacidade e Segurança (${kind.label}: negar)."
            recordAudit(context, kind.label, detail, result)
            result
        }
        ConfirmationMode.ASK -> {
            pendingBlock = { block() }
            _pending.value = PendingAction(kind, detail)
            recordAudit(context, kind.label, detail, "Aguardando confirmação do usuário.")
            "Confirmação pendente: abra Privacidade e Segurança para confirmar ou cancelar " +
                "(${kind.label} — $detail)."
        }
    }

    /** Usuário confirmou a ação pendente na tela. */
    fun confirmPending(context: Context) {
        val action = _pending.value ?: return
        val block = pendingBlock ?: return
        _pending.value = null
        pendingBlock = null
        scope.launch {
            val result = runCatching { block() }.getOrElse { "Falha: ${it.message}" }
            val count = confirmedCount(context, action.kind) + 1
            prefs(context).edit().putInt("confirmed_${action.kind.name}", count).apply()
            recordAudit(context, action.kind.label, action.detail, "Confirmado pelo usuário. $result")
            bump()
        }
    }

    fun cancelPending(context: Context) {
        val action = _pending.value ?: return
        _pending.value = null
        pendingBlock = null
        recordAudit(context, action.kind.label, action.detail, "Cancelado pelo usuário.")
        bump()
    }
}
