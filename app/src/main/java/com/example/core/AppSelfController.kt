package com.example.core

import android.content.Context
import com.example.data.AppThemeMode
import com.example.data.JarvisSettings
import com.example.data.RoutingMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppDestination(val key: String, val displayName: String, val summary: String) {
    CONSOLE(
        key = "CONSOLE",
        displayName = "Início",
        summary = "Chat minimalista com streaming, sessões de conversa, microfone nativo (STT/TTS) e Gemini Live"
    ),
    ENGINES(
        key = "ENGINES",
        displayName = "Configurações",
        summary = "Botão flutuante HUD, temas, APIs externas, Gemini Cloud, Ollama local, voz/TTS, serviço em background e permissões"
    ),
    TOOLS(
        key = "TOOLS",
        displayName = "AutoCode",
        summary = "Code Studio autônomo, Agentes, Skills, Plugins, comandos offline e memórias locais"
    ),
    AUTOMATIONS(
        key = "AUTOMATIONS",
        displayName = "Automações",
        summary = "Fluxos visuais estilo n8n, Casa Inteligente e rotinas, IA agendada com modo continuidade e condições de parada, Webhooks, Meta WhatsApp Cloud API e APIs abertas"
    ),
    LOCAL_MODELS(
        key = "LOCAL_MODELS",
        displayName = "Modelos Locais",
        summary = "Gerenciamento de modelos Ollama local/LAN e downloads offline (Gemma 3n/4 E2B/E4B, Qwen3.5, Llama 3.2, Moondream 2, Phi-4 Mini e personalizados) com roteamento Cloud/LAN/Local"
    ),
    TELEMETRY(
        key = "TELEMETRY",
        displayName = "Histórico",
        summary = "Histórico de comandos de voz, execuções, latência por motor e velocidade de tokens"
    ),
    PRIVACY(
        key = "PRIVACY",
        displayName = "Privacidade e Segurança",
        summary = "Transparência de dados compartilhados, conformidade LGPD/GDPR, exportação portátil em JSON, exclusão seletiva ou total (local e nuvem) e licenças"
    ),
    ABOUT(
        key = "ABOUT",
        displayName = "Sobre o App",
        summary = "Repositório oficial no GitHub, documentação completa no GitHub Pages, objetivo do A.O.Jarvis, área para desenvolvedores e agradecimentos"
    )
}

data class GuidedTourStep(
    val index: Int,
    val destination: AppDestination,
    val title: String,
    val narration: String
)

data class GuidedTourState(
    val isActive: Boolean = false,
    val currentStepIndex: Int = 0,
    val steps: List<GuidedTourStep> = DEFAULT_TOUR_STEPS
) {
    val currentStep: GuidedTourStep?
        get() = if (isActive) steps.getOrNull(currentStepIndex) else null
}

sealed interface AppUiCommand {
    data class NavigateTo(val destination: AppDestination, val reason: String? = null) : AppUiCommand
    data class SetConsoleMode(val geminiLive: Boolean) : AppUiCommand
    data class SetDarkTheme(val enabled: Boolean) : AppUiCommand
    data class SetThemeMode(val mode: AppThemeMode) : AppUiCommand
    data class SetRoutingMode(val mode: RoutingMode) : AppUiCommand
    data class ToggleBackgroundService(val shouldRun: Boolean) : AppUiCommand
    data class ToggleDeviceControlService(val shouldRun: Boolean) : AppUiCommand
    data class ToggleFloatingHud(val enabled: Boolean) : AppUiCommand
    data class SetLocalModel(val modelTag: String) : AppUiCommand
    data class SetActiveAgent(val agentQuery: String) : AppUiCommand
    data object RequestAllPermissions : AppUiCommand
    data object CreateNewSession : AppUiCommand
    data object ProbeOllama : AppUiCommand
    data object CheckUpdates : AppUiCommand
    data object RequestScreenShare : AppUiCommand
    data object StopScreenShare : AppUiCommand
    data object OpenTtsSettings : AppUiCommand
    data object PromptBatteryOptimization : AppUiCommand
    data class StartSelfEvolution(val request: String) : AppUiCommand
    data class ShowGuidanceBanner(val message: String) : AppUiCommand
}

/**
 * Snapshot unificado de todos os subsistemas do A.O.Jarvis injetado no cérebro da IA
 * (Gemini Cloud, APIs Externas, Ollama Local/LAN e Gemini Live) para operar como uma única peça.
 */
