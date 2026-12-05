package com.example.automation

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.core.BatteryStatusMonitor
import com.example.core.DeviceSettingsController
import com.example.data.JarvisDatabase
import com.example.data.MemoryEntity
import com.example.engine.ExternalAiEndpointResolver
import com.example.engine.InferenceStreamEvent
import com.example.engine.NetworkEngineManager
import com.example.state.CommandSource
import com.example.state.ConversationStateManager
import com.example.voice.NativeSpeechController
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "AutomationEngine"
private const val META_GRAPH_VERSION = "v21.0"

data class AutomationActionResult(
    val success: Boolean,
    val message: String,
    val output: String = ""
)

/**
 * Motor real de execução da aba Automações:
 * - Casa Inteligente (Home Assistant REST API, Philips Hue Bridge, HTTP/ESPHome/Tasmota, Apps 3º)
 * - Rotinas multi-etapas
 * - Automações de IA agendadas e modo continuidade com guardas reais de bateria/Wi-Fi/palavra-chave
 * - Webhooks HTTP de saída com interpolação de variáveis
 * - Fluxos visuais estilo n8n com execução sequencial de nós e histórico completo
 * - Meta WhatsApp Cloud API (verificação, envio, leitura via Webhook LAN ou Relay + resumo IA)
 * - Conectores de APIs abertas de outros apps (Telegram, Notion, Discord, Slack, Spotify, GitHub, REST)
 */
