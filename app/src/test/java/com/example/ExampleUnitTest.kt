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
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-2.0-flash"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-2.5-flash"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-1.5-pro"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel(""))
        assertEquals("gemini-4-argon", normalizeSupportedGeminiModel("gemini-4-argon"))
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
}
