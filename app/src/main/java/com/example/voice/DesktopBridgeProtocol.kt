package com.example.voice

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

private const val BRIDGE_TAG = "DesktopBridge"
private const val CHALLENGE_TTL_MS = 60_000L
private const val MAX_ACTIVE_CHALLENGES = 16
private const val MAX_PAIRED_SESSIONS = 8
private const val MAX_OUTBOX_ITEMS = 64
private const val TIMESTAMP_SKEW_SEC = 120L
private const val RATE_LIMIT_WINDOW_MS = 60_000L
private const val MAX_AUTH_FAILURES_PER_WINDOW = 10

const val DESKTOP_BRIDGE_PROTOCOL_VERSION = 2
const val DESKTOP_BRIDGE_MDNS_TYPE = "_aojarvis._tcp."

data class PairingChallenge(
    val challengeId: String,
    val nonce: String,
    val remoteIp: String,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

data class DesktopPeerSession(
    val sessionToken: String,
    val deviceId: String,
    val deviceName: String,
    val remoteIp: String,
    val callbackUrl: String?,
    val pairedAtMs: Long,
    @Volatile var lastSeenAtMs: Long
) {
    fun toPublicJson(): JSONObject = JSONObject()
        .put("device_id", deviceId)
        .put("device_name", deviceName)
        .put("remote_ip", remoteIp)
        .put("has_callback", !callbackUrl.isNullOrBlank())
        .put("paired_at_ms", pairedAtMs)
        .put("last_seen_at_ms", lastSeenAtMs)
}

data class DesktopOutboxCommand(
    val id: String,
    val targetDeviceId: String?, // null = broadcast to any paired desktop
    val action: String,          // "ping", "prompt", "open_url", "clipboard", "notify", "sync_hint", "custom"
    val payload: JSONObject,
    val source: String,
    val createdAtMs: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("target_device_id", targetDeviceId ?: JSONObject.NULL)
        .put("action", action)
        .put("payload", payload)
        .put("source", source)
        .put("created_at_ms", createdAtMs)
}

data class DesktopBridgeEvent(
    val id: String,
    val type: String, // "desktop_command", "voice_transcript", "assistant_reply", "sync_updated", "peer_paired"
    val payload: JSONObject,
    val timestampMs: Long = System.currentTimeMillis()
)

data class BridgeAuthContext(
    val isSessionAuth: Boolean,
    val session: DesktopPeerSession? = null
)

sealed class PairingVerifyResult {
    data class Success(val session: DesktopPeerSession) : PairingVerifyResult()
    data class Rejected(val httpStatus: Int, val reason: String) : PairingVerifyResult()
}

/**
 * Gerenciador de segurança, pareamento HMAC-SHA256, rate-limiting e fila unilateral
 * para comunicação estável entre um Jarvis Desktop/Notebook e o A.O.Jarvis Android na LAN.
 */
class DesktopBridgeSecurityManager {

    private val secureRandom = SecureRandom()
    private val pendingChallenges = ConcurrentHashMap<String, PairingChallenge>()
    private val activeSessions = ConcurrentHashMap<String, DesktopPeerSession>()
    private val failureTimestampsByIp = ConcurrentHashMap<String, MutableList<Long>>()
    private val outboxCommands = ConcurrentHashMap<String, DesktopOutboxCommand>()

    private val _events = MutableSharedFlow<DesktopBridgeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<DesktopBridgeEvent> = _events.asSharedFlow()

    fun isRateLimited(remoteIp: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val list = failureTimestampsByIp[remoteIp] ?: return false
        synchronized(list) {
            list.removeAll { nowMs - it > RATE_LIMIT_WINDOW_MS }
            return list.size >= MAX_AUTH_FAILURES_PER_WINDOW
        }
    }

    fun recordAuthFailure(remoteIp: String, nowMs: Long = System.currentTimeMillis()) {
        val list = failureTimestampsByIp.computeIfAbsent(remoteIp) { mutableListOf() }
        synchronized(list) {
            list.removeAll { nowMs - it > RATE_LIMIT_WINDOW_MS }
            list.add(nowMs)
        }
    }

    fun issueChallenge(remoteIp: String, nowMs: Long = System.currentTimeMillis()): PairingChallenge {
        pruneExpiredChallenges(nowMs)
        if (pendingChallenges.size >= MAX_ACTIVE_CHALLENGES) {
            val oldestKey = pendingChallenges.values.minByOrNull { it.createdAtMs }?.challengeId
            if (oldestKey != null) pendingChallenges.remove(oldestKey)
        }
        val challenge = PairingChallenge(
            challengeId = randomHex(12),
            nonce = randomHex(32),
            remoteIp = remoteIp,
            createdAtMs = nowMs,
            expiresAtMs = nowMs + CHALLENGE_TTL_MS
        )
        pendingChallenges[challenge.challengeId] = challenge
        return challenge
    }

    /**
     * Verifica assinatura HMAC-SHA256 sobre `"$challengeId:$nonce:$deviceId:$timestampSec"`
     * usando o token de pareamento (comparação em tempo constante) e emite um `session_token` único.
     */
    fun verifyChallengeAndCreateSession(
        pairingToken: String,
        challengeId: String,
        deviceId: String,
        deviceName: String,
        timestampSec: Long,
        signatureHex: String,
        callbackUrl: String?,
        remoteIp: String,
        nowMs: Long = System.currentTimeMillis()
    ): PairingVerifyResult {
        if (pairingToken.isBlank()) {
            return PairingVerifyResult.Rejected(503, "Token de pareamento LAN não configurado no aparelho.")
        }
        if (isRateLimited(remoteIp, nowMs)) {
            return PairingVerifyResult.Rejected(429, "Muitas tentativas inválidas. Aguarde 60 segundos.")
        }

        val cleanDeviceId = deviceId.trim().take(64)
        val cleanDeviceName = deviceName.trim().ifBlank { "Jarvis Desktop" }.take(64)
        if (cleanDeviceId.length < 3) {
            recordAuthFailure(remoteIp, nowMs)
            return PairingVerifyResult.Rejected(400, "device_id inválido (mínimo 3 caracteres).")
        }

        val nowSec = nowMs / 1000L
        if (abs(nowSec - timestampSec) > TIMESTAMP_SKEW_SEC) {
            recordAuthFailure(remoteIp, nowMs)
            return PairingVerifyResult.Rejected(401, "Timestamp fora da janela permitida (±${TIMESTAMP_SKEW_SEC}s).")
        }

        val challenge = pendingChallenges.remove(challengeId.trim())
        if (challenge == null || nowMs > challenge.expiresAtMs) {
            recordAuthFailure(remoteIp, nowMs)
            return PairingVerifyResult.Rejected(401, "Challenge expirado ou inexistente. Solicite /v1/pair/challenge novamente.")
        }

        val canonicalMessage = "${challenge.challengeId}:${challenge.nonce}:$cleanDeviceId:$timestampSec"
        val expectedSig = computeHmacSha256Hex(pairingToken, canonicalMessage)
        val providedSig = signatureHex.trim().lowercase()
        val matches = MessageDigest.isEqual(
            expectedSig.toByteArray(StandardCharsets.UTF_8),
            providedSig.toByteArray(StandardCharsets.UTF_8)
        )
        if (!matches) {
            recordAuthFailure(remoteIp, nowMs)
            return PairingVerifyResult.Rejected(401, "Assinatura HMAC-SHA256 inválida.")
        }

        val validatedCallback = callbackUrl?.trim()?.takeIf { it.isNotBlank() }
        if (validatedCallback != null && !isValidPrivateLanCallbackUrl(validatedCallback)) {
            return PairingVerifyResult.Rejected(
                400,
                "callback_url rejeitada: apenas endereços IP privados da rede local (RFC1918) via http/https são aceitos."
            )
        }

        // Replace any previous session for the same deviceId to keep peer list clean
        activeSessions.entries.removeIf { it.value.deviceId == cleanDeviceId }
        if (activeSessions.size >= MAX_PAIRED_SESSIONS) {
            val oldest = activeSessions.values.minByOrNull { it.lastSeenAtMs }
            if (oldest != null) activeSessions.remove(oldest.sessionToken)
        }

        val session = DesktopPeerSession(
            sessionToken = randomHex(32),
            deviceId = cleanDeviceId,
            deviceName = cleanDeviceName,
            remoteIp = remoteIp,
            callbackUrl = validatedCallback,
            pairedAtMs = nowMs,
            lastSeenAtMs = nowMs
        )
        activeSessions[session.sessionToken] = session

        emitEvent(
            type = "peer_paired",
            payload = session.toPublicJson()
        )
        return PairingVerifyResult.Success(session)
    }

    /**
     * Autentica requisições aceitando:
     * 1) `X-Jarvis-Session` ou `Authorization: Bearer <session_token>` (sessão pareada via HMAC)
     * 2) `X-Jarvis-Token` ou `Authorization: Bearer <pairing_token>` (compatibilidade direta/curl)
     */
    fun authenticate(
        headers: Map<String, String>,
        pairingToken: String,
        remoteIp: String,
        nowMs: Long = System.currentTimeMillis()
    ): BridgeAuthContext? {
        if (isRateLimited(remoteIp, nowMs)) return null

        val sessionHeader = headers["x-jarvis-session"]?.trim()
        val tokenHeader = headers["x-jarvis-token"]?.trim()
        val authHeader = headers["authorization"]?.trim()
        val bearer = if (authHeader != null && authHeader.startsWith("Bearer ", ignoreCase = true)) {
            authHeader.substring(7).trim()
        } else {
            null
        }

        val sessionCandidate = sessionHeader ?: bearer
        if (!sessionCandidate.isNullOrBlank()) {
            val matchedSession = findSessionConstantTime(sessionCandidate)
            if (matchedSession != null) {
                matchedSession.lastSeenAtMs = nowMs
                return BridgeAuthContext(isSessionAuth = true, session = matchedSession)
            }
        }

        val masterCandidate = tokenHeader ?: bearer
        if (!masterCandidate.isNullOrBlank() && pairingToken.isNotBlank()) {
            val ok = MessageDigest.isEqual(
                pairingToken.toByteArray(StandardCharsets.UTF_8),
                masterCandidate.toByteArray(StandardCharsets.UTF_8)
            )
            if (ok) {
                return BridgeAuthContext(isSessionAuth = false, session = null)
            }
        }

        recordAuthFailure(remoteIp, nowMs)
        return null
    }

    fun revokeAllSessions() {
        activeSessions.clear()
        pendingChallenges.clear()
    }

    fun listPeers(): List<DesktopPeerSession> {
        return activeSessions.values.sortedByDescending { it.lastSeenAtMs }
    }

    fun enqueueCommandForDesktop(
        action: String,
        payload: JSONObject,
        targetDeviceId: String? = null,
        source: String = "android"
    ): DesktopOutboxCommand {
        if (outboxCommands.size >= MAX_OUTBOX_ITEMS) {
            val oldestKey = outboxCommands.values.minByOrNull { it.createdAtMs }?.id
            if (oldestKey != null) outboxCommands.remove(oldestKey)
        }
        val cleanAction = action.trim().lowercase().take(48).ifBlank { "custom" }
        val command = DesktopOutboxCommand(
            id = "cmd_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            targetDeviceId = targetDeviceId?.trim()?.ifBlank { null },
            action = cleanAction,
            payload = payload,
            source = source.take(32),
            createdAtMs = System.currentTimeMillis()
        )
        outboxCommands[command.id] = command
        emitEvent(type = "desktop_command", payload = command.toJson())
        return command
    }

    fun getPendingOutbox(deviceId: String?): List<DesktopOutboxCommand> {
        return outboxCommands.values
            .filter { cmd ->
                cmd.targetDeviceId == null ||
                    deviceId.isNullOrBlank() ||
                    cmd.targetDeviceId == deviceId
            }
            .sortedBy { it.createdAtMs }
    }

    fun acknowledgeCommand(commandId: String): Boolean {
        return outboxCommands.remove(commandId.trim()) != null
    }

    fun pendingOutboxCount(): Int = outboxCommands.size

    fun emitEvent(type: String, payload: JSONObject) {
        val event = DesktopBridgeEvent(
            id = "evt_${randomHex(6)}",
            type = type,
            payload = payload
        )
        _events.tryEmit(event)
    }

    fun buildPeersJsonArray(): JSONArray {
        val array = JSONArray()
        listPeers().forEach { array.put(it.toPublicJson()) }
        return array
    }

    private fun findSessionConstantTime(candidate: String): DesktopPeerSession? {
        val candidateBytes = candidate.toByteArray(StandardCharsets.UTF_8)
        var found: DesktopPeerSession? = null
        for ((token, session) in activeSessions) {
            if (MessageDigest.isEqual(token.toByteArray(StandardCharsets.UTF_8), candidateBytes)) {
                found = session
            }
        }
        return found
    }

    private fun pruneExpiredChallenges(nowMs: Long) {
        pendingChallenges.entries.removeIf { nowMs > it.value.expiresAtMs }
    }

    private fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun computeHmacSha256Hex(secret: String, message: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
            val digest = mac.doFinal(message.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        /**
         * Proteção contra SSRF: permite callback apenas para endereços IPv4 privados da LAN (RFC1918),
         * bloqueando loopback (127.x), link-local/metadata (169.254.x.x) e IPs públicos.
         */
        fun isValidPrivateLanCallbackUrl(rawUrl: String): Boolean {
            return runCatching {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme != "http" && scheme != "https") return false
                val host = uri.host?.trim()?.lowercase() ?: return false
                if (host.isBlank() || host == "localhost") return false
                val port = if (uri.port == -1) (if (scheme == "https") 443 else 80) else uri.port
                if (port !in 1..65535) return false

                // Reject hostnames that are not direct RFC1918 IPv4 literals to avoid DNS rebinding/SSRF
                val octets = host.split('.')
                if (octets.size != 4) return false
                val nums = octets.map { it.toIntOrNull() ?: return false }
                if (nums.any { it !in 0..255 }) return false
                val addr = InetAddress.getByName(host) as? Inet4Address ?: return false
                if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) return false
                val b0 = nums[0]
                val b1 = nums[1]
                val isPrivate10 = b0 == 10
                val isPrivate172 = b0 == 172 && b1 in 16..31
                val isPrivate192 = b0 == 192 && b1 == 168
                isPrivate10 || isPrivate172 || isPrivate192
            }.getOrDefault(false)
        }
    }
}

