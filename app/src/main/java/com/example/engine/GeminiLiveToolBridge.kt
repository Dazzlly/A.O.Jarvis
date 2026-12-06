package com.example.engine

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.util.Log
import com.example.automation.AutomationEngine
import com.example.automation.AutomationRepository
import com.example.core.AppIntegrationManager
import com.example.core.AppSelfController
import com.example.core.AppUiCommand
import com.example.core.BatteryStatusMonitor
import com.example.core.DeviceSettingsController
import com.example.data.JarvisDatabase
import com.example.data.MemoryEntity
import com.example.vision.ScreenVisionManager
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val BRIDGE_TAG = "GeminiLiveToolBridge"

data class LiveToolExecutionResult(
    val responsePart: FunctionResponsePart,
    val badgeMessage: String
)

/**
 * Ponte real de Function Calling entre o Gemini Live (áudio em tempo real) e TODOS os controladores
 * nativos do Android no A.O.Jarvis: bateria, brilho, volume, Bluetooth, Wi-Fi, lanterna, Não Perturbe,
 * compartilhamento/leitura de tela, abertura de apps, chamadas/WhatsApp/SMS, alarmes/timers,
 * mídia/Maps, agenda/GPS, pesquisa na web em tempo real, casa inteligente, rotinas, n8n e memórias.
 */