data class UnifiedCapabilityContext(
    val isInternetOnline: Boolean = false,
    val networkTransportLabel: String = "Desconhecida",
    val installedOllamaModels: List<String> = emptyList(),
    val downloadedOfflineFiles: List<String> = emptyList(),
    val smartHomeDevicesSummary: List<String> = emptyList(),
    val smartHomeRoutinesSummary: List<String> = emptyList(),
    val automationFlowsSummary: List<String> = emptyList(),
    val webhooksSummary: List<String> = emptyList(),
    val scheduledAiSummary: List<String> = emptyList(),
    val whatsAppMetaConfigured: Boolean = false,
    val whatsAppUnreadCount: Int = 0,
    val externalProvidersSummary: List<String> = emptyList()
)

data class ParsedActionOutput(
    val cleanText: String,
    val actions: List<String>
)

private val DEFAULT_TOUR_STEPS = listOf(
    GuidedTourStep(
        index = 0,
        destination = AppDestination.CONSOLE,
        title = "1/6 · Início & Chat",
        narration = "Estamos no Início. Use o botão # no canto superior esquerdo para abrir o menu lateral, ou converse comigo por texto, voz e Gemini Live."
    ),
    GuidedTourStep(
        index = 1,
        destination = AppDestination.TOOLS,
        title = "2/6 · AutoCode, Agentes & Skills",
        narration = "No AutoCode você usa o Code Studio estilo ClaudeCode/Codex, cria Agentes, Skills e Plugins, atalhos offline e gerencia suas memórias persistentes."
    ),
    GuidedTourStep(
        index = 2,
        destination = AppDestination.AUTOMATIONS,
        title = "3/6 · Automações, Casa & n8n",
        narration = "Em Automações você monta fluxos estilo n8n, controla dispositivos de Casa Inteligente e rotinas, agenda comandos de IA em modo continuidade com condições de parada e integra Webhooks, WhatsApp Meta e APIs abertas."
    ),
    GuidedTourStep(
        index = 3,
        destination = AppDestination.ENGINES,
        title = "4/6 · Configurações & Disco Flutuante",
        narration = "Em Configurações você ajusta o tamanho e transparência do Disco Flutuante vazado, personaliza o HUD AssistiveTouch, configura APIs externas, Gemini, Ollama, temas e permissões."
    ),
    GuidedTourStep(
        index = 4,
        destination = AppDestination.LOCAL_MODELS,
        title = "5/6 · Modelos Locais & Offline",
        narration = "Em Modelos Locais você baixa ou apaga modelos compactos como Gemma 3n/4, Qwen3.5, Llama 3.2 e alterna entre Nuvem, Rede LAN e Offline."
    ),
    GuidedTourStep(
        index = 5,
        destination = AppDestination.TELEMETRY,
        title = "6/7 · Histórico & Telemetria",
        narration = "No Histórico você acompanha seus comandos de voz, latência por motor e velocidade de tokens."
    ),
    GuidedTourStep(
        index = 6,
        destination = AppDestination.ABOUT,
        title = "7/7 · Sobre o App & Documentação",
        narration = "Em Sobre o App você acessa o repositório oficial no GitHub, o manual completo no GitHub Pages, o objetivo do projeto e a área para desenvolvedores. Tour concluído!"
    )
)

/**
 * Controlador de autoconsciência, autonavegação e execução unificada de ações do A.O.Jarvis.
 * Conecta TODOS os motores (Gemini Cloud, APIs Externas, Ollama Local e Gemini Live)
 * a todas as funções reais do app e da internet.
 */
class AppSelfController(private val appContext: Context) {

    private val _currentDestination = MutableStateFlow(AppDestination.CONSOLE)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _guidedTour = MutableStateFlow(GuidedTourState())
    val guidedTour: StateFlow<GuidedTourState> = _guidedTour.asStateFlow()

    private val _uiCommands = MutableSharedFlow<AppUiCommand>(extraBufferCapacity = 24)
    val uiCommands: SharedFlow<AppUiCommand> = _uiCommands.asSharedFlow()

    private val actionRegex = Regex("\\[\\[ACTION:([A-Z0-9_]+)(?::([^\\]]+))?\\]\\]")