class AutomationEngine(
    private val context: Context,
    private val repository: AutomationRepository,
    private val conversationStateManager: ConversationStateManager,
    private val deviceSettingsController: DeviceSettingsController,
    private val networkEngineManager: NetworkEngineManager,
    private val speechController: NativeSpeechController,
    private val database: JarvisDatabase
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val aiJobs = ConcurrentHashMap<String, Job>()

    private val _aiRuntimeState = MutableStateFlow(AiAutomationRuntimeState())
    val aiRuntimeState: StateFlow<AiAutomationRuntimeState> = _aiRuntimeState.asStateFlow()

    private val _isExecutingFlow = MutableStateFlow(false)
    val isExecutingFlow: StateFlow<Boolean> = _isExecutingFlow.asStateFlow()

    // -----------------------------------------------------------------------
    // 1. Smart Home Execution (Real HTTP & App Launch)
    // -----------------------------------------------------------------------

    suspend fun controlSmartHomeDevice(
        deviceId: String,
        turnOn: Boolean? = null
    ): AutomationActionResult = withContext(Dispatchers.IO) {
        val device = repository.smartHomeDevices.value.firstOrNull { it.id == deviceId }
            ?: return@withContext AutomationActionResult(false, "Dispositivo não encontrado.")
        val targetOn = turnOn ?: !device.isOn

        if (device.platform == SmartHomePlatform.APP_LAUNCH) {
            val pkg = device.appPackageName.ifBlank { device.entityId }
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent == null) {
                val msg = "App '$pkg' não encontrado neste dispositivo."
                repository.updateSmartHomeDeviceState(device.id, targetOn, msg)
                return@withContext AutomationActionResult(false, msg)
            }
            val launched = runCatching { context.startActivity(launchIntent); true }.getOrDefault(false)
            val msg = if (launched) "App ${device.name} aberto." else "Falha ao abrir ${device.name}."
            repository.updateSmartHomeDeviceState(device.id, targetOn, msg)
            return@withContext AutomationActionResult(launched, msg, msg)
        }

        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(device.endpointUrl).getOrElse { err ->
            val msg = err.message ?: "URL do dispositivo inválida."
            repository.updateSmartHomeDeviceState(device.id, device.isOn, msg)
            return@withContext AutomationActionResult(false, msg)
        }

        val token = repository.getSecret("sh_${device.id}")
        val request = when (device.platform) {
            SmartHomePlatform.HOME_ASSISTANT -> {
                val domain = device.entityId.substringBefore('.', "homeassistant").ifBlank { "homeassistant" }
                val service = if (targetOn) "turn_on" else "turn_off"
                val url = "${validUrl.trimEnd('/')}/api/services/$domain/$service"
                val payload = if (targetOn && device.onPayload.isNotBlank()) {
                    device.onPayload
                } else if (!targetOn && device.offPayload.isNotBlank()) {
                    device.offPayload
                } else {
                    JSONObject().put("entity_id", device.entityId).toString()
                }
                Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMediaType))
                    .apply {
                        if (!token.isNullOrBlank()) {
                            val headerVal = if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token"
                            header(device.authHeaderName.ifBlank { "Authorization" }, headerVal)
                        }
                    }
                    .build()
            }

            SmartHomePlatform.PHILIPS_HUE -> {
                val payload = if (targetOn && device.onPayload.isNotBlank()) {
                    device.onPayload
                } else if (!targetOn && device.offPayload.isNotBlank()) {
                    device.offPayload
                } else {
                    JSONObject().put("on", targetOn).toString()
                }
                Request.Builder()
                    .url(validUrl)
                    .put(payload.toRequestBody(jsonMediaType))
                    .build()
            }

            SmartHomePlatform.TUYA_WEBHOOK, SmartHomePlatform.GENERIC_HTTP -> {
                val payload = if (targetOn) device.onPayload else device.offPayload
                val builder = Request.Builder().url(validUrl)
                if (!token.isNullOrBlank()) {
                    builder.header(device.authHeaderName.ifBlank { "Authorization" }, token)
                }
                if (payload.isNotBlank()) {
                    builder.post(payload.toRequestBody(jsonMediaType))
                } else {
                    builder.get()
                }
                builder.build()
            }

            SmartHomePlatform.APP_LAUNCH -> error("handled above")
        }

        try {
            httpClient.newCall(request).execute().use { resp ->
                val bodyPreview = resp.body?.string().orEmpty().take(160)
                if (resp.isSuccessful) {
                    val stateLabel = if (targetOn) "Ligado" else "Desligado"
                    val msg = "$stateLabel (HTTP ${resp.code})"
                    repository.updateSmartHomeDeviceState(device.id, targetOn, msg)
                    AutomationActionResult(true, "${device.name}: $msg", bodyPreview.ifBlank { msg })
                } else {
                    val msg = "HTTP ${resp.code}: ${bodyPreview.ifBlank { resp.message }}"
                    repository.updateSmartHomeDeviceState(device.id, device.isOn, msg)
                    AutomationActionResult(false, "${device.name} falhou ($msg)", bodyPreview)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Falha de conexão com ${device.name}"
            repository.updateSmartHomeDeviceState(device.id, device.isOn, msg)
            AutomationActionResult(false, msg)
        }
    }

    suspend fun runRoutine(routineId: String): AutomationActionResult = withContext(Dispatchers.IO) {
        val routine = repository.routines.value.firstOrNull { it.id == routineId }
            ?: return@withContext AutomationActionResult(false, "Rotina não encontrada.")
        if (routine.steps.isEmpty()) {
            return@withContext AutomationActionResult(false, "A rotina não possui etapas.")
        }

        val summaries = mutableListOf<String>()
        var allOk = true
        for (step in routine.steps) {
            val stepResult = when (step.type) {
                RoutineStepType.SMART_HOME_ON -> controlSmartHomeDevice(step.targetId, turnOn = true)
                RoutineStepType.SMART_HOME_OFF -> controlSmartHomeDevice(step.targetId, turnOn = false)
                RoutineStepType.SMART_HOME_TOGGLE -> controlSmartHomeDevice(step.targetId, turnOn = null)
                RoutineStepType.DEVICE_CONTROL -> executeDeviceControlSpec(step.parameter)
                RoutineStepType.AI_PROMPT -> executeAiPromptText(step.parameter)
                RoutineStepType.WEBHOOK_CALL -> triggerWebhook(step.targetId, step.parameter)
                RoutineStepType.WHATSAPP_SEND -> sendWhatsAppTextMessage(step.targetId, step.parameter)
                RoutineStepType.WAIT_SECONDS -> {
                    val sec = step.parameter.toIntOrNull()?.coerceIn(1, 120) ?: 2
                    delay(sec * 1000L)
                    AutomationActionResult(true, "Aguardou ${sec}s")
                }
                RoutineStepType.LAUNCH_APP -> launchInstalledApp(step.parameter.ifBlank { step.targetId })
            }
            if (!stepResult.success) allOk = false
            summaries.add("${step.label}: ${stepResult.message.take(70)}")
        }

        val finalSummary = summaries.joinToString(" · ").take(220)
        repository.recordRoutineRun(routine.id, finalSummary)
        AutomationActionResult(allOk, finalSummary, finalSummary)
    }

    // -----------------------------------------------------------------------
    // 2. Scheduled AI Automations & Auto-Continuity Engine
    // -----------------------------------------------------------------------

    fun startAiAutomation(automationId: String) {
        val item = repository.aiAutomations.value.firstOrNull { it.id == automationId } ?: return
        stopAiAutomation(automationId, reason = "")
        repository.updateAiAutomationStatus(
            automationId = automationId,
            enabled = true,
            cycleCount = 0,
            lastStopReason = "Em execução (ciclo agendado ativo)"
        )

        val job = engineScope.launch {
            var completedCycles = 0
            try {
                while (isActive) {
                    val latest = repository.aiAutomations.value.firstOrNull { it.id == automationId } ?: break
                    if (!latest.enabled) break

                    // Pre-run guard check (battery, Wi-Fi, charging, max cycles)
                    val battery = BatteryStatusMonitor.readSnapshot(context)
                    val wifiOn = networkEngineManager.state.value.isWifiConnected
                    val preGuard = AutomationEvaluator.evaluateAiStopConditions(
                        conditions = latest.conditions,
                        completedCycles = completedCycles,
                        lastAiResponse = null,
                        batteryPercent = battery.levelPercent,
                        isCharging = battery.isCharging,
                        isWifiConnected = wifiOn
                    )
                    if (preGuard.shouldStop) {
                        repository.updateAiAutomationStatus(
                            automationId = automationId,
                            enabled = false,
                            cycleCount = completedCycles,
                            lastStopReason = preGuard.reason ?: "Parado por condição"
                        )
                        _aiRuntimeState.update { it.copy(activeStatusMessage = preGuard.reason.orEmpty()) }
                        break
                    }

                    // If daily schedule, wait until target hour:minute before first/next cycle
                    if (latest.scheduleType == AiAutomationScheduleType.DAILY_TIME && completedCycles > 0) {
                        delay(computeDelayUntilDailyTimeMs(latest.dailyHour, latest.dailyMinute))
                    }

                    val cyclePrompt = if (completedCycles == 0 || !latest.autoContinuity) {
                        latest.prompt
                    } else {
                        "${latest.prompt}\n\n[Modo Continuidade · Ciclo ${completedCycles + 1}. Resumo anterior: ${latest.lastOutputPreview.take(240)}]"
                    }

                    _aiRuntimeState.update {
                        it.copy(activeStatusMessage = "Executando '${latest.name}' (ciclo ${completedCycles + 1})…")
                    }
                    val aiRes = executeAiPromptText(cyclePrompt)
                    completedCycles++

                    repository.updateAiAutomationStatus(
                        automationId = automationId,
                        cycleCount = completedCycles,
                        lastOutputPreview = aiRes.output.ifBlank { aiRes.message }.take(320),
                        lastStopReason = if (aiRes.success) "Ciclo $completedCycles concluído" else aiRes.message,
                        updateRunTime = true
                    )

                    if (latest.speakResponse && aiRes.output.isNotBlank()) {
                        speechController.speak(aiRes.output.take(280))
                    }
                    if (latest.notifyWebhookId.isNotBlank() && aiRes.output.isNotBlank()) {
                        triggerWebhook(latest.notifyWebhookId, aiRes.output)
                    }

                    // Post-run stop condition check (keyword match, max cycles, battery)
                    val postBattery = BatteryStatusMonitor.readSnapshot(context)
                    val postGuard = AutomationEvaluator.evaluateAiStopConditions(
                        conditions = latest.conditions,
                        completedCycles = completedCycles,
                        lastAiResponse = aiRes.output,
                        batteryPercent = postBattery.levelPercent,
                        isCharging = postBattery.isCharging,
                        isWifiConnected = networkEngineManager.state.value.isWifiConnected
                    )
                    if (postGuard.shouldStop || !latest.autoContinuity) {
                        val stopReason = postGuard.reason
                            ?: if (!latest.autoContinuity) "Execução única concluída." else "Parado."
                        repository.updateAiAutomationStatus(
                            automationId = automationId,
                            enabled = false,
                            cycleCount = completedCycles,
                            lastStopReason = stopReason
                        )
                        _aiRuntimeState.update { it.copy(activeStatusMessage = stopReason) }
                        break
                    }

                    val waitMs = if (latest.scheduleType == AiAutomationScheduleType.DAILY_TIME) {
                        computeDelayUntilDailyTimeMs(latest.dailyHour, latest.dailyMinute)
                    } else {
                        latest.intervalMinutes.coerceAtLeast(1) * 60_000L
                    }
                    delay(waitMs)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Scheduled AI automation failed: ${e.message}")
                repository.updateAiAutomationStatus(
                    automationId = automationId,
                    enabled = false,
                    lastStopReason = "Erro: ${e.localizedMessage ?: "falha inesperada"}"
                )
            } finally {
                aiJobs.remove(automationId)
                syncRunningIds()
            }
        }

        aiJobs[automationId] = job
        syncRunningIds()
    }

    fun stopAiAutomation(automationId: String, reason: String = "Parado manualmente pelo usuário") {
        aiJobs.remove(automationId)?.cancel()
        if (reason.isNotEmpty()) {
            repository.updateAiAutomationStatus(
                automationId = automationId,
                enabled = false,
                lastStopReason = reason
            )
            _aiRuntimeState.update { it.copy(activeStatusMessage = reason) }
        }
        syncRunningIds()
    }

    fun stopAllAiAutomations() {
        val ids = aiJobs.keys.toList()
        ids.forEach { stopAiAutomation(it, "Parada global acionada") }
    }

    suspend fun runAiAutomationOnce(automationId: String): AutomationActionResult = withContext(Dispatchers.IO) {
        val item = repository.aiAutomations.value.firstOrNull { it.id == automationId }
            ?: return@withContext AutomationActionResult(false, "Automação de IA não encontrada.")
        val result = executeAiPromptText(item.prompt)
        repository.updateAiAutomationStatus(
            automationId = item.id,
            cycleCount = item.cycleCount + 1,
            lastOutputPreview = result.output.ifBlank { result.message }.take(320),
            lastStopReason = if (result.success) "Execução manual OK" else result.message,
            updateRunTime = true
        )
        if (item.speakResponse && result.output.isNotBlank()) {
            speechController.speak(result.output.take(280))
        }
        if (item.notifyWebhookId.isNotBlank() && result.output.isNotBlank()) {
            triggerWebhook(item.notifyWebhookId, result.output)
        }
        result
    }

    private fun syncRunningIds() {
        _aiRuntimeState.update { it.copy(runningAutomationIds = aiJobs.keys.toSet()) }
    }

    private fun computeDelayUntilDailyTimeMs(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    }

    // -----------------------------------------------------------------------
    // 3. Outgoing Webhooks Execution
    // -----------------------------------------------------------------------

    suspend fun triggerWebhook(
        webhookId: String,
        inputValue: String = "",
        extraVars: Map<String, String> = emptyMap()
    ): AutomationActionResult = withContext(Dispatchers.IO) {
        val hook = repository.webhooks.value.firstOrNull { it.id == webhookId }
            ?: return@withContext AutomationActionResult(false, "Webhook não encontrado.")

        val battery = BatteryStatusMonitor.readSnapshot(context)
        val vars = buildMap {
            put("input", inputValue)
            put("prev_output", inputValue)
            put("battery", battery.levelPercent.toString())
            put("timestamp", AutomationEvaluator.formatIsoTimestamp())
            putAll(extraVars)
        }

        val resolvedUrl = AutomationEvaluator.interpolateTemplate(hook.url, vars)
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(resolvedUrl).getOrElse { err ->
            val msg = err.message ?: "URL do Webhook inválida."
            repository.recordWebhookRun(hook.id, 0, msg)
            return@withContext AutomationActionResult(false, msg)
        }

        val builder = Request.Builder().url(validUrl)
        // Custom headers from JSON map
        runCatching {
            val map = mapAdapter.fromJson(hook.headersJson.ifBlank { "{}" }) ?: emptyMap()
            map.forEach { (k, v) ->
                if (k.isNotBlank() && v != null) {
                    builder.header(k.trim(), AutomationEvaluator.interpolateTemplate(v.toString(), vars))
                }
            }
        }
        val token = repository.getSecret("wh_${hook.id}")
        if (!token.isNullOrBlank() && hook.authHeaderName.isNotBlank()) {
            builder.header(hook.authHeaderName, token)
        }

        val bodyText = AutomationEvaluator.interpolateTemplate(hook.bodyTemplate, vars)
        when (hook.method) {
            WebhookHttpMethod.GET -> builder.get()
            WebhookHttpMethod.DELETE -> if (bodyText.isNotBlank()) builder.delete(bodyText.toRequestBody(jsonMediaType)) else builder.delete()
            WebhookHttpMethod.POST -> builder.post(bodyText.toRequestBody(jsonMediaType))
            WebhookHttpMethod.PUT -> builder.put(bodyText.toRequestBody(jsonMediaType))
            WebhookHttpMethod.PATCH -> builder.patch(bodyText.toRequestBody(jsonMediaType))
        }

        try {
            httpClient.newCall(builder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                repository.recordWebhookRun(hook.id, resp.code, body.ifBlank { resp.message })
                AutomationActionResult(
                    success = resp.isSuccessful,
                    message = "HTTP ${resp.code} (${hook.name})",
                    output = body.take(800)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Falha de rede no Webhook"
            repository.recordWebhookRun(hook.id, 0, msg)
            AutomationActionResult(false, msg)
        }
    }

    // -----------------------------------------------------------------------
    // 4. n8n-Style Visual Workflow Execution Engine
    // -----------------------------------------------------------------------

    suspend fun runFlow(
        flowId: String,
        initialInput: String = "",
        senderLabel: String = "manual"
    ): FlowRunLog = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val flow = repository.flows.value.firstOrNull { it.id == flowId }
            ?: return@withContext FlowRunLog(
                id = "log_${UUID.randomUUID().toString().take(8)}",
                flowId = flowId,
                flowName = "Desconhecido",
                startedAt = startedAt,
                finishedAt = System.currentTimeMillis(),
                success = false,
                summary = "Fluxo não encontrado."
            )

        _isExecutingFlow.value = true
        val nodeResults = mutableListOf<FlowNodeExecutionResult>()
        var currentOutput = initialInput.ifBlank { "Evento manual em ${AutomationEvaluator.formatIsoTimestamp()}" }
        var overallSuccess = true
        var haltedReason: String? = null

        try {
            for (node in flow.nodes) {
                val nodeStart = System.currentTimeMillis()
                val battery = BatteryStatusMonitor.readSnapshot(context)
                val wifiOn = networkEngineManager.state.value.isWifiConnected
                val vars = mapOf(
                    "input" to initialInput.ifBlank { currentOutput },
                    "prev_output" to currentOutput,
                    "battery" to battery.levelPercent.toString(),
                    "timestamp" to AutomationEvaluator.formatIsoTimestamp(),
                    "sender" to senderLabel
                )

                if (haltedReason != null) {
                    nodeResults.add(
                        FlowNodeExecutionResult(
                            nodeId = node.id,
                            nodeTitle = node.title,
                            nodeType = node.type,
                            success = false,
                            skipped = true,
                            outputPreview = "Ignorado ($haltedReason)",
                            durationMs = 0L
                        )
                    )
                    continue
                }

                val actionRes = when (node.type) {
                    FlowNodeType.CONDITION -> {
                        val eval = AutomationEvaluator.evaluateCondition(
                            operator = node.conditionOperator,
                            expectedValue = node.conditionValue,
                            currentOutput = currentOutput,
                            batteryPercent = battery.levelPercent,
                            isWifiConnected = wifiOn
                        )
                        if (!eval.passed) {
                            haltedReason = "Condição '${node.title}' falsa: ${eval.reason}"
                        }
                        AutomationActionResult(
                            success = eval.passed,
                            message = eval.reason,
                            output = currentOutput
                        )
                    }

                    FlowNodeType.AI_PROMPT -> {
                        val prompt = AutomationEvaluator.interpolateTemplate(
                            node.configPrimary.ifBlank { "Resuma: {{prev_output}}" },
                            vars
                        )
                        executeAiPromptText(prompt)
                    }

                    FlowNodeType.HTTP_REQUEST -> {
                        // configPrimary can be either a saved webhook ID or a direct URL
                        val savedHook = repository.webhooks.value.firstOrNull { it.id == node.configPrimary }
                        if (savedHook != null) {
                            triggerWebhook(savedHook.id, currentOutput, vars)
                        } else {
                            executeAdHocHttp(
                                rawUrl = AutomationEvaluator.interpolateTemplate(node.configPrimary, vars),
                                bodyTemplate = AutomationEvaluator.interpolateTemplate(node.configSecondary, vars)
                            )
                        }
                    }

                    FlowNodeType.SMART_HOME -> {
                        val turnOn = when (node.configSecondary.trim().lowercase()) {
                            "on", "ligar", "true" -> true
                            "off", "desligar", "false" -> false
                            else -> null
                        }
                        controlSmartHomeDevice(node.configPrimary, turnOn)
                    }

                    FlowNodeType.DEVICE_CONTROL -> {
                        executeDeviceControlSpec(
                            AutomationEvaluator.interpolateTemplate(node.configPrimary, vars)
                        )
                    }

                    FlowNodeType.WHATSAPP_SEND -> {
                        val recipient = AutomationEvaluator.interpolateTemplate(node.configPrimary, vars)
                        val body = AutomationEvaluator.interpolateTemplate(
                            node.configSecondary.ifBlank { "{{prev_output}}" },
                            vars
                        )
                        sendWhatsAppTextMessage(recipient, body)
                    }

                    FlowNodeType.SPEAK_OR_MEMORY -> {
                        val mode = node.configPrimary.ifBlank { "speak_and_save" }
                        val keyTitle = node.configSecondary.ifBlank { flow.name }
                        val textToUse = currentOutput.take(320)
                        if (mode.contains("speak")) {
                            speechController.speak(textToUse)
                        }
                        if (mode.contains("save") || mode.contains("memory")) {
                            database.memoryDao().insertMemory(
                                MemoryEntity(
                                    key = keyTitle.take(48),
                                    content = currentOutput.take(500),
                                    category = "Automação"
                                )
                            )
                        }
                        AutomationActionResult(true, "Saída processada ($mode)", textToUse)
                    }
                }

                val dur = System.currentTimeMillis() - nodeStart
                if (actionRes.output.isNotBlank() && node.type != FlowNodeType.CONDITION) {
                    currentOutput = actionRes.output
                }
                nodeResults.add(
                    FlowNodeExecutionResult(
                        nodeId = node.id,
                        nodeTitle = node.title,
                        nodeType = node.type,
                        success = actionRes.success,
                        skipped = false,
                        outputPreview = (actionRes.output.ifBlank { actionRes.message }).take(200),
                        durationMs = dur
                    )
                )
                if (!actionRes.success && !node.continueOnError && haltedReason == null) {
                    overallSuccess = false
                    haltedReason = "Falha em '${node.title}': ${actionRes.message}"
                }
            }
        } finally {
            _isExecutingFlow.value = false
        }

        val finishedAt = System.currentTimeMillis()
        val summary = haltedReason
            ?: "Fluxo '${flow.name}' concluído (${nodeResults.count { it.success }}/${flow.nodes.size} nós OK)."
        val log = FlowRunLog(
            id = "log_${UUID.randomUUID().toString().take(8)}",
            flowId = flow.id,
            flowName = flow.name,
            startedAt = startedAt,
            finishedAt = finishedAt,
            success = overallSuccess && haltedReason == null,
            summary = summary,
            nodeResults = nodeResults
        )
        repository.recordFlowRun(log)
        log
    }

    // -----------------------------------------------------------------------
    // 5. Meta WhatsApp Cloud API v21.0 (Verify, Send, Read Webhook & Relay)
    // -----------------------------------------------------------------------

    suspend fun verifyWhatsAppConnection(): AutomationActionResult = withContext(Dispatchers.IO) {
        val cfg = repository.whatsAppConfig.value
        val token = repository.getSecret(WHATSAPP_ACCESS_TOKEN_SECRET_ID)
        if (cfg.phoneNumberId.isBlank() || token.isNullOrBlank()) {
            return@withContext AutomationActionResult(
                false,
                "Informe o Phone Number ID e o Access Token da Meta Cloud API."
            )
        }
        val url = "https://graph.facebook.com/$META_GRAPH_VERSION/${cfg.phoneNumberId}?fields=display_phone_number,verified_name"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext AutomationActionResult(false, "Meta API HTTP ${resp.code}: ${raw.take(180)}")
                }
                val parsed = runCatching { mapAdapter.fromJson(raw) }.getOrNull()
                val phone = parsed?.get("display_phone_number")?.toString().orEmpty()
                val verifiedName = parsed?.get("verified_name")?.toString().orEmpty()
                val label = listOf(verifiedName, phone).filter { it.isNotBlank() }.joinToString(" · ")
                    .ifBlank { cfg.phoneNumberId }
                repository.updateWhatsAppVerifiedPhone(label)
                AutomationActionResult(true, "Conectado à Meta Cloud API: $label", raw)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AutomationActionResult(false, e.localizedMessage ?: "Falha ao conectar na Meta Graph API")
        }
    }

    suspend fun sendWhatsAppTextMessage(toPhone: String, textBody: String): AutomationActionResult =
        withContext(Dispatchers.IO) {
            val cfg = repository.whatsAppConfig.value
            val token = repository.getSecret(WHATSAPP_ACCESS_TOKEN_SECRET_ID)
            val cleanTo = toPhone.replace(Regex("[^0-9]"), "")
            if (cfg.phoneNumberId.isBlank() || token.isNullOrBlank()) {
                return@withContext AutomationActionResult(false, "Configure Phone Number ID e Access Token do WhatsApp Meta.")
            }
            if (cleanTo.length < 8 || textBody.isBlank()) {
                return@withContext AutomationActionResult(false, "Informe um número com DDI/DDD e o texto da mensagem.")
            }
            val url = "https://graph.facebook.com/$META_GRAPH_VERSION/${cfg.phoneNumberId}/messages"
            val payload = JSONObject()
                .put("messaging_product", "whatsapp")
                .put("recipient_type", "individual")
                .put("to", cleanTo)
                .put("type", "text")
                .put("text", JSONObject().put("preview_url", false).put("body", textBody.take(4096)))
                .toString()

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        repository.appendWhatsAppMessages(
                            listOf(
                                WhatsAppInboxMessage(
                                    id = "out_${UUID.randomUUID().toString().take(8)}",
                                    fromNumber = cleanTo,
                                    senderName = "Você -> $cleanTo",
                                    body = textBody,
                                    timestampMs = System.currentTimeMillis(),
                                    direction = "OUTBOUND"
                                )
                            )
                        )
                        AutomationActionResult(true, "Mensagem enviada via WhatsApp Cloud API para $cleanTo.", raw)
                    } else {
                        AutomationActionResult(false, "Meta API HTTP ${resp.code}: ${raw.take(180)}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AutomationActionResult(false, e.localizedMessage ?: "Erro ao enviar mensagem WhatsApp")
            }
        }

    suspend fun syncWhatsAppInboxFromRelay(): AutomationActionResult = withContext(Dispatchers.IO) {
        val cfg = repository.whatsAppConfig.value
        val relayUrl = cfg.relayInboxUrl.trim()
        if (relayUrl.isBlank()) {
            return@withContext AutomationActionResult(
                true,
                "Nenhum Relay externo configurado. Mensagens chegam diretamente via POST /webhooks/meta/whatsapp no servidor LAN."
            )
        }
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(relayUrl).getOrElse { err ->
            return@withContext AutomationActionResult(false, err.message ?: "URL do Relay inválida.")
        }
        val reqBuilder = Request.Builder().url(validUrl).get()
        if (cfg.verifyToken.isNotBlank()) {
            reqBuilder.header("X-Verify-Token", cfg.verifyToken)
        }
        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext AutomationActionResult(false, "Relay HTTP ${resp.code}: ${raw.take(140)}")
                }
                val added = ingestMetaWebhookPayload(raw)
                AutomationActionResult(true, "Sincronizado: $added nova(s) mensagem(ns) recebida(s).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AutomationActionResult(false, e.localizedMessage ?: "Falha ao sincronizar Relay WhatsApp")
        }
    }

    /**
     * Ingests a raw Meta WhatsApp webhook JSON payload (called by LAN server `POST /webhooks/meta/whatsapp`
     * or by Relay sync), stores incoming messages, and triggers matching enabled n8n flows.
     */
    fun ingestMetaWebhookPayload(rawJson: String): Int {
        val parsed = AutomationEvaluator.parseMetaWhatsAppWebhook(rawJson)
        val addedCount = repository.appendWhatsAppMessages(parsed)
        val cfg = repository.whatsAppConfig.value
        if (addedCount > 0 && cfg.autoTriggerFlows) {
            val waFlows = repository.flows.value.filter {
                it.enabled && it.triggerType == FlowTriggerType.WHATSAPP_MESSAGE
            }
            parsed.forEach { msg ->
                waFlows.forEach { flow ->
                    val filter = flow.triggerFilter.trim()
                    if (filter.isEmpty() || msg.body.contains(filter, ignoreCase = true) || msg.fromNumber.contains(filter)) {
                        engineScope.launch {
                            runFlow(
                                flowId = flow.id,
                                initialInput = "${msg.senderName} (${msg.fromNumber}): ${msg.body}",
                                senderLabel = msg.fromNumber
                            )
                        }
                    }
                }
            }
        }
        return addedCount
    }

    suspend fun summarizeWhatsAppInboxWithAi(): AutomationActionResult = withContext(Dispatchers.IO) {
        val recent = repository.whatsAppMessages.value.take(12)
        if (recent.isEmpty()) {
            return@withContext AutomationActionResult(false, "Caixa de entrada WhatsApp vazia.")
        }
        val transcript = recent.joinToString("\n") { m ->
            "[${m.direction}] ${m.senderName} (${m.fromNumber}): ${m.body}"
        }
        executeAiPromptText(
            "Resuma as mensagens recentes do WhatsApp abaixo destacando pendências urgentes e respostas sugeridas:\n\n$transcript"
        )
    }

    // -----------------------------------------------------------------------
    // 6. Open App API Connectors (Telegram, Notion, Discord, Slack, Spotify, REST)
    // -----------------------------------------------------------------------

    suspend fun probeAppApiConnector(connectorId: String): AutomationActionResult = withContext(Dispatchers.IO) {
        val connector = repository.appApiConnectors.value.firstOrNull { it.id == connectorId }
            ?: return@withContext AutomationActionResult(false, "Conector de API não encontrado.")
        val apiKey = repository.getSecret("api_${connector.id}").orEmpty()

        val resolvedBase = if (connector.provider == AppApiProvider.TELEGRAM && connector.baseUrl.contains("<TOKEN>")) {
            connector.baseUrl.replace("<TOKEN>", apiKey)
        } else {
            connector.baseUrl
        }
        val path = connector.testPath.ifBlank { "/" }
        val fullUrl = "${resolvedBase.trimEnd('/')}/${path.trimStart('/')}"
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(fullUrl).getOrElse { err ->
            val msg = err.message ?: "URL inválida."
            repository.updateAppApiConnectorStatus(connector.id, msg)
            return@withContext AutomationActionResult(false, msg)
        }

        val reqBuilder = Request.Builder().url(validUrl).get()
        if (connector.authHeaderName.isNotBlank() && apiKey.isNotBlank()) {
            reqBuilder.header(connector.authHeaderName, "${connector.authPrefix}$apiKey")
        }
        if (connector.provider == AppApiProvider.NOTION) {
            reqBuilder.header("Notion-Version", "2022-06-28")
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty().take(240)
                val status = if (resp.isSuccessful) {
                    "Conectado (HTTP ${resp.code})"
                } else {
                    "Erro HTTP ${resp.code}: ${raw.take(100)}"
                }
                repository.updateAppApiConnectorStatus(connector.id, status)
                AutomationActionResult(resp.isSuccessful, status, raw)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Falha ao testar ${connector.name}"
            repository.updateAppApiConnectorStatus(connector.id, msg)
            AutomationActionResult(false, msg)
        }
    }

    // -----------------------------------------------------------------------
    // Internal Helpers
    // -----------------------------------------------------------------------

    private suspend fun executeAiPromptText(prompt: String): AutomationActionResult {
        if (prompt.isBlank()) return AutomationActionResult(false, "Prompt vazio.")
        var latestText = ""
        var errorMsg: String? = null
        conversationStateManager.executeCommand(
            prompt = prompt,
            source = CommandSource.TOOL_TEST
        ).collect { event ->
            when (event) {
                is InferenceStreamEvent.Chunk -> {
                    if (event.accumulatedText.isNotBlank()) {
                        latestText = event.accumulatedText
                    }
                }
                is InferenceStreamEvent.Completed -> {
                    if (event.fullText.isNotBlank()) {
                        latestText = event.fullText
                    }
                }
                is InferenceStreamEvent.Error -> errorMsg = event.message
            }
        }
        val text = latestText.trim()
        return if (errorMsg != null && text.isBlank()) {
            AutomationActionResult(false, errorMsg ?: "Falha na IA")
        } else {
            AutomationActionResult(true, text.take(140).ifBlank { "Resposta gerada" }, text)
        }
    }

    private fun executeDeviceControlSpec(spec: String): AutomationActionResult {
        val clean = spec.trim().lowercase()
        val key = clean.substringBefore('=').trim()
        val value = clean.substringAfter('=', "").trim()
        val res = when (key) {
            "brightness", "brilho" -> {
                val pct = value.toIntOrNull()
                if (pct != null) deviceSettingsController.setBrightnessPercent(pct)
                else deviceSettingsController.adjustBrightness(if (value == "down") -20 else 20)
            }
            "volume" -> {
                val pct = value.toIntOrNull()
                if (pct != null) deviceSettingsController.setMediaVolumePercent(pct)
                else deviceSettingsController.adjustMediaVolume(if (value == "down") -2 else 2)
            }
            "wifi" -> deviceSettingsController.toggleWifi(value != "off" && value != "false")
            "bluetooth" -> deviceSettingsController.toggleBluetooth(value != "off" && value != "false")
            "torch", "lanterna" -> deviceSettingsController.setTorchEnabled(value != "off" && value != "false")
            "dnd", "nao_perturbe" -> deviceSettingsController.setDoNotDisturb(value != "off" && value != "false")
            "power_save", "economia" -> deviceSettingsController.applyPowerSavingActions(openBatteryPanelIfNeeded = false)
            "rotate", "rotacao" -> deviceSettingsController.setAutoRotate(value != "off" && value != "false")
            else -> deviceSettingsController.openSystemPanelOrSettings(key.ifBlank { "settings" })
        }
        return AutomationActionResult(res.success, res.message, res.message)
    }

    private fun launchInstalledApp(packageName: String): AutomationActionResult {
        val pkg = packageName.trim()
        if (pkg.isBlank()) return AutomationActionResult(false, "Pacote do app não informado.")
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return AutomationActionResult(false, "App '$pkg' não instalado.")
        val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
        return AutomationActionResult(ok, if (ok) "App $pkg aberto." else "Falha ao abrir $pkg.")
    }

    private suspend fun executeAdHocHttp(rawUrl: String, bodyTemplate: String): AutomationActionResult =
        withContext(Dispatchers.IO) {
            val validUrl = ExternalAiEndpointResolver.validateBaseUrl(rawUrl).getOrElse { err ->
                return@withContext AutomationActionResult(false, err.message ?: "URL HTTP inválida.")
            }
            val builder = Request.Builder().url(validUrl)
            if (bodyTemplate.isNotBlank()) {
                builder.post(bodyTemplate.toRequestBody(jsonMediaType))
            } else {
                builder.get()
            }
            try {
                httpClient.newCall(builder.build()).execute().use { resp ->
                    val out = resp.body?.string().orEmpty().take(800)
                    AutomationActionResult(resp.isSuccessful, "HTTP ${resp.code}", out)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AutomationActionResult(false, e.localizedMessage ?: "Falha na chamada HTTP")
            }
        }
}
