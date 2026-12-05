package com.example.voice

import android.util.Log
import com.example.data.RoutingMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "LocalNetworkTriggerSrv"
private const val SOCKET_TIMEOUT_MS = 10_000
private const val MAX_HEADER_BYTES = 8_192
private const val MAX_TRIGGER_BODY_BYTES = 16_384
private const val MAX_SYNC_BODY_BYTES = 131_072 // 128 KB max sync batch
private const val MAX_PROMPT_LENGTH = 2_000
private const val MAX_SSE_SUBSCRIBERS = 4
private const val SSE_HEARTBEAT_INTERVAL_MS = 15_000L

data class LanServerState(
    val isRunning: Boolean = false,
    val port: Int = 8765,
    val localIp: String? = null,
    val triggerCount: Int = 0,
    val lastTriggerPreview: String? = null,
    val lastTriggerAt: Long = 0L,
    val errorMessage: String? = null,
    val protocolVersion: Int = DESKTOP_BRIDGE_PROTOCOL_VERSION,
    val pairedDesktopCount: Int = 0,
    val pairedDesktopNames: List<String> = emptyList(),
    val sseSubscriberCount: Int = 0,
    val pendingOutboxCount: Int = 0,
    val mdnsActive: Boolean = false,
    val mdnsServiceName: String? = null
) {
    val baseUrl: String
        get() = "http://${localIp ?: "<ip-do-android>"}:$port"

    val endpointUrl: String
        get() = "$baseUrl/trigger"

    val eventsUrl: String
        get() = "$baseUrl/v1/events"

    val whatsAppWebhookUrl: String
        get() = "$baseUrl/webhooks/meta/whatsapp"

    val flowWebhookUrl: String
        get() = "$baseUrl/v1/automations/webhook"
}

data class LanTriggerRequest(
    val action: String, // "prompt", "speak", "pause", "resume", "new_session", "ping"
    val prompt: String = "",
    val speak: Boolean = true,
    val routingOverride: RoutingMode? = null,
    val senderDeviceId: String? = null
)

data class LanTriggerResponse(
    val statusCode: Int,
    val body: JSONObject
)

/**
 * Servidor interno de rede local (HTTP/1.1 + SSE + Pareamento HMAC-SHA256) do A.O.Jarvis.
 *
 * Permite conexão estável, autenticada e unilateral/bidirecional entre um Jarvis de
 * Desktop/Notebook (Python, Node.js, Go, Rust, etc.) e o celular na rede Wi-Fi/LAN:
 *
 * - Pareamento seguro por desafio/resposta HMAC-SHA256 (`POST /v1/pair/challenge` -> `POST /v1/pair/verify`)
 *   emitindo `session_token` único por dispositivo, além de compatibilidade com `X-Jarvis-Token`.
 * - Canal persistente Server-Sent Events (`GET /v1/events`) com heartbeats de 15s para entrega
 *   imediata de comandos unilaterais Celular -> PC e eventos de voz/sync sem precisar abrir firewall no PC.
 * - Comandos unilaterais PC -> Celular (`POST /v1/commands/dispatch` e `POST /trigger`).
 * - Comandos unilaterais Celular -> PC via Outbox (`GET /v1/commands/outbox`, `POST /v1/commands/ack`).
 * - Sincronização de conversas, memórias e comandos (`GET /v1/sync/pull`, `POST /v1/sync/push`).
 * - Proteções: comparação em tempo constante, rate-limiting por IP (HTTP 429), limites de payload,
 *   validação estrita de callback RFC1918 (anti-SSRF) e ausência de CORS curinga.
 */
