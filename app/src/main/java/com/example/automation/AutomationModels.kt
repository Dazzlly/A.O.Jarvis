package com.example.automation

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// 1. Smart Home & Routines (Casa Inteligente)
// ---------------------------------------------------------------------------

enum class SmartHomePlatform(
    val displayName: String,
    val description: String,
    val defaultUrlHint: String,
    val defaultEntityHint: String
) {
    HOME_ASSISTANT(
        displayName = "Home Assistant",
        description = "API REST local ou Nabu Casa (/api/services/light/turn_on)",
        defaultUrlHint = "http://192.168.1.50:8123",
        defaultEntityHint = "light.sala"
    ),
    PHILIPS_HUE(
        displayName = "Philips Hue Bridge",
        description = "API local da Bridge Hue (/api/<usuario>/lights/1/state)",
        defaultUrlHint = "http://192.168.1.40/api/<usuario>/lights/1/state",
        defaultEntityHint = "1"
    ),
    TUYA_WEBHOOK(
        displayName = "Tuya / IFTTT / SmartLife",
        description = "Acionamento via Webhook HTTP ou Scene Relay",
        defaultUrlHint = "https://maker.ifttt.com/trigger/luz_sala/with/key/<chave>",
        defaultEntityHint = "luz_sala"
    ),
    GENERIC_HTTP(
        displayName = "Dispositivo HTTP / ESPHome / Tasmota",
        description = "Chamada direta GET/POST para dispositivos Wi-Fi locais",
        defaultUrlHint = "http://192.168.1.80/cm?cmnd=Power%20Toggle",
        defaultEntityHint = "power"
    ),
    APP_LAUNCH(
        displayName = "App de Casa Inteligente (3º)",
        description = "Abre diretamente o app instalado (Google Home, SmartThings, Alexa, Tuya)",
        defaultUrlHint = "",
        defaultEntityHint = "com.google.android.apps.chromecast.app"
    )
}

data class SmartHomeDevice(
    val id: String,
    val name: String,
    val room: String = "Geral",
    val platform: SmartHomePlatform = SmartHomePlatform.HOME_ASSISTANT,
    val endpointUrl: String = "",
    val entityId: String = "",
    val onPayload: String = "",
    val offPayload: String = "",
    val appPackageName: String = "",
    val authHeaderName: String = "Authorization",
    val hasAuthToken: Boolean = false,
    val maskedToken: String = "",
    val isOn: Boolean = false,
    val lastStatusMessage: String = ""
)

enum class RoutineStepType(val label: String) {
    SMART_HOME_ON("Ligar Dispositivo"),
    SMART_HOME_OFF("Desligar Dispositivo"),
    SMART_HOME_TOGGLE("Alternar Dispositivo"),
    DEVICE_CONTROL("Controle do Celular"),
    AI_PROMPT("Executar Prompt de IA"),
    WEBHOOK_CALL("Disparar Webhook"),
    WHATSAPP_SEND("Enviar WhatsApp (Meta)"),
    WAIT_SECONDS("Aguardar (segundos)"),
    LAUNCH_APP("Abrir App Instalado")
}

data class RoutineStep(
    val id: String,
    val type: RoutineStepType,
    val label: String,
    val targetId: String = "",
    val parameter: String = ""
)

data class SmartHomeRoutine(
    val id: String,
    val name: String,
    val description: String = "",
    val steps: List<RoutineStep> = emptyList(),
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L,
    val lastRunSummary: String = ""
)

// ---------------------------------------------------------------------------
// 2. Scheduled AI Automations & Auto-Continuity Mode
// ---------------------------------------------------------------------------

enum class AiAutomationScheduleType(val label: String) {
    INTERVAL_MINUTES("Intervalo (minutos)"),
    DAILY_TIME("Horário Diário")
}

data class AiAutomationConditions(
    val stopIfResponseContains: String = "",
    val stopIfBatteryBelowPercent: Int = 15,
    val onlyOnWifi: Boolean = false,
    val onlyWhenCharging: Boolean = false,
    val maxCycles: Int = 10
)

