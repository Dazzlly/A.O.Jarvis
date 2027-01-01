package com.example

import com.example.cloud.FirebaseRuntimeConfig
import com.example.coding.CodingDiffUtil
import com.example.coding.CodingToolAction
import com.example.data.normalizeSupportedGeminiModel
import com.example.engine.ExternalAiEndpointResolver
import com.example.engine.ExternalAiInferenceEngine
import com.example.engine.ExternalAiPlatform
import com.example.engine.ExternalAiProtocol
import com.example.extensions.ExtensionsRepository
import com.example.extensions.JarvisAgent
import com.example.extensions.JarvisPlugin
import com.example.extensions.JarvisSkill
import com.example.overlay.FloatingHudConfigHelper
import com.example.overlay.HUD_MAX_QUICK_ACTIONS
import com.example.overlay.HUD_MIN_QUICK_ACTIONS
import com.example.overlay.HudQuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun detectsSha1RegisteredUnderWrongFirebasePackage() {
        val rawOtherPackages =
            "com.aistudio.openjarvis.vk=BF:28:7D:77:56:66:C0:C2:8E:B8:64:09:86:87:E2:B6:15:74:4D:80"
        val parsedMap = FirebaseRuntimeConfig.parseOtherPackageSha1Map(rawOtherPackages)

        val wrongPkg = FirebaseRuntimeConfig.findWrongPackageForSha1(
            apkSha1 = "bf287d775666c0c28eb864098687e2b615744d80",
            otherPackageSha1s = parsedMap
        )
        assertEquals("com.aistudio.openjarvis.vk", wrongPkg)

        val noMatch = FirebaseRuntimeConfig.findWrongPackageForSha1(
            apkSha1 = "41:30:76:9F:F5:34:34:07:2D:62:A0:32:C1:25:0B:08:7A:80:3B:2A",
            otherPackageSha1s = parsedMap
        )
        assertNull(noMatch)
    }

    @Test
    fun normalizesSha1AndLegacyGeminiModels() {
        assertEquals(
            "BF:28:7D:77:56:66:C0:C2:8E:B8:64:09:86:87:E2:B6:15:74:4D:80",
            FirebaseRuntimeConfig.normalizeSha1("bf287d775666c0c28eb864098687e2b615744d80")
        )
        assertEquals("gemini-2.5-flash", normalizeSupportedGeminiModel("gemini-2.0-flash"))
        assertEquals("gemini-2.5-flash", normalizeSupportedGeminiModel("gemini-2.5-flash"))
        assertEquals("gemini-2.5-flash", normalizeSupportedGeminiModel("gemini-1.5-pro"))
        assertEquals("gemini-2.5-flash", normalizeSupportedGeminiModel(""))
        assertEquals("gemini-2.5-flash", normalizeSupportedGeminiModel("gemini-4-argon"))
        assertEquals("gemini-2.5-pro", normalizeSupportedGeminiModel("gemini-2.5-pro"))
    }

    @Test
    fun resolvesExternalAiEndpointsAndMasksApiKeysSafely() {
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            ExternalAiEndpointResolver.resolveChatEndpoint(ExternalAiPlatform.CLAUDE, "https://api.anthropic.com")
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            ExternalAiEndpointResolver.resolveChatEndpoint(ExternalAiPlatform.OPENAI, "https://api.openai.com/v1")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            ExternalAiEndpointResolver.resolveChatEndpoint(ExternalAiPlatform.GROQ, "https://api.groq.com/openai/v1")
        )
        assertEquals("sk-ant••••9999", ExternalAiEndpointResolver.maskApiKey("sk-ant-api03-abcdef9999"))
        assertTrue(ExternalAiEndpointResolver.validateBaseUrl("https://api.openai.com/v1").isSuccess)
        assertTrue(ExternalAiEndpointResolver.validateBaseUrl("http://192.168.1.50:8080").isSuccess)
        assertFalse(ExternalAiEndpointResolver.validateBaseUrl("http://api.openai.com/v1").isSuccess)
    }

    @Test
    fun parsesAnthropicAndOpenAiSseDeltas() {
        val claudeDelta = """{"type":"content_block_delta","delta":{"type":"text_delta","text":"Olá Claude"}}"""
        val openAiDelta = """{"choices":[{"delta":{"content":"Olá GPT"}}]}"""

        assertEquals(
            "Olá Claude",
            ExternalAiInferenceEngine.parseSseDelta(ExternalAiProtocol.ANTHROPIC, claudeDelta)
        )
        assertEquals(
            "Olá GPT",
            ExternalAiInferenceEngine.parseSseDelta(ExternalAiProtocol.OPENAI_COMPATIBLE, openAiDelta)
        )
    }

    @Test
    fun composesAgentSkillsPluginsAndParsesPluginTags() {
        val agent = JarvisAgent(
            id = "agent_custom",
            name = "Arquiteto",
            role = "Sênior",
            systemPrompt = "Foco em arquitetura limpa."
        )
        val skill = JarvisSkill(
            id = "s1",
            name = "Code Review",
            description = "Revisa PRs",
            triggerCommand = "/review",
            instructions = "Liste bugs críticos primeiro."
        )
        val plugin = JarvisPlugin(
            id = "p1",
            name = "Clima",
            description = "Consulta clima",
            triggerKey = "clima",
            endpointUrl = "https://example.com/weather"
        )
        val addendum = ExtensionsRepository.composeExtensionsAddendum(agent, listOf(skill), listOf(plugin))
        assertTrue(addendum.contains("Arquiteto"))
        assertTrue(addendum.contains("/review"))
        assertTrue(addendum.contains("chave=clima"))

        val parsed = ExtensionsRepository.parsePluginInvocations("Consultando agora [[PLUGIN:clima|São Paulo]] pronto.")
        assertEquals(1, parsed.invocations.size)
        assertEquals("clima", parsed.invocations[0].triggerKey)
        assertEquals("São Paulo", parsed.invocations[0].input)
        assertFalse(parsed.cleanText.contains("[[PLUGIN:"))
    }

    @Test
    fun parsesCodingAgentToolsAndGeneratesUnifiedDiff() {
        val llmReply = """
            Vou ler e atualizar o arquivo.
            [[TOOL:READ_FILE|Main.kt]]
            [[TOOL:WRITE_FILE|Main.kt|Adiciona saudação personalizada]]
            fun main() {
                println("Olá Jarvis Code!")
            }
            [[END_FILE]]
            [[TOOL:DONE|Arquivo atualizado]]
        """.trimIndent()

        val actions = CodingDiffUtil.parseToolActions(llmReply)
        assertEquals(3, actions.size)
        assertTrue(actions[0] is CodingToolAction.ReadFile)
        val writeAction = actions[1] as CodingToolAction.WriteFile
        assertEquals("Main.kt", writeAction.path)
        assertTrue(writeAction.content.contains("Olá Jarvis Code!"))
        assertTrue(actions[2] is CodingToolAction.Finish)

        val diff = CodingDiffUtil.generateUnifiedDiff(
            path = "Main.kt",
            original = "fun main() {\n    println(\"Oi\")\n}",
            updated = "fun main() {\n    println(\"Olá Jarvis Code!\")\n}"
        )
        assertEquals(1, diff.addedLines)
        assertEquals(1, diff.removedLines)
        assertTrue(diff.diffText.contains("-    println(\"Oi\")"))
        assertTrue(diff.diffText.contains("+    println(\"Olá Jarvis Code!\")"))
    }

    @Test
    fun managesFloatingHudQuickActionsAndTransparency() {
        // Normalization enforces 4..6 unique valid actions
        val tooFew = FloatingHudConfigHelper.normalizeQuickActions(listOf("HOME", "TORCH"))
        assertEquals(HUD_MIN_QUICK_ACTIONS, tooFew.size)
        assertEquals(HudQuickAction.HOME, tooFew[0])
        assertEquals(HudQuickAction.TORCH, tooFew[1])

        val tooMany = FloatingHudConfigHelper.normalizeQuickActions(HudQuickAction.entries.map { it.id })
        assertEquals(HUD_MAX_QUICK_ACTIONS, tooMany.size)

        // Add up to 6 and block 7th
        val added = FloatingHudConfigHelper.addAction(HudQuickAction.DEFAULT_ACTIONS, HudQuickAction.DND)
        assertEquals(6, added.size)
        assertEquals(HudQuickAction.DND, added.last())
        val stillSix = FloatingHudConfigHelper.addAction(added, HudQuickAction.SETTINGS)
        assertEquals(6, stillSix.size)

        // Move and swap preserve uniqueness and order
        val movedLeft = FloatingHudConfigHelper.moveAction(added, 1, -1)
        assertEquals(HudQuickAction.TORCH, movedLeft[0])
        assertEquals(HudQuickAction.HOME, movedLeft[1])

        val swapped = FloatingHudConfigHelper.replaceAction(movedLeft, 0, HudQuickAction.BLUETOOTH)
        assertEquals(HudQuickAction.BLUETOOTH, swapped[0])
        assertEquals(6, swapped.distinct().size)

        // Remove down to 4, then refuse going below 4
        val five = FloatingHudConfigHelper.removeAction(swapped, HudQuickAction.DND)
        val four = FloatingHudConfigHelper.removeAction(five, HudQuickAction.BLUETOOTH)
        assertEquals(4, four.size)
        val stillFour = FloatingHudConfigHelper.removeAction(four, four.first())
        assertEquals(4, stillFour.size)

        // Transparency & opacity clamp properly
        val opacity = FloatingHudConfigHelper.opacityFromTransparencyPercent(30)
        assertEquals(0.70f, opacity, 0.001f)
        assertEquals(30, FloatingHudConfigHelper.transparencyPercent(opacity))
        assertEquals(0.35f, FloatingHudConfigHelper.clampOpacity(0.10f), 0.001f)

        // Hollow floating disc logo defaults: 40% translucent (= 60% transparent) & adjustable size
        assertEquals(60, FloatingHudConfigHelper.bubbleTransparencyPercent(com.example.overlay.DEFAULT_BUBBLE_OPACITY))
        assertEquals(0.40f, FloatingHudConfigHelper.bubbleOpacityFromTransparencyPercent(60), 0.001f)
        assertEquals(42, FloatingHudConfigHelper.clampBubbleSizeDp(10))
        assertEquals(96, FloatingHudConfigHelper.clampBubbleSizeDp(180))
    }

    @Test
    fun automationEvaluator_interpolatesAndChecksStopConditions() {
        val interpolated = com.example.automation.AutomationEvaluator.interpolateTemplate(
            "Msg={{input}} Bat={{battery}}%",
            mapOf("input" to "Alerta", "battery" to "82")
        )
        assertEquals("Msg=Alerta Bat=82%", interpolated)

        val condOk = com.example.automation.AutomationEvaluator.evaluateCondition(
            operator = com.example.automation.FlowConditionOperator.CONTAINS,
            expectedValue = "urgente",
            currentOutput = "Chamado URGENTE na sala",
            batteryPercent = 80,
            isWifiConnected = true
        )
        assertTrue(condOk.passed)

        val stopByKeyword = com.example.automation.AutomationEvaluator.evaluateAiStopConditions(
            conditions = com.example.automation.AiAutomationConditions(
                stopIfResponseContains = "CONCLUIDO",
                stopIfBatteryBelowPercent = 20,
                maxCycles = 5
            ),
            completedCycles = 2,
            lastAiResponse = "Todas as etapas finalizadas: CONCLUIDO.",
            batteryPercent = 75,
            isCharging = false,
            isWifiConnected = true
        )
        assertTrue(stopByKeyword.shouldStop)

        val stopByBattery = com.example.automation.AutomationEvaluator.evaluateAiStopConditions(
            conditions = com.example.automation.AiAutomationConditions(
                stopIfBatteryBelowPercent = 25,
                maxCycles = 5
            ),
            completedCycles = 1,
            lastAiResponse = "Continuando monitoramento",
            batteryPercent = 18,
            isCharging = false,
            isWifiConnected = true
        )
        assertTrue(stopByBattery.shouldStop)
    }

    @Test
    fun automationEvaluator_parsesMetaWhatsAppCloudApiWebhookPayload() {
        val metaJson = """
            {
              "object": "whatsapp_business_account",
              "entry": [{
                "id": "WABA_123",
                "changes": [{
                  "field": "messages",
                  "value": {
                    "contacts": [{
                      "profile": { "name": "Carlos Silva" },
                      "wa_id": "5511999990000"
                    }],
                    "messages": [{
                      "from": "5511999990000",
                      "id": "wamid.HBgNNTUxMTk5OTk5MDAwMA==",
                      "timestamp": "1733400000",
                      "type": "text",
                      "text": { "body": "Ligar luz da sala agora" }
                    }]
                  }
                }]
              }]
            }
        """.trimIndent()

        val parsed = com.example.automation.AutomationEvaluator.parseMetaWhatsAppWebhook(metaJson)
        assertEquals(1, parsed.size)
        assertEquals("Carlos Silva", parsed.first().senderName)
        assertEquals("5511999990000", parsed.first().fromNumber)
        assertEquals("Ligar luz da sala agora", parsed.first().body)
        assertEquals("INBOUND", parsed.first().direction)
    }

    @Test
    fun localModelCatalog_containsAllRequestedModelsAndExactCapabilities() {
        val models = com.example.localmodels.LocalModelCatalog.BUILTIN_MODELS
        assertEquals(15, models.size)

        val recommended = models.filter { it.recommended }
        assertEquals(
            setOf("gemma3n_e2b", "gemma3n_e4b", "gemma4_e2b", "gemma4_e4b"),
            recommended.map { it.id }.toSet()
        )
        recommended.forEach { spec ->
            assertEquals(
                setOf(
                    com.example.localmodels.LocalModelCapability.AUDIO,
                    com.example.localmodels.LocalModelCapability.VISION,
                    com.example.localmodels.LocalModelCapability.VIDEO,
                    com.example.localmodels.LocalModelCapability.TEXT
                ),
                spec.capabilities
            )
        }

        val qwen35Models = models.filter { it.id == "qwen3_5_0_8b" || it.id == "qwen3_5_2b" }
        assertEquals(2, qwen35Models.size)
        qwen35Models.forEach { spec ->
            assertTrue(com.example.localmodels.LocalModelCapability.VISION in spec.capabilities)
            assertTrue(com.example.localmodels.LocalModelCapability.VIDEO in spec.capabilities)
            assertFalse(com.example.localmodels.LocalModelCapability.AUDIO in spec.capabilities)
        }

        val moondream = models.first { it.id == "moondream2" }
        assertEquals(setOf(com.example.localmodels.LocalModelCapability.VISION), moondream.capabilities)

        val textOnlyIds = setOf(
            "gemma3_1b", "llama3_2_1b", "qwen3_1_7b", "gemma2_2b",
            "llama3_2_3b", "smollm3_3b", "phi4_mini", "gemma3_4b"
        )
        textOnlyIds.forEach { id ->
            val spec = models.first { it.id == id }
            assertEquals(setOf(com.example.localmodels.LocalModelCapability.TEXT), spec.capabilities)
        }
    }

    @Test
    fun localModelCatalogHelper_validatesRamFilenamesAndActiveTagMatching() {
        val gemma3_4b = com.example.localmodels.LocalModelCatalog.BUILTIN_MODELS.first { it.id == "gemma3_4b" }
        val gemma3n_e2b = com.example.localmodels.LocalModelCatalog.BUILTIN_MODELS.first { it.id == "gemma3n_e2b" }
        val moondream = com.example.localmodels.LocalModelCatalog.BUILTIN_MODELS.first { it.id == "moondream2" }

        assertTrue(com.example.localmodels.LocalModelCatalogHelper.isRamCompatible(gemma3n_e2b, 4.0f))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.isRamCompatible(gemma3_4b, 4.0f))
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.isRamCompatible(gemma3_4b, 8.0f))

        val sanitized = com.example.localmodels.LocalModelCatalogHelper.sanitizeFileName("../../evil/my model?.gguf")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertTrue(sanitized.endsWith(".gguf"))
        assertEquals("custom_model.gguf", com.example.localmodels.LocalModelCatalogHelper.sanitizeFileName("   ...  "))

        assertTrue(com.example.localmodels.LocalModelCatalogHelper.matchesActiveOllamaModel(moondream, "moondream"))
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.matchesActiveOllamaModel(moondream, "moondream:latest"))
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.matchesActiveOllamaModel(gemma3n_e2b, "GEMMA3N:E2B"))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.matchesActiveOllamaModel(gemma3n_e2b, "gemma4:e2b"))
    }

    @Test
    fun webResearchHelper_detectsIntentExtractsUrlsAndParsesHtmlResults() {
        assertTrue(com.example.engine.WebResearchHelper.shouldAutoResearchPrompt("Jarvis, pesquise na internet a cotação do dólar hoje"))
        assertTrue(com.example.engine.WebResearchHelper.shouldAutoResearchPrompt("Leia https://example.com/artigo e resuma"))
        assertFalse(com.example.engine.WebResearchHelper.shouldAutoResearchPrompt("Oi"))

        val urls = com.example.engine.WebResearchHelper.extractUrls("Compare https://kotlinlang.org/docs e https://developer.android.com.")
        assertEquals(listOf("https://kotlinlang.org/docs", "https://developer.android.com"), urls)

        assertEquals(
            "cotação do dólar hoje",
            com.example.engine.WebResearchHelper.extractSearchQuery("Jarvis, pesquise na internet sobre cotação do dólar hoje")
        )

        val sampleHtml = """
            <html><head><title>Notícias &amp; Tech</title><style>body{color:red}</style></head>
            <body>
              <script>alert("ignore")</script>
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fnews&rut=1">Portal de Notícias</a>
              <a class="result__snippet">Resumo atualizado de tecnologia &amp; IA.</a>
            </body></html>
        """.trimIndent()
        assertEquals("Notícias & Tech", com.example.engine.WebResearchHelper.extractHtmlTitle(sampleHtml))
        val plain = com.example.engine.WebResearchHelper.stripHtmlToPlainText(sampleHtml)
        assertFalse(plain.contains("alert"))
        assertFalse(plain.contains("color:red"))
        assertTrue(plain.contains("Portal de Notícias"))

        val ddgItems = com.example.engine.WebResearchHelper.parseDuckDuckGoHtml(sampleHtml, maxResults = 3)
        assertEquals(1, ddgItems.size)
        assertEquals("https://example.com/news", ddgItems.first().url)
        assertEquals("Portal de Notícias", ddgItems.first().title)
        assertTrue(ddgItems.first().snippet.contains("tecnologia & IA"))
    }

    @Test
    fun ollamaPreviewStripper_hidesActionAndPluginTagsWhileStreaming() {
        val rawComplete = "Vou pesquisar agora. [[ACTION:RESEARCH_WEB:tempo em sp]] [[PLUGIN:clima|SP]]"
        assertEquals(
            "Vou pesquisar agora.",
            com.example.engine.OllamaInferenceEngine.stripInternalTagsForPreview(rawComplete)
        )
        val rawPartial = "Ligando luz da sala [[ACTION:SMART_HOME:luz"
        assertEquals(
            "Ligando luz da sala",
            com.example.engine.OllamaInferenceEngine.stripInternalTagsForPreview(rawPartial)
        )
    }

    @Test
    fun aboutDestinationAndOfficialProjectLinksAreConfiguredProperly() {
        assertEquals(com.example.core.AppDestination.ABOUT, com.example.core.AppDestination.entries.last())
        assertEquals("Sobre o App", com.example.core.AppDestination.ABOUT.displayName)
        assertEquals(
            "https://github.com/Dazzlly/A.O.Jarvis",
            com.example.ui.screens.AboutProjectLinks.GITHUB_REPO_URL
        )
        assertEquals(
            "https://dazzlly.github.io/A.O.Jarvis/",
            com.example.ui.screens.AboutProjectLinks.GITHUB_PAGES_URL
        )
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_PAGES_MANUAL_URL.endsWith("#manual"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_PAGES_DEV_URL.endsWith("#desenvolvedores"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_PAGES_OBJECTIVE_URL.endsWith("#objetivo"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_PAGES_PRIVACY_URL.endsWith("#privacidade"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_CHANGELOG_URL.endsWith("CHANGELOG.md"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_PRIVACY_MD_URL.endsWith("PRIVACY.md"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_SECURITY_MD_URL.endsWith("SECURITY.md"))
        assertTrue(com.example.ui.screens.AboutProjectLinks.GITHUB_LICENSE_URL.endsWith("LICENSE"))
    }

    @Test
    fun privacySectionLgpdCategoriesAndReleaseHistoryMatchCurrentBuild() {
        val destinations = com.example.core.AppDestination.entries
        val privacyIndex = destinations.indexOf(com.example.core.AppDestination.PRIVACY)
        val aboutIndex = destinations.indexOf(com.example.core.AppDestination.ABOUT)
        assertTrue("PRIVACY must exist", privacyIndex >= 0)
        assertEquals("PRIVACY must be immediately before ABOUT", aboutIndex - 1, privacyIndex)
        assertEquals("ABOUT must remain last", destinations.lastIndex, aboutIndex)

        val categories = com.example.core.PrivacyExportFormatter.DATA_CATEGORIES
        assertEquals(8, categories.size)
        categories.forEach { cat ->
            assertTrue(cat.title.isNotBlank())
            assertTrue(cat.destination.isNotBlank())
            assertTrue(cat.purpose.isNotBlank())
            assertTrue(cat.lgpdLegalBasis.contains("Art."))
            assertTrue(cat.retention.isNotBlank())
        }

        val suggestedName = com.example.core.PrivacyExportFormatter.suggestedExportFileName(1764940800000L)
        assertTrue(suggestedName.startsWith("aojarvis_meus_dados_"))
        assertTrue(suggestedName.endsWith(".json"))

        // Guarantees every compiled build/version has a matching release description
        val currentRelease = com.example.core.AppReleaseHistory.findForVersionCode(BuildConfig.VERSION_CODE)
        assertEquals(BuildConfig.VERSION_CODE, currentRelease.versionCode)
        assertEquals(BuildConfig.VERSION_NAME, currentRelease.versionName)
        assertTrue(currentRelease.headline.isNotBlank())
        assertTrue(currentRelease.changes.isNotEmpty())
    }

    @Test
    fun geminiLiveToolBridge_normalizesSettingsAndExposesAllElevenTools() {
        assertEquals("brightness=up", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("brilho", "aumenta"))
        assertEquals("brightness=down", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("brightness", "diminui"))
        assertEquals("brightness=80", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("brilho", "80"))
        assertEquals("bluetooth=off", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("bluetooth", "desliga"))
        assertEquals("bluetooth=on", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("bt", "liga"))
        assertEquals("wifi=off", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("wi-fi", "desativar"))
        assertEquals("volume=mute", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("volume", "mutar"))
        assertEquals("torch=on", com.example.engine.GeminiLiveToolBridge.buildSettingSpec("lanterna", "ligar"))

        val declarations = com.example.engine.GeminiLiveToolBridge.buildStandardToolDeclarations()
        val names = com.example.engine.GeminiLiveToolBridge.STANDARD_TOOL_NAMES
        assertEquals(11, declarations.size)
        assertEquals(declarations.size, names.size)
        assertTrue("get_device_and_battery_status" in names)
        assertTrue("control_device_setting" in names)
        assertTrue("read_shared_screen" in names)
        assertTrue("toggle_screen_share" in names)
        assertTrue("open_android_app" in names)
        assertTrue("communication_action" in names)
        assertTrue("set_alarm_or_timer" in names)
        assertTrue("media_and_navigation" in names)
        assertTrue("calendar_and_location" in names)
        assertTrue("search_web_realtime" in names)
        assertTrue("smart_home_and_memory" in names)
    }

    @Test
    fun documentParserHelper_detectsKindsAndExtractsOoxmlFiles() {
        assertEquals(
            com.example.engine.DocumentKind.PDF,
            com.example.engine.DocumentParserHelper.detectKind("contrato.pdf", "application/pdf")
        )
        assertEquals(
            com.example.engine.DocumentKind.DOCX,
            com.example.engine.DocumentParserHelper.detectKind("relatorio.docx", "")
        )
        assertEquals(
            com.example.engine.DocumentKind.XLSX,
            com.example.engine.DocumentParserHelper.detectKind("financeiro.xlsx", "")
        )
        assertEquals(
            com.example.engine.DocumentKind.PPTX,
            com.example.engine.DocumentParserHelper.detectKind("pitch.pptx", "")
        )
        assertEquals(
            com.example.engine.DocumentKind.TEXT,
            com.example.engine.DocumentParserHelper.detectKind("notas.md", "text/markdown")
        )

        fun buildZip(entries: Map<String, String>): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(out).use { zos ->
                entries.forEach { (name, xml) ->
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }
            return out.toByteArray()
        }

        val docxBytes = buildZip(
            mapOf(
                "word/document.xml" to """
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:body>
                        <w:p><w:r><w:t>Resumo Executivo A.O.Jarvis</w:t></w:r></w:p>
                        <w:p><w:r><w:t>Meta concluída com sucesso.</w:t></w:r></w:p>
                      </w:body>
                    </w:document>
                """.trimIndent()
            )
        )
        val docxText = com.example.engine.DocumentParserHelper.extractDocxText(docxBytes)
        assertTrue(docxText.contains("Resumo Executivo A.O.Jarvis"))
        assertTrue(docxText.contains("Meta concluída com sucesso."))

        val xlsxBytes = buildZip(
            mapOf(
                "xl/sharedStrings.xml" to """
                    <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <si><t>Categoria</t></si>
                      <si><t>Mercado</t></si>
                    </sst>
                """.trimIndent(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <sheetData>
                        <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1"><v>450</v></c></row>
                        <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>180</v></c></row>
                      </sheetData>
                    </worksheet>
                """.trimIndent()
            )
        )
        val xlsxText = com.example.engine.DocumentParserHelper.extractXlsxText(xlsxBytes)
        assertTrue(xlsxText.contains("Categoria | 450"))
        assertTrue(xlsxText.contains("Mercado | 180"))

        val pptxBytes = buildZip(
            mapOf(
                "ppt/slides/slide1.xml" to """
                    <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                           xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <p:cSld><p:spTree><p:sp><p:txBody>
                        <a:p><a:r><a:t>Slide Inicial Jarvis</a:t></a:r></a:p>
                      </p:txBody></p:sp></p:spTree></p:cSld>
                    </p:sld>
                """.trimIndent()
            )
        )
        val pptxText = com.example.engine.DocumentParserHelper.extractPptxText(pptxBytes)
        assertTrue(pptxText.contains("Slide 1"))
        assertTrue(pptxText.contains("Slide Inicial Jarvis"))
    }

    @Test
    fun everydayIntelligenceHelpers_parseDecisionsAndRankSemanticMatches() {
        val rawDecision = """
            ```json
            {
              "verdict": "SIM",
              "category": "Finanças",
              "score": 84,
              "confidencePercent": 91,
              "summary": "A troca de plano economiza 28% ao ano sem perda de cobertura.",
              "pros": ["Redução imediata de custo", "Sem fidelidade"],
              "cons": ["Migração leva 2 dias úteis"],
              "criteria": [
                {"name": "Custo-benefício", "score": 92, "note": "Economia recorrente"},
                {"name": "Risco", "score": 78, "note": "Baixo risco operacional"}
              ],
              "nextAction": "Solicitar portabilidade após fechar a fatura atual."
            }
            ```
        """.trimIndent()

        val parsed = com.example.engine.EverydayIntelligenceParser.parseDecisionJson(
            rawJson = rawDecision,
            modelUsed = "gemini-3.5-flash-lite",
            latencyMs = 420L
        )
        assertTrue(parsed.isSuccess)
        assertEquals("SIM", parsed.verdict)
        assertEquals("Finanças", parsed.category)
        assertEquals(84, parsed.score)
        assertEquals(2, parsed.pros.size)
        assertEquals(2, parsed.criteria.size)

        val candidates = listOf(
            com.example.engine.SemanticCandidateItem(
                id = "1",
                title = "Manutenção da bateria do carro",
                body = "Trocar a bateria automotiva e revisar o alternador antes da viagem.",
                sourceLabel = "Memória"
            ),
            com.example.engine.SemanticCandidateItem(
                id = "2",
                title = "Receita de bolo de cenoura",
                body = "Bater cenouras, ovos e óleo com cobertura de chocolate.",
                sourceLabel = "Memória"
            ),
            com.example.engine.SemanticCandidateItem(
                id = "3",
                title = "Revisão do veículo",
                body = "Checar pneus, freios e carga das baterias.",
                sourceLabel = "Memória"
            )
        )
        val ranked = com.example.engine.SemanticMatchHelper.rankLocally(
            query = "bateria carro alternador",
            candidates = candidates,
            maxResults = 3
        )
        assertTrue(ranked.isNotEmpty())
        assertEquals("1", ranked.first().item.id)
        assertTrue(ranked.first().similarityPercent > (ranked.lastOrNull()?.similarityPercent ?: 0))
    }

    @Test
    fun localModelCatalogHelper_checksVisionCapabilitiesAndGgufHeader() {
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.supportsVisionTag("gemma3n:e2b"))
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.supportsVisionTag("moondream:latest"))
        assertTrue(com.example.localmodels.LocalModelCatalogHelper.supportsVisionTag("qwen3.5:2b"))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.supportsVisionTag("llama3.2:1b"))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.supportsVisionTag("phi4-mini:latest"))

        assertTrue(com.example.localmodels.LocalModelCatalogHelper.hasValidGgufHeader("GGUF\u0003\u0000".toByteArray()))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.hasValidGgufHeader("<html>404</html>".toByteArray()))
        assertFalse(com.example.localmodels.LocalModelCatalogHelper.hasValidGgufHeader(byteArrayOf(0x47, 0x47)))

        val modelsWithDirectGguf = com.example.localmodels.LocalModelCatalog.BUILTIN_MODELS.count {
            it.directDownloadUrl.endsWith(".gguf")
        }
        assertTrue("Expected direct HuggingFace GGUF URLs for compact text models", modelsWithDirectGguf >= 6)
    }

    @Test
    fun jarvisWidgetContract_resolvesLaunchCommandsProvidersAndUniqueRequestCodes() {
        assertEquals(3, com.example.widget.JarvisWidgetType.entries.size)
        assertEquals(
            com.example.widget.WidgetLaunchCommand.VOICE_CHAT,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                com.example.widget.JarvisWidgetContract.ACTION_WIDGET_VOICE_CHAT
            )
        )
        assertEquals(
            com.example.widget.WidgetLaunchCommand.LIVE_VOICE,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                com.example.widget.JarvisWidgetContract.ACTION_WIDGET_LIVE_VOICE
            )
        )
        assertEquals(
            com.example.widget.WidgetLaunchCommand.OPEN_HUD,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                com.example.widget.JarvisWidgetContract.ACTION_WIDGET_OPEN_HUD
            )
        )
        assertEquals(
            com.example.widget.WidgetLaunchCommand.EVERYDAY_TOOLS,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                com.example.widget.JarvisWidgetContract.ACTION_WIDGET_EVERYDAY_TOOLS
            )
        )
        assertEquals(
            com.example.widget.WidgetLaunchCommand.SCREEN_SHARE,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                com.example.widget.JarvisWidgetContract.ACTION_WIDGET_SCREEN_SHARE
            )
        )
        assertEquals(
            com.example.widget.WidgetLaunchCommand.LIVE_VOICE,
            com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
                action = null,
                extraCommand = "live_voice"
            )
        )
        assertNull(com.example.widget.JarvisWidgetContract.resolveLaunchCommand("android.intent.action.MAIN", null))

        val providers = com.example.widget.JarvisWidgetType.entries
            .map { com.example.widget.JarvisWidgetContract.providerClassFor(it) }
            .distinct()
        assertEquals(3, providers.size)

        val requestCodes = setOf(
            com.example.widget.JarvisWidgetContract.REQ_OPEN_APP,
            com.example.widget.JarvisWidgetContract.REQ_VOICE_CHAT,
            com.example.widget.JarvisWidgetContract.REQ_LIVE_VOICE,
            com.example.widget.JarvisWidgetContract.REQ_OPEN_HUD,
            com.example.widget.JarvisWidgetContract.REQ_TOGGLE_HUD,
            com.example.widget.JarvisWidgetContract.REQ_EVERYDAY_TOOLS,
            com.example.widget.JarvisWidgetContract.REQ_SCREEN_SHARE
        )
        assertEquals(7, requestCodes.size)

        val quickActionCodes = com.example.widget.WidgetQuickAction.entries
            .map { com.example.widget.JarvisWidgetContract.requestCodeForAction(it) }
            .toSet()
        assertEquals(com.example.widget.WidgetQuickAction.entries.size, quickActionCodes.size)
    }

    @Test
    fun widgetConfigHelper_adaptsLayoutTiersThemesActionsAndHudSync() {
        // 1) Proportional layout tiers
        assertEquals(
            com.example.widget.WidgetLayoutTier.MICRO_1X1,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(72, 72)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.COMPACT_2X1,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(150, 72)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.COMPACT_3X1,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(220, 72)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.WIDE_4X1,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(300, 72)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.STANDARD_3X2,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(210, 140)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.STANDARD_4X2,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(290, 140)
        )
        assertEquals(
            com.example.widget.WidgetLayoutTier.EXPANDED_GRID,
            com.example.widget.WidgetConfigHelper.resolveLayoutTier(310, 210)
        )

        // 2) Action editing, bounds (2..6), swap & move
        val defaults = com.example.widget.WidgetQuickAction.DEFAULT_ACTIONS
        assertEquals(6, defaults.size)
        val moved = com.example.widget.WidgetConfigHelper.moveAction(defaults, 0, +1)
        assertEquals(defaults[1], moved[0])
        assertEquals(defaults[0], moved[1])

        val shrunk = com.example.widget.WidgetConfigHelper.normalizeActions(listOf("TORCH"))
        assertEquals(com.example.widget.WIDGET_MIN_ACTIONS, shrunk.size)
        assertEquals(com.example.widget.WidgetQuickAction.TORCH, shrunk.first())

        val swapped = com.example.widget.WidgetConfigHelper.replaceAction(
            defaults,
            index = 0,
            replacement = com.example.widget.WidgetQuickAction.BLUETOOTH
        )
        assertEquals(com.example.widget.WidgetQuickAction.BLUETOOTH, swapped[0])

        // 3) Sync hardware favorites to Floating HUD
        val syncedHud = com.example.widget.WidgetConfigHelper.deriveSyncedHudActions(
            widgetActions = listOf(
                com.example.widget.WidgetQuickAction.VOICE_CHAT,
                com.example.widget.WidgetQuickAction.BLUETOOTH,
                com.example.widget.WidgetQuickAction.DND
            ),
            currentHudActions = com.example.overlay.HudQuickAction.DEFAULT_ACTIONS
        )
        assertTrue(syncedHud.contains(com.example.overlay.HudQuickAction.BLUETOOTH))
        assertTrue(syncedHud.contains(com.example.overlay.HudQuickAction.DND))

        // 4) Theme palettes follow active app theme
        val daylight = com.example.widget.WidgetConfigHelper.resolveThemePalette(com.example.data.AppThemeMode.DAYLIGHT)
        assertFalse(daylight.isDark)
        val custom = com.example.widget.WidgetConfigHelper.resolveThemePalette(
            themeMode = com.example.data.AppThemeMode.CUSTOM,
            customAccentArgb = 0xFFFF3366L
        )
        assertTrue(custom.isDark)
        assertEquals(0xFF3366, custom.accentRgb)

        // 5) Transparency round-trip
        val opacity = com.example.widget.WidgetConfigHelper.opacityFromTransparencyPercent(30, 0.05f)
        assertEquals(30, com.example.widget.WidgetConfigHelper.transparencyPercentFromOpacity(opacity))
    }

    @Test
    fun audioVisualizerAndPhonemeVisemeEngine_enforcesDefaultModesVisemesAndActivationGate() {
        // 1) Exactly 4 modes and DEFAULT is OFF_COMPATIBLE (Modo Compatível/Leve)
        assertEquals(4, com.example.voice.AudioVisualizerMode.entries.size)
        assertEquals(
            com.example.voice.AudioVisualizerMode.OFF_COMPATIBLE,
            com.example.voice.AudioVisualizerMode.DEFAULT
        )
        assertEquals(
            com.example.voice.AudioVisualizerMode.OFF_COMPATIBLE,
            com.example.voice.AudioVisualizerMode.fromNameOrDefault(null)
        )
        assertEquals(
            com.example.voice.AudioVisualizerMode.OFF_COMPATIBLE,
            com.example.voice.AudioVisualizerMode.fromNameOrDefault("UNKNOWN_MODE")
        )
        assertEquals(
            com.example.voice.AudioVisualizerMode.GLOBALFORM,
            com.example.voice.AudioVisualizerMode.fromNameOrDefault("GLOBALFORM")
        )
        assertEquals(
            com.example.voice.AudioVisualizerMode.CIRCLE,
            com.example.voice.AudioVisualizerMode.fromNameOrDefault("CIRCLE")
        )
        assertEquals(
            com.example.voice.AudioVisualizerMode.WAVEFORM,
            com.example.voice.AudioVisualizerMode.fromNameOrDefault("WAVEFORM")
        )

        // 2) Strict activation gate: NEVER allowed for text-only or image-only (all flags false)
        assertFalse(
            com.example.voice.PhonemeVisemeEngine.isVisualizerAllowed(
                isListening = false,
                isTtsSpeaking = false,
                isLiveAudioActive = false
            )
        )
        assertEquals(
            com.example.voice.AudioVisualizerSource.NONE,
            com.example.voice.PhonemeVisemeEngine.resolveActiveSource(
                isListening = false,
                isTtsSpeaking = false,
                isLiveAudioActive = false
            )
        )

        // Allowed for Microphone, TTS speech/read-aloud, and Gemini Live
        assertTrue(
            com.example.voice.PhonemeVisemeEngine.isVisualizerAllowed(
                isListening = true,
                isTtsSpeaking = false,
                isLiveAudioActive = false
            )
        )
        assertTrue(
            com.example.voice.PhonemeVisemeEngine.isVisualizerAllowed(
                isListening = false,
                isTtsSpeaking = true,
                isLiveAudioActive = false
            )
        )
        assertTrue(
            com.example.voice.PhonemeVisemeEngine.isVisualizerAllowed(
                isListening = false,
                isTtsSpeaking = false,
                isLiveAudioActive = true
            )
        )
        assertEquals(
            com.example.voice.AudioVisualizerSource.TTS_SPEECH,
            com.example.voice.PhonemeVisemeEngine.resolveActiveSource(
                isListening = false,
                isTtsSpeaking = true,
                isLiveAudioActive = false
            )
        )

        // 3) Phoneme-to-viseme sequence mapping (PT-BR & EN)
        val olaVisemes = com.example.voice.PhonemeVisemeEngine.wordToVisemeSequence("olá")
        assertTrue(olaVisemes.contains(com.example.voice.SpeechViseme.OH))
        assertTrue(olaVisemes.contains(com.example.voice.SpeechViseme.AA))

        val bomVisemes = com.example.voice.PhonemeVisemeEngine.wordToVisemeSequence("bom")
        assertTrue(bomVisemes.contains(com.example.voice.SpeechViseme.MBP))

        val falarVisemes = com.example.voice.PhonemeVisemeEngine.wordToVisemeSequence("falar")
        assertTrue(falarVisemes.contains(com.example.voice.SpeechViseme.FV))

        val chuvaVisemes = com.example.voice.PhonemeVisemeEngine.wordToVisemeSequence("chuva")
        assertTrue(chuvaVisemes.contains(com.example.voice.SpeechViseme.OO))

        val simVisemes = com.example.voice.PhonemeVisemeEngine.wordToVisemeSequence("sim")
        assertTrue(simVisemes.contains(com.example.voice.SpeechViseme.II))

        // 4) Viseme mouth pose geometry bounds
        val openAa = com.example.voice.PhonemeVisemeEngine.visemePose(com.example.voice.SpeechViseme.AA)
        val closedMbp = com.example.voice.PhonemeVisemeEngine.visemePose(com.example.voice.SpeechViseme.MBP)
        assertTrue(openAa.jawOpen > closedMbp.jawOpen)

        // 5) Emotional cues
        assertEquals(
            com.example.voice.VisualizerEmotionCue.CURIOUS,
            com.example.voice.PhonemeVisemeEngine.inferEmotionCue(
                text = "Como está o tempo hoje?",
                source = com.example.voice.AudioVisualizerSource.TTS_SPEECH
            )
        )
        assertEquals(
            com.example.voice.VisualizerEmotionCue.ENTHUSIASTIC,
            com.example.voice.PhonemeVisemeEngine.inferEmotionCue(
                text = "Perfeito, missão concluída!",
                source = com.example.voice.AudioVisualizerSource.TTS_SPEECH
            )
        )
        assertEquals(
            com.example.voice.VisualizerEmotionCue.FOCUSED,
            com.example.voice.PhonemeVisemeEngine.inferEmotionCue(
                text = "Analisando",
                source = com.example.voice.AudioVisualizerSource.MICROPHONE
            )
        )

        // 6) Synthesized speech waveform stays bounded in [0.06f, 1.0f]
        val wave = com.example.voice.PhonemeVisemeEngine.synthesizeSpeechWaveform(
            viseme = com.example.voice.SpeechViseme.OH,
            energy = 0.85f,
            tickIndex = 4,
            barCount = 24
        )
        assertEquals(24, wave.size)
        assertTrue(wave.all { it in 0.06f..1.0f })
    }

    @Test
    fun globalform3DConfigAndMeshCache_validates100CombinationsMixerSilenceGateAndCaches() {
        // 1) All 5 styles × 5 engines × 4 reactivity modes = 100 distinct base combinations
        val allCodes = mutableSetOf<String>()
        for (s in 1..5) {
            for (e in 1..5) {
                for (r in 1..4) {
                    val cfg = com.example.voice.GlobalformConfig.fromIndices(s, e, r)
                    allCodes.add(cfg.code)
                }
            }
        }
        assertEquals(100, allCodes.size)

        val neuralGpuCombo = com.example.voice.GlobalformConfig.fromIndices(5, 4, 4)
        assertEquals("5, 4, 4", neuralGpuCombo.code)
        assertEquals(com.example.voice.GlobalformStyle.NEURAL_ATOM, neuralGpuCombo.style)
        assertEquals(com.example.voice.GlobalformRenderEngine.GPU_OPENGL_VECTOR, neuralGpuCombo.engine)
        assertEquals(com.example.voice.GlobalformReactivity.NEURAL_SPIKE_RAYS, neuralGpuCombo.reactivity)
        assertTrue(com.example.voice.GlobalformConfig.QUICK_PRESETS.any { it.config == neuralGpuCombo })

        val jarvis322 = com.example.voice.GlobalformConfig.fromIndices(3, 2, 2)
        assertEquals("3, 2, 2", jarvis322.code)
        assertTrue(com.example.voice.GlobalformConfig.QUICK_PRESETS.any { it.config == jarvis322 })

        // 2) Layer Mixer serialization round-trip & custom mix detection
        val customLayers = com.example.voice.GlobalformMixLayers(
            showNeuralSynapses = true,
            showSpikeLines = true,
            showAtomicOrbits = true,
            showGeodesicMesh = true,
            showFibonacciParticles = false,
            showCoreGlow = true,
            rayIntensity = 1.45f,
            orbitSpeed = 1.35f,
            synapseDensity = 0.85f
        )
        val serialized = customLayers.serialize()
        val restored = com.example.voice.GlobalformMixLayers.deserialize(
            raw = serialized,
            fallback = com.example.voice.GlobalformMixLayers()
        )
        assertEquals(customLayers, restored)
        val mixedCfg = neuralGpuCombo.copy(layers = customLayers)
        assertTrue(mixedCfg.isCustomMix)
        assertTrue(mixedCfg.code.contains("+ Mix"))

        // 3) Pre-cached 3D meshes, Neural Network graph, and 180-keyframe pre-baked motion cache
        val crystal = com.example.ui.components.Globalform3DMeshCache.crystalMesh
        assertEquals(42, crystal.vertexCount)
        assertEquals(80, crystal.triangleCount)
        assertEquals(120, crystal.edgeCount)

        val geodesic = com.example.ui.components.Globalform3DMeshCache.geodesicMesh
        assertEquals(162, geodesic.vertexCount)
        assertEquals(320, geodesic.triangleCount)
        assertEquals(480, geodesic.edgeCount)
        for (i in 0 until geodesic.vertexCount) {
            val x = geodesic.vertices[i * 3]
            val y = geodesic.vertices[i * 3 + 1]
            val z = geodesic.vertices[i * 3 + 2]
            val norm = kotlin.math.sqrt(x * x + y * y + z * z)
            assertTrue("Vertex $i must lie on unit sphere (norm=$norm)", norm in 0.99f..1.01f)
        }

        val particles = com.example.ui.components.Globalform3DMeshCache.particleGlobe
        assertEquals(240, particles.pointCount)
        assertEquals(3, particles.rings.size)

        val neural = com.example.ui.components.Globalform3DMeshCache.neuralGraph
        assertEquals(168, neural.nodeCount)
        assertTrue("Neural graph must have synaptic edges", neural.synapseCount > 150)
        assertTrue("Neural graph must have electric impulse pathways", neural.impulseCount >= 24)

        val motionCache = com.example.ui.components.Globalform3DMeshCache.motionKeyframeCache
        assertEquals(180, motionCache.keyframeCount)
        assertEquals(180 * 9, motionCache.rotMatrices.size)
        assertEquals(180 * 6 * 3, motionCache.electronPositions.size)

        // 4) Strict Silence Gate: zero spikes and unit radial scale (1.0f) during silence
        val silentTelemetry = com.example.voice.SpeechVisualizerTelemetry(
            isActive = true,
            source = com.example.voice.AudioVisualizerSource.MICROPHONE,
            energy = 0.05f,
            currentViseme = com.example.voice.SpeechViseme.SILENCE
        )
        assertEquals(0f, com.example.ui.components.Globalform3DMeshCache.computeAudioReactivityGain(silentTelemetry), 0.0001f)
        val silentBands = com.example.ui.components.Globalform3DMeshCache.extractAudioBands(silentTelemetry)
        for (react in com.example.voice.GlobalformReactivity.entries) {
            val silentScale = com.example.ui.components.Globalform3DMeshCache.computeRadialScale(
                nx = 0.577f, ny = 0.577f, nz = 0.577f,
                timeSec = 2.4f, bands = silentBands, reactivity = react
            )
            assertEquals("Silent radial scale must remain 1.0f for $react", 1.0f, silentScale, 0.0001f)
        }
        assertEquals(
            0f,
            com.example.ui.components.Globalform3DMeshCache.computeSpikeRayLength(
                nodeIndex = 12, nx = 0.577f, ny = 0.577f, nz = 0.577f,
                timeSec = 2.4f, bands = silentBands, audioGain = 0f,
                reactivity = com.example.voice.GlobalformReactivity.NEURAL_SPIKE_RAYS, rayIntensity = 1.5f
            ),
            0.0001f
        )

        // 5) Active voice telemetry drives finite, bounded 3D deformation across all 4 reactivity modes
        val activeTelemetry = com.example.voice.SpeechVisualizerTelemetry(
            isActive = true,
            source = com.example.voice.AudioVisualizerSource.TTS_SPEECH,
            energy = 0.85f,
            currentViseme = com.example.voice.SpeechViseme.AA
        )
        val activeGain = com.example.ui.components.Globalform3DMeshCache.computeAudioReactivityGain(activeTelemetry)
        assertTrue("Active speech must open silence gate", activeGain > 0.7f)
        val activeBands = com.example.ui.components.Globalform3DMeshCache.extractAudioBands(activeTelemetry)
        for (react in com.example.voice.GlobalformReactivity.entries) {
            val scale = com.example.ui.components.Globalform3DMeshCache.computeRadialScale(
                nx = 0.577f, ny = 0.577f, nz = 0.577f,
                timeSec = 2.4f, bands = activeBands, reactivity = react
            )
            assertFalse(scale.isNaN())
            assertTrue("Scale $scale out of bounds for $react", scale in 0.74f..1.54f)
        }
    }

    @Test
    fun updFridayPermissionsCatalogAndOnDeviceContracts() {
        // As 3 listas do Android existem e têm rótulos claros
        assertEquals(3, com.example.core.PermissionGroup.entries.size)
        assertTrue(com.example.core.PermissionGroup.entries.all { it.label.isNotBlank() })

        // Runtime em lote cobre as permissões pedidas (SMS, telefone, mídia, saúde...)
        val runtime = com.example.core.FullPermissionsCatalog.allRuntimePermissions().toList()
        assertTrue(runtime.contains(android.Manifest.permission.SEND_SMS))
        assertTrue(runtime.contains(android.Manifest.permission.CALL_PHONE))
        assertTrue(runtime.contains(android.Manifest.permission.RECORD_AUDIO))
        assertEquals(runtime.size, runtime.distinct().size)

        // Catálogo do modelo no aparelho: arquivos .task com URL https
        val models = com.example.localmodels.OnDeviceModelCatalog.MODELS
        assertTrue(models.isNotEmpty())
        models.forEach { spec ->
            assertTrue(spec.fileName.endsWith(".task"))
            assertTrue(spec.downloadUrl.startsWith("https://"))
            assertTrue(spec.minRamGb >= 4)
        }

        // HMAC da ponte PC confere com vetor conhecido (RFC 4231, caso 2)
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            com.example.voice.HttpDesktopBridgeClient.hmacSha256Hex(
                key = "Jefe",
                message = "what do ya want for nothing?"
            )
        )
        assertTrue(
            com.example.voice.HttpDesktopBridgeClient.CAPABILITIES.contains("ondevice_llm")
        )

        // Release history no topo corresponde à build atual
        val top = com.example.core.AppReleaseHistory.entries.first()
        assertEquals(com.example.BuildConfig.VERSION_CODE, top.versionCode)
        assertEquals(com.example.BuildConfig.VERSION_NAME, top.versionName)
    }

    @Test
    fun geminiAccessRouteContracts() {
        // Ponto 10: Firebase desligado -> só a chave própria; sem chave, indisponível
        assertEquals(com.example.cloud.GeminiRoute.OWN_API_KEY,
            com.example.cloud.GeminiAccess.resolveRoute(false, true,
                com.example.cloud.GeminiAccessMode.FIREBASE))
        assertEquals(com.example.cloud.GeminiRoute.UNAVAILABLE,
            com.example.cloud.GeminiAccess.resolveRoute(false, false,
                com.example.cloud.GeminiAccessMode.OWN_API_KEY))
        // Firebase ligado -> ele opta; sem chave, cai para Firebase
        assertEquals(com.example.cloud.GeminiRoute.FIREBASE,
            com.example.cloud.GeminiAccess.resolveRoute(true, true,
                com.example.cloud.GeminiAccessMode.FIREBASE))
        assertEquals(com.example.cloud.GeminiRoute.OWN_API_KEY,
            com.example.cloud.GeminiAccess.resolveRoute(true, true,
                com.example.cloud.GeminiAccessMode.OWN_API_KEY))
        assertEquals(com.example.cloud.GeminiRoute.FIREBASE,
            com.example.cloud.GeminiAccess.resolveRoute(true, false,
                com.example.cloud.GeminiAccessMode.OWN_API_KEY))
        // Parser da API direta
        assertEquals("OK", com.example.engine.GeminiDirectApiEngine.parseGenerateContentText(
            "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"O\"},{\"text\":\"K\"}]}}]}"))
    }
}
