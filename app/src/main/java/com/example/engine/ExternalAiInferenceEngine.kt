package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val ANTHROPIC_API_VERSION = "2023-06-01"

/**
 * Motor de inferência streaming SSE para APIs externas configuradas pelo usuário:
 * - Anthropic Claude (`/v1/messages`)
 * - OpenAI, DeepSeek, OpenRouter, Groq e endpoints OpenAI-compatíveis (`/v1/chat/completions`)
 */
class ExternalAiInferenceEngine {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun streamChat(
        provider: ExternalAiProviderConfig,
        apiKey: String,
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null,
        systemPromptOverride: String? = null,
        temperatureOverride: Float? = null,
        modelOverride: String? = null
    ): Flow<InferenceStreamEvent> = flow {
        val startMs = System.currentTimeMillis()
        val effectiveModel = modelOverride?.takeIf { it.isNotBlank() } ?: provider.model
        val displayModel = "${provider.name} · $effectiveModel"

        val validBaseUrl = ExternalAiEndpointResolver.validateBaseUrl(provider.baseUrl).getOrElse { err ->
            emit(
                InferenceStreamEvent.Error(
                    message = err.message ?: "URL da API externa inválida.",
                    engineType = EngineType.EXTERNAL_API,
                    modelName = displayModel,
                    latencyMs = System.currentTimeMillis() - startMs
                )
            )
            return@flow
        }

        if (apiKey.isBlank()) {
            emit(
                InferenceStreamEvent.Error(
                    message = "Token/chave de API ausente para ${provider.name}. Configure em Motores → APIs Externas.",
                    engineType = EngineType.EXTERNAL_API,
                    modelName = displayModel,
                    latencyMs = System.currentTimeMillis() - startMs
                )
            )
            return@flow
        }

        val endpoint = ExternalAiEndpointResolver.resolveChatEndpoint(provider.platform, validBaseUrl)
        val systemInstruction = buildSystemPrompt(
            basePrompt = systemPromptOverride ?: settings.systemPrompt,
            memories = memories,
            selfAwarenessContext = selfAwarenessContext
        )
        val temp = (temperatureOverride ?: settings.temperature).coerceIn(0f, 1.5f)
        val imageBase64 = attachedBitmap?.takeIf { !it.isRecycled }?.let { encodeBitmapToJpegBase64(it) }

        val request = buildStreamingRequest(
            platform = provider.platform,
            endpoint = endpoint,
            apiKey = apiKey,
            model = effectiveModel,
            systemPrompt = systemInstruction,
            prompt = prompt,
            history = history,
            temperature = temp,
            imageBase64 = imageBase64,
            stream = true
        )

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    val parsedErr = extractApiErrorMessage(errorBody, response.code)
                    emit(
                        InferenceStreamEvent.Error(
                            message = "${provider.name}: $parsedErr",
                            engineType = EngineType.EXTERNAL_API,
                            modelName = displayModel,
                            latencyMs = System.currentTimeMillis() - startMs
                        )
                    )
                    return@flow
                }

                val reader = response.body?.charStream()?.buffered()
                if (reader == null) {
                    emit(
                        InferenceStreamEvent.Error(
                            message = "${provider.name} retornou resposta vazia.",
                            engineType = EngineType.EXTERNAL_API,
                            modelName = displayModel,
                            latencyMs = System.currentTimeMillis() - startMs
                        )
                    )
                    return@flow
                }