class LocalNetworkTriggerServer(
    private val onStatusRequested: suspend () -> JSONObject,
    private val onTriggerReceived: suspend (LanTriggerRequest) -> LanTriggerResponse,
    private val onSyncPullRequested: suspend (sinceMs: Long) -> JSONObject = { JSONObject() },
    private val onSyncPushReceived: suspend (JSONObject, String?) -> LanTriggerResponse = { _, _ ->
        LanTriggerResponse(200, JSONObject().put("status", "ok"))
    },
    private val onMetaWebhookVerify: (verifyToken: String?) -> Boolean = { false },
    private val onMetaWebhookEvent: suspend (rawJson: String) -> Int = { 0 },
    private val onAutomationWebhookTrigger: suspend (filterTag: String, rawJson: String) -> Int = { _, _ -> 0 },
    val securityManager: DesktopBridgeSecurityManager = DesktopBridgeSecurityManager()
) {
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var acceptJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private val activeSseCount = AtomicInteger(0)

    @Volatile
    private var activeToken: String = ""

    private val _state = MutableStateFlow(LanServerState())
    val state: StateFlow<LanServerState> = _state.asStateFlow()

    fun start(port: Int, token: String, localIp: String?) {
        val safePort = port.coerceIn(1024, 65535)
        if (token.isBlank()) {
            _state.update {
                it.copy(
                    isRunning = false,
                    port = safePort,
                    localIp = localIp,
                    errorMessage = "Token LAN não configurado. Regenere o token em Motores."
                )
            }
            return
        }

        // If already running on the same port, refresh token (revoke old paired sessions if rotated) & IP
        if (_state.value.isRunning && _state.value.port == safePort && serverSocket?.isClosed == false) {
            if (activeToken != token) {
                activeToken = token
                securityManager.revokeAllSessions()
                syncBridgeCounters()
            }
            _state.update { it.copy(localIp = localIp, errorMessage = null) }
            return
        }

        stop()
        activeToken = token

        acceptJob = serverScope.launch {
            try {
                val socket = ServerSocket(safePort, 16, InetAddress.getByName("0.0.0.0"))
                serverSocket = socket
                _state.update {
                    it.copy(
                        isRunning = true,
                        port = safePort,
                        localIp = localIp,
                        errorMessage = null
                    )
                }
                syncBridgeCounters()
                Log.i(TAG, "LAN Desktop Bridge v$DESKTOP_BRIDGE_PROTOCOL_VERSION listening on port $safePort")

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    launch { handleClient(client) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "LAN server error on port $safePort: ${e.message}")
                _state.update {
                    it.copy(
                        isRunning = false,
                        port = safePort,
                        localIp = localIp,
                        errorMessage = "Erro ao abrir porta LAN $safePort: ${e.localizedMessage ?: "porta ocupada"}"
                    )
                }
            }
        }
    }

    fun updateLocalIp(localIp: String?) {
        _state.update { it.copy(localIp = localIp) }
    }

    fun updateMdnsStatus(active: Boolean, serviceName: String?) {
        _state.update { it.copy(mdnsActive = active, mdnsServiceName = serviceName) }
    }

    /**
     * Enfileira um comando unilateral do celular Android para o(s) Desktop(s) Jarvis pareados
     * e o transmite instantaneamente pelo canal SSE `/v1/events`.
     */
    fun enqueueCommandForDesktop(
        action: String,
        payload: JSONObject,
        targetDeviceId: String? = null,
        source: String = "android"
    ): DesktopOutboxCommand {
        val cmd = securityManager.enqueueCommandForDesktop(
            action = action,
            payload = payload,
            targetDeviceId = targetDeviceId,
            source = source
        )
        syncBridgeCounters()
        return cmd
    }

    fun publishRealtimeEvent(type: String, payload: JSONObject) {
        securityManager.emitEvent(type, payload)
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeSseCount.set(0)
        _state.update {
            it.copy(
                isRunning = false,
                sseSubscriberCount = 0,
                mdnsActive = false,
                mdnsServiceName = null
            )
        }
    }

    fun destroy() {
        stop()
        serverScope.cancel()
    }

    private fun syncBridgeCounters() {
        val peers = securityManager.listPeers()
        _state.update {
            it.copy(
                pairedDesktopCount = peers.size,
                pairedDesktopNames = peers.map { peer -> peer.deviceName },
                sseSubscriberCount = activeSseCount.get().coerceAtLeast(0),
                pendingOutboxCount = securityManager.pendingOutboxCount()
            )
        }
    }

    private suspend fun handleClient(socket: Socket) {
        val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
        socket.use { client ->
            client.soTimeout = SOCKET_TIMEOUT_MS
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: run {
                writeJsonResponse(output, 400, JSONObject().put("error", "Requisição HTTP inválida"))
                return
            }

            val headerText = String(headerBytes, StandardCharsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().trim()
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                writeJsonResponse(output, 400, JSONObject().put("error", "Linha de requisição malformada"))
                return
            }

            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val path = rawTarget.substringBefore("?")
            val queryParams = parseQueryParams(rawTarget.substringAfter("?", ""))

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size.coerceAtMost(48)) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase()
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            // 1) Minimal public health endpoint (zero sensitive data)
            if (method == "GET" && path == "/health") {
                writeJsonResponse(
                    output,
                    200,
                    JSONObject()
                        .put("status", "ok")
                        .put("service", "aojarvis")
                        .put("protocol_version", DESKTOP_BRIDGE_PROTOCOL_VERSION)
                        .put("mdns_type", DESKTOP_BRIDGE_MDNS_TYPE)
                        .put("auth_methods", JSONArray().put("hmac-sha256-session").put("x-jarvis-token"))
                )
                return
            }

            // 1B) Official Meta WhatsApp Cloud API Webhook verification (GET) & event ingestion (POST)
            if (path == "/webhooks/meta/whatsapp") {
                if (securityManager.isRateLimited(remoteIp)) {
                    writeJsonResponse(output, 429, JSONObject().put("error", "Rate limit excedido."))
                    return
                }
                if (method == "GET") {
                    val mode = queryParams["hub.mode"]
                    val token = queryParams["hub.verify_token"]
                    val challenge = queryParams["hub.challenge"].orEmpty()
                    if (mode == "subscribe" && challenge.isNotBlank() && onMetaWebhookVerify(token)) {
                        writePlainTextResponse(output, 200, challenge)
                    } else {
                        writeJsonResponse(output, 403, JSONObject().put("error", "Verify token Meta inválido."))
                    }
                    return
                }
                if (method == "POST") {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_SYNC_BODY_BYTES) ?: return
                    val added = onMetaWebhookEvent(bodyStr)
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject().put("status", "received").put("messages_ingested", added)
                    )
                    return
                }
            }

            // 2) Public rate-limited HMAC challenge-response pairing endpoints
            if (method == "POST" && path == "/v1/pair/challenge") {
                if (securityManager.isRateLimited(remoteIp)) {
                    writeJsonResponse(
                        output,
                        429,
                        JSONObject().put("error", "Muitas tentativas. Aguarde 60 segundos.")
                    )
                    return
                }
                val challenge = securityManager.issueChallenge(remoteIp)
                writeJsonResponse(
                    output,
                    200,
                    JSONObject()
                        .put("challenge_id", challenge.challengeId)
                        .put("nonce", challenge.nonce)
                        .put("expires_in_sec", 60)
                        .put("algorithm", "HMAC-SHA256")
                        .put("message_format", "<challenge_id>:<nonce>:<device_id>:<unix_timestamp_sec>")
                )
                return
            }

            if (method == "POST" && path == "/v1/pair/verify") {
                val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_TRIGGER_BODY_BYTES) ?: return
                val reqJson = runCatching { JSONObject(bodyStr) }.getOrNull()
                if (reqJson == null) {
                    writeJsonResponse(output, 400, JSONObject().put("error", "JSON inválido em /v1/pair/verify."))
                    return
                }
                val result = securityManager.verifyChallengeAndCreateSession(
                    pairingToken = activeToken,
                    challengeId = reqJson.optString("challenge_id", ""),
                    deviceId = reqJson.optString("device_id", ""),
                    deviceName = reqJson.optString("device_name", "Jarvis Desktop"),
                    timestampSec = reqJson.optLong("timestamp", 0L),
                    signatureHex = reqJson.optString("signature", ""),
                    callbackUrl = reqJson.optString("callback_url", "").ifBlank { null },
                    remoteIp = remoteIp
                )
                when (result) {
                    is PairingVerifyResult.Success -> {
                        syncBridgeCounters()
                        val session = result.session
                        writeJsonResponse(
                            output,
                            200,
                            JSONObject()
                                .put("status", "paired")
                                .put("protocol_version", DESKTOP_BRIDGE_PROTOCOL_VERSION)
                                .put("session_token", session.sessionToken)
                                .put("device_id", session.deviceId)
                                .put("device_name", session.deviceName)
                                .put(
                                    "endpoints",
                                    JSONObject()
                                        .put("status", "/v1/status")
                                        .put("events_sse", "/v1/events")
                                        .put("dispatch", "/v1/commands/dispatch")
                                        .put("outbox", "/v1/commands/outbox")
                                        .put("ack", "/v1/commands/ack")
                                        .put("sync_pull", "/v1/sync/pull")
                                        .put("sync_push", "/v1/sync/push")
                                )
                        )
                    }

                    is PairingVerifyResult.Rejected -> {
                        writeJsonResponse(output, result.httpStatus, JSONObject().put("error", result.reason))
                    }
                }
                return
            }

            // 3) All operational endpoints require valid constant-time session or pairing token authentication
            if (securityManager.isRateLimited(remoteIp)) {
                writeJsonResponse(
                    output,
                    429,
                    JSONObject().put("error", "Limite de tentativas excedido. Aguarde 60 segundos.")
                )
                return
            }
            val authContext = securityManager.authenticate(headers, activeToken, remoteIp)
            if (authContext == null) {
                writeJsonResponse(
                    output,
                    401,
                    JSONObject().put(
                        "error",
                        "Não autorizado. Pareie via /v1/pair/challenge + /v1/pair/verify (Authorization: Bearer <session_token>) ou envie X-Jarvis-Token."
                    )
                )
                return
            }

            when {
                method == "GET" && (path == "/status" || path == "/v1/status") -> {
                    val statusJson = onStatusRequested()
                    statusJson
                        .put("protocol_version", DESKTOP_BRIDGE_PROTOCOL_VERSION)
                        .put("paired_desktops", securityManager.buildPeersJsonArray())
                        .put("sse_subscribers", activeSseCount.get())
                        .put("pending_outbox", securityManager.pendingOutboxCount())
                    writeJsonResponse(output, 200, statusJson)
                }

                method == "GET" && path == "/v1/events" -> {
                    handleSseStream(client, output, authContext)
                }

                method == "GET" && path == "/v1/sync/pull" -> {
                    val sinceMs = queryParams["since"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    val syncPayload = onSyncPullRequested(sinceMs)
                    syncPayload
                        .put("status", "ok")
                        .put("server_time_ms", System.currentTimeMillis())
                        .put("protocol_version", DESKTOP_BRIDGE_PROTOCOL_VERSION)
                    writeJsonResponse(output, 200, syncPayload)
                }

                method == "POST" && path == "/v1/sync/push" -> {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_SYNC_BODY_BYTES) ?: return
                    val pushJson = runCatching { JSONObject(bodyStr) }.getOrNull()
                    if (pushJson == null) {
                        writeJsonResponse(output, 400, JSONObject().put("error", "JSON inválido em /v1/sync/push."))
                        return
                    }
                    val resp = onSyncPushReceived(pushJson, authContext.session?.deviceId)
                    writeJsonResponse(output, resp.statusCode, resp.body)
                }

                method == "GET" && path == "/v1/commands/outbox" -> {
                    val targetDevice = queryParams["device_id"] ?: authContext.session?.deviceId
                    val pending = securityManager.getPendingOutbox(targetDevice)
                    val arr = JSONArray()
                    pending.forEach { arr.put(it.toJson()) }
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("status", "ok")
                            .put("count", pending.size)
                            .put("commands", arr)
                    )
                }

                method == "POST" && path == "/v1/commands/ack" -> {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_TRIGGER_BODY_BYTES) ?: return
                    val ackJson = runCatching { JSONObject(bodyStr) }.getOrNull()
                    val commandId = ackJson?.optString("command_id", "").orEmpty().trim()
                    if (commandId.isBlank()) {
                        writeJsonResponse(output, 400, JSONObject().put("error", "Informe command_id no corpo JSON."))
                        return
                    }
                    val removed = securityManager.acknowledgeCommand(commandId)
                    syncBridgeCounters()
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("status", if (removed) "acknowledged" else "not_found")
                            .put("command_id", commandId)
                    )
                }

                method == "POST" && path == "/v1/commands/enqueue_desktop" -> {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_TRIGGER_BODY_BYTES) ?: return
                    val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                    val action = json?.optString("action", "").orEmpty().trim()
                    if (json == null || action.isBlank()) {
                        writeJsonResponse(output, 400, JSONObject().put("error", "Informe {\"action\":\"...\",\"payload\":{}}"))
                        return
                    }
                    val payload = json.optJSONObject("payload") ?: JSONObject()
                    val target = json.optString("target_device_id", "").ifBlank { null }
                    val cmd = enqueueCommandForDesktop(
                        action = action,
                        payload = payload,
                        targetDeviceId = target,
                        source = authContext.session?.deviceName ?: "lan_client"
                    )
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("status", "enqueued")
                            .put("command", cmd.toJson())
                    )
                }

                method == "POST" && (path == "/trigger" || path == "/v1/commands/dispatch") -> {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_TRIGGER_BODY_BYTES) ?: return
                    val parsed = parseTriggerJson(bodyStr, authContext.session?.deviceId)
                    if (parsed == null) {
                        writeJsonResponse(
                            output,
                            400,
                            JSONObject().put(
                                "error",
                                "JSON inválido. Envie {\"prompt\":\"...\"} ou {\"action\":\"prompt|speak|pause|resume|new_session|ping\"}."
                            )
                        )
                        return
                    }

                    _state.update {
                        it.copy(
                            triggerCount = it.triggerCount + 1,
                            lastTriggerPreview = if (parsed.action == "prompt" || parsed.action == "speak") {
                                parsed.prompt.take(64)
                            } else {
                                "Ação: ${parsed.action}"
                            },
                            lastTriggerAt = System.currentTimeMillis()
                        )
                    }

                    val response = onTriggerReceived(parsed)
                    writeJsonResponse(output, response.statusCode, response.body)
                }

                method == "POST" && (path == "/v1/automations/webhook" || path == "/webhooks/flow") -> {
                    val bodyStr = readJsonBodyOrRespondError(input, output, headers, MAX_SYNC_BODY_BYTES) ?: return
                    val filterTag = queryParams["tag"].orEmpty()
                    val triggeredCount = onAutomationWebhookTrigger(filterTag, bodyStr)
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject()
                            .put("status", "ok")
                            .put("flows_triggered", triggeredCount)
                    )
                }

                else -> {
                    writeJsonResponse(
                        output,
                        404,
                        JSONObject().put(
                            "error",
                            "Rota não encontrada. Rotas v2: GET /health, POST /v1/pair/challenge, POST /v1/pair/verify, GET /v1/status, GET /v1/events, GET /v1/sync/pull, POST /v1/sync/push, POST /v1/commands/dispatch, GET /v1/commands/outbox, POST /v1/commands/ack."
                        )
                    )
                }
            }
        }
    }

    private suspend fun handleSseStream(
        client: Socket,
        output: OutputStream,
        authContext: BridgeAuthContext
    ) {
        if (activeSseCount.incrementAndGet() > MAX_SSE_SUBSCRIBERS) {
            activeSseCount.decrementAndGet()
            writeJsonResponse(
                output,
                429,
                JSONObject().put("error", "Número máximo de streams SSE simultâneos ($MAX_SSE_SUBSCRIBERS) atingido.")
            )
            return
        }
        syncBridgeCounters()
        try {
            client.soTimeout = 0 // persistent keep-alive stream
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/event-stream; charset=utf-8\r\n")
                append("Cache-Control: no-cache\r\n")
                append("Connection: keep-alive\r\n")
                append("X-Content-Type-Options: nosniff\r\n\r\n")
            }
            output.write(headers.toByteArray(StandardCharsets.UTF_8))

            // Initial hello + flush any pending unilateral outbox commands for this desktop
            val helloJson = JSONObject()
                .put("type", "connected")
                .put("protocol_version", DESKTOP_BRIDGE_PROTOCOL_VERSION)
                .put("device_id", authContext.session?.deviceId ?: "direct_token")
                .put("server_time_ms", System.currentTimeMillis())
            writeSseFrame(output, "hello", "connected", helloJson.toString())

            val pending = securityManager.getPendingOutbox(authContext.session?.deviceId)
            pending.forEach { cmd ->
                writeSseFrame(output, cmd.id, "desktop_command", cmd.toJson().toString())
            }

            val writeLock = Any()
            val heartbeatJob = serverScope.launch {
                while (isActive && !client.isClosed) {
                    delay(SSE_HEARTBEAT_INTERVAL_MS)
                    synchronized(writeLock) {
                        output.write(": heartbeat ${System.currentTimeMillis()}\n\n".toByteArray(StandardCharsets.UTF_8))
                        output.flush()
                    }
                }
            }

            try {
                securityManager.events.collect { event ->
                    if (client.isClosed) throw SocketException("SSE client disconnected")
                    // Filter targeted desktop commands so other peers don't receive private commands
                    if (event.type == "desktop_command") {
                        val targetId = event.payload.optString("target_device_id", "")
                        val myId = authContext.session?.deviceId.orEmpty()
                        if (targetId.isNotBlank() && myId.isNotBlank() && targetId != myId) {
                            return@collect
                        }
                    }
                    synchronized(writeLock) {
                        writeSseFrame(output, event.id, event.type, event.payload.toString())
                    }
                }
            } finally {
                heartbeatJob.cancel()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Normal disconnect from desktop client
        } finally {
            activeSseCount.decrementAndGet()
            syncBridgeCounters()
        }
    }

    private fun writeSseFrame(output: OutputStream, id: String, event: String, dataJson: String) {
        val frame = buildString {
            append("id: $id\n")
            append("event: $event\n")
            append("data: $dataJson\n\n")
        }
        output.write(frame.toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    private fun readJsonBodyOrRespondError(
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>,
        maxBytes: Int
    ): String? {
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > maxBytes) {
            writeJsonResponse(
                output,
                413,
                JSONObject().put("error", "Payload excede o limite de $maxBytes bytes.")
            )
            return null
        }
        val bodyBytes = readExactBytes(input, contentLength)
        return String(bodyBytes, StandardCharsets.UTF_8).trim()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        query.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = pair.substring(0, idx).trim()
                val v = pair.substring(idx + 1).trim()
                result[k] = v
            }
        }
        return result
    }

    private fun parseTriggerJson(bodyStr: String, senderDeviceId: String?): LanTriggerRequest? {
        if (bodyStr.isBlank()) return null
        return runCatching {
            val json = JSONObject(bodyStr)
            val rawAction = json.optString("action", "prompt").trim().lowercase()
            val allowedActions = setOf("prompt", "speak", "pause", "resume", "new_session", "ping")
            if (rawAction !in allowedActions) return null

            val prompt = json.optString("prompt", json.optString("text", "")).trim().take(MAX_PROMPT_LENGTH)
            if ((rawAction == "prompt" || rawAction == "speak") && prompt.isBlank()) return null

            val speak = json.optBoolean("speak", true)
            val engineStr = json.optString("engine", "").trim().uppercase()
            val overrideMode = if (engineStr.isNotEmpty()) {
                runCatching { RoutingMode.valueOf(engineStr) }.getOrNull()
            } else {
                null
            }

            LanTriggerRequest(
                action = rawAction,
                prompt = prompt,
                speak = speak,
                routingOverride = overrideMode,
                senderDeviceId = senderDeviceId
            )
        }.getOrNull()
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        while (buffer.size() < MAX_HEADER_BYTES) {
            val byteRead = input.read()
            if (byteRead == -1) return null
            buffer.write(byteRead)
            matched = when {
                matched == 0 && byteRead == '\r'.code -> 1
                matched == 1 && byteRead == '\n'.code -> 2
                matched == 2 && byteRead == '\r'.code -> 3
                matched == 3 && byteRead == '\n'.code -> 4
                byteRead == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) {
                return buffer.toByteArray()
            }
        }
        return null
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(data, offset, length - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == length) data else data.copyOf(offset)
    }

    private fun writeJsonResponse(output: OutputStream, statusCode: Int, json: JSONObject) {
        val statusText = when (statusCode) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            503 -> "Service Unavailable"
            else -> "Internal Server Error"
        }
        val bodyBytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)

        runCatching {
            output.write(headers)
            output.write(bodyBytes)
            output.flush()
        }
    }

    private fun writePlainTextResponse(output: OutputStream, statusCode: Int, text: String) {
        val statusText = if (statusCode == 200) "OK" else "Error"
        val bodyBytes = text.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.UTF_8)
        runCatching {
            output.write(headers)
            output.write(bodyBytes)
            output.flush()
        }
    }
}