data class ScheduledAiAutomation(
    val id: String,
    val name: String,
    val prompt: String,
    val scheduleType: AiAutomationScheduleType = AiAutomationScheduleType.INTERVAL_MINUTES,
    val intervalMinutes: Int = 15,
    val dailyHour: Int = 8,
    val dailyMinute: Int = 0,
    val autoContinuity: Boolean = true,
    val speakResponse: Boolean = false,
    val notifyWebhookId: String = "",
    val conditions: AiAutomationConditions = AiAutomationConditions(),
    val enabled: Boolean = false,
    val cycleCount: Int = 0,
    val lastRunAt: Long = 0L,
    val lastOutputPreview: String = "",
    val lastStopReason: String = ""
)

data class AiAutomationRuntimeState(
    val runningAutomationIds: Set<String> = emptySet(),
    val activeStatusMessage: String = ""
)

// ---------------------------------------------------------------------------
// 3. Webhooks (Outgoing + Incoming Info)
// ---------------------------------------------------------------------------

enum class WebhookHttpMethod(val verb: String) {
    GET("GET"),
    POST("POST"),
    PUT("PUT"),
    PATCH("PATCH"),
    DELETE("DELETE")
}

data class AutomationWebhook(
    val id: String,
    val name: String,
    val url: String,
    val method: WebhookHttpMethod = WebhookHttpMethod.POST,
    val headersJson: String = "{}",
    val bodyTemplate: String = "{\"source\":\"aojarvis\",\"message\":\"{{input}}\"}",
    val authHeaderName: String = "Authorization",
    val hasAuthToken: Boolean = false,
    val maskedToken: String = "",
    val lastStatusCode: Int = 0,
    val lastResponsePreview: String = "",
    val lastRunAt: Long = 0L
)

// ---------------------------------------------------------------------------
// 4. n8n-Style Visual Workflow Engine
// ---------------------------------------------------------------------------

enum class FlowTriggerType(val label: String, val hint: String) {
    MANUAL("Manual (1 toque)", "Dispare manualmente ou por comando de voz"),
    SCHEDULED("Agendado (Intervalo)", "Executa periodicamente enquanto ativo"),
    WEBHOOK("Webhook LAN", "Disparado ao receber POST no servidor local"),
    WHATSAPP_MESSAGE("Mensagem WhatsApp (Meta)", "Disparado ao receber mensagem no webhook Meta")
}

enum class FlowNodeType(val label: String, val badge: String) {
    CONDITION("Condição (IF)", "IF"),
    AI_PROMPT("Prompt de IA", "IA"),
    HTTP_REQUEST("HTTP / Webhook", "HTTP"),
    SMART_HOME("Casa Inteligente", "CASA"),
    DEVICE_CONTROL("Controle Android", "DEV"),
    WHATSAPP_SEND("Enviar WhatsApp", "WA"),
    SPEAK_OR_MEMORY("Falar / Salvar Memória", "OUT")
}

enum class FlowConditionOperator(val label: String) {
    CONTAINS("Contém texto"),
    NOT_CONTAINS("Não contém texto"),
    EQUALS("Igual a"),
    NOT_EMPTY("Não está vazio"),
    REGEX_MATCH("Combina Regex"),
    BATTERY_ABOVE("Bateria acima de (%)"),
    WIFI_ONLY("Somente no Wi-Fi")
}

data class AutomationFlowNode(
    val id: String,
    val title: String,
    val type: FlowNodeType,
    val configPrimary: String = "",
    val configSecondary: String = "",
    val conditionOperator: FlowConditionOperator = FlowConditionOperator.CONTAINS,
    val conditionValue: String = "",
    val continueOnError: Boolean = false
)

data class AutomationFlow(
    val id: String,
    val name: String,
    val description: String = "",
    val triggerType: FlowTriggerType = FlowTriggerType.MANUAL,
    val triggerFilter: String = "",
    val nodes: List<AutomationFlowNode> = emptyList(),
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L,
    val lastRunSuccess: Boolean? = null,
    val lastRunSummary: String = ""
)

data class FlowNodeExecutionResult(
    val nodeId: String,
    val nodeTitle: String,
    val nodeType: FlowNodeType,
    val success: Boolean,
    val skipped: Boolean = false,
    val outputPreview: String,
    val durationMs: Long
)

data class FlowRunLog(
    val id: String,
    val flowId: String,
    val flowName: String,
    val startedAt: Long,
    val finishedAt: Long,
    val success: Boolean,
    val summary: String,
    val nodeResults: List<FlowNodeExecutionResult> = emptyList()
)