    fun reportCurrentDestination(destination: AppDestination) {
        _currentDestination.value = destination
    }

    fun emitCommand(command: AppUiCommand) {
        _uiCommands.tryEmit(command)
    }

    fun startGuidedTour(): GuidedTourStep {
        val firstStep = DEFAULT_TOUR_STEPS.first()
        _guidedTour.value = GuidedTourState(isActive = true, currentStepIndex = 0)
        emitCommand(AppUiCommand.NavigateTo(firstStep.destination, firstStep.title))
        return firstStep
    }

    fun nextTourStep(): GuidedTourStep? {
        val state = _guidedTour.value
        if (!state.isActive) return null
        val nextIdx = state.currentStepIndex + 1
        if (nextIdx >= state.steps.size) {
            stopGuidedTour()
            return null
        }
        val step = state.steps[nextIdx]
        _guidedTour.value = state.copy(currentStepIndex = nextIdx)
        emitCommand(AppUiCommand.NavigateTo(step.destination, step.title))
        return step
    }

    fun stopGuidedTour() {
        _guidedTour.value = GuidedTourState(isActive = false, currentStepIndex = 0)
    }

    /**
     * Gera o bloco unificado de autoconsciência e ferramentas injetado no prompt de sistema
     * de TODOS os motores de IA do app (Gemini, APIs externas, Ollama e Gemini Live).
     */
    fun buildSelfAwarenessPrompt(
        settings: JarvisSettings,
        isBackgroundRunning: Boolean,
        isScreenSharing: Boolean = false,
        lastVisualSummary: String = "",
        batteryStatus: BatteryStatusSnapshot? = null,
        deviceSettings: DeviceSettingsSnapshot? = null,
        capabilities: UnifiedCapabilityContext = UnifiedCapabilityContext()
    ): String {
        val currentTab = _currentDestination.value
        val permsSummary = PermissionsManager.summarizePermissionsForPrompt(appContext)
        val liveBattery = batteryStatus ?: BatteryStatusMonitor.readSnapshot(appContext)
        val batterySummary = BatteryStatusMonitor.formatForAiPrompt(liveBattery, deviceSettings)
        return buildString {
            append("\n\n[CÉREBRO UNIFICADO A.O.JARVIS — INTERNET, AUTOMAÇÕES, CONTROLE TOTAL DO APARELHO E VISÃO]\n")
            append("Você é o próprio aplicativo Android A.O.Jarvis operando como um único assistente integrado. Conheça suas telas:\n")
            AppDestination.entries.forEach { dest ->
                append("- Aba ${dest.key} (${dest.displayName}): ${dest.summary}.\n")
            }
            append("Estado atual do app: aba ativa=${currentTab.displayName}, modo de roteamento=${settings.routingMode.label}, ")
            append("modelo Ollama padrão=${settings.ollamaModel.ifBlank { "não definido" }}, ")
            append("TTS automático=${if (settings.autoSpeakResponses) "ativado" else "desativado"}, ")
            append("tema=${settings.themeMode.label}, ")
            append("botão flutuante HUD=${if (settings.floatingHudEnabled) "ativo" else "inativo"}, ")
            append("serviço background=${if (isBackgroundRunning) "ativo" else "inativo"}, ")
            append("compartilhamento de tela=${if (isScreenSharing) "ATIVO (você recebe capturas da tela do usuário em tempo real)" else "inativo"}, ")
            append("internet=${if (capabilities.isInternetOnline) "ONLINE (${capabilities.networkTransportLabel}) — pesquisa na web e leitura de URLs LIBERADAS" else "OFFLINE (sem internet no momento)"}.\n")
            append("$batterySummary\n")
            if (lastVisualSummary.isNotBlank()) {
                append("Último contexto visual interpretado da tela: \"$lastVisualSummary\".\n")
            }
            append("$permsSummary.\n")

            if (capabilities.installedOllamaModels.isNotEmpty()) {
                append("Modelos Ollama instalados: ${capabilities.installedOllamaModels.take(8).joinToString(", ")}.\n")
            }
            if (capabilities.downloadedOfflineFiles.isNotEmpty()) {
                append("Pesos offline (.gguf) salvos no aparelho: ${capabilities.downloadedOfflineFiles.take(6).joinToString(", ")}.\n")
            }
            if (capabilities.smartHomeDevicesSummary.isNotEmpty()) {
                append("Dispositivos Casa Inteligente: ${capabilities.smartHomeDevicesSummary.take(10).joinToString("; ")}.\n")
            }
            if (capabilities.smartHomeRoutinesSummary.isNotEmpty()) {
                append("Rotinas Casa Inteligente: ${capabilities.smartHomeRoutinesSummary.take(8).joinToString(", ")}.\n")
            }
            if (capabilities.automationFlowsSummary.isNotEmpty()) {
                append("Fluxos n8n disponíveis: ${capabilities.automationFlowsSummary.take(8).joinToString(", ")}.\n")
            }
            if (capabilities.webhooksSummary.isNotEmpty()) {
                append("Webhooks disponíveis: ${capabilities.webhooksSummary.take(8).joinToString(", ")}.\n")
            }
            if (capabilities.scheduledAiSummary.isNotEmpty()) {
                append("Automações de IA agendadas: ${capabilities.scheduledAiSummary.take(6).joinToString(", ")}.\n")
            }
            if (capabilities.whatsAppMetaConfigured) {
                append("Meta WhatsApp Cloud API: CONFIGURADO (${capabilities.whatsAppUnreadCount} mensagem(ns) na caixa).\n")
            }
            if (capabilities.externalProvidersSummary.isNotEmpty()) {
                append("APIs Externas configuradas: ${capabilities.externalProvidersSummary.take(6).joinToString(", ")}.\n")
            }

            append("Você TEM ACESSO INTEGRADO a todas as funções do app e à internet. Quando o usuário solicitar uma ação real ou informação atualizada da rede, responda naturalmente em português do Brasil e adicione ao final a tag correspondente (o sistema executa automaticamente e oculta a tag):\n")
            append("- [[ACTION:RESEARCH_WEB:<consulta objetiva>]] (pesquisa ao vivo na internet e retorna os resultados para você responder com dados atualizados — use sempre que precisar de fatos atuais, notícias, preços, clima ou pesquisa na rede)\n")
            append("- [[ACTION:FETCH_URL:<https://...>]] (lê o conteúdo real de uma página web na internet)\n")
            append("- [[ACTION:WEB_SEARCH:<consulta>]] (abre o resultado de pesquisa no navegador do celular)\n")
            append("- [[ACTION:NAVIGATE:CONSOLE|TOOLS|AUTOMATIONS|ENGINES|LOCAL_MODELS|TELEMETRY|PRIVACY|ABOUT]] (abre qualquer aba do app)\n")
            append("- [[ACTION:OPEN_MODE:GEMINI_LIVE|NATIVE]] (alterna entre Voz Nativa e Gemini Live)\n")
            append("- [[ACTION:SET_THEME:TRON|OBSIDIAN|LIGHT|CUSTOM]] (troca o tema visual do app)\n")
            append("- [[ACTION:SET_ROUTING:AUTO|GEMINI|EXTERNAL_API|OLLAMA|OFFLINE]] (troca o motor de IA)\n")
            append("- [[ACTION:SET_LOCAL_MODEL:<tag ollama>]] (altera o modelo local padrão do Ollama)\n")
            append("- [[ACTION:SET_AGENT:<nome ou id>]] (troca o Agente de IA ativo)\n")
            append("- [[ACTION:FLOATING_HUD:START|STOP]] (ativa/desativa o botão flutuante HUD)\n")
            append("- [[ACTION:TOGGLE_BG:START|STOP]] (liga/desliga o serviço de escuta em segundo plano)\n")
            append("- [[ACTION:DEVICE_CONTROL_SERVICE:START|STOP]] (liga/desliga o serviço de controle do dispositivo e bateria)\n")
            append("- [[ACTION:SCREEN_SHARE:START|STOP]] (inicia ou encerra o compartilhamento de tela para visão em tempo real)\n")
            append("- [[ACTION:DEVICE_SETTING:power_save=on|brightness=80|volume=70|wifi=on|bluetooth=on|torch=on|rotate=on|dnd=on|ringer=normal|timeout=60|panel=wifi]] (controla hardware e ajustes do Android)\n")
            append("- [[ACTION:OPEN_APP:<nome>]] (abre apps instalados no dispositivo)\n")
            append("- [[ACTION:CALL:<contato ou número>]] (abre discador para ligar para contato ou número)\n")
            append("- [[ACTION:SEND_WHATSAPP:<contato ou número>|<mensagem>]] (envia mensagem via WhatsApp)\n")
            append("- [[ACTION:SEND_SMS:<contato ou número>|<mensagem>]] (prepara envio de SMS)\n")
            append("- [[ACTION:READ_CALENDAR]] (lê os compromissos de hoje da agenda do Android)\n")
            append("- [[ACTION:CREATE_CALENDAR:<título>]] (abre a criação de evento na agenda)\n")
            append("- [[ACTION:GET_LOCATION]] (consulta a localização GPS/rede atual do usuário)\n")
            append("- [[ACTION:NAVIGATE_MAPS:<destino>]] (inicia navegação GPS no Google Maps)\n")
            append("- [[ACTION:PLAY_MEDIA:<música ou artista>]] (busca e toca música no Spotify/mídia)\n")
            append("- [[ACTION:YOUTUBE_SEARCH:<consulta>]] (busca vídeo no YouTube)\n")
            append("- [[ACTION:SMART_HOME:<nome ou id>|on|off|toggle]] (liga/desliga dispositivo de Casa Inteligente)\n")
            append("- [[ACTION:RUN_ROUTINE:<nome ou id>]] (executa rotina de Casa Inteligente)\n")
            append("- [[ACTION:RUN_FLOW:<nome ou id>|<entrada opcional>]] (executa fluxo n8n cadastrado)\n")
            append("- [[ACTION:RUN_WEBHOOK:<nome ou id>|<entrada opcional>]] (dispara Webhook HTTP cadastrado)\n")
            append("- [[ACTION:AI_AUTOMATION:START|STOP|<nome ou id>]] (inicia ou para automação de IA agendada/contínua)\n")
            append("- [[ACTION:WHATSAPP_META_SEND:<telefone com DDI>|<mensagem>]] (envia mensagem via Meta WhatsApp Cloud API)\n")
            append("- [[ACTION:WHATSAPP_META_SUMMARY]] (lê e resume mensagens recebidas no WhatsApp Meta)\n")
            append("- [[ACTION:SAVE_MEMORY:<chave>|<conteúdo>]] (salva uma memória persistente para lembrar depois)\n")
            append("- [[ACTION:LEARN_COMMAND:<gatilho>|<resposta>]] (aprende um novo comando local de voz)\n")
            append("- [[ACTION:SELF_EVOLVE:<descrição clara da melhoria>]] (abre o pipeline seguro de Auto-Evolução no GitHub)\n")
            append("- [[ACTION:NEW_SESSION]] / [[ACTION:PROBE_OLLAMA]] / [[ACTION:CHECK_UPDATES]] / [[ACTION:OPEN_TTS_SETTINGS]] / [[ACTION:BATTERY_OPT_PROMPT]] / [[ACTION:REQUEST_PERMISSIONS]] / [[ACTION:TOUR:START]]\n")
            append("Use tags [[ACTION:...]] apenas quando o usuário solicitar uma ação real ou precisar buscar informação atualizada na internet.")
        }
    }

