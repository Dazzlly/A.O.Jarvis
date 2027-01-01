package com.example.channels

import kotlinx.coroutines.flow.Flow

/**
 * Arquitetura de canais do A.O.Jarvis (DECIDIDO 8 — Lucas, 2027-01-01).
 * Plano completo: docs/communication-plan.md.
 *
 * - Cada app (Android e desktop) tem seu canal PRINCIPAL próprio com o
 *   usuário; nenhum é o principal do outro.
 * - O VÍNCULO PC↔celular é um canal próprio de ligação, nomeado pelo
 *   dispositivo de cada ponta (ex.: "S23+Dazzlly ↔ MC-Oficina"), por onde
 *   sincronizam histórico, memórias, comandos e eventos.
 * - Canais EXTERNOS (WhatsApp, Instagram, Telegram...) conectam via
 *   MCP/conectores/APIs; o que ainda não der fica com esta estrutura pronta.
 */
enum class JarvisChannelKind { PRINCIPAL, VINCULO, EXTERNO }

enum class JarvisChannelState { DESCONECTADO, CONECTANDO, CONECTADO, AGUARDANDO_SERVIDOR, ERRO }

data class JarvisChannelInfo(
    val id: String,
    val kind: JarvisChannelKind,
    /** Nome exibido; no vínculo, "dispositivoA ↔ dispositivoB". */
    val displayName: String,
    /** Provedor externo (whatsapp/instagram/telegram/mcp/...) ou "" nos internos. */
    val provider: String = "",
    val state: JarvisChannelState = JarvisChannelState.DESCONECTADO,
    /** true quando a estrutura existe mas a conexão depende de passo futuro. */
    val awaitingSetup: Boolean = false
)

/** Evento nomeado com confirmação de recebimento (disciplina de webhook). */
data class JarvisChannelEvent(
    val id: String,
    val type: String,
    val channelId: String,
    val payloadJson: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val requiresAck: Boolean = true
)

interface JarvisChannel {
    val info: JarvisChannelInfo
    suspend fun connect(): Result<Unit>
    suspend fun disconnect()
    suspend fun send(event: JarvisChannelEvent): Result<Unit>
    fun events(): Flow<JarvisChannelEvent>
}

/** Registro central de canais (principal + vínculo + externos). */
object JarvisChannelRegistry {
    private val channels = linkedMapOf<String, JarvisChannel>()

    fun register(channel: JarvisChannel) { channels[channel.info.id] = channel }
    fun unregister(id: String) { channels.remove(id) }
    fun all(): List<JarvisChannel> = channels.values.toList()
    fun byKind(kind: JarvisChannelKind): List<JarvisChannel> =
        channels.values.filter { it.info.kind == kind }
    fun get(id: String): JarvisChannel? = channels[id]

    /** Canais externos previstos; conectar quando MCP/conector/API permitir. */
    val PLANNED_EXTERNAL_PROVIDERS = listOf("whatsapp", "instagram", "telegram", "mcp")
}