// ---------------------------------------------------------------------------
// 5. Meta WhatsApp Cloud API & Open App APIs
// ---------------------------------------------------------------------------

data class WhatsAppCloudConfig(
    val phoneNumberId: String = "",
    val wabaId: String = "",
    val verifyToken: String = "jarvis_meta_verify_token",
    val relayInboxUrl: String = "",
    val hasAccessToken: Boolean = false,
    val maskedAccessToken: String = "",
    val verifiedDisplayPhone: String = "",
    val enabled: Boolean = false,
    val autoTriggerFlows: Boolean = true
)

data class WhatsAppInboxMessage(
    val id: String,
    val fromNumber: String,
    val senderName: String,
    val body: String,
    val timestampMs: Long,
    val direction: String = "INBOUND" // INBOUND | OUTBOUND
)

enum class AppApiProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultAuthHeader: String,
    val defaultAuthPrefix: String,
    val defaultTestPath: String,
    val description: String
) {
    TELEGRAM(
        displayName = "Telegram Bot API",
        defaultBaseUrl = "https://api.telegram.org/bot<TOKEN>",
        defaultAuthHeader = "",
        defaultAuthPrefix = "",
        defaultTestPath = "/getMe",
        description = "Ler atualizações e enviar mensagens via bot oficial"
    ),
    NOTION(
        displayName = "Notion API",
        defaultBaseUrl = "https://api.notion.com/v1",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bearer ",
        defaultTestPath = "/users/me",
        description = "Consultar e criar páginas ou bancos de dados no Notion"
    ),
    DISCORD(
        displayName = "Discord Webhook / API",
        defaultBaseUrl = "https://discord.com/api/v10",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bot ",
        defaultTestPath = "/users/@me",
        description = "Enviar alertas em canais ou consultar servidor Discord"
    ),
    SLACK(
        displayName = "Slack Web API",
        defaultBaseUrl = "https://slack.com/api",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bearer ",
        defaultTestPath = "/auth.test",
        description = "Enviar mensagens e monitorar canais Slack"
    ),
    SPOTIFY(
        displayName = "Spotify Web API",
        defaultBaseUrl = "https://api.spotify.com/v1",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bearer ",
        defaultTestPath = "/me",
        description = "Consultar perfil, playlists e reprodução atual"
    ),
    GITHUB(
        displayName = "GitHub REST API",
        defaultBaseUrl = "https://api.github.com",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bearer ",
        defaultTestPath = "/user",
        description = "Issues, workflows Actions e repositórios"
    ),
    CUSTOM_REST(
        displayName = "API Aberta Personalizada",
        defaultBaseUrl = "https://api.exemplo.com",
        defaultAuthHeader = "Authorization",
        defaultAuthPrefix = "Bearer ",
        defaultTestPath = "/health",
        description = "Qualquer app ou serviço com endpoint REST aberto"
    )
}

data class AppApiConnector(
    val id: String,
    val name: String,
    val provider: AppApiProvider = AppApiProvider.CUSTOM_REST,
    val baseUrl: String = provider.defaultBaseUrl,
    val authHeaderName: String = provider.defaultAuthHeader,
    val authPrefix: String = provider.defaultAuthPrefix,
    val testPath: String = provider.defaultTestPath,
    val hasApiKey: Boolean = false,
    val maskedApiKey: String = "",
    val lastStatusMessage: String = "",
    val lastCheckedAt: Long = 0L
)

// ---------------------------------------------------------------------------
// 6. Pure JVM Evaluator & Meta WhatsApp Webhook Parser (Unit-Testable)
// ---------------------------------------------------------------------------

data class ConditionEvalResult(
    val passed: Boolean,
    val reason: String
)

data class StopConditionDecision(
    val shouldStop: Boolean,
    val reason: String? = null
)

object AutomationEvaluator {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun interpolateTemplate(
        template: String,
        variables: Map<String, String>
    ): String {
        if (template.isBlank()) return template
        var result = template
        variables.forEach { (key, value) ->
            result = result.replace("{{$key}}", value)
        }
        return result
    }

