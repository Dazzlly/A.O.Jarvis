package com.example.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Esqueleto do cliente do canal de VÍNCULO PC↔celular (DECIDIDO 8):
 * WebSocket sobre TLS (WSS) com pinning do certificado autoassinado do PC,
 * atrás da interface [DesktopBridgeClient] existente.
 *
 * ESTADO HONESTO: aguardando o servidor PC (versão desktop). Sem servidor,
 * nada aqui finge conexão — [connectLink] retorna falha explicando isso.
 * HTTPS segue para sincronização pesada (HttpDesktopBridgeClient, a migrar
 * para TLS com o mesmo pinning quando o servidor PC existir).
 */
class WssDesktopBridgeClient(
    private val httpFallback: DesktopBridgeClient = HttpDesktopBridgeClient()
) : DesktopBridgeClient by httpFallback {

    @Volatile private var socket: WebSocket? = null
    @Volatile var linkState: String = "desconectado"
        private set

    /**
     * Abre o WSS do vínculo. Exige o pin SHA-256 do certificado do PC,
     * fixado no pareamento (código visual + HMAC + MAC real registrado).
     * Se o MAC apresentado mudar, o pareamento deve ser refeito — a
     * verificação acontece no servidor e na tela de pareamento.
     */
    fun connectLink(peer: DesktopPeerInfo, sessionToken: String): Result<Unit> {
        val pin = peer.certificatePinSha256
        if (pin.isBlank()) {
            return Result.failure(IllegalStateException(
                "Sem pin de certificado: pareie primeiro (código visual + HMAC). " +
                "Servidor PC ainda não existe — aguardando a versão desktop."))
        }
        val client = OkHttpClient.Builder()
            .certificatePinner(
                CertificatePinner.Builder().add(peer.host, "sha256/$pin").build())
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url("wss://${peer.host}:${peer.port}/v1/link")
            .header("Authorization", "Bearer $sessionToken")
            .header("X-Jarvis-Link", "${peer.myDeviceName} ↔ ${peer.deviceName}")
            .build()
        linkState = "conectando"
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                linkState = "conectado"
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Reconexão com backoff + fila idempotente: implementar junto
                // do servidor PC; por ora registra o estado, sem fingir.
                linkState = "erro: ${t.message}"
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                linkState = "desconectado"
            }
        })
        return Result.success(Unit)
    }

    fun disconnectLink() {
        socket?.close(1000, "fechado pelo usuário")
        socket = null
        linkState = "desconectado"
    }

    /** Eventos do vínculo; vazio até o servidor PC existir. */
    override fun events(peer: DesktopPeerInfo): Flow<DesktopBridgeEvent> = emptyFlow()
}
