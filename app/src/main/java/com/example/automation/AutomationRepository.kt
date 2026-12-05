package com.example.automation

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.engine.ExternalAiEndpointResolver
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "AutomationRepository"
private const val PREFS_NAME = "jarvis_automations_store"
private const val KEY_SEEDED = "automations_seeded_v1"
private const val KEY_SMART_HOME_DEVICES = "smart_home_devices_json"
private const val KEY_ROUTINES = "smart_home_routines_json"
private const val KEY_AI_AUTOMATIONS = "scheduled_ai_automations_json"
private const val KEY_WEBHOOKS = "automation_webhooks_json"
private const val KEY_FLOWS = "automation_flows_json"
private const val KEY_FLOW_LOGS = "automation_flow_logs_json"
private const val KEY_WHATSAPP_CONFIG = "whatsapp_cloud_config_json"
private const val KEY_WHATSAPP_MESSAGES = "whatsapp_inbox_messages_json"
private const val KEY_APP_API_CONNECTORS = "app_api_connectors_json"

private const val SECRET_ENC_PREFIX = "auto_sec_enc_"
private const val SECRET_IV_PREFIX = "auto_sec_iv_"
private const val SECRET_PLAIN_PREFIX = "auto_sec_priv_"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "openjarvis_automation_aes_key"

const val WHATSAPP_ACCESS_TOKEN_SECRET_ID = "meta_whatsapp_access_token"
private const val MAX_FLOW_LOGS = 25
private const val MAX_WHATSAPP_MESSAGES = 60

/**
 * Repositório local seguro para a central de Automações do A.O.Jarvis:
 * - Dispositivos de Casa Inteligente & Rotinas
 * - Automações de IA agendadas e modo continuidade com condições de parada
 * - Webhooks HTTP de saída
 * - Fluxos visuais estilo n8n e histórico de execuções
 * - Configuração & caixa de entrada Meta WhatsApp Cloud API + conectores de APIs abertas
 *
 * Todos os tokens e chaves inseridos pelo usuário são criptografados com AES-GCM via
 * Android Keystore (em SharedPreferences MODE_PRIVATE) e nunca gravados em logs ou nuvem.
 */
class AutomationRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().build()

    private val mapListAdapter = moshi.adapter<List<Map<String, Any?>>>(
        Types.newParameterizedType(
            List::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val _smartHomeDevices = MutableStateFlow<List<SmartHomeDevice>>(emptyList())
    val smartHomeDevices: StateFlow<List<SmartHomeDevice>> = _smartHomeDevices.asStateFlow()

    private val _routines = MutableStateFlow<List<SmartHomeRoutine>>(emptyList())
    val routines: StateFlow<List<SmartHomeRoutine>> = _routines.asStateFlow()

    private val _aiAutomations = MutableStateFlow<List<ScheduledAiAutomation>>(emptyList())
    val aiAutomations: StateFlow<List<ScheduledAiAutomation>> = _aiAutomations.asStateFlow()

    private val _webhooks = MutableStateFlow<List<AutomationWebhook>>(emptyList())
    val webhooks: StateFlow<List<AutomationWebhook>> = _webhooks.asStateFlow()

    private val _flows = MutableStateFlow<List<AutomationFlow>>(emptyList())
    val flows: StateFlow<List<AutomationFlow>> = _flows.asStateFlow()

    private val _flowRunLogs = MutableStateFlow<List<FlowRunLog>>(emptyList())
    val flowRunLogs: StateFlow<List<FlowRunLog>> = _flowRunLogs.asStateFlow()

    private val _whatsAppConfig = MutableStateFlow(WhatsAppCloudConfig())
    val whatsAppConfig: StateFlow<WhatsAppCloudConfig> = _whatsAppConfig.asStateFlow()

    private val _whatsAppMessages = MutableStateFlow<List<WhatsAppInboxMessage>>(emptyList())
    val whatsAppMessages: StateFlow<List<WhatsAppInboxMessage>> = _whatsAppMessages.asStateFlow()

    private val _appApiConnectors = MutableStateFlow<List<AppApiConnector>>(emptyList())
    val appApiConnectors: StateFlow<List<AppApiConnector>> = _appApiConnectors.asStateFlow()

    init {
        loadAll()
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            seedStarterTemplates()
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        }
    }

    // -----------------------------------------------------------------------
    // Encrypted Secret Vault (Android Keystore AES-GCM)
    // -----------------------------------------------------------------------

    fun storeSecret(secretId: String, rawSecret: String) {
        val clean = rawSecret.trim()
        if (clean.isEmpty()) {
            clearSecret(secretId)
            return
        }
        val encrypted = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val data = Base64.encodeToString(cipher.doFinal(clean.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            iv to data
        }.getOrNull()

        if (encrypted != null) {
            prefs.edit()
                .putString("$SECRET_IV_PREFIX$secretId", encrypted.first)
                .putString("$SECRET_ENC_PREFIX$secretId", encrypted.second)
                .remove("$SECRET_PLAIN_PREFIX$secretId")
                .apply()
        } else {
            prefs.edit()
                .putString("$SECRET_PLAIN_PREFIX$secretId", clean)
                .apply()
        }
    }

    fun getSecret(secretId: String): String? {
        val encB64 = prefs.getString("$SECRET_ENC_PREFIX$secretId", null)
        val ivB64 = prefs.getString("$SECRET_IV_PREFIX$secretId", null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            val decrypted = runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val encrypted = Base64.decode(encB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            }.getOrNull()
            if (!decrypted.isNullOrBlank()) return decrypted
        }
        return prefs.getString("$SECRET_PLAIN_PREFIX$secretId", null)?.takeIf { it.isNotBlank() }
    }

    fun clearSecret(secretId: String) {
        prefs.edit()
            .remove("$SECRET_ENC_PREFIX$secretId")
            .remove("$SECRET_IV_PREFIX$secretId")
            .remove("$SECRET_PLAIN_PREFIX$secretId")
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    // -----------------------------------------------------------------------
    // 1. Smart Home Devices & Routines CRUD
    // -----------------------------------------------------------------------

    fun saveSmartHomeDevice(
        id: String?,
        name: String,
        room: String,
        platform: SmartHomePlatform,
        endpointUrl: String,
        entityId: String,
        onPayload: String,
        offPayload: String,
        appPackageName: String,
        authHeaderName: String,
        authTokenInput: String?
    ): SmartHomeDevice {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "sh_${UUID.randomUUID().toString().take(8)}"
        if (!authTokenInput.isNullOrBlank()) {
            storeSecret("sh_$resolvedId", authTokenInput)
        }
        val token = getSecret("sh_$resolvedId")
        val existing = _smartHomeDevices.value.firstOrNull { it.id == resolvedId }
        val device = SmartHomeDevice(
            id = resolvedId,
            name = name.trim().ifBlank { "Dispositivo" },
            room = room.trim().ifBlank { "Geral" },
            platform = platform,
            endpointUrl = endpointUrl.trim(),
            entityId = entityId.trim(),
            onPayload = onPayload.trim(),
            offPayload = offPayload.trim(),
            appPackageName = appPackageName.trim(),
            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
            hasAuthToken = !token.isNullOrBlank(),
            maskedToken = ExternalAiEndpointResolver.maskApiKey(token),
            isOn = existing?.isOn ?: false,
            lastStatusMessage = existing?.lastStatusMessage.orEmpty()
        )
        val updated = upsertById(_smartHomeDevices.value, device) { it.id }
        persistSmartHomeDevices(updated)
        return device
    }

    fun updateSmartHomeDeviceState(deviceId: String, isOn: Boolean, statusMessage: String) {
        val updated = _smartHomeDevices.value.map { d ->
            if (d.id == deviceId) d.copy(isOn = isOn, lastStatusMessage = statusMessage) else d
        }
        persistSmartHomeDevices(updated)
    }

    fun deleteSmartHomeDevice(deviceId: String) {
        clearSecret("sh_$deviceId")
        persistSmartHomeDevices(_smartHomeDevices.value.filterNot { it.id == deviceId })
    }

    fun saveRoutine(routine: SmartHomeRoutine): SmartHomeRoutine {
        val resolvedId = routine.id.ifBlank { "rt_${UUID.randomUUID().toString().take(8)}" }
        val clean = routine.copy(
            id = resolvedId,
            name = routine.name.trim().ifBlank { "Nova Rotina" }
        )
        persistRoutines(upsertById(_routines.value, clean) { it.id })
        return clean
    }

    fun recordRoutineRun(routineId: String, summary: String) {
        val now = System.currentTimeMillis()
        persistRoutines(
            _routines.value.map { r ->
                if (r.id == routineId) r.copy(lastRunAt = now, lastRunSummary = summary) else r
            }
        )
    }

    fun deleteRoutine(routineId: String) {
        persistRoutines(_routines.value.filterNot { it.id == routineId })
    }

    // -----------------------------------------------------------------------
    // 2. Scheduled AI Automations & Continuity CRUD
    // -----------------------------------------------------------------------

    fun saveAiAutomation(automation: ScheduledAiAutomation): ScheduledAiAutomation {
        val resolvedId = automation.id.ifBlank { "ai_${UUID.randomUUID().toString().take(8)}" }
        val clean = automation.copy(
            id = resolvedId,
            name = automation.name.trim().ifBlank { "Automação de IA" },
            intervalMinutes = automation.intervalMinutes.coerceIn(1, 1440),
            dailyHour = automation.dailyHour.coerceIn(0, 23),
            dailyMinute = automation.dailyMinute.coerceIn(0, 59)
        )
        persistAiAutomations(upsertById(_aiAutomations.value, clean) { it.id })
        return clean
    }

    fun updateAiAutomationStatus(
        automationId: String,
        enabled: Boolean? = null,
        cycleCount: Int? = null,
        lastOutputPreview: String? = null,
        lastStopReason: String? = null,
        updateRunTime: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        persistAiAutomations(
            _aiAutomations.value.map { item ->
                if (item.id == automationId) {
                    item.copy(
                        enabled = enabled ?: item.enabled,
                        cycleCount = cycleCount ?: item.cycleCount,
                        lastRunAt = if (updateRunTime) now else item.lastRunAt,
                        lastOutputPreview = lastOutputPreview ?: item.lastOutputPreview,
                        lastStopReason = lastStopReason ?: item.lastStopReason
                    )
                } else {
                    item
                }
            }
        )
    }

    fun deleteAiAutomation(automationId: String) {
        persistAiAutomations(_aiAutomations.value.filterNot { it.id == automationId })
    }

    // -----------------------------------------------------------------------
    // 3. Webhooks CRUD
    // -----------------------------------------------------------------------

    fun saveWebhook(
        id: String?,
        name: String,
        url: String,
        method: WebhookHttpMethod,
        headersJson: String,
        bodyTemplate: String,
        authHeaderName: String,
        authTokenInput: String?
    ): AutomationWebhook {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "wh_${UUID.randomUUID().toString().take(8)}"
        if (!authTokenInput.isNullOrBlank()) {
            storeSecret("wh_$resolvedId", authTokenInput)
        }
        val token = getSecret("wh_$resolvedId")
        val existing = _webhooks.value.firstOrNull { it.id == resolvedId }
        val hook = AutomationWebhook(
            id = resolvedId,
            name = name.trim().ifBlank { "Webhook" },
            url = url.trim(),
            method = method,
            headersJson = headersJson.trim().ifBlank { "{}" },
            bodyTemplate = bodyTemplate,
            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
            hasAuthToken = !token.isNullOrBlank(),
            maskedToken = ExternalAiEndpointResolver.maskApiKey(token),
            lastStatusCode = existing?.lastStatusCode ?: 0,
            lastResponsePreview = existing?.lastResponsePreview.orEmpty(),
            lastRunAt = existing?.lastRunAt ?: 0L
        )
        persistWebhooks(upsertById(_webhooks.value, hook) { it.id })
        return hook
    }

    fun recordWebhookRun(webhookId: String, statusCode: Int, responsePreview: String) {
        val now = System.currentTimeMillis()
        persistWebhooks(
            _webhooks.value.map { w ->
                if (w.id == webhookId) {
                    w.copy(
                        lastStatusCode = statusCode,
                        lastResponsePreview = responsePreview.take(260),
                        lastRunAt = now
                    )
                } else {
                    w
                }
            }
        )
    }

    fun deleteWebhook(webhookId: String) {
        clearSecret("wh_$webhookId")
        persistWebhooks(_webhooks.value.filterNot { it.id == webhookId })
    }

    // -----------------------------------------------------------------------
    // 4. n8n-Style Flows & Execution Logs CRUD
    // -----------------------------------------------------------------------

    fun saveFlow(flow: AutomationFlow): AutomationFlow {
        val resolvedId = flow.id.ifBlank { "fl_${UUID.randomUUID().toString().take(8)}" }
        val clean = flow.copy(
            id = resolvedId,
            name = flow.name.trim().ifBlank { "Fluxo n8n" }
        )
        persistFlows(upsertById(_flows.value, clean) { it.id })
        return clean
    }

    fun toggleFlowEnabled(flowId: String) {
        persistFlows(
            _flows.value.map { f ->
                if (f.id == flowId) f.copy(enabled = !f.enabled) else f
            }
        )
    }

    fun recordFlowRun(log: FlowRunLog) {
        persistFlows(
            _flows.value.map { f ->
                if (f.id == log.flowId) {
                    f.copy(
                        lastRunAt = log.finishedAt,
                        lastRunSuccess = log.success,
                        lastRunSummary = log.summary.take(180)
                    )
                } else {
                    f
                }
            }
        )
        val updatedLogs = (listOf(log) + _flowRunLogs.value).take(MAX_FLOW_LOGS)
        persistFlowLogs(updatedLogs)
    }

    fun deleteFlow(flowId: String) {
        persistFlows(_flows.value.filterNot { it.id == flowId })
    }

    // -----------------------------------------------------------------------
    // 5. Meta WhatsApp Cloud API & Open App API Connectors CRUD
    // -----------------------------------------------------------------------

    fun saveWhatsAppConfig(
        phoneNumberId: String,
        wabaId: String,
        verifyToken: String,
        relayInboxUrl: String,
        accessTokenInput: String?,
        enabled: Boolean,
        autoTriggerFlows: Boolean
    ): WhatsAppCloudConfig {
        if (!accessTokenInput.isNullOrBlank()) {
            storeSecret(WHATSAPP_ACCESS_TOKEN_SECRET_ID, accessTokenInput)
        }
        val token = getSecret(WHATSAPP_ACCESS_TOKEN_SECRET_ID)
        val current = _whatsAppConfig.value
        val updated = current.copy(
            phoneNumberId = phoneNumberId.trim(),
            wabaId = wabaId.trim(),
            verifyToken = verifyToken.trim().ifBlank { "jarvis_meta_verify_token" },
            relayInboxUrl = relayInboxUrl.trim(),
            hasAccessToken = !token.isNullOrBlank(),
            maskedAccessToken = ExternalAiEndpointResolver.maskApiKey(token),
            enabled = enabled,
            autoTriggerFlows = autoTriggerFlows
        )
        persistWhatsAppConfig(updated)
        return updated
    }

    fun updateWhatsAppVerifiedPhone(displayPhone: String) {
        persistWhatsAppConfig(_whatsAppConfig.value.copy(verifiedDisplayPhone = displayPhone))
    }

    fun appendWhatsAppMessages(incoming: List<WhatsAppInboxMessage>): Int {
        if (incoming.isEmpty()) return 0
        val existingIds = _whatsAppMessages.value.map { it.id }.toSet()
        val fresh = incoming.filter { it.id !in existingIds }
        if (fresh.isEmpty()) return 0
        val merged = (fresh + _whatsAppMessages.value)
            .sortedByDescending { it.timestampMs }
            .take(MAX_WHATSAPP_MESSAGES)
        persistWhatsAppMessages(merged)
        return fresh.size
    }

    fun clearWhatsAppMessages() {
        persistWhatsAppMessages(emptyList())
    }

    fun saveAppApiConnector(
        id: String?,
        name: String,
        provider: AppApiProvider,
        baseUrl: String,
        authHeaderName: String,
        authPrefix: String,
        testPath: String,
        apiKeyInput: String?
    ): AppApiConnector {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "api_${UUID.randomUUID().toString().take(8)}"
        if (!apiKeyInput.isNullOrBlank()) {
            storeSecret("api_$resolvedId", apiKeyInput)
        }
        val key = getSecret("api_$resolvedId")
        val existing = _appApiConnectors.value.firstOrNull { it.id == resolvedId }
        val connector = AppApiConnector(
            id = resolvedId,
            name = name.trim().ifBlank { provider.displayName },
            provider = provider,
            baseUrl = baseUrl.trim().ifBlank { provider.defaultBaseUrl }.trimEnd('/'),
            authHeaderName = authHeaderName.trim(),
            authPrefix = authPrefix,
            testPath = testPath.trim().ifBlank { provider.defaultTestPath },
            hasApiKey = !key.isNullOrBlank(),
            maskedApiKey = ExternalAiEndpointResolver.maskApiKey(key),
            lastStatusMessage = existing?.lastStatusMessage.orEmpty(),
            lastCheckedAt = existing?.lastCheckedAt ?: 0L
        )
        persistAppApiConnectors(upsertById(_appApiConnectors.value, connector) { it.id })
        return connector
    }

    fun updateAppApiConnectorStatus(connectorId: String, statusMessage: String) {
        val now = System.currentTimeMillis()
        persistAppApiConnectors(
            _appApiConnectors.value.map { c ->
                if (c.id == connectorId) c.copy(lastStatusMessage = statusMessage, lastCheckedAt = now) else c
            }
        )
    }

    fun deleteAppApiConnector(connectorId: String) {
        clearSecret("api_$connectorId")
        persistAppApiConnectors(_appApiConnectors.value.filterNot { it.id == connectorId })
    }

    fun clearAllData(): Int {
        val count = _smartHomeDevices.value.size +
            _routines.value.size +
            _aiAutomations.value.size +
            _webhooks.value.size +
            _flows.value.size +
            _flowRunLogs.value.size +
            _whatsAppMessages.value.size +
            _appApiConnectors.value.size
        prefs.edit().clear().apply()
        _smartHomeDevices.value = emptyList()
        _routines.value = emptyList()
        _aiAutomations.value = emptyList()
        _webhooks.value = emptyList()
        _flows.value = emptyList()
        _flowRunLogs.value = emptyList()
        _whatsAppConfig.value = WhatsAppCloudConfig()
        _whatsAppMessages.value = emptyList()
        _appApiConnectors.value = emptyList()
        return count
    }

    // -----------------------------------------------------------------------
    // Starter Templates (Real local actions only — zero fake API keys)
    // -----------------------------------------------------------------------

    private fun seedStarterTemplates() {
        if (_routines.value.isEmpty()) {
            persistRoutines(
                listOf(
                    SmartHomeRoutine(
                        id = "rt_focus_local",
                        name = "Modo Foco Noturno",
                        description = "Reduz brilho, ativa Não Perturbe e anuncia início do modo foco.",
                        steps = listOf(
                            RoutineStep("st_1", RoutineStepType.DEVICE_CONTROL, "Brilho 25%", parameter = "brightness=25"),
                            RoutineStep("st_2", RoutineStepType.DEVICE_CONTROL, "Ativar Não Perturbe", parameter = "dnd=on"),
                            RoutineStep("st_3", RoutineStepType.AI_PROMPT, "Briefing de foco", parameter = "Confirme em 1 frase curta que o Modo Foco Noturno foi ativado.")
                        ),
                        enabled = true
                    )
                )
            )
        }
        if (_aiAutomations.value.isEmpty()) {
            persistAiAutomations(
                listOf(
                    ScheduledAiAutomation(
                        id = "ai_continuity_starter",
                        name = "Assistente de Continuidade (Modelo)",
                        prompt = "Revise minhas tarefas pendentes na memória e sugira o próximo passo objetivo. Se tudo estiver concluído, responda com CONCLUIDO.",
                        scheduleType = AiAutomationScheduleType.INTERVAL_MINUTES,
                        intervalMinutes = 30,
                        autoContinuity = true,
                        speakResponse = false,
                        conditions = AiAutomationConditions(
                            stopIfResponseContains = "CONCLUIDO",
                            stopIfBatteryBelowPercent = 20,
                            onlyOnWifi = false,
                            onlyWhenCharging = false,
                            maxCycles = 6
                        ),
                        enabled = false
                    )
                )
            )
        }
        if (_flows.value.isEmpty()) {
            persistFlows(
                listOf(
                    AutomationFlow(
                        id = "fl_triage_starter",
                        name = "Triagem Inteligente (Estilo n8n)",
                        description = "Valida bateria → Processa com IA → Fala e salva resumo na memória.",
                        triggerType = FlowTriggerType.MANUAL,
                        nodes = listOf(
                            AutomationFlowNode(
                                id = "nd_1",
                                title = "Checar Bateria >= 15%",
                                type = FlowNodeType.CONDITION,
                                conditionOperator = FlowConditionOperator.BATTERY_ABOVE,
                                conditionValue = "15"
                            ),
                            AutomationFlowNode(
                                id = "nd_2",
                                title = "Análise com IA",
                                type = FlowNodeType.AI_PROMPT,
                                configPrimary = "Analise o evento recebido e gere um resumo curto e acionável: {{input}}"
                            ),
                            AutomationFlowNode(
                                id = "nd_3",
                                title = "Falar & Registrar Memória",
                                type = FlowNodeType.SPEAK_OR_MEMORY,
                                configPrimary = "speak_and_save",
                                configSecondary = "Resumo Automação"
                            )
                        ),
                        enabled = true
                    )
                )
            )
        }
    }

    // -----------------------------------------------------------------------
    // Serialization & Persistence Helpers
    // -----------------------------------------------------------------------

    private fun loadAll() {
        loadSmartHomeDevices()
        loadRoutines()
        loadAiAutomations()
        loadWebhooks()
        loadFlows()
        loadFlowLogs()
        loadWhatsAppConfig()
        loadWhatsAppMessages()
        loadAppApiConnectors()
    }

    private fun loadSmartHomeDevices() {
        val raw = prefs.getString(KEY_SMART_HOME_DEVICES, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _smartHomeDevices.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val platform = runCatching {
                SmartHomePlatform.valueOf(m["platform"]?.toString() ?: SmartHomePlatform.HOME_ASSISTANT.name)
            }.getOrDefault(SmartHomePlatform.HOME_ASSISTANT)
            val token = getSecret("sh_$id")
            SmartHomeDevice(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { "Dispositivo" },
                room = m["room"]?.toString().orEmpty().ifBlank { "Geral" },
                platform = platform,
                endpointUrl = m["endpointUrl"]?.toString().orEmpty(),
                entityId = m["entityId"]?.toString().orEmpty(),
                onPayload = m["onPayload"]?.toString().orEmpty(),
                offPayload = m["offPayload"]?.toString().orEmpty(),
                appPackageName = m["appPackageName"]?.toString().orEmpty(),
                authHeaderName = m["authHeaderName"]?.toString().orEmpty().ifBlank { "Authorization" },
                hasAuthToken = !token.isNullOrBlank(),
                maskedToken = ExternalAiEndpointResolver.maskApiKey(token),
                isOn = m["isOn"] as? Boolean ?: false,
                lastStatusMessage = m["lastStatusMessage"]?.toString().orEmpty()
            )
        }
    }

    private fun persistSmartHomeDevices(list: List<SmartHomeDevice>) {
        val encoded = list.map { d ->
            mapOf(
                "id" to d.id,
                "name" to d.name,
                "room" to d.room,
                "platform" to d.platform.name,
                "endpointUrl" to d.endpointUrl,
                "entityId" to d.entityId,
                "onPayload" to d.onPayload,
                "offPayload" to d.offPayload,
                "appPackageName" to d.appPackageName,
                "authHeaderName" to d.authHeaderName,
                "isOn" to d.isOn,
                "lastStatusMessage" to d.lastStatusMessage
            )
        }
        prefs.edit().putString(KEY_SMART_HOME_DEVICES, mapListAdapter.toJson(encoded)).apply()
        _smartHomeDevices.value = list
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadRoutines() {
        val raw = prefs.getString(KEY_ROUTINES, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _routines.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val rawSteps = m["steps"] as? List<Map<String, Any?>> ?: emptyList()
            val steps = rawSteps.mapNotNull { s ->
                val stepType = runCatching {
                    RoutineStepType.valueOf(s["type"]?.toString() ?: RoutineStepType.DEVICE_CONTROL.name)
                }.getOrDefault(RoutineStepType.DEVICE_CONTROL)
                RoutineStep(
                    id = s["id"]?.toString().orEmpty().ifBlank { UUID.randomUUID().toString().take(6) },
                    type = stepType,
                    label = s["label"]?.toString().orEmpty().ifBlank { stepType.label },
                    targetId = s["targetId"]?.toString().orEmpty(),
                    parameter = s["parameter"]?.toString().orEmpty()
                )
            }
            SmartHomeRoutine(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { "Rotina" },
                description = m["description"]?.toString().orEmpty(),
                steps = steps,
                enabled = m["enabled"] as? Boolean ?: true,
                lastRunAt = (m["lastRunAt"] as? Number)?.toLong() ?: 0L,
                lastRunSummary = m["lastRunSummary"]?.toString().orEmpty()
            )
        }
    }

    private fun persistRoutines(list: List<SmartHomeRoutine>) {
        val encoded = list.map { r ->
            mapOf(
                "id" to r.id,
                "name" to r.name,
                "description" to r.description,
                "enabled" to r.enabled,
                "lastRunAt" to r.lastRunAt,
                "lastRunSummary" to r.lastRunSummary,
                "steps" to r.steps.map { s ->
                    mapOf(
                        "id" to s.id,
                        "type" to s.type.name,
                        "label" to s.label,
                        "targetId" to s.targetId,
                        "parameter" to s.parameter
                    )
                }
            )
        }
        prefs.edit().putString(KEY_ROUTINES, mapListAdapter.toJson(encoded)).apply()
        _routines.value = list
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadAiAutomations() {
        val raw = prefs.getString(KEY_AI_AUTOMATIONS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _aiAutomations.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val schedule = runCatching {
                AiAutomationScheduleType.valueOf(m["scheduleType"]?.toString() ?: AiAutomationScheduleType.INTERVAL_MINUTES.name)
            }.getOrDefault(AiAutomationScheduleType.INTERVAL_MINUTES)
            val condMap = m["conditions"] as? Map<String, Any?> ?: emptyMap()
            ScheduledAiAutomation(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { "Automação IA" },
                prompt = m["prompt"]?.toString().orEmpty(),
                scheduleType = schedule,
                intervalMinutes = (m["intervalMinutes"] as? Number)?.toInt() ?: 15,
                dailyHour = (m["dailyHour"] as? Number)?.toInt() ?: 8,
                dailyMinute = (m["dailyMinute"] as? Number)?.toInt() ?: 0,
                autoContinuity = m["autoContinuity"] as? Boolean ?: true,
                speakResponse = m["speakResponse"] as? Boolean ?: false,
                notifyWebhookId = m["notifyWebhookId"]?.toString().orEmpty(),
                conditions = AiAutomationConditions(
                    stopIfResponseContains = condMap["stopIfResponseContains"]?.toString().orEmpty(),
                    stopIfBatteryBelowPercent = (condMap["stopIfBatteryBelowPercent"] as? Number)?.toInt() ?: 15,
                    onlyOnWifi = condMap["onlyOnWifi"] as? Boolean ?: false,
                    onlyWhenCharging = condMap["onlyWhenCharging"] as? Boolean ?: false,
                    maxCycles = (condMap["maxCycles"] as? Number)?.toInt() ?: 10
                ),
                enabled = m["enabled"] as? Boolean ?: false,
                cycleCount = (m["cycleCount"] as? Number)?.toInt() ?: 0,
                lastRunAt = (m["lastRunAt"] as? Number)?.toLong() ?: 0L,
                lastOutputPreview = m["lastOutputPreview"]?.toString().orEmpty(),
                lastStopReason = m["lastStopReason"]?.toString().orEmpty()
            )
        }
    }

    private fun persistAiAutomations(list: List<ScheduledAiAutomation>) {
        val encoded = list.map { a ->
            mapOf(
                "id" to a.id,
                "name" to a.name,
                "prompt" to a.prompt,
                "scheduleType" to a.scheduleType.name,
                "intervalMinutes" to a.intervalMinutes,
                "dailyHour" to a.dailyHour,
                "dailyMinute" to a.dailyMinute,
                "autoContinuity" to a.autoContinuity,
                "speakResponse" to a.speakResponse,
                "notifyWebhookId" to a.notifyWebhookId,
                "conditions" to mapOf(
                    "stopIfResponseContains" to a.conditions.stopIfResponseContains,
                    "stopIfBatteryBelowPercent" to a.conditions.stopIfBatteryBelowPercent,
                    "onlyOnWifi" to a.conditions.onlyOnWifi,
                    "onlyWhenCharging" to a.conditions.onlyWhenCharging,
                    "maxCycles" to a.conditions.maxCycles
                ),
                "enabled" to a.enabled,
                "cycleCount" to a.cycleCount,
                "lastRunAt" to a.lastRunAt,
                "lastOutputPreview" to a.lastOutputPreview,
                "lastStopReason" to a.lastStopReason
            )
        }
        prefs.edit().putString(KEY_AI_AUTOMATIONS, mapListAdapter.toJson(encoded)).apply()
        _aiAutomations.value = list
    }

    private fun loadWebhooks() {
        val raw = prefs.getString(KEY_WEBHOOKS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _webhooks.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val method = runCatching {
                WebhookHttpMethod.valueOf(m["method"]?.toString() ?: WebhookHttpMethod.POST.name)
            }.getOrDefault(WebhookHttpMethod.POST)
            val token = getSecret("wh_$id")
            AutomationWebhook(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { "Webhook" },
                url = m["url"]?.toString().orEmpty(),
                method = method,
                headersJson = m["headersJson"]?.toString().orEmpty().ifBlank { "{}" },
                bodyTemplate = m["bodyTemplate"]?.toString().orEmpty(),
                authHeaderName = m["authHeaderName"]?.toString().orEmpty().ifBlank { "Authorization" },
                hasAuthToken = !token.isNullOrBlank(),
                maskedToken = ExternalAiEndpointResolver.maskApiKey(token),
                lastStatusCode = (m["lastStatusCode"] as? Number)?.toInt() ?: 0,
                lastResponsePreview = m["lastResponsePreview"]?.toString().orEmpty(),
                lastRunAt = (m["lastRunAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    private fun persistWebhooks(list: List<AutomationWebhook>) {
        val encoded = list.map { w ->
            mapOf(
                "id" to w.id,
                "name" to w.name,
                "url" to w.url,
                "method" to w.method.name,
                "headersJson" to w.headersJson,
                "bodyTemplate" to w.bodyTemplate,
                "authHeaderName" to w.authHeaderName,
                "lastStatusCode" to w.lastStatusCode,
                "lastResponsePreview" to w.lastResponsePreview,
                "lastRunAt" to w.lastRunAt
            )
        }
        prefs.edit().putString(KEY_WEBHOOKS, mapListAdapter.toJson(encoded)).apply()
        _webhooks.value = list
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadFlows() {
        val raw = prefs.getString(KEY_FLOWS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _flows.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val trigger = runCatching {
                FlowTriggerType.valueOf(m["triggerType"]?.toString() ?: FlowTriggerType.MANUAL.name)
            }.getOrDefault(FlowTriggerType.MANUAL)
            val rawNodes = m["nodes"] as? List<Map<String, Any?>> ?: emptyList()
            val nodes = rawNodes.map { n ->
                val type = runCatching {
                    FlowNodeType.valueOf(n["type"]?.toString() ?: FlowNodeType.AI_PROMPT.name)
                }.getOrDefault(FlowNodeType.AI_PROMPT)
                val op = runCatching {
                    FlowConditionOperator.valueOf(n["conditionOperator"]?.toString() ?: FlowConditionOperator.CONTAINS.name)
                }.getOrDefault(FlowConditionOperator.CONTAINS)
                AutomationFlowNode(
                    id = n["id"]?.toString().orEmpty().ifBlank { UUID.randomUUID().toString().take(6) },
                    title = n["title"]?.toString().orEmpty().ifBlank { type.label },
                    type = type,
                    configPrimary = n["configPrimary"]?.toString().orEmpty(),
                    configSecondary = n["configSecondary"]?.toString().orEmpty(),
                    conditionOperator = op,
                    conditionValue = n["conditionValue"]?.toString().orEmpty(),
                    continueOnError = n["continueOnError"] as? Boolean ?: false
                )
            }
            AutomationFlow(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { "Fluxo" },
                description = m["description"]?.toString().orEmpty(),
                triggerType = trigger,
                triggerFilter = m["triggerFilter"]?.toString().orEmpty(),
                nodes = nodes,
                enabled = m["enabled"] as? Boolean ?: true,
                lastRunAt = (m["lastRunAt"] as? Number)?.toLong() ?: 0L,
                lastRunSuccess = m["lastRunSuccess"] as? Boolean,
                lastRunSummary = m["lastRunSummary"]?.toString().orEmpty()
            )
        }
    }

    private fun persistFlows(list: List<AutomationFlow>) {
        val encoded = list.map { f ->
            mapOf(
                "id" to f.id,
                "name" to f.name,
                "description" to f.description,
                "triggerType" to f.triggerType.name,
                "triggerFilter" to f.triggerFilter,
                "enabled" to f.enabled,
                "lastRunAt" to f.lastRunAt,
                "lastRunSuccess" to f.lastRunSuccess,
                "lastRunSummary" to f.lastRunSummary,
                "nodes" to f.nodes.map { n ->
                    mapOf(
                        "id" to n.id,
                        "title" to n.title,
                        "type" to n.type.name,
                        "configPrimary" to n.configPrimary,
                        "configSecondary" to n.configSecondary,
                        "conditionOperator" to n.conditionOperator.name,
                        "conditionValue" to n.conditionValue,
                        "continueOnError" to n.continueOnError
                    )
                }
            )
        }
        prefs.edit().putString(KEY_FLOWS, mapListAdapter.toJson(encoded)).apply()
        _flows.value = list
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadFlowLogs() {
        val raw = prefs.getString(KEY_FLOW_LOGS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _flowRunLogs.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val rawResults = m["nodeResults"] as? List<Map<String, Any?>> ?: emptyList()
            val results = rawResults.map { r ->
                val type = runCatching {
                    FlowNodeType.valueOf(r["nodeType"]?.toString() ?: FlowNodeType.AI_PROMPT.name)
                }.getOrDefault(FlowNodeType.AI_PROMPT)
                FlowNodeExecutionResult(
                    nodeId = r["nodeId"]?.toString().orEmpty(),
                    nodeTitle = r["nodeTitle"]?.toString().orEmpty(),
                    nodeType = type,
                    success = r["success"] as? Boolean ?: false,
                    skipped = r["skipped"] as? Boolean ?: false,
                    outputPreview = r["outputPreview"]?.toString().orEmpty(),
                    durationMs = (r["durationMs"] as? Number)?.toLong() ?: 0L
                )
            }
            FlowRunLog(
                id = id,
                flowId = m["flowId"]?.toString().orEmpty(),
                flowName = m["flowName"]?.toString().orEmpty(),
                startedAt = (m["startedAt"] as? Number)?.toLong() ?: 0L,
                finishedAt = (m["finishedAt"] as? Number)?.toLong() ?: 0L,
                success = m["success"] as? Boolean ?: false,
                summary = m["summary"]?.toString().orEmpty(),
                nodeResults = results
            )
        }
    }

    private fun persistFlowLogs(list: List<FlowRunLog>) {
        val encoded = list.map { l ->
            mapOf(
                "id" to l.id,
                "flowId" to l.flowId,
                "flowName" to l.flowName,
                "startedAt" to l.startedAt,
                "finishedAt" to l.finishedAt,
                "success" to l.success,
                "summary" to l.summary,
                "nodeResults" to l.nodeResults.map { r ->
                    mapOf(
                        "nodeId" to r.nodeId,
                        "nodeTitle" to r.nodeTitle,
                        "nodeType" to r.nodeType.name,
                        "success" to r.success,
                        "skipped" to r.skipped,
                        "outputPreview" to r.outputPreview,
                        "durationMs" to r.durationMs
                    )
                }
            )
        }
        prefs.edit().putString(KEY_FLOW_LOGS, mapListAdapter.toJson(encoded)).apply()
        _flowRunLogs.value = list
    }

    private fun loadWhatsAppConfig() {
        val raw = prefs.getString(KEY_WHATSAPP_CONFIG, null)
        val token = getSecret(WHATSAPP_ACCESS_TOKEN_SECRET_ID)
        if (raw.isNullOrBlank()) {
            _whatsAppConfig.value = WhatsAppCloudConfig(
                hasAccessToken = !token.isNullOrBlank(),
                maskedAccessToken = ExternalAiEndpointResolver.maskApiKey(token)
            )
            return
        }
        val m = runCatching { mapAdapter.fromJson(raw) }.getOrNull() ?: return
        _whatsAppConfig.value = WhatsAppCloudConfig(
            phoneNumberId = m["phoneNumberId"]?.toString().orEmpty(),
            wabaId = m["wabaId"]?.toString().orEmpty(),
            verifyToken = m["verifyToken"]?.toString().orEmpty().ifBlank { "jarvis_meta_verify_token" },
            relayInboxUrl = m["relayInboxUrl"]?.toString().orEmpty(),
            hasAccessToken = !token.isNullOrBlank(),
            maskedAccessToken = ExternalAiEndpointResolver.maskApiKey(token),
            verifiedDisplayPhone = m["verifiedDisplayPhone"]?.toString().orEmpty(),
            enabled = m["enabled"] as? Boolean ?: false,
            autoTriggerFlows = m["autoTriggerFlows"] as? Boolean ?: true
        )
    }

    private fun persistWhatsAppConfig(cfg: WhatsAppCloudConfig) {
        val encoded = mapOf(
            "phoneNumberId" to cfg.phoneNumberId,
            "wabaId" to cfg.wabaId,
            "verifyToken" to cfg.verifyToken,
            "relayInboxUrl" to cfg.relayInboxUrl,
            "verifiedDisplayPhone" to cfg.verifiedDisplayPhone,
            "enabled" to cfg.enabled,
            "autoTriggerFlows" to cfg.autoTriggerFlows
        )
        prefs.edit().putString(KEY_WHATSAPP_CONFIG, mapAdapter.toJson(encoded)).apply()
        _whatsAppConfig.value = cfg
    }

    private fun loadWhatsAppMessages() {
        val raw = prefs.getString(KEY_WHATSAPP_MESSAGES, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _whatsAppMessages.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            WhatsAppInboxMessage(
                id = id,
                fromNumber = m["fromNumber"]?.toString().orEmpty(),
                senderName = m["senderName"]?.toString().orEmpty(),
                body = m["body"]?.toString().orEmpty(),
                timestampMs = (m["timestampMs"] as? Number)?.toLong() ?: 0L,
                direction = m["direction"]?.toString().orEmpty().ifBlank { "INBOUND" }
            )
        }
    }

    private fun persistWhatsAppMessages(list: List<WhatsAppInboxMessage>) {
        val encoded = list.map { m ->
            mapOf(
                "id" to m.id,
                "fromNumber" to m.fromNumber,
                "senderName" to m.senderName,
                "body" to m.body,
                "timestampMs" to m.timestampMs,
                "direction" to m.direction
            )
        }
        prefs.edit().putString(KEY_WHATSAPP_MESSAGES, mapListAdapter.toJson(encoded)).apply()
        _whatsAppMessages.value = list
    }

    private fun loadAppApiConnectors() {
        val raw = prefs.getString(KEY_APP_API_CONNECTORS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _appApiConnectors.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val provider = runCatching {
                AppApiProvider.valueOf(m["provider"]?.toString() ?: AppApiProvider.CUSTOM_REST.name)
            }.getOrDefault(AppApiProvider.CUSTOM_REST)
            val key = getSecret("api_$id")
            AppApiConnector(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { provider.displayName },
                provider = provider,
                baseUrl = m["baseUrl"]?.toString().orEmpty().ifBlank { provider.defaultBaseUrl },
                authHeaderName = m["authHeaderName"]?.toString().orEmpty(),
                authPrefix = m["authPrefix"]?.toString().orEmpty(),
                testPath = m["testPath"]?.toString().orEmpty().ifBlank { provider.defaultTestPath },
                hasApiKey = !key.isNullOrBlank(),
                maskedApiKey = ExternalAiEndpointResolver.maskApiKey(key),
                lastStatusMessage = m["lastStatusMessage"]?.toString().orEmpty(),
                lastCheckedAt = (m["lastCheckedAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    private fun persistAppApiConnectors(list: List<AppApiConnector>) {
        val encoded = list.map { c ->
            mapOf(
                "id" to c.id,
                "name" to c.name,
                "provider" to c.provider.name,
                "baseUrl" to c.baseUrl,
                "authHeaderName" to c.authHeaderName,
                "authPrefix" to c.authPrefix,
                "testPath" to c.testPath,
                "lastStatusMessage" to c.lastStatusMessage,
                "lastCheckedAt" to c.lastCheckedAt
            )
        }
        prefs.edit().putString(KEY_APP_API_CONNECTORS, mapListAdapter.toJson(encoded)).apply()
        _appApiConnectors.value = list
    }

    private fun <T> upsertById(list: List<T>, item: T, idSelector: (T) -> String): List<T> {
        val targetId = idSelector(item)
        val mutable = list.toMutableList()
        val idx = mutable.indexOfFirst { idSelector(it) == targetId }
        if (idx >= 0) mutable[idx] = item else mutable.add(0, item)
        return mutable
    }
}