                val accumulated = StringBuilder()
                var tokenChunks = 0
                reader.useLines { lines ->
                    for (rawLine in lines) {
                        val line = rawLine.trim()
                        if (line.isEmpty() || !line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]") break

                        val delta = parseSseDelta(provider.platform.protocol, payload)
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            tokenChunks++
                            emit(
                                InferenceStreamEvent.Chunk(
                                    accumulatedText = OllamaInferenceEngine.stripInternalTagsForPreview(accumulated.toString()),
                                    engineType = EngineType.EXTERNAL_API,
                                    modelName = displayModel
                                )
                            )
                        }
                    }
                }

                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val fullText = accumulated.toString().trim()
                if (fullText.isEmpty()) {
                    emit(
                        InferenceStreamEvent.Error(
                            message = "${provider.name} encerrou o stream sem conteúdo.",
                            engineType = EngineType.EXTERNAL_API,
                            modelName = displayModel,
                            latencyMs = elapsed
                        )
                    )
                } else {
                    val tokPerSec = if (tokenChunks > 0) (tokenChunks * 1000.0 / elapsed) else 0.0
                    emit(
                        InferenceStreamEvent.Completed(
                            fullText = fullText,
                            engineType = EngineType.EXTERNAL_API,
                            modelName = displayModel,
                            latencyMs = elapsed,
                            tokensPerSec = tokPerSec
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                InferenceStreamEvent.Error(
                    message = "Erro ao conectar em ${provider.name}: ${e.localizedMessage ?: "falha de rede"}",
                    engineType = EngineType.EXTERNAL_API,
                    modelName = displayModel,
                    latencyMs = System.currentTimeMillis() - startMs
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Chamada síncrona (não-streaming) usada pelo modo Coding Studio (ClaudeCode/Codex)
     * para executar cada etapa de raciocínio e geração de patches.
     */
    suspend fun completeOnce(
        provider: ExternalAiProviderConfig,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        history: List<ConversationTurn> = emptyList(),
        temperature: Float = 0.2f,
        maxTokens: Int = 4096
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val validBaseUrl = ExternalAiEndpointResolver.validateBaseUrl(provider.baseUrl).getOrThrow()
            require(apiKey.isNotBlank()) { "Token da API ${provider.name} não configurado." }
            val endpoint = ExternalAiEndpointResolver.resolveChatEndpoint(provider.platform, validBaseUrl)
            val request = buildStreamingRequest(
                platform = provider.platform,
                endpoint = endpoint,
                apiKey = apiKey,
                model = provider.model,
                systemPrompt = systemPrompt,
                prompt = userPrompt,
                history = history,
                temperature = temperature,
                imageBase64 = null,
                stream = false,
                maxTokens = maxTokens
            )
            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("${provider.name}: ${extractApiErrorMessage(bodyText, response.code)}")
                }
                val text = parseNonStreamingResponse(provider.platform.protocol, bodyText)
                require(text.isNotBlank()) { "${provider.name} retornou uma resposta vazia." }
                text
            }
        }
    }

    suspend fun probeConnectivity(
        provider: ExternalAiProviderConfig,
        apiKey: String
    ): ExternalAiProbeResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val result = completeOnce(
            provider = provider,
            apiKey = apiKey,
            systemPrompt = "Responda apenas com OK.",
            userPrompt = "Ping de conectividade. Responda OK.",
            temperature = 0f,
            maxTokens = 24
        )
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        result.fold(
            onSuccess = { reply ->
                ExternalAiProbeResult(
                    providerId = provider.id,
                    isSuccess = true,
                    latencyMs = latency,
                    message = "${provider.name} (${provider.model}) conectado em ${latency}ms · \"${reply.take(40)}\""
                )
            },
            onFailure = { err ->
                ExternalAiProbeResult(
                    providerId = provider.id,
                    isSuccess = false,
                    latencyMs = latency,
                    message = err.message ?: "Falha ao testar conexão com ${provider.name}."
                )
            }
        )
    }

    private fun buildStreamingRequest(
        platform: ExternalAiPlatform,
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        prompt: String,
        history: List<ConversationTurn>,
        temperature: Float,
        imageBase64: String?,
        stream: Boolean,
        maxTokens: Int = 2048
    ): Request {
        val bodyJson = when (platform.protocol) {
            ExternalAiProtocol.ANTHROPIC -> buildAnthropicPayload(
                model = model,
                systemPrompt = systemPrompt,
                prompt = prompt,
                history = history,
                temperature = temperature,
                imageBase64 = imageBase64,
                stream = stream,
                maxTokens = maxTokens
            )

            ExternalAiProtocol.OPENAI_COMPATIBLE -> buildOpenAiPayload(
                model = model,
                systemPrompt = systemPrompt,
                prompt = prompt,
                history = history,
                temperature = temperature,
                imageBase64 = imageBase64,
                stream = stream,
                maxTokens = maxTokens
            )
        }

        val builder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", if (stream) "text/event-stream" else "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))

        when (platform.protocol) {
            ExternalAiProtocol.ANTHROPIC -> {
                builder.header("x-api-key", apiKey)
                builder.header("anthropic-version", ANTHROPIC_API_VERSION)
            }

            ExternalAiProtocol.OPENAI_COMPATIBLE -> {
                builder.header("Authorization", "Bearer $apiKey")
                if (platform == ExternalAiPlatform.OPENROUTER) {
                    builder.header("HTTP-Referer", "https://aojarvis.local")
                    builder.header("X-Title", "A.O.Jarvis")
                }
            }
        }
        return builder.build()
    }

    private fun buildAnthropicPayload(
        model: String,
        systemPrompt: String,
        prompt: String,
        history: List<ConversationTurn>,
        temperature: Float,
        imageBase64: String?,
        stream: Boolean,
        maxTokens: Int
    ): JSONObject {
        val messages = JSONArray()
        history.takeLast(12).forEach { turn ->
            val role = if (turn.role.equals("user", ignoreCase = true)) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", turn.content))
        }
        if (imageBase64 != null) {
            val contentBlocks = JSONArray()
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", imageBase64)
                        )
                )
                .put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", prompt)
                )
            messages.put(JSONObject().put("role", "user").put("content", contentBlocks))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", prompt))
        }

        return JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("temperature", temperature.coerceIn(0f, 1.0f).toDouble())
            .put("system", systemPrompt)
            .put("messages", messages)
            .put("stream", stream)
    }

    private fun buildOpenAiPayload(
        model: String,
        systemPrompt: String,
        prompt: String,
        history: List<ConversationTurn>,
        temperature: Float,
        imageBase64: String?,
        stream: Boolean,
        maxTokens: Int
    ): JSONObject {
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        history.takeLast(12).forEach { turn ->
            val role = if (turn.role.equals("user", ignoreCase = true)) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", turn.content))
        }
        if (imageBase64 != null) {
            val contentArray = JSONArray()
                .put(JSONObject().put("type", "text").put("text", prompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$imageBase64")
                        )
                )
            messages.put(JSONObject().put("role", "user").put("content", contentArray))
        } else {
            messages.put(JSONObject().put("role", "user").put("content", prompt))
        }

        val payload = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", stream)
            .put("max_tokens", maxTokens)
        if (!model.lowercase().startsWith("o1") && !model.lowercase().startsWith("o3") && !model.lowercase().startsWith("o4")) {
            payload.put("temperature", temperature.toDouble())
        }
        return payload
    }

    private fun buildSystemPrompt(
        basePrompt: String,
        memories: List<MemoryEntity>,
        selfAwarenessContext: String
    ): String = buildString {
        append(basePrompt.trim())
        if (selfAwarenessContext.isNotBlank()) {
            append("\n\n")
            append(selfAwarenessContext.trim())
        }
        if (memories.isNotEmpty()) {
            append("\n\nMemórias persistentes do usuário:\n")
            memories.take(12).forEach { mem ->
                append("- [${mem.category}] ${mem.key}: ${mem.content}\n")
            }
        }
    }

    private fun encodeBitmapToJpegBase64(bitmap: Bitmap): String {
        val maxDim = 1024
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        if (scaled !== bitmap) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    companion object {
        private val moshi: Moshi = Moshi.Builder().build()
        private val mapAdapter = moshi.adapter<Map<String, Any?>>(
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )

        @Suppress("UNCHECKED_CAST")
        fun parseSseDelta(protocol: ExternalAiProtocol, jsonPayload: String): String? {
            val obj = runCatching { mapAdapter.fromJson(jsonPayload) }.getOrNull() ?: return null
            return when (protocol) {
                ExternalAiProtocol.ANTHROPIC -> {
                    val type = obj["type"] as? String
                    if (type == "content_block_delta") {
                        val delta = obj["delta"] as? Map<String, Any?>
                        (delta?.get("text") as? String)?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                }

                ExternalAiProtocol.OPENAI_COMPATIBLE -> {
                    val choices = obj["choices"] as? List<Map<String, Any?>> ?: return null
                    val first = choices.firstOrNull() ?: return null
                    val delta = first["delta"] as? Map<String, Any?> ?: return null
                    (delta["content"] as? String)?.takeIf { it.isNotEmpty() }
                }
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun parseNonStreamingResponse(protocol: ExternalAiProtocol, jsonBody: String): String {
            val obj = runCatching { mapAdapter.fromJson(jsonBody) }.getOrNull() ?: return ""
            return when (protocol) {
                ExternalAiProtocol.ANTHROPIC -> {
                    val content = obj["content"] as? List<Map<String, Any?>> ?: return ""
                    buildString {
                        for (block in content) {
                            if (block["type"] == "text") {
                                append((block["text"] as? String).orEmpty())
                            }
                        }
                    }.trim()
                }

                ExternalAiProtocol.OPENAI_COMPATIBLE -> {
                    val choices = obj["choices"] as? List<Map<String, Any?>> ?: return ""
                    val first = choices.firstOrNull() ?: return ""
                    val message = first["message"] as? Map<String, Any?> ?: return ""
                    (message["content"] as? String).orEmpty().trim()
                }
            }
        }

        fun extractApiErrorMessage(rawBody: String, httpCode: Int): String {
            val parsed = runCatching {
                val obj = JSONObject(rawBody)
                val errObj = obj.optJSONObject("error")
                errObj?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: obj.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull()
            return if (!parsed.isNullOrBlank()) {
                "HTTP $httpCode — $parsed"
            } else {
                "HTTP $httpCode — verifique token, URL base e modelo."
            }
        }
    }
}