/**
 * Anuncia o serviço A.O.Jarvis na rede local via mDNS/DNS-SD (`_aojarvis._tcp.`)
 * para que um Jarvis Desktop/Notebook descubra automaticamente o IP e a porta do celular.
 * Nunca inclui tokens ou dados sensíveis nos registros TXT.
 */
class JarvisMdnsAdvertiser(private val appContext: Context) {

    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null

    @Volatile
    var isRegistered: Boolean = false
        private set

    @Volatile
    var registeredServiceName: String? = null
        private set

    fun start(port: Int, onStateChanged: (Boolean, String?) -> Unit = { _, _ -> }) {
        stop()
        runCatching {
            val manager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "AOJarvis-Android"
                serviceType = DESKTOP_BRIDGE_MDNS_TYPE
                setPort(port)
                setAttribute("protocol", DESKTOP_BRIDGE_PROTOCOL_VERSION.toString())
                setAttribute("app", "aojarvis")
                setAttribute("auth", "hmac-sha256")
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {
                    isRegistered = true
                    registeredServiceName = info.serviceName
                    Log.i(BRIDGE_TAG, "mDNS registered: ${info.serviceName} (${info.serviceType}) on :$port")
                    onStateChanged(true, info.serviceName)
                }

                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    isRegistered = false
                    registeredServiceName = null
                    Log.w(BRIDGE_TAG, "mDNS registration failed (code=$errorCode)")
                    onStateChanged(false, null)
                }

                override fun onServiceUnregistered(info: NsdServiceInfo) {
                    isRegistered = false
                    registeredServiceName = null
                    onStateChanged(false, null)
                }

                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    isRegistered = false
                    registeredServiceName = null
                    onStateChanged(false, null)
                }
            }
            nsdManager = manager
            registrationListener = listener
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { err ->
            Log.w(BRIDGE_TAG, "mDNS advertisement skipped: ${err.message}")
            isRegistered = false
            registeredServiceName = null
            onStateChanged(false, null)
        }
    }

    fun stop() {
        val manager = nsdManager
        val listener = registrationListener
        nsdManager = null
        registrationListener = null
        isRegistered = false
        registeredServiceName = null
        if (manager != null && listener != null) {
            runCatching { manager.unregisterService(listener) }
        }
    }
}