    fun formatIsoTimestamp(timestampMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    fun evaluateCondition(
        operator: FlowConditionOperator,
        expectedValue: String,
        currentOutput: String,
        batteryPercent: Int,
        isWifiConnected: Boolean
    ): ConditionEvalResult {
        val expected = expectedValue.trim()
        return when (operator) {
            FlowConditionOperator.CONTAINS -> {
                val ok = expected.isNotEmpty() && currentOutput.contains(expected, ignoreCase = true)
                ConditionEvalResult(ok, if (ok) "Contém \"$expected\"" else "Não contém \"$expected\"")
            }
            FlowConditionOperator.NOT_CONTAINS -> {
                val ok = expected.isEmpty() || !currentOutput.contains(expected, ignoreCase = true)
                ConditionEvalResult(ok, if (ok) "Não contém \"$expected\"" else "Contém termo bloqueado \"$expected\"")
            }
            FlowConditionOperator.EQUALS -> {
                val ok = currentOutput.trim().equals(expected, ignoreCase = true)
                ConditionEvalResult(ok, if (ok) "Igual a \"$expected\"" else "Diferente de \"$expected\"")
            }
            FlowConditionOperator.NOT_EMPTY -> {
                val ok = currentOutput.isNotBlank()
                ConditionEvalResult(ok, if (ok) "Saída preenchida" else "Saída vazia")
            }
            FlowConditionOperator.REGEX_MATCH -> {
                val ok = runCatching {
                    expected.isNotEmpty() && Regex(expected, RegexOption.IGNORE_CASE).containsMatchIn(currentOutput)
                }.getOrDefault(false)
                ConditionEvalResult(ok, if (ok) "Regex combinou" else "Regex não combinou")
            }
            FlowConditionOperator.BATTERY_ABOVE -> {
                val threshold = expected.toIntOrNull()?.coerceIn(1, 100) ?: 20
                val ok = batteryPercent < 0 || batteryPercent >= threshold
                ConditionEvalResult(
                    ok,
                    if (ok) "Bateria ($batteryPercent%) >= $threshold%" else "Bateria baixa ($batteryPercent% < $threshold%)"
                )
            }
            FlowConditionOperator.WIFI_ONLY -> {
                ConditionEvalResult(
                    isWifiConnected,
                    if (isWifiConnected) "Conectado ao Wi-Fi" else "Fora do Wi-Fi"
                )
            }
        }
    }

    fun evaluateAiStopConditions(
        conditions: AiAutomationConditions,
        completedCycles: Int,
        lastAiResponse: String?,
        batteryPercent: Int,
        isCharging: Boolean,
        isWifiConnected: Boolean
    ): StopConditionDecision {
        if (conditions.maxCycles > 0 && completedCycles >= conditions.maxCycles) {
            return StopConditionDecision(
                shouldStop = true,
                reason = "Limite máximo de ${conditions.maxCycles} ciclos atingido."
            )
        }
        val stopKeyword = conditions.stopIfResponseContains.trim()
        if (stopKeyword.isNotEmpty() && !lastAiResponse.isNullOrBlank()) {
            if (lastAiResponse.contains(stopKeyword, ignoreCase = true)) {
                return StopConditionDecision(
                    shouldStop = true,
                    reason = "Condição de parada atingida: resposta conteve \"$stopKeyword\"."
                )
            }
        }
        if (conditions.stopIfBatteryBelowPercent > 0 && batteryPercent in 0 until conditions.stopIfBatteryBelowPercent) {
            return StopConditionDecision(
                shouldStop = true,
                reason = "Parado por bateria baixa ($batteryPercent% < ${conditions.stopIfBatteryBelowPercent}%)."
            )
        }
        if (conditions.onlyOnWifi && !isWifiConnected) {
            return StopConditionDecision(
                shouldStop = true,
                reason = "Pausado: condição 'Somente no Wi-Fi' não atendida."
            )
        }
        if (conditions.onlyWhenCharging && !isCharging) {
            return StopConditionDecision(
                shouldStop = true,
                reason = "Pausado: condição 'Somente carregando' não atendida."
            )
        }
        return StopConditionDecision(shouldStop = false, reason = null)
    }

    /**
     * Parses official Meta WhatsApp Cloud API webhook JSON payloads into [WhatsAppInboxMessage] items.
     * Supports standard `entry[].changes[].value.messages[]` as well as flat relay arrays/objects.
     */
    @Suppress("UNCHECKED_CAST")
    fun parseMetaWhatsAppWebhook(rawJson: String): List<WhatsAppInboxMessage> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { mapAdapter.fromJson(rawJson) }.getOrNull() ?: return emptyList()
        val messages = mutableListOf<WhatsAppInboxMessage>()

        val entries = root["entry"] as? List<Map<String, Any?>>
        if (entries != null) {
            entries.forEach { entry ->
                val changes = entry["changes"] as? List<Map<String, Any?>> ?: return@forEach
                changes.forEach { change ->
                    val value = change["value"] as? Map<String, Any?> ?: return@forEach
                    val contactNames = mutableMapOf<String, String>()
                    val contacts = value["contacts"] as? List<Map<String, Any?>> ?: emptyList()
                    contacts.forEach { c ->
                        val waId = c["wa_id"]?.toString().orEmpty()
                        val profile = c["profile"] as? Map<String, Any?>
                        val name = profile?.get("name")?.toString().orEmpty()
                        if (waId.isNotBlank() && name.isNotBlank()) {
                            contactNames[waId] = name
                        }
                    }

                    val rawMsgs = value["messages"] as? List<Map<String, Any?>> ?: return@forEach
                    rawMsgs.forEach { msg ->
                        val id = msg["id"]?.toString().orEmpty().ifBlank { "wa_${System.nanoTime()}" }
                        val from = msg["from"]?.toString().orEmpty()
                        val senderName = contactNames[from] ?: from.ifBlank { "Contato WhatsApp" }
                        val tsSec = msg["timestamp"]?.toString()?.toLongOrNull()
                        val tsMs = if (tsSec != null && tsSec > 0) tsSec * 1000L else System.currentTimeMillis()
                        val type = msg["type"]?.toString().orEmpty()
                        val body = when (type) {
                            "text" -> {
                                val textObj = msg["text"] as? Map<String, Any?>
                                textObj?.get("body")?.toString().orEmpty()
                            }
                            "button" -> {
                                val btn = msg["button"] as? Map<String, Any?>
                                btn?.get("text")?.toString().orEmpty()
                            }
                            "interactive" -> {
                                val inter = msg["interactive"] as? Map<String, Any?>
                                val btnReply = inter?.get("button_reply") as? Map<String, Any?>
                                val listReply = inter?.get("list_reply") as? Map<String, Any?>
                                btnReply?.get("title")?.toString()
                                    ?: listReply?.get("title")?.toString()
                                    ?: "[Interativo]"
                            }
                            else -> {
                                val captionObj = msg[type] as? Map<String, Any?>
                                val caption = captionObj?.get("caption")?.toString().orEmpty()
                                if (caption.isNotBlank()) "[$type] $caption" else "[$type]"
                            }
                        }
                        if (from.isNotBlank() || body.isNotBlank()) {
                            messages.add(
                                WhatsAppInboxMessage(
                                    id = id,
                                    fromNumber = from,
                                    senderName = senderName,
                                    body = body.ifBlank { "(sem texto)" },
                                    timestampMs = tsMs,
                                    direction = "INBOUND"
                                )
                            )
                        }
                    }
                }
            }
            return messages
        }

        // Also support simple JSON relay format: { "messages": [ { "id", "from", "senderName", "body", "timestampMs" } ] }
        val flatMsgs = root["messages"] as? List<Map<String, Any?>> ?: return emptyList()
        flatMsgs.forEach { m ->
            val from = m["from"]?.toString() ?: m["fromNumber"]?.toString().orEmpty()
            val body = m["body"]?.toString() ?: m["text"]?.toString().orEmpty()
            if (from.isNotBlank() || body.isNotBlank()) {
                val id = m["id"]?.toString().orEmpty().ifBlank { "relay_${System.nanoTime()}" }
                val sender = m["senderName"]?.toString().orEmpty().ifBlank { from.ifBlank { "WhatsApp" } }
                val ts = (m["timestampMs"] as? Number)?.toLong() ?: System.currentTimeMillis()
                messages.add(
                    WhatsAppInboxMessage(
                        id = id,
                        fromNumber = from,
                        senderName = sender,
                        body = body.ifBlank { "(sem texto)" },
                        timestampMs = ts,
                        direction = m["direction"]?.toString()?.uppercase() ?: "INBOUND"
                    )
                )
            }
        }
        return messages
    }
}
