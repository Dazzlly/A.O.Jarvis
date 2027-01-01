package com.example.engine

import android.graphics.Bitmap
import com.example.automation.AutomationEngine
import com.example.automation.AutomationRepository
import com.example.core.AppIntegrationManager
import com.example.core.AppSelfController
import com.example.core.BatteryStatusSnapshot
import com.example.core.DeviceSettingsController
import com.example.core.ParsedActionOutput
import com.example.core.UnifiedCapabilityContext
import com.example.data.ChatMessageEntity
import com.example.data.DEFAULT_SESSION_ID
import com.example.data.JarvisDatabase
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.example.data.RoutingMode
import com.example.data.SettingsDataStore
import com.example.data.TraceEntity
import com.example.data.VoiceCommandEntity
import com.example.extensions.ExtensionsRepository
import com.example.localmodels.LocalModelDownloadManager
import com.example.vision.ScreenVisionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

class OpenJarvisOrchestrator(
    private val database: JarvisDatabase,
    private val settingsDataStore: SettingsDataStore,
    val networkEngineManager: NetworkEngineManager,
    val offlineEngine: OfflineCommandEngine,
    val appSelfController: AppSelfController,
    val integrationManager: AppIntegrationManager,
    val deviceSettingsController: DeviceSettingsController,
    val screenVisionManager: ScreenVisionManager,
    val extensionsRepository: ExtensionsRepository,
    val webResearchEngine: WebResearchEngine = WebResearchEngine(),
    private val externalAiRepository: ExternalAiRepository? = null,
    private val localModelDownloadManagerProvider: () -> LocalModelDownloadManager? = { null },
    private val onDeviceModelEngineProvider: () -> com.example.localmodels.OnDeviceModelEngine? = { null },
    private val automationRepoProvider: () -> AutomationRepository? = { null },
    private val automationEngineProvider: () -> AutomationEngine? = { null },
    private val isBackgroundRunningProvider: () -> Boolean = { false },
    private val batteryStatusProvider: () -> BatteryStatusSnapshot? = { null }
) {
    val geminiEngine: GeminiInferenceEngine get() = networkEngineManager.geminiEngine
    val ollamaEngine: OllamaInferenceEngine get() = networkEngineManager.ollamaEngine

    /**
     * Constrói o contexto unificado do cérebro do A.O.Jarvis com visão em tempo real de TODOS os subsistemas:
     * Internet, Modelos Locais, Casa Inteligente, Automações n8n, Webhooks, WhatsApp Meta, APIs Externas,
     * Permissões, Bateria, Tela e Extensões. Compartilhado entre Chat/Voz/HUD e Gemini Live.
     */
    fun buildUnifiedSelfAwarenessContext(
        settings: JarvisSettings,
        userPrompt: String = ""
    ): String {
        val screenState = screenVisionManager.state.value
        val netState = networkEngineManager.state.value
        val ollamaHealth = netState.ollamaHealth
        val localMgr = localModelDownloadManagerProvider()
        val autoRepo = automationRepoProvider()

        val capabilities = UnifiedCapabilityContext(
            isInternetOnline = netState.isOnline,
            networkTransportLabel = netState.transportLabel,
            installedOllamaModels = ollamaHealth?.models?.map { it.name }.orEmpty(),
            downloadedOfflineFiles = localMgr?.downloadedFiles?.value
                ?.map { "${it.displayName} (${it.ollamaTag})" }
                .orEmpty(),
            smartHomeDevicesSummary = autoRepo?.smartHomeDevices?.value
                ?.map { "${it.name} [${if (it.isOn) "LIGADO" else "DESLIGADO"}]" }
                .orEmpty(),
            smartHomeRoutinesSummary = autoRepo?.routines?.value
                ?.map { it.name }
                .orEmpty(),
            automationFlowsSummary = autoRepo?.flows?.value
                ?.map { it.name }
                .orEmpty(),
            webhooksSummary = autoRepo?.webhooks?.value
                ?.map { it.name }
                .orEmpty(),
            scheduledAiSummary = autoRepo?.aiAutomations?.value
                ?.map { "${it.name}${if (it.enabled) " (ATIVO)" else ""}" }
                .orEmpty(),
            whatsAppMetaConfigured = autoRepo?.whatsAppConfig?.value?.phoneNumberId?.isNotBlank() == true,
            whatsAppUnreadCount = autoRepo?.whatsAppMessages?.value?.size ?: 0,
            externalProvidersSummary = externalAiRepository?.providers?.value
                ?.filter { it.enabled && it.hasApiKey }
                ?.map { "${it.name} (${it.model})" }
                .orEmpty()
        )

        val extensionsAddendum = extensionsRepository.buildExtensionsSystemAddendum(
            activeAgentId = settings.activeAgentId,
            userPrompt = userPrompt
        )

        return buildString {
            append(
                appSelfController.buildSelfAwarenessPrompt(
                    settings = settings,
                    isBackgroundRunning = isBackgroundRunningProvider(),
                    isScreenSharing = screenState.isSharing,
                    lastVisualSummary = screenState.lastVisualSummary,
                    batteryStatus = batteryStatusProvider(),
                    deviceSettings = deviceSettingsController.readSnapshot(),
                    capabilities = capabilities
                )
            )
            if (extensionsAddendum.isNotBlank()) {
                append("\n\n")
                append(extensionsAddendum)
            }
        }
    }

    fun dispatchPrompt(
        rawPrompt: String,
        sourceTag: String = "TEXT",
        sessionId: String = DEFAULT_SESSION_ID,
        routingOverride: RoutingMode? = null,
        attachedBitmap: Bitmap? = null
    ): Flow<InferenceStreamEvent> = flow {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) return@flow

        val startMs = System.currentTimeMillis()
        val settings: JarvisSettings = settingsDataStore.settingsFlow.first()
        val effectiveRoutingMode = routingOverride ?: settings.routingMode

        // Persist user message immediately scoped to active conversation session
        val userMessageId = database.chatMessageDao().insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = "USER",
                content = trimmed,
                engineType = sourceTag
            )
        )

        // 0. Direct /plugin <trigger> [input] slash command
        if (trimmed.startsWith("/plugin ", ignoreCase = true)) {
            val rest = trimmed.removePrefix("/plugin ").removePrefix("/PLUGIN ").trim()
            val triggerKey = rest.substringBefore(" ").trim()
            val pluginInput = rest.substringAfter(" ", "").trim()
            val result = extensionsRepository.executePlugin(triggerKey, pluginInput)
            val reply = if (result.success) {
                "Plugin ${result.pluginName} (${result.latencyMs}ms):\n${result.output}"
            } else {
                "Falha no plugin ${result.pluginName}: ${result.output}"
            }
            recordAssistantAndTrace(
                sessionId = sessionId,
                text = reply,
                engineType = EngineType.EXTERNAL_API,
                modelName = "plugin:${result.triggerKey}",
                promptPreview = trimmed,
                latencyMs = result.latencyMs,
                tokensPerSec = 0.0,
                success = result.success,
                errorMessage = if (result.success) null else result.output
            )
            emit(
                InferenceStreamEvent.Completed(
                    fullText = reply,
                    engineType = EngineType.EXTERNAL_API,
                    modelName = "plugin:${result.triggerKey}",
                    latencyMs = result.latencyMs
                )
            )
            return@flow
        }

        // 1. Always evaluate Offline Commands, App Integrations & Self-Navigation first
        val offlineMatch = offlineEngine.tryHandle(trimmed)
        val effectivePrompt = when (offlineMatch) {
            is OfflineMatchResult.Handled -> {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                recordAssistantAndTrace(
                    sessionId = sessionId,
                    text = offlineMatch.responseText,
                    engineType = EngineType.OFFLINE,
                    modelName = offlineMatch.toolName,
                    promptPreview = trimmed,
                    latencyMs = elapsed,
                    tokensPerSec = 0.0,
                    success = true
                )
                emit(
                    InferenceStreamEvent.Completed(
                        fullText = offlineMatch.responseText,
                        engineType = EngineType.OFFLINE,
                        modelName = offlineMatch.toolName,
                        latencyMs = elapsed
                    )
                )
                return@flow
            }

            is OfflineMatchResult.RedirectToAgentPrompt -> offlineMatch.expandedPrompt
            OfflineMatchResult.NotMatched -> trimmed
        }

        // 2. If forced OFFLINE mode and no command matched:
        //    primeiro tenta o LLM no próprio aparelho (MediaPipe); sem modelo
        //    baixado, cai na mensagem de fallback honesta.
        if (effectiveRoutingMode == RoutingMode.OFFLINE) {
            // Opção posterior de integração: direcionar para um PC na LAN (Ollama).
            // Padrão (ON_DEVICE) é só o aparelho, sem PC.
            if (settings.offlineMode == com.example.data.OfflineMode.LAN_PC) {
                var finalText = ""
                var finalModel = settings.ollamaModel
                var finalLatency = 0L
                var finalError: String? = null
                ollamaEngine.streamChat(
                    prompt = effectivePrompt,
                    history = emptyList(),
                    memories = emptyList(),
                    settings = settings
                ).collect { event ->
                    when (event) {
                        is InferenceStreamEvent.Chunk -> emit(event)
                        is InferenceStreamEvent.Completed -> {
                            finalText = event.fullText
                            finalModel = event.modelName
                            finalLatency = event.latencyMs
                            emit(event)
                        }
                        is InferenceStreamEvent.Error -> {
                            finalText = event.message
                            finalModel = event.modelName
                            finalLatency = event.latencyMs
                            finalError = event.message
                            emit(event)
                        }
                    }
                }
                recordAssistantAndTrace(
                    sessionId = sessionId,
                    text = finalText,
                    engineType = EngineType.OLLAMA,
                    modelName = finalModel,
                    promptPreview = trimmed,
                    latencyMs = finalLatency.coerceAtLeast(1L),
                    tokensPerSec = 0.0,
                    success = finalError == null,
                    errorMessage = finalError
                )
                return@flow
            }
            val onDevice = onDeviceModelEngineProvider()
            if (onDevice != null && onDevice.downloadedSpecs().isNotEmpty()) {
                val prompt = buildString {
                    append(settings.systemPrompt)
                    append("\n\nUsuário: ")
                    append(effectivePrompt)
                    append("\nAssistente:")
                }
                val result = onDevice.generate(prompt)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val reply = result.getOrElse {
                    "Modelo offline no aparelho falhou: ${it.message}. " +
                        "Verifique em Modelos Locais > Modelo no aparelho."
                }
                recordAssistantAndTrace(
                    sessionId = sessionId,
                    text = reply,
                    engineType = EngineType.OFFLINE,
                    modelName = "ondevice:mediapipe",
                    promptPreview = trimmed,
                    latencyMs = elapsed,
                    tokensPerSec = 0.0,
                    success = result.isSuccess,
                    errorMessage = result.exceptionOrNull()?.message
                )
                emit(
                    InferenceStreamEvent.Completed(
                        fullText = reply,
                        engineType = EngineType.OFFLINE,
                        modelName = "ondevice:mediapipe",
                        latencyMs = elapsed
                    )
                )
                return@flow
            }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val fallbackMsg = "Modo Somente Offline ativo e nenhum modelo offline baixado no aparelho. " +
                "Baixe um em Modelos Locais > Modelo no aparelho para conversar offline, " +
                "ou diga \"status do sistema\", \"abrir WhatsApp\", \"ir para Modelos Locais\"."
            recordAssistantAndTrace(
                sessionId = sessionId,
                text = fallbackMsg,
                engineType = EngineType.OFFLINE,
                modelName = "offline:router",
                promptPreview = trimmed,
                latencyMs = elapsed,
                tokensPerSec = 0.0,
                success = true
            )
            emit(
                InferenceStreamEvent.Completed(
                    fullText = fallbackMsg,
                    engineType = EngineType.OFFLINE,
                    modelName = "offline:router",
                    latencyMs = elapsed
                )
            )
            return@flow
        }

        // Gather session-scoped conversation history (excluding exact inserted user message) & memories
        val history = database.chatMessageDao().getRecentMessagesForSession(sessionId, 16)
            .filter { it.id != userMessageId && !it.isError }
            .reversed()
            .map {
                ConversationTurn(
                    role = if (it.role == "USER") "user" else "assistant",
                    content = it.content
                )
            }
        val memories = database.memoryDao().getAllMemories()
        val screenState = screenVisionManager.state.value
        val isScreenSharing = screenState.isSharing
        val effectiveBitmap = attachedBitmap ?: when {
            isScreenSharing -> screenVisionManager.waitForFreshFrame(timeoutMs = 2_200L)
            screenState.hasFrame -> screenVisionManager.getLatestFrameCopy()
            else -> null
        }
        val assistScreenText = screenVisionManager.getFreshAssistContextSummary()
        if (effectiveBitmap != null) {
            screenVisionManager.markAnalyzing(true)
        }

        val activeAgent = extensionsRepository.getAgentById(settings.activeAgentId)
        val selfAwarenessContext = buildUnifiedSelfAwarenessContext(
            settings = settings,
            userPrompt = effectivePrompt
        )
        val resolvedRoutingOverride = routingOverride ?: activeAgent?.preferredRoutingMode
        val agentSystemPromptOverride = activeAgent
            ?.takeIf { it.id != ExtensionsRepository.DEFAULT_AGENT_ID }
            ?.systemPrompt
        val agentTemperatureOverride = activeAgent
            ?.takeIf { it.id != ExtensionsRepository.DEFAULT_AGENT_ID }
            ?.temperature
        val agentModelOverride = activeAgent?.preferredModel?.takeIf { it.isNotBlank() }

        // 2.5 Automatic Live Internet Research / URL Fetching (works for Gemini, Claude, OpenAI AND Local Ollama)
        val isOnline = networkEngineManager.state.value.isOnline
        var preFetchedWebContext = ""
        if (isOnline && WebResearchHelper.shouldAutoResearchPrompt(effectivePrompt)) {
            val urls = WebResearchHelper.extractUrls(effectivePrompt)
            preFetchedWebContext = buildString {
                if (urls.isNotEmpty()) {
                    urls.take(2).forEach { url ->
                        val page = webResearchEngine.fetchWebPageText(url)
                        append(page.formatForAiContext())
                        append("\n")
                    }
                } else {
                    val search = webResearchEngine.searchWeb(effectivePrompt, maxResults = 5)
                    if (search.hasResults) {
                        append(search.formatForAiContext())
                    }
                }
            }.trim()
        }

        val promptForFirstPass = buildString {
            append(effectivePrompt)
            if (assistScreenText.isNotBlank()) {
                append("\n\n[TEXTO VISÍVEL NA TELA DO USUÁRIO]\n")
                append(assistScreenText)
            }
            if (preFetchedWebContext.isNotBlank()) {
                append("\n\n")
                append(preFetchedWebContext)
            }
        }

        // 3. Delegate routing across Local Ollama, External AI APIs (Claude/OpenAI), and Gemini Cloud
        var completedFirstPass: InferenceStreamEvent.Completed? = null
        networkEngineManager.streamInference(
            prompt = promptForFirstPass,
            history = history,
            memories = memories,
            settings = settings,
            routingOverride = resolvedRoutingOverride,
            selfAwarenessContext = selfAwarenessContext,
            attachedBitmap = effectiveBitmap,
            externalProviderIdOverride = activeAgent?.preferredExternalProviderId,
            systemPromptOverride = agentSystemPromptOverride,
            temperatureOverride = agentTemperatureOverride,
            modelOverride = agentModelOverride
        ).collect { event ->
            when (event) {
                is InferenceStreamEvent.Chunk -> emit(event)
                is InferenceStreamEvent.Completed -> completedFirstPass = event
                is InferenceStreamEvent.Error -> {
                    if (effectiveBitmap != null) {
                        screenVisionManager.markAnalyzing(false)
                    }
                    recordAssistantAndTrace(
                        sessionId = sessionId,
                        text = event.message,
                        engineType = event.engineType,
                        modelName = event.modelName,
                        promptPreview = trimmed,
                        latencyMs = event.latencyMs,
                        tokensPerSec = 0.0,
                        success = false,
                        errorMessage = event.message
                    )
                    emit(event)
                }
            }
        }

        val firstPass = completedFirstPass ?: return@flow

        // 4. Check if the model requested on-demand Internet Research ([[ACTION:RESEARCH_WEB:...]] or [[ACTION:FETCH_URL:...]])
        val firstParsed = appSelfController.parseActions(firstPass.fullText)
        val researchActions = firstParsed.actions.filter {
            it.startsWith("RESEARCH_WEB:") || it.startsWith("FETCH_URL:")
        }
        var finalCompletedEvent = firstPass
        var effectiveParsed = firstParsed

        if (researchActions.isNotEmpty() && isOnline) {
            val onDemandContext = buildString {
                researchActions.take(2).forEach { act ->
                    val verb = act.substringBefore(":")
                    val arg = act.substringAfter(":", "").trim()
                    if (verb == "RESEARCH_WEB" && arg.isNotBlank()) {
                        val res = webResearchEngine.searchWeb(arg, maxResults = 5)
                        append(res.formatForAiContext())
                        append("\n")
                    } else if (verb == "FETCH_URL" && arg.isNotBlank()) {
                        val page = webResearchEngine.fetchWebPageText(arg)
                        append(page.formatForAiContext())
                        append("\n")
                    }
                }
            }.trim()

            if (onDemandContext.isNotBlank()) {
                val followUpPrompt = buildString {
                    append("Pergunta original do usuário: $effectivePrompt\n\n")
                    append(onDemandContext)
                    append("\nCom base nesses dados reais obtidos agora da internet, forneça a resposta final completa e objetiva em português do Brasil sem emitir novamente RESEARCH_WEB ou FETCH_URL.")
                }
                var secondPassCompleted: InferenceStreamEvent.Completed? = null
                networkEngineManager.streamInference(
                    prompt = followUpPrompt,
                    history = history,
                    memories = memories,
                    settings = settings,
                    routingOverride = resolvedRoutingOverride,
                    selfAwarenessContext = selfAwarenessContext,
                    attachedBitmap = null,
                    externalProviderIdOverride = activeAgent?.preferredExternalProviderId,
                    systemPromptOverride = agentSystemPromptOverride,
                    temperatureOverride = agentTemperatureOverride,
                    modelOverride = agentModelOverride
                ).collect { secondEvent ->
                    when (secondEvent) {
                        is InferenceStreamEvent.Chunk -> emit(secondEvent)
                        is InferenceStreamEvent.Completed -> secondPassCompleted = secondEvent
                        is InferenceStreamEvent.Error -> Unit
                    }
                }
                if (secondPassCompleted != null) {
                    finalCompletedEvent = secondPassCompleted!!
                    val secondParsed = appSelfController.parseActions(finalCompletedEvent.fullText)
                    val mergedNonResearchActions = (
                        firstParsed.actions.filterNot { it.startsWith("RESEARCH_WEB:") || it.startsWith("FETCH_URL:") } +
                            secondParsed.actions.filterNot { it.startsWith("RESEARCH_WEB:") || it.startsWith("FETCH_URL:") }
                        ).distinct()
                    effectiveParsed = ParsedActionOutput(
                        cleanText = secondParsed.cleanText,
                        actions = mergedNonResearchActions
                    )
                }
            }
        }

        // 5. Execute all parsed [[ACTION:...]] unified app/device/automation actions
        val executedNotes = if (effectiveParsed.actions.isNotEmpty()) {
            appSelfController.executeParsedActions(
                actions = effectiveParsed.actions,
                integrationManager = integrationManager,
                deviceSettingsController = deviceSettingsController,
                onLearnCommand = { trigger, reply ->
                    database.voiceCommandDao().insertCommand(
                        VoiceCommandEntity(
                            triggerPhrase = trigger,
                            actionType = "OFFLINE_RESPONSE",
                            actionPayload = reply,
                            enabled = true
                        )
                    )
                },
                onSaveMemory = { key, content ->
                    database.memoryDao().insertMemory(
                        MemoryEntity(
                            key = key.take(64),
                            content = content.take(600),
                            category = "IA"
                        )
                    )
                },
                onExecuteAutomationAction = { verb, arg ->
                    executeUnifiedAutomationAction(verb, arg)
                }
            )
        } else {
            emptyList()
        }

        // 6. Intercept & execute any [[PLUGIN:trigger|input]] tags
        val parsedPlugins = ExtensionsRepository.parsePluginInvocations(effectiveParsed.cleanText)
        val pluginNotes = parsedPlugins.invocations.map { inv ->
            val res = extensionsRepository.executePlugin(inv.triggerKey, inv.input)
            if (res.success) {
                "[Plugin ${res.pluginName}]: ${res.output.take(500)}"
            } else {
                "[Plugin ${res.pluginName} erro]: ${res.output.take(200)}"
            }
        }

        val informationalActionVerbs = setOf(
            "READ_CALENDAR", "GET_LOCATION", "SMART_HOME", "RUN_ROUTINE",
            "RUN_FLOW", "RUN_WEBHOOK", "AI_AUTOMATION", "WHATSAPP_META_SEND",
            "WHATSAPP_META_SUMMARY", "DEVICE_SETTING"
        )
        val hasInformationalAction = effectiveParsed.actions.any { act ->
            act.substringBefore(":") in informationalActionVerbs
        }

        val baseReply = parsedPlugins.cleanText.ifBlank {
            executedNotes.joinToString("\n")
        }
        val finalReplyText = buildString {
            if (baseReply.isNotBlank()) append(baseReply)
            if (hasInformationalAction && parsedPlugins.cleanText.isNotBlank() && executedNotes.isNotEmpty()) {
                val freshNotes = executedNotes.filter { note ->
                    note.isNotBlank() && !baseReply.contains(note.take(40), ignoreCase = true)
                }
                if (freshNotes.isNotEmpty()) {
                    append("\n\n")
                    append(freshNotes.joinToString("\n") { "• $it" })
                }
            }
            if (pluginNotes.isNotEmpty()) {
                if (isNotBlank()) append("\n\n")
                append(pluginNotes.joinToString("\n"))
            }
            if (isBlank()) append("Ação executada.")
        }

        if (effectiveBitmap != null) {
            screenVisionManager.recordVisualInterpretation(
                summary = finalReplyText,
                engineLabel = finalCompletedEvent.modelName
            )
        }

        val totalLatency = (System.currentTimeMillis() - startMs).coerceAtLeast(finalCompletedEvent.latencyMs)
        recordAssistantAndTrace(
            sessionId = sessionId,
            text = finalReplyText,
            engineType = finalCompletedEvent.engineType,
            modelName = finalCompletedEvent.modelName,
            promptPreview = trimmed,
            latencyMs = totalLatency,
            tokensPerSec = finalCompletedEvent.tokensPerSec,
            success = true
        )
        emit(finalCompletedEvent.copy(fullText = finalReplyText, latencyMs = totalLatency))
    }

    private suspend fun executeUnifiedAutomationAction(verb: String, arg: String): String {
        val repo = automationRepoProvider()
            ?: return "Subsistemas de Automação ainda não inicializados."
        val engine = automationEngineProvider()
            ?: return "Motor de Automação indisponível."

        return when (verb) {
            "SMART_HOME" -> {
                val query = arg.substringBefore("|").trim()
                val actionRaw = arg.substringAfter("|", "toggle").trim().lowercase()
                val device = repo.smartHomeDevices.value.firstOrNull {
                    it.id.equals(query, ignoreCase = true) ||
                        it.name.equals(query, ignoreCase = true) ||
                        it.name.contains(query, ignoreCase = true)
                } ?: return "Dispositivo de Casa Inteligente \"$query\" não encontrado na aba Automações."
                val turnOn = when (actionRaw) {
                    "on", "ligar", "true", "ativar" -> true
                    "off", "desligar", "false", "desativar" -> false
                    else -> null
                }
                engine.controlSmartHomeDevice(device.id, turnOn).message
            }

            "RUN_ROUTINE" -> {
                val query = arg.trim()
                val routine = repo.routines.value.firstOrNull {
                    it.id.equals(query, ignoreCase = true) ||
                        it.name.equals(query, ignoreCase = true) ||
                        it.name.contains(query, ignoreCase = true)
                } ?: return "Rotina \"$query\" não encontrada na aba Automações."
                engine.runRoutine(routine.id).message
            }

            "RUN_FLOW" -> {
                val query = arg.substringBefore("|").trim()
                val input = arg.substringAfter("|", "").trim()
                val flow = repo.flows.value.firstOrNull {
                    it.id.equals(query, ignoreCase = true) ||
                        it.name.equals(query, ignoreCase = true) ||
                        it.name.contains(query, ignoreCase = true)
                } ?: return "Fluxo n8n \"$query\" não encontrado na aba Automações."
                val log = engine.runFlow(flow.id, initialInput = input, senderLabel = "jarvis_ai")
                log.summary
            }

            "RUN_WEBHOOK" -> {
                val query = arg.substringBefore("|").trim()
                val input = arg.substringAfter("|", "").trim()
                val hook = repo.webhooks.value.firstOrNull {
                    it.id.equals(query, ignoreCase = true) ||
                        it.name.equals(query, ignoreCase = true) ||
                        it.name.contains(query, ignoreCase = true)
                } ?: return "Webhook \"$query\" não encontrado na aba Automações."
                val res = engine.triggerWebhook(hook.id, inputValue = input)
                if (res.output.isNotBlank()) "${res.message}: ${res.output.take(180)}" else res.message
            }

            "AI_AUTOMATION" -> {
                val mode = arg.substringBefore("|").trim().uppercase()
                val query = arg.substringAfter("|", "").trim()
                val item = repo.aiAutomations.value.firstOrNull {
                    it.id.equals(query, ignoreCase = true) ||
                        it.name.equals(query, ignoreCase = true) ||
                        it.name.contains(query, ignoreCase = true)
                } ?: return "Automação de IA \"$query\" não encontrada."
                if (mode == "STOP" || mode == "PARAR") {
                    engine.stopAiAutomation(item.id, "Parado pelo assistente Jarvis")
                    "Automação de IA \"${item.name}\" parada."
                } else {
                    engine.startAiAutomation(item.id)
                    "Automação de IA \"${item.name}\" iniciada."
                }
            }

            "WHATSAPP_META_SEND" -> {
                val phone = arg.substringBefore("|").trim()
                val body = arg.substringAfter("|", "").trim()
                engine.sendWhatsAppTextMessage(phone, body).message
            }

            "WHATSAPP_META_SUMMARY" -> {
                val res = engine.summarizeWhatsAppInboxWithAi()
                res.output.ifBlank { res.message }
            }

            else -> ""
        }
    }

    suspend fun recordLiveTrace(durationMs: Long, voiceName: String, error: String?) {
        database.traceDao().insertTrace(
            TraceEntity(
                engineType = EngineType.GEMINI_LIVE.name,
                modelName = "gemini-2.5-flash-native-audio-preview-12-2025 ($voiceName)",
                promptPreview = "Sessão de voz em tempo real (Live API)",
                latencyMs = durationMs,
                tokensPerSec = 0.0,
                success = error == null,
                errorMessage = error
            )
        )
    }

    private suspend fun recordAssistantAndTrace(
        sessionId: String,
        text: String,
        engineType: EngineType,
        modelName: String,
        promptPreview: String,
        latencyMs: Long,
        tokensPerSec: Double,
        success: Boolean,
        errorMessage: String? = null
    ) {
        database.chatMessageDao().insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = "ASSISTANT",
                content = text,
                engineType = engineType.name,
                modelName = modelName,
                latencyMs = latencyMs,
                tokensPerSec = tokensPerSec,
                isError = !success
            )
        )
        database.traceDao().insertTrace(
            TraceEntity(
                engineType = engineType.name,
                modelName = modelName,
                promptPreview = promptPreview.take(90),
                latencyMs = latencyMs,
                tokensPerSec = tokensPerSec,
                success = success,
                errorMessage = errorMessage
            )
        )
    }
}