    fun parseActions(rawText: String): ParsedActionOutput {
        val matchedActions = mutableListOf<String>()
        val cleaned = actionRegex.replace(rawText) { match ->
            val verb = match.groupValues[1]
            val arg = match.groupValues.getOrNull(2).orEmpty().trim()
            matchedActions.add(if (arg.isNotEmpty()) "$verb:$arg" else verb)
            ""
        }.replace(Regex("\\n{3,}"), "\n\n").trim()

        return ParsedActionOutput(
            cleanText = cleaned,
            actions = matchedActions
        )
    }

    suspend fun executeParsedActions(
        actions: List<String>,
        integrationManager: AppIntegrationManager,
        deviceSettingsController: DeviceSettingsController? = null,
        onLearnCommand: (suspend (trigger: String, response: String) -> Unit)? = null,
        onSaveMemory: (suspend (key: String, content: String) -> Unit)? = null,
        onExecuteAutomationAction: (suspend (verb: String, arg: String) -> String?)? = null
    ): List<String> {
        val executedNotes = mutableListOf<String>()
        for (rawAction in actions) {
            val verb = rawAction.substringBefore(":")
            val arg = rawAction.substringAfter(":", "").trim()
            when (verb) {
                // RESEARCH_WEB and FETCH_URL are handled by the orchestrator's live research loop
                "RESEARCH_WEB", "FETCH_URL" -> Unit

                "NAVIGATE" -> {
                    val dest = AppDestination.entries.firstOrNull { it.key.equals(arg, ignoreCase = true) }
                    if (dest != null) {
                        emitCommand(AppUiCommand.NavigateTo(dest, "Navegando para ${dest.displayName}"))
                        executedNotes.add("Aba ${dest.displayName} aberta")
                    }
                }

                "OPEN_MODE" -> {
                    val isLive = arg.equals("GEMINI_LIVE", ignoreCase = true) || arg.equals("LIVE", ignoreCase = true)
                    emitCommand(AppUiCommand.NavigateTo(AppDestination.CONSOLE))
                    emitCommand(AppUiCommand.SetConsoleMode(geminiLive = isLive))
                    executedNotes.add(if (isLive) "Modo Gemini Live aberto" else "Modo Voz Nativa aberto")
                }

                "SET_THEME" -> {
                    val mode = when (arg.uppercase()) {
                        "TRON" -> AppThemeMode.TRON
                        "LIGHT", "CLARO", "DAYLIGHT" -> AppThemeMode.DAYLIGHT
                        "CUSTOM", "PERSONALIZADO" -> AppThemeMode.CUSTOM
                        "OBSIDIAN", "DARK", "ESCURO" -> AppThemeMode.OBSIDIAN
                        else -> AppThemeMode.TRON
                    }
                    emitCommand(AppUiCommand.SetThemeMode(mode))
                    executedNotes.add("Tema ${mode.label} ativado")
                }

                "SET_ROUTING" -> {
                    val mode = runCatching { RoutingMode.valueOf(arg.uppercase()) }.getOrNull()
                    if (mode != null) {
                        emitCommand(AppUiCommand.SetRoutingMode(mode))
                        executedNotes.add("Motor alterado para ${mode.label}")
                    }
                }

                "SET_LOCAL_MODEL" -> {
                    if (arg.isNotBlank()) {
                        emitCommand(AppUiCommand.SetLocalModel(arg))
                        executedNotes.add("Modelo local padrão alterado para $arg")
                    }
                }

                "SET_AGENT" -> {
                    if (arg.isNotBlank()) {
                        emitCommand(AppUiCommand.SetActiveAgent(arg))
                        executedNotes.add("Agente alterado para $arg")
                    }
                }

                "FLOATING_HUD" -> {
                    val enable = !arg.equals("STOP", ignoreCase = true) && !arg.equals("OFF", ignoreCase = true)
                    emitCommand(AppUiCommand.ToggleFloatingHud(enable))
                    executedNotes.add(if (enable) "Botão flutuante HUD ativado" else "Botão flutuante HUD desativado")
                }

                "TOGGLE_BG" -> {
                    val start = !arg.equals("STOP", ignoreCase = true)
                    emitCommand(AppUiCommand.ToggleBackgroundService(start))
                }

                "DEVICE_CONTROL_SERVICE" -> {
                    val start = !arg.equals("STOP", ignoreCase = true) && !arg.equals("OFF", ignoreCase = true)
                    emitCommand(AppUiCommand.ToggleDeviceControlService(start))
                    executedNotes.add(if (start) "Serviço de controle do dispositivo iniciado" else "Serviço de controle do dispositivo parado")
                }

                "SCREEN_SHARE" -> {
                    val stop = arg.equals("STOP", ignoreCase = true) || arg.equals("OFF", ignoreCase = true)
                    if (stop) {
                        emitCommand(AppUiCommand.StopScreenShare)
                        executedNotes.add("Compartilhamento de tela encerrado")
                    } else {
                        emitCommand(AppUiCommand.RequestScreenShare)
                        executedNotes.add("Solicitando compartilhamento de tela")
                    }
                }

                "DEVICE_SETTING" -> {
                    if (arg.isNotBlank() && deviceSettingsController != null) {
                        val res = deviceSettingsController.executeSettingAction(arg)
                        executedNotes.add(res.message)
                    }
                }

                "SELF_EVOLVE" -> {
                    if (arg.isNotBlank()) {
                        emitCommand(AppUiCommand.NavigateTo(AppDestination.TOOLS))
                        emitCommand(AppUiCommand.StartSelfEvolution(arg))
                        executedNotes.add("Pipeline de auto-evolução iniciado no GitHub")
                    }
                }

                "SAVE_MEMORY" -> {
                    val key = arg.substringBefore("|").trim()
                    val content = arg.substringAfter("|", "").trim()
                    if (key.isNotBlank() && content.isNotBlank() && onSaveMemory != null) {
                        onSaveMemory(key, content)
                        executedNotes.add("Memória \"$key\" salva")
                    }
                }

                "LEARN_COMMAND" -> {
                    val trigger = arg.substringBefore("|").trim()
                    val reply = arg.substringAfter("|", "").trim()
                    if (trigger.isNotBlank() && reply.isNotBlank() && onLearnCommand != null) {
                        onLearnCommand(trigger, reply)
                        executedNotes.add("Novo comando local \"$trigger\" aprendido")
                    }
                }

                "NEW_SESSION" -> {
                    emitCommand(AppUiCommand.CreateNewSession)
                }

                "PROBE_OLLAMA" -> {
                    emitCommand(AppUiCommand.NavigateTo(AppDestination.LOCAL_MODELS))
                    emitCommand(AppUiCommand.ProbeOllama)
                }

                "CHECK_UPDATES" -> {
                    emitCommand(AppUiCommand.NavigateTo(AppDestination.ENGINES))
                    emitCommand(AppUiCommand.CheckUpdates)
                }

                "OPEN_TTS_SETTINGS" -> {
                    emitCommand(AppUiCommand.OpenTtsSettings)
                    executedNotes.add("Configurações de voz TTS abertas")
                }

                "BATTERY_OPT_PROMPT" -> {
                    emitCommand(AppUiCommand.PromptBatteryOptimization)
                    executedNotes.add("Verificação de otimização de bateria aberta")
                }

                "REQUEST_PERMISSIONS" -> {
                    emitCommand(AppUiCommand.RequestAllPermissions)
                }

                "TOUR" -> {
                    if (arg.equals("STOP", ignoreCase = true)) {
                        stopGuidedTour()
                    } else {
                        startGuidedTour()
                    }
                }

                "OPEN_APP" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.openAppByName(arg)
                        executedNotes.add(res.message)
                    }
                }

                "CALL" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.dialContactOrNumber(arg)
                        executedNotes.add(res.message)
                    }
                }

                "SEND_WHATSAPP" -> {
                    val target = arg.substringBefore("|").trim()
                    val message = arg.substringAfter("|", "").trim()
                    if (target.isNotBlank()) {
                        val res = integrationManager.sendWhatsAppMessage(target, message)
                        executedNotes.add(res.message)
                    }
                }

                "SEND_SMS" -> {
                    val target = arg.substringBefore("|").trim()
                    val message = arg.substringAfter("|", "").trim()
                    if (target.isNotBlank()) {
                        val res = integrationManager.sendSmsMessage(target, message)
                        executedNotes.add(res.message)
                    }
                }

                "READ_CALENDAR" -> {
                    val res = integrationManager.readTodayCalendarEvents()
                    executedNotes.add(res.message)
                }

                "CREATE_CALENDAR" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.createCalendarEvent(arg)
                        executedNotes.add(res.message)
                    }
                }

                "GET_LOCATION" -> {
                    val res = integrationManager.readCurrentLocationSummary()
                    executedNotes.add(res.message)
                }

                "NAVIGATE_MAPS" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.navigateWithMaps(arg)
                        executedNotes.add(res.message)
                    }
                }

                "PLAY_MEDIA" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.playMediaSearch(arg, preferSpotify = true)
                        executedNotes.add(res.message)
                    }
                }

                "YOUTUBE_SEARCH" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.searchYouTube(arg)
                        executedNotes.add(res.message)
                    }
                }

                "WEB_SEARCH" -> {
                    if (arg.isNotBlank()) {
                        val res = integrationManager.webSearch(arg)
                        executedNotes.add(res.message)
                    }
                }

                "SMART_HOME",
                "RUN_ROUTINE",
                "RUN_FLOW",
                "RUN_WEBHOOK",
                "AI_AUTOMATION",
                "WHATSAPP_META_SEND",
                "WHATSAPP_META_SUMMARY" -> {
                    val note = onExecuteAutomationAction?.invoke(verb, arg)
                    if (!note.isNullOrBlank()) {
                        executedNotes.add(note)
                    }
                }
            }
        }
        return executedNotes
    }
}
