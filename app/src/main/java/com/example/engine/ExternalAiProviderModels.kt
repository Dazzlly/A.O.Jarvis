package com.example.engine

import java.net.URI

enum class ExternalAiProtocol {
    ANTHROPIC,
    OPENAI_COMPATIBLE
}

enum class ExternalAiPlatform(
    val displayName: String,
    val protocol: ExternalAiProtocol,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyPlaceholder: String
) {
    CLAUDE(
        displayName = "Claude (Anthropic)",
        protocol = ExternalAiProtocol.ANTHROPIC,
        defaultBaseUrl = "https://api.anthropic.com",
        defaultModel = "claude-sonnet-4-20250514",
        suggestedModels = listOf(
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-latest",
            "claude-3-5-haiku-latest"
        ),
        keyPlaceholder = "sk-ant-api03-..."
    ),
    OPENAI(
        displayName = "OpenAI",
        protocol = ExternalAiProtocol.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4.1",
        suggestedModels = listOf(
            "gpt-4.1",
            "gpt-4.1-mini",
            "o4-mini",
            "gpt-4o"
        ),
        keyPlaceholder = "sk-proj-..."
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        protocol = ExternalAiProtocol.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner"
        ),
        keyPlaceholder = "sk-..."
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        protocol = ExternalAiProtocol.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "anthropic/claude-sonnet-4",
        suggestedModels = listOf(
            "anthropic/claude-sonnet-4",
            "openai/gpt-4.1",
            "deepseek/deepseek-r1"
        ),
        keyPlaceholder = "sk-or-v1-..."
    ),
    GROQ(
        displayName = "Groq",
        protocol = ExternalAiProtocol.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        suggestedModels = listOf(
            "llama-3.3-70b-versatile",
            "qwen/qwen3-32b",
            "llama-3.1-8b-instant"
        ),
        keyPlaceholder = "gsk_..."
    ),
    CUSTOM_OPENAI(
        displayName = "API Compatível OpenAI",
        protocol = ExternalAiProtocol.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf("gpt-4o-mini"),
        keyPlaceholder = "Token / Bearer Key"
    )
}

data class ExternalAiProviderConfig(
    val id: String,
    val name: String,
    val platform: ExternalAiPlatform,
    val baseUrl: String,
    val model: String,
    val hasApiKey: Boolean,
    val maskedKey: String = "",
    val enabled: Boolean = true,
    val customHeadersNote: String = ""
)

data class ExternalAiProbeResult(
    val providerId: String,
    val isSuccess: Boolean,
    val latencyMs: Long,
    val message: String,
    val checkedAt: Long = System.currentTimeMillis()
)

object ExternalAiEndpointResolver {

    fun maskApiKey(rawKey: String?): String {
        val clean = rawKey?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        if (clean.length <= 8) return "••••${clean.takeLast(2)}"
        return "${clean.take(6)}••••${clean.takeLast(4)}"
    }

    fun validateBaseUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Informe a URL base da API."))
        }
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            require(scheme == "https" || scheme == "http") {
                "A URL da API deve iniciar com https:// (ou http:// na rede local)."
            }
            require(!uri.host.isNullOrBlank()) {
                "Host inválido na URL da API."
            }
            if (scheme == "http") {
                val host = uri.host.lowercase()
                val isLocal = host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "10.0.2.2" ||
                    host.startsWith("192.168.") ||
                    host.startsWith("10.") ||
                    host.endsWith(".local")
                require(isLocal) {
                    "Use HTTPS para servidores externos. HTTP só é permitido em rede local."
                }
            }
            trimmed
        }
    }

    fun resolveChatEndpoint(platform: ExternalAiPlatform, rawBaseUrl: String): String {
        val clean = rawBaseUrl.trim().trimEnd('/')
        return when (platform.protocol) {
            ExternalAiProtocol.ANTHROPIC -> {
                when {
                    clean.endsWith("/v1/messages") -> clean
                    clean.endsWith("/v1") -> "$clean/messages"
                    else -> "$clean/v1/messages"
                }
            }

            ExternalAiProtocol.OPENAI_COMPATIBLE -> {
                when {
                    clean.endsWith("/chat/completions") -> clean
                    clean.endsWith("/v1") || clean.endsWith("/openai/v1") -> "$clean/chat/completions"
                    else -> "$clean/v1/chat/completions"
                }
            }
        }
    }
}
