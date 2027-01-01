package com.example.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Caminho de integração com a versão PC do Jarvis (missão Upd-Friday).
 *
 * Hoje o celular é o servidor da ponte LAN (LocalNetworkTriggerServer +
 * DesktopBridgeSecurityManager, protocolo v2) e o PC é cliente
 * (desktop_bridge/jarvis_desktop_client.py).
 *
 * Esta interface prepara o sentido inverso — o Android como CLIENTE de um
 * servidor Jarvis rodando no PC — para quando a versão desktop existir,
 * sem amarrar o app a uma implementação específica do PC. O contrato de
 * mensagens é o mesmo do desktop_bridge/PROTOCOL.md (v2, com a seção v3
 * de capacidades/sincronização).
 */
data class DesktopPeerInfo(
    val deviceId: String,
    val deviceName: String,
    val host: String,
    val port: Int,
    val protocolVersion: Int = DESKTOP_BRIDGE_PROTOCOL_VERSION,
    val capabilities: List<String> = emptyList(),
    // DECIDIDO 8: canal de vínculo nomeado pelas pontas + travas do pareamento.
    val myDeviceName: String = "",
    /** MAC real do aparelho par, registrado no pareamento; se mudar, reparear. */
    val registeredMacAddress: String = "",
    /** Pin SHA-256 (base64) do certificado autoassinado do PC. */
    val certificatePinSha256: String = ""
) {
    /** Nome do canal de vínculo, ex.: "S23+Dazzlly ↔ MC-Oficina". */
    val linkChannelName: String
        get() = listOf(myDeviceName, deviceName).filter { it.isNotBlank() }
            .joinToString(" ↔ ")
}

data class DesktopCommand(
    val action: String, // prompt | speak | ping | open_url | clipboard | notify | sync_hint | custom
    val payload: JSONObject = JSONObject(),
    val commandId: String = ""
)

data class DesktopCommandResult(
    val success: Boolean,
    val message: String,
    val payload: JSONObject? = null
)

interface DesktopBridgeClient {
    /** Pareia com o PC (challenge + HMAC-SHA256) e guarda o session_token. */
    suspend fun pair(peer: DesktopPeerInfo, pairingToken: String, myDeviceId: String, myDeviceName: String): Result<String>

    suspend fun status(peer: DesktopPeerInfo): Result<JSONObject>

    suspend fun dispatch(peer: DesktopPeerInfo, command: DesktopCommand): Result<DesktopCommandResult>

    /** Puxa sessões/memórias/comandos do PC desde [sinceMs]. */
    suspend fun syncPull(peer: DesktopPeerInfo, sinceMs: Long): Result<JSONObject>

    /** Envia memórias/notas/comandos do celular para o PC. */
    suspend fun syncPush(peer: DesktopPeerInfo, body: JSONObject): Result<JSONObject>

    /** Stream SSE de eventos PC → celular. */
    fun events(peer: DesktopPeerInfo): Flow<DesktopBridgeEvent>
}

/**
 * Implementação HTTP/JSON + SSE do cliente Android, espelhando o protocolo
 * que o servidor do celular já expõe — o PC só precisa implementar as
 * mesmas rotas (ver desktop_bridge/PROTOCOL.md).
 */
class HttpDesktopBridgeClient : DesktopBridgeClient {

    @Volatile
    private var sessionToken: String = ""

    override suspend fun pair(
        peer: DesktopPeerInfo,
        pairingToken: String,
        myDeviceId: String,
        myDeviceName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val challenge = postJson(peer, "/v1/pair/challenge", JSONObject(), auth = false)
            val challengeId = challenge.getString("challenge_id")
            val nonce = challenge.getString("nonce")
            val timestampSec = System.currentTimeMillis() / 1000
            val signature = hmacSha256Hex(
                key = pairingToken,
                message = "$challengeId:$nonce:$myDeviceId:$timestampSec"
            )
            val verifyBody = JSONObject()
                .put("challenge_id", challengeId)
                .put("device_id", myDeviceId)
                .put("device_name", myDeviceName)
                .put("timestamp", timestampSec)
                .put("signature", signature)
                .put("capabilities", org.json.JSONArray(CAPABILITIES))
            val verified = postJson(peer, "/v1/pair/verify", verifyBody, auth = false)
            sessionToken = verified.getString("session_token")
            sessionToken
        }
    }

    override suspend fun status(peer: DesktopPeerInfo): Result<JSONObject> =
        withContext(Dispatchers.IO) { runCatching { getJson(peer, "/v1/status") } }

    override suspend fun dispatch(
        peer: DesktopPeerInfo,
        command: DesktopCommand
    ): Result<DesktopCommandResult> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
                .put("action", command.action)
                .put("payload", command.payload)
            if (command.commandId.isNotBlank()) body.put("command_id", command.commandId)
            val response = postJson(peer, "/v1/commands/dispatch", body, auth = true)
            DesktopCommandResult(
                success = response.optBoolean("success", true),
                message = response.optString("message", "Comando enviado ao PC."),
                payload = response.optJSONObject("payload")
            )
        }
    }

    override suspend fun syncPull(peer: DesktopPeerInfo, sinceMs: Long): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            runCatching { getJson(peer, "/v1/sync/pull?since=$sinceMs") }
        }

    override suspend fun syncPush(peer: DesktopPeerInfo, body: JSONObject): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            runCatching { postJson(peer, "/v1/sync/push", body, auth = true) }
        }

    override fun events(peer: DesktopPeerInfo): Flow<DesktopBridgeEvent> = flow {
        val connection = open(peer, "/v1/events", auth = true).apply {
            setRequestProperty("Accept", "text/event-stream")
            readTimeout = 0
        }
        try {
            BufferedReader(InputStreamReader(connection.inputStream)).use { reader ->
                var eventType = "message"
                var data = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
                        line.startsWith("data:") -> data.append(line.removePrefix("data:").trim())
                        line.isBlank() && data.isNotEmpty() -> {
                            val payload = runCatching { JSONObject(data.toString()) }
                                .getOrElse { JSONObject().put("raw", data.toString()) }
                            emit(
                                DesktopBridgeEvent(
                                    id = payload.optString("id", randomId()),
                                    type = payload.optString("type", eventType),
                                    payload = payload.optJSONObject("payload") ?: payload
                                )
                            )
                            data = StringBuilder()
                            eventType = "message"
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun open(peer: DesktopPeerInfo, path: String, auth: Boolean): HttpURLConnection {
        val url = URL("http://${peer.host}:${peer.port}$path")
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json")
            if (auth && sessionToken.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $sessionToken")
            }
        }
    }

    private fun getJson(peer: DesktopPeerInfo, path: String): JSONObject {
        val connection = open(peer, path, auth = true).apply { requestMethod = "GET" }
        return readJson(connection)
    }

    private fun postJson(
        peer: DesktopPeerInfo,
        path: String,
        body: JSONObject,
        auth: Boolean
    ): JSONObject {
        val connection = open(peer, path, auth).apply {
            requestMethod = "POST"
            doOutput = true
        }
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        return readJson(connection)
    }

    private fun readJson(connection: HttpURLConnection): JSONObject {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        connection.disconnect()
        if (code !in 200..299) error("PC respondeu HTTP $code: $text")
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun randomId(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Capacidades que o Android anuncia ao parear (negociação v3). */
        val CAPABILITIES: List<String> = listOf(
            "prompt", "speak", "notify", "sync", "events_sse",
            "ondevice_llm", "device_tools", "notifications_read"
        )

        fun hmacSha256Hex(key: String, message: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            return mac.doFinal(message.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