class GeminiLiveToolBridge(
    private val appContext: Context,
    private val deviceSettingsController: DeviceSettingsController,
    private val integrationManager: AppIntegrationManager,
    private val appSelfController: AppSelfController,
    private val screenVisionManager: ScreenVisionManager,
    private val webResearchEngine: WebResearchEngine,
    private val database: JarvisDatabase,
    private val networkEngineManager: NetworkEngineManager,
    private val automationRepoProvider: () -> AutomationRepository? = { null },
    private val automationEngineProvider: () -> AutomationEngine? = { null },
    private val onDeviceSnapshotChanged: () -> Unit = {}
) {

    fun buildLiveToolDeclarations(): List<FunctionDeclaration> = buildStandardToolDeclarations()

    /**
     * Executa a chamada de ferramenta solicitada pelo Gemini Live e retorna um FunctionResponsePart
     * estruturado para o modelo confirmar naturalmente por voz em tempo real.
     */
    fun executeToolCall(
        call: FunctionCallPart,
        pushScreenFrameNow: () -> Boolean = { false }
    ): LiveToolExecutionResult {
        val args = call.args
        Log.i(BRIDGE_TAG, "Executing Gemini Live tool: ${call.name} args=$args")

        return try {
            val (success, summary, extraFields) = when (call.name) {
                "get_device_and_battery_status" -> handleGetDeviceAndBatteryStatus()
                "control_device_setting" -> handleControlDeviceSetting(
                    setting = args.str("setting"),
                    value = args.str("value")
                )
                "read_shared_screen" -> handleReadSharedScreen(pushScreenFrameNow)
                "toggle_screen_share" -> handleToggleScreenShare(args.str("action"))
                "open_android_app" -> handleOpenAndroidApp(args.str("app_name"))
                "communication_action" -> handleCommunicationAction(
                    type = args.str("type"),
                    contact = args.str("contact"),
                    message = args.str("message")
                )
                "set_alarm_or_timer" -> handleAlarmOrTimer(
                    type = args.str("type"),
                    hour = args.intVal("hour"),
                    minute = args.intVal("minute") ?: 0,
                    seconds = args.intVal("seconds"),
                    label = args.str("label")
                )
                "media_and_navigation" -> handleMediaAndNavigation(
                    type = args.str("type"),
                    query = args.str("query")
                )
                "calendar_and_location" -> handleCalendarAndLocation(
                    action = args.str("action"),
                    title = args.str("title"),
                    hour = args.intVal("hour"),
                    minute = args.intVal("minute") ?: 0,
                    tomorrow = args.boolVal("tomorrow") ?: false
                )
                "search_web_realtime" -> handleWebSearchRealtime(args.str("query"))
                "smart_home_and_memory" -> handleSmartHomeAndMemory(
                    action = args.str("action"),
                    target = args.str("target"),
                    value = args.str("value")
                )
                else -> Triple(false, "Ferramenta desconhecida: ${call.name}", emptyMap())
            }

            val payload = buildJsonObject {
                put("success", success)
                put("message", summary)
                extraFields.forEach { (k, v) -> put(k, v) }
            }
            LiveToolExecutionResult(
                responsePart = FunctionResponsePart(
                    name = call.name,
                    response = payload,
                    id = call.id
                ),
                badgeMessage = summary.take(96)
            )
        } catch (e: Exception) {
            Log.e(BRIDGE_TAG, "Tool execution error for ${call.name}", e)
            val errMsg = "Erro ao executar ${call.name}: ${e.localizedMessage ?: "falha interna"}"
            val payload = buildJsonObject {
                put("success", false)
                put("message", errMsg)
            }
            LiveToolExecutionResult(
                responsePart = FunctionResponsePart(
                    name = call.name,
                    response = payload,
                    id = call.id
                ),
                badgeMessage = errMsg.take(96)
            )
        }
    }

    private fun handleGetDeviceAndBatteryStatus(): Triple<Boolean, String, Map<String, String>> {
        val battery = BatteryStatusMonitor.readSnapshot(appContext)
        val settings = deviceSettingsController.readSnapshot()
        val net = networkEngineManager.state.value
        val screen = screenVisionManager.state.value
        val timeStr = SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())
        val dateStr = SimpleDateFormat("EEEE, dd 'de' MMMM 'de' yyyy", Locale("pt", "BR")).format(Date())

        val batteryText = BatteryStatusMonitor.buildDirectSpokenSummary(battery, settings)
        val extras = mapOf(
            "battery_percent" to if (battery.isKnown) "${battery.levelPercent}%" else "desconhecida",
            "battery_charging" to if (battery.isCharging) "sim (${battery.chargingSource})" else "não",
            "battery_temperature_c" to if (battery.temperatureCelsius > 0f) String.format(Locale.US, "%.1f", battery.temperatureCelsius) else "n/d",
            "power_save_mode" to if (battery.isPowerSaveMode) "ativo" else "desativado",
            "brightness_percent" to "${settings.brightnessPercent}%",
            "auto_brightness" to if (settings.isAutoBrightness) "ativo" else "manual",
            "media_volume_percent" to "${settings.mediaVolumePercent}%",
            "bluetooth_enabled" to if (settings.isBluetoothEnabled) "ligado" else "desligado",
            "wifi_enabled" to if (settings.isWifiEnabled) "ligado" else "desligado",
            "torch_enabled" to if (settings.isTorchOn) "ligada" else "desligada",
            "dnd_enabled" to if (settings.isDndEnabled) "ativo" else "desativado",
            "ringer_mode" to settings.ringerModeLabel,
            "can_write_system_settings" to if (settings.canWriteSystemSettings) "sim" else "não",
            "network_transport" to net.transportLabel,
            "screen_sharing_active" to if (screen.isSharing) "ativo" else "inativo",
            "current_time" to timeStr,
            "current_date" to dateStr
        )
        return Triple(true, batteryText, extras)
    }

    private fun handleControlDeviceSetting(
        setting: String,
        value: String
    ): Triple<Boolean, String, Map<String, String>> {
        val spec = buildSettingSpec(setting, value)
        val res = deviceSettingsController.executeSettingAction(spec)
        onDeviceSnapshotChanged()
        val fresh = deviceSettingsController.readSnapshot()
        return Triple(
            res.success,
            res.message,
            mapOf(
                "applied_spec" to spec,
                "brightness_percent" to "${fresh.brightnessPercent}%",
                "media_volume_percent" to "${fresh.mediaVolumePercent}%",
                "bluetooth_enabled" to if (fresh.isBluetoothEnabled) "ligado" else "desligado",
                "wifi_enabled" to if (fresh.isWifiEnabled) "ligado" else "desligado",
                "torch_enabled" to if (fresh.isTorchOn) "ligada" else "desligada",
                "can_write_system_settings" to if (fresh.canWriteSystemSettings) "sim" else "não"
            )
        )
    }

    private fun handleReadSharedScreen(
        pushScreenFrameNow: () -> Boolean
    ): Triple<Boolean, String, Map<String, String>> {
        val state = screenVisionManager.state.value
        val assistText = screenVisionManager.getFreshAssistContextSummary()

        if (!state.isSharing && !state.hasFrame && assistText.isBlank()) {
            appSelfController.emitCommand(AppUiCommand.RequestScreenShare)
            return Triple(
                false,
                "Compartilhamento de tela estava desligado. Abri o pedido de permissão do Android para compartilhar a tela agora.",
                mapOf("screen_sharing_active" to "solicitado")
            )
        }

        // Wait briefly if sharing just started so frame 1 arrives before sending
        if (state.isSharing && !state.hasFrame) {
            runBlocking(Dispatchers.IO) {
                screenVisionManager.waitForFreshFrame(timeoutMs = 2_000L)
            }
        }
        val frameSent = pushScreenFrameNow()
        val updatedState = screenVisionManager.state.value
        val summary = buildString {
            if (frameSent) {
                append("Imagem atual da tela (${updatedState.frameWidth}x${updatedState.frameHeight}) enviada agora ao seu fluxo visual. Descreva diretamente o que você vê na imagem recebida.")
            } else if (updatedState.hasFrame) {
                append("Captura de tela disponível (${updatedState.frameWidth}x${updatedState.frameHeight}).")
            } else {
                append("Compartilhamento ativo, aguardando atualização visual da tela.")
            }
            if (assistText.isNotBlank()) {
                append(" Textos lidos da interface: ")
                append(assistText.take(1_200))
            }
            if (updatedState.lastVisualSummary.isNotBlank()) {
                append(" Último resumo visual: ${updatedState.lastVisualSummary}")
            }
        }
        return Triple(
            frameSent || assistText.isNotBlank(),
            summary,
            mapOf(
                "screen_sharing_active" to if (updatedState.isSharing) "ativo" else "captura_pontual",
                "frame_sent_to_live" to if (frameSent) "sim" else "não",
                "resolution" to "${updatedState.frameWidth}x${updatedState.frameHeight}",
                "assist_text" to assistText.take(1_200)
            )
        )
    }

    private fun handleToggleScreenShare(action: String): Triple<Boolean, String, Map<String, String>> {
        val clean = action.trim().lowercase()
        val isStop = clean == "stop" || clean == "off" || clean == "parar" || clean == "desligar"
        return if (isStop) {
            appSelfController.emitCommand(AppUiCommand.StopScreenShare)
            Triple(true, "Compartilhamento de tela encerrado.", mapOf("screen_sharing_active" to "inativo"))
        } else {
            if (screenVisionManager.state.value.isSharing) {
                Triple(true, "O compartilhamento de tela já está ativo e sendo enviado ao vivo.", mapOf("screen_sharing_active" to "ativo"))
            } else {
                appSelfController.emitCommand(AppUiCommand.RequestScreenShare)
                Triple(true, "Abri a permissão do Android para iniciar o compartilhamento de tela ao vivo.", mapOf("screen_sharing_active" to "solicitado"))
            }
        }
    }

    private fun handleOpenAndroidApp(appName: String): Triple<Boolean, String, Map<String, String>> {
        if (appName.isBlank()) {
            return Triple(false, "Informe o nome do aplicativo para abrir.", emptyMap())
        }
        val res = integrationManager.openAppByName(appName)
        return Triple(res.success, res.message, mapOf("app_name" to appName))
    }

    private fun handleCommunicationAction(
        type: String,
        contact: String,
        message: String
    ): Triple<Boolean, String, Map<String, String>> {
        if (contact.isBlank()) {
            return Triple(false, "Informe o contato ou número de destino.", emptyMap())
        }
        val res = runBlocking(Dispatchers.IO) {
            when (type.trim().lowercase()) {
                "whatsapp", "zap" -> integrationManager.sendWhatsAppMessage(contact, message.ifBlank { "Olá!" })
                "sms" -> integrationManager.sendSmsMessage(contact, message)
                else -> integrationManager.dialContactOrNumber(contact)
            }
        }
        return Triple(res.success, res.message, mapOf("contact" to contact))
    }

    private fun handleAlarmOrTimer(
        type: String,
        hour: Int?,
        minute: Int,
        seconds: Int?,
        label: String
    ): Triple<Boolean, String, Map<String, String>> {
        val isTimer = type.trim().lowercase() == "timer" || (seconds != null && seconds > 0 && hour == null)
        return if (isTimer) {
            val totalSeconds = (seconds ?: 60).coerceAtLeast(1)
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, totalSeconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "A.O.Jarvis Timer" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { appContext.startActivity(intent); true }.getOrDefault(false)
            val msg = if (ok) "Temporizador de $totalSeconds segundos iniciado." else "Não foi possível abrir o temporizador do Android."
            Triple(ok, msg, mapOf("seconds" to totalSeconds.toString()))
        } else {
            val safeHour = (hour ?: 8).coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "A.O.Jarvis" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { appContext.startActivity(intent); true }.getOrDefault(false)
            val formatted = String.format(Locale.US, "%02d:%02d", safeHour, safeMinute)
            val msg = if (ok) "Alarme configurado para $formatted." else "Não foi possível abrir o relógio do Android."
            Triple(ok, msg, mapOf("alarm_time" to formatted))
        }
    }

    private fun handleMediaAndNavigation(
        type: String,
        query: String
    ): Triple<Boolean, String, Map<String, String>> {
        if (query.isBlank()) {
            return Triple(false, "Informe o que tocar, buscar ou o destino no mapa.", emptyMap())
        }
        val res = when (type.trim().lowercase()) {
            "maps", "navigate", "rota" -> integrationManager.navigateWithMaps(query)
            "youtube" -> integrationManager.searchYouTube(query)
            "spotify" -> integrationManager.playMediaSearch(query, preferSpotify = true)
            else -> integrationManager.playMediaSearch(query, preferSpotify = false)
        }
        return Triple(res.success, res.message, mapOf("query" to query))
    }

    private fun handleCalendarAndLocation(
        action: String,
        title: String,
        hour: Int?,
        minute: Int,
        tomorrow: Boolean
    ): Triple<Boolean, String, Map<String, String>> {
        val clean = action.trim().lowercase()
        val res = runBlocking(Dispatchers.IO) {
            when (clean) {
                "get_location", "location", "localizacao" -> integrationManager.readCurrentLocationSummary()
                "create_event", "agendar" -> {
                    val startMillis = if (hour != null) {
                        Calendar.getInstance().apply {
                            if (tomorrow) add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                            set(Calendar.MINUTE, minute.coerceIn(0, 59))
                            set(Calendar.SECOND, 0)
                        }.timeInMillis
                    } else null
                    integrationManager.createCalendarEvent(title.ifBlank { "Compromisso A.O.Jarvis" }, startMillis)
                }
                else -> integrationManager.readTodayCalendarEvents()
            }
        }
        return Triple(res.success, res.message, emptyMap())
    }

    private fun handleWebSearchRealtime(query: String): Triple<Boolean, String, Map<String, String>> {
        if (query.isBlank()) {
            return Triple(false, "Informe o termo de pesquisa na internet.", emptyMap())
        }
        val searchResult = runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(12_000L) {
                webResearchEngine.searchWeb(query, maxResults = 5)
            }
        }
        return if (searchResult != null && searchResult.hasResults) {
            Triple(
                true,
                searchResult.formatForAiContext().take(2_000),
                mapOf("query" to query, "result_count" to searchResult.items.size.toString())
            )
        } else {
            Triple(
                false,
                "Não foi possível obter resultados da web agora para \"$query\".",
                mapOf("query" to query)
            )
        }
    }

    private fun handleSmartHomeAndMemory(
        action: String,
        target: String,
        value: String
    ): Triple<Boolean, String, Map<String, String>> {
        val clean = action.trim().lowercase()
        return runBlocking(Dispatchers.IO) {
            when (clean) {
                "save_memory" -> {
                    val content = value.ifBlank { target }.trim()
                    if (content.isBlank()) {
                        Triple(false, "Informe o conteúdo para salvar na memória.", emptyMap())
                    } else {
                        val key = target.ifBlank { content.split(" ").take(4).joinToString(" ") }.take(64)
                        database.memoryDao().insertMemory(
                            MemoryEntity(key = key, content = content.take(600), category = "Gemini Live")
                        )
                        Triple(true, "Memória salva: $key — $content", emptyMap())
                    }
                }
                "list_memories" -> {
                    val memories = database.memoryDao().getAllMemories()
                    val txt = if (memories.isEmpty()) {
                        "Não há memórias salvas ainda."
                    } else {
                        memories.take(8).joinToString("; ") { "${it.key}: ${it.content}" }
                    }
                    Triple(true, txt, mapOf("count" to memories.size.toString()))
                }
                "smart_home" -> {
                    val repo = automationRepoProvider()
                    val engine = automationEngineProvider()
                    if (repo == null || engine == null) {
                        Triple(false, "Módulo de Casa Inteligente ainda não inicializado.", emptyMap())
                    } else {
                        val device = repo.smartHomeDevices.value.firstOrNull {
                            it.id.equals(target, ignoreCase = true) ||
                                it.name.equals(target, ignoreCase = true) ||
                                it.name.contains(target, ignoreCase = true)
                        }
                        if (device == null) {
                            Triple(false, "Dispositivo de casa inteligente \"$target\" não encontrado.", emptyMap())
                        } else {
                            val turnOn = when (value.trim().lowercase()) {
                                "on", "ligar", "true", "ativar" -> true
                                "off", "desligar", "false", "desativar" -> false
                                else -> null
                            }
                            val res = engine.controlSmartHomeDevice(device.id, turnOn)
                            Triple(res.success, res.message, emptyMap())
                        }
                    }
                }
                "run_routine" -> {
                    val repo = automationRepoProvider()
                    val engine = automationEngineProvider()
                    val routine = repo?.routines?.value?.firstOrNull {
                        it.id.equals(target, ignoreCase = true) ||
                            it.name.contains(target, ignoreCase = true)
                    }
                    if (routine == null || engine == null) {
                        Triple(false, "Rotina \"$target\" não encontrada na aba Automações.", emptyMap())
                    } else {
                        val res = engine.runRoutine(routine.id)
                        Triple(res.success, res.message, emptyMap())
                    }
                }
                "run_flow" -> {
                    val repo = automationRepoProvider()
                    val engine = automationEngineProvider()
                    val flow = repo?.flows?.value?.firstOrNull {
                        it.id.equals(target, ignoreCase = true) ||
                            it.name.contains(target, ignoreCase = true)
                    }
                    if (flow == null || engine == null) {
                        Triple(false, "Fluxo n8n \"$target\" não encontrado.", emptyMap())
                    } else {
                        val log = engine.runFlow(flow.id, initialInput = value, senderLabel = "gemini_live")
                        Triple(log.success, log.summary, emptyMap())
                    }
                }
                "run_webhook" -> {
                    val repo = automationRepoProvider()
                    val engine = automationEngineProvider()
                    val hook = repo?.webhooks?.value?.firstOrNull {
                        it.id.equals(target, ignoreCase = true) ||
                            it.name.contains(target, ignoreCase = true)
                    }
                    if (hook == null || engine == null) {
                        Triple(false, "Webhook \"$target\" não encontrado.", emptyMap())
                    } else {
                        val res = engine.triggerWebhook(hook.id, inputValue = value)
                        Triple(res.success, res.message, emptyMap())
                    }
                }
                else -> Triple(false, "Ação de automação/memória desconhecida: $action", emptyMap())
            }
        }
    }

    private fun Map<String, JsonElement>.str(key: String): String =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.orEmpty().trim()

    private fun Map<String, JsonElement>.intVal(key: String): Int? =
        this[key]?.let { el ->
            runCatching {
                val prim = el.jsonPrimitive
                prim.contentOrNull?.toDoubleOrNull()?.toInt()
            }.getOrNull()
        }

    private fun Map<String, JsonElement>.boolVal(key: String): Boolean? =
        this[key]?.let { el ->
            runCatching {
                val raw = (el as? JsonPrimitive)?.contentOrNull?.lowercase()
                when (raw) {
                    "true", "1", "yes", "sim" -> true
                    "false", "0", "no", "nao", "não" -> false
                    else -> null
                }
            }.getOrNull()
        }

    companion object {
        fun buildSettingSpec(setting: String, value: String): String {
            val cleanSetting = setting.trim().lowercase()
            val cleanValue = value.trim().lowercase()
            val normalizedKey = when (cleanSetting) {
                "brilho", "screen_brightness", "brightness" -> "brightness"
                "vol", "som", "audio", "volume" -> "volume"
                "bt", "bluetooth" -> "bluetooth"
                "wi-fi", "wifi" -> "wifi"
                "lanterna", "flashlight", "flash", "torch" -> "torch"
                "nao_perturbe", "não_perturbe", "do_not_disturb", "dnd" -> "dnd"
                "toque", "silencioso", "vibrar", "ringer" -> "ringer"
                "rotacao", "rotação", "auto_rotate", "rotate" -> "rotate"
                "economia", "economia_bateria", "battery_saver", "power_save" -> "power_save"
                "tempo_tela", "screen_timeout", "timeout" -> "timeout"
                "painel", "configuracoes", "panel" -> "panel"
                else -> cleanSetting
            }
            val normalizedVal = when (cleanValue) {
                "aumentar", "aumenta", "subir", "sobe", "mais", "+" -> "up"
                "diminuir", "diminui", "baixar", "baixa", "abaixar", "abaixa", "menos", "-" -> "down"
                "ligar", "liga", "ativar", "ativa", "true", "habilitar" -> "on"
                "desligar", "desliga", "desativar", "desativa", "false", "desabilitar" -> "off"
                "alternar", "inverter" -> "toggle"
                "maximo", "máximo" -> "100"
                "minimo", "mínimo" -> "10"
                "metade", "medio", "médio" -> "50"
                "mudo", "mutar", "silenciar" -> if (normalizedKey == "volume") "mute" else "silent"
                else -> cleanValue
            }
            return "$normalizedKey=$normalizedVal"
        }

        val STANDARD_TOOL_NAMES: Set<String> = setOf(
            "get_device_and_battery_status",
            "control_device_setting",
            "read_shared_screen",
            "toggle_screen_share",
            "open_android_app",
            "communication_action",
            "set_alarm_or_timer",
            "media_and_navigation",
            "calendar_and_location",
            "search_web_realtime",
            "smart_home_and_memory"
        )

        fun buildStandardToolDeclarations(): List<FunctionDeclaration> = listOf(
            FunctionDeclaration(
                name = "get_device_and_battery_status",
                description = "Lê em tempo real a porcentagem da bateria, se está carregando, temperatura, economia de energia, brilho da tela, volume, Bluetooth, Wi-Fi, lanterna, Não Perturbe, rede, hora e data do celular Android. SEMPRE chame esta função quando o usuário perguntar sobre bateria, carga, brilho atual, volume ou status do celular.",
                parameters = emptyMap()
            ),
            FunctionDeclaration(
                name = "control_device_setting",
                description = "Controla configurações reais do celular Android: brilho da tela, volume de mídia, Bluetooth, Wi-Fi, lanterna, modo Não Perturbe, toque silencioso/vibrar/normal, rotação automática, economia de bateria, tempo de tela ou abertura de painéis do sistema. SEMPRE chame esta função quando o usuário pedir para aumentar/diminuir brilho ou volume, ligar/desligar Bluetooth, Wi-Fi, lanterna ou modo silencioso.",
                parameters = mapOf(
                    "setting" to Schema.enumeration(
                        listOf("brightness", "volume", "bluetooth", "wifi", "torch", "dnd", "ringer", "rotate", "power_save", "timeout", "panel"),
                        "Qual configuração do dispositivo controlar."
                    ),
                    "value" to Schema.string("Valor desejado: 'up', 'down', 'on', 'off', 'toggle', 'auto', 'manual', 'mute', 'max', 'min', 'silent', 'vibrate', 'normal', ou um número como '80' para porcentagem/segundos.")
                )
            ),
            FunctionDeclaration(
                name = "read_shared_screen",
                description = "Captura e lê em tempo real o que está aparecendo na tela compartilhada do usuário (envia um quadro de imagem atualizado imediatamente e retorna textos extraídos da tela). SEMPRE chame esta função quando o usuário perguntar 'o que está na minha tela', 'lê a tela', 'o que estou vendo', 'me ajude com isso na tela' ou precisar de contexto visual da tela.",
                parameters = emptyMap()
            ),
            FunctionDeclaration(
                name = "toggle_screen_share",
                description = "Inicia ou encerra o compartilhamento de tela em tempo real no Android.",
                parameters = mapOf(
                    "action" to Schema.enumeration(
                        listOf("start", "stop"),
                        "'start' para iniciar o compartilhamento de tela ou 'stop' para encerrar."
                    )
                )
            ),
            FunctionDeclaration(
                name = "open_android_app",
                description = "Abre qualquer aplicativo instalado no celular Android pelo nome (ex: WhatsApp, Spotify, YouTube, Instagram, Google Maps, Chrome, Câmera, Configurações).",
                parameters = mapOf(
                    "app_name" to Schema.string("Nome do aplicativo para abrir.")
                )
            ),
            FunctionDeclaration(
                name = "communication_action",
                description = "Realiza ações de comunicação no celular: ligar para um contato/número, enviar mensagem no WhatsApp ou enviar SMS.",
                parameters = mapOf(
                    "type" to Schema.enumeration(listOf("call", "whatsapp", "sms"), "Tipo de comunicação."),
                    "contact" to Schema.string("Nome do contato ou número de telefone."),
                    "message" to Schema.string("Conteúdo da mensagem (obrigatório para WhatsApp/SMS, opcional para ligação).")
                ),
                optionalParameters = listOf("message")
            ),
            FunctionDeclaration(
                name = "set_alarm_or_timer",
                description = "Configura um alarme ou temporizador nativo no relógio do Android.",
                parameters = mapOf(
                    "type" to Schema.enumeration(listOf("alarm", "timer"), "Escolha 'alarm' para alarme com hora/minuto ou 'timer' para contagem regressiva em segundos."),
                    "hour" to Schema.integer("Hora do alarme (0 a 23)."),
                    "minute" to Schema.integer("Minuto do alarme (0 a 59)."),
                    "seconds" to Schema.integer("Duração do temporizador em segundos."),
                    "label" to Schema.string("Rótulo opcional para o alarme ou temporizador.")
                ),
                optionalParameters = listOf("hour", "minute", "seconds", "label")
            ),
            FunctionDeclaration(
                name = "media_and_navigation",
                description = "Toca música no Spotify/player padrão, busca vídeos no YouTube ou inicia rota de navegação no Google Maps.",
                parameters = mapOf(
                    "type" to Schema.enumeration(listOf("play_music", "spotify", "youtube", "maps"), "Tipo de ação de mídia ou navegação."),
                    "query" to Schema.string("Nome da música/artista, busca no YouTube ou endereço de destino no Maps.")
                )
            ),
            FunctionDeclaration(
                name = "calendar_and_location",
                description = "Lê compromissos da agenda de hoje, cria novo evento no calendário ou lê a localização GPS atual do usuário.",
                parameters = mapOf(
                    "action" to Schema.enumeration(listOf("read_calendar", "create_event", "get_location"), "Ação desejada."),
                    "title" to Schema.string("Título do evento (apenas para create_event)."),
                    "hour" to Schema.integer("Hora do evento (0-23)."),
                    "minute" to Schema.integer("Minuto do evento (0-59)."),
                    "tomorrow" to Schema.boolean("True se o evento for amanhã.")
                ),
                optionalParameters = listOf("title", "hour", "minute", "tomorrow")
            ),
            FunctionDeclaration(
                name = "search_web_realtime",
                description = "Pesquisa informações atualizadas em tempo real na internet (notícias, clima, cotações, placares, fatos recentes).",
                parameters = mapOf(
                    "query" to Schema.string("Consulta de pesquisa na web em linguagem natural.")
                )
            ),
            FunctionDeclaration(
                name = "smart_home_and_memory",
                description = "Controla dispositivos de casa inteligente, executa rotinas/fluxos n8n/webhooks configurados na aba Automações ou salva/lista memórias pessoais do usuário.",
                parameters = mapOf(
                    "action" to Schema.enumeration(
                        listOf("smart_home", "run_routine", "run_flow", "run_webhook", "save_memory", "list_memories"),
                        "Ação de automação ou memória."
                    ),
                    "target" to Schema.string("Nome do dispositivo, rotina, fluxo, webhook ou título da memória."),
                    "value" to Schema.string("Valor opcional ('on'/'off'/'toggle', entrada do fluxo/webhook ou texto da memória).")
                ),
                optionalParameters = listOf("target", "value")
            )
        )
    }
}
