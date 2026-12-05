package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

private const val TAG = "OllamaInferenceEngine"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class OllamaInferenceEngine {

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .build()

    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return "http://192.168.1.100:11434"
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    suspend fun probeHealthAndModels(rawBaseUrl: String): OllamaHealthStatus =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val startMs = System.currentTimeMillis()
            try {
                val request = Request.Builder()
                    .url("$baseUrl/api/tags")
                    .get()
                    .build()

                probeClient.newCall(request).execute().use { response ->
                    val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    if (!response.isSuccessful) {
                        return@withContext OllamaHealthStatus(
                            isReachable = false,
                            latencyMs = elapsed,
                            errorMessage = "Servidor respondeu HTTP ${response.code}",
                            checkedAt = System.currentTimeMillis()
                        )
                    }

                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val modelsArray = json.optJSONArray("models") ?: JSONArray()
                    val parsedModels = buildList {
                        for (i in 0 until modelsArray.length()) {
                            val item = modelsArray.optJSONObject(i) ?: continue
                            val details = item.optJSONObject("details")
                            add(
                                OllamaModelInfo(
                                    name = item.optString("name", ""),
                                    sizeBytes = item.optLong("size", 0L),
                                    parameterSize = details?.optString("parameter_size", "").orEmpty(),
                                    quantization = details?.optString("quantization_level", "").orEmpty()
                                )
                            )
                        }
                    }.filter { it.name.isNotBlank() }

                    OllamaHealthStatus(
                        isReachable = true,
                        latencyMs = elapsed,
                        models = parsedModels,
                        errorMessage = null,
                        checkedAt = System.currentTimeMillis()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ollama probe failed for $baseUrl: ${e.message}")
                OllamaHealthStatus(
                    isReachable = false,
                    latencyMs = System.currentTimeMillis() - startMs,
                    errorMessage = e.localizedMessage ?: "Servidor Ollama inacessível na rede local",
                    checkedAt = System.currentTimeMillis()
                )
            }
        }

    fun streamChat(
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null
    ): Flow<InferenceStreamEvent> = flow {
        val baseUrl = normalizeBaseUrl(settings.ollamaBaseUrl)
        val modelName = settings.ollamaModel.ifBlank { "llama3.2" }
        val startMs = System.currentTimeMillis()
        val accumulated = StringBuilder()

        try {
            val memoryContext = if (memories.isNotEmpty()) {
                "\n\nMemórias salvas localmente:\n" +
                    memories.take(12).joinToString("\n") { "- [${it.category}] ${it.key}: ${it.content}" }
            } else ""

            val encodedImageBase64 = if (attachedBitmap != null && !attachedBitmap.isRecycled) {
                encodeBitmapToBase64Jpeg(attachedBitmap)
            } else {
                null
            }

            val messages = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("role", "system")
                        put("content", settings.systemPrompt + selfAwarenessContext + memoryContext)
                    }
                )
                history.takeLast(10).forEach { turn ->
                    put(
                        JSONObject().apply {
                            put("role", if (turn.role == "user") "user" else "assistant")
                            put("content", turn.content)
                        }
                    )
                }
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                        if (!encodedImageBase64.isNullOrBlank()) {
                            put("images", JSONArray().put(encodedImageBase64))
                        }
                    }
                )
            }

            val payload = JSONObject().apply {
                put("model", modelName)
                put("stream", true)
                put("messages", messages)
                put(
                    "options",
                    JSONObject().apply {
                        put("temperature", settings.temperature.toDouble())
                    }
                )
            }

            val request = Request.Builder()
                .url("$baseUrl/api/chat")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            var tokensPerSec = 0.0

            streamClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = response.body?.string()?.take(240).orEmpty()
                    val elapsed = System.currentTimeMillis() - startMs
                    emit(
                        InferenceStreamEvent.Error(
                            message = "Ollama retornou HTTP ${response.code}: ${errText.ifBlank { response.message }}",
                            engineType = EngineType.OLLAMA,
                            modelName = modelName,
                            latencyMs = elapsed
                        )
                    )
                    return@flow
                }

                val bodyStream = response.body?.byteStream()
                    ?: throw IllegalStateException("Corpo de resposta vazio do Ollama.")

                BufferedReader(InputStreamReader(bodyStream)).use { reader ->
                    var line: String? = reader.readLine()
                    while (line != null) {
                        val trimmedLine = line.trim()
                        if (trimmedLine.isNotEmpty()) {
                            val obj = JSONObject(trimmedLine)
                            val msgObj = obj.optJSONObject("message")
                            val delta = msgObj?.optString("content", "").orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                val visiblePreview = accumulated.toString()
                                    .substringBefore("[[ACTION")
                                    .trimEnd()
                                emit(
                                    InferenceStreamEvent.Chunk(
                                        accumulatedText = visiblePreview,
                                        engineType = EngineType.OLLAMA,
                                        modelName = modelName
                                    )
                                )
                            }
                            if (obj.optBoolean("done", false)) {
                                val evalCount = obj.optLong("eval_count", 0L)
                                val evalDurationNs = obj.optLong("eval_duration", 0L)
                                if (evalCount > 0L && evalDurationNs > 0L) {
                                    tokensPerSec = evalCount / (evalDurationNs / 1_000_000_000.0)
                                }
                                break
                            }
                        }
                        line = reader.readLine()
                    }
                }
            }

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val finalText = accumulated.toString().trim()
            if (finalText.isNotEmpty()) {
                if (tokensPerSec <= 0.0) {
                    tokensPerSec = (finalText.length / 4.0) / (elapsed / 1000.0)
                }
                emit(
                    InferenceStreamEvent.Completed(
                        fullText = finalText,
                        engineType = EngineType.OLLAMA,
                        modelName = modelName,
                        latencyMs = elapsed,
                        tokensPerSec = tokensPerSec
                    )
                )
            } else {
                emit(
                    InferenceStreamEvent.Error(
                        message = "O modelo local '$modelName' não retornou conteúdo.",
                        engineType = EngineType.OLLAMA,
                        modelName = modelName,
                        latencyMs = elapsed
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            Log.e(TAG, "Ollama chat failed for $baseUrl", e)
            emit(
                InferenceStreamEvent.Error(
                    message = "Erro ao conectar no Ollama ($baseUrl): ${e.localizedMessage ?: "Verifique se OLLAMA_HOST=0.0.0.0 está ativo no PC."}",
                    engineType = EngineType.OLLAMA,
                    modelName = modelName,
                    latencyMs = elapsed
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    suspend fun executeLocalWebhook(rawUrl: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = rawUrl.trim()
            require(url.startsWith("http://") || url.startsWith("https://")) {
                "URL inválida. Use http:// ou https://"
            }
            val request = Request.Builder().url(url).get().build()
            probeClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(320)
                if (response.isSuccessful) {
                    Result.success("HTTP ${response.code} OK${if (body.isNotBlank()) " — $body" else ""}")
                } else {
                    Result.failure(IllegalStateException("HTTP ${response.code} (${response.message})"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String? {
        return runCatching {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    /**
     * Baixa um modelo diretamente no servidor Ollama (Local no aparelho ou PC via LAN)
     * fazendo streaming em tempo real do endpoint oficial `POST /api/pull`.
     */
    fun pullModel(rawBaseUrl: String, modelTag: String): Flow<OllamaPullProgress> = flow {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val cleanTag = modelTag.trim()
        require(cleanTag.isNotEmpty()) { "Informe a tag do modelo Ollama (ex: gemma3n:e2b)." }

        val pullClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS) // streaming pull can take several minutes
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val payload = JSONObject()
            .put("name", cleanTag)
            .put("stream", true)
            .toString()

        val request = Request.Builder()
            .url("$baseUrl/api/pull")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        emit(OllamaPullProgress(modelTag = cleanTag, status = "Conectando ao Ollama ($baseUrl)…"))

        pullClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                throw IllegalStateException("Ollama HTTP ${response.code}: ${errBody.ifBlank { response.message }}")
            }
            val stream = response.body?.byteStream()
                ?: throw IllegalStateException("Resposta vazia do Ollama ao baixar $cleanTag.")

            BufferedReader(InputStreamReader(stream)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty()) {
                        val obj = JSONObject(trimmed)
                        val error = obj.optString("error", "")
                        if (error.isNotBlank()) {
                            throw IllegalStateException(error)
                        }
                        val status = obj.optString("status", "Baixando…")
                        val completed = obj.optLong("completed", 0L)
                        val total = obj.optLong("total", 0L)
                        val progress = if (total > 0L) {
                            (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else if (status.equals("success", ignoreCase = true)) {
                            1f
                        } else {
                            -1f
                        }
                        emit(
                            OllamaPullProgress(
                                modelTag = cleanTag,
                                status = status,
                                completedBytes = completed,
                                totalBytes = total,
                                progressFraction = progress,
                                isDone = status.equals("success", ignoreCase = true)
                            )
                        )
                    }
                    line = reader.readLine()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Remove um modelo instalado do servidor Ollama (`DELETE /api/delete`).
     */
    suspend fun deleteModel(rawBaseUrl: String, modelTag: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val cleanTag = modelTag.trim()
            val payload = JSONObject().put("name", cleanTag).toString()
            val request = Request.Builder()
                .url("$baseUrl/api/delete")
                .delete(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            probeClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("Modelo '$cleanTag' removido do Ollama.")
                } else {
                    val err = response.body?.string().orEmpty().take(180)
                    Result.failure(IllegalStateException("HTTP ${response.code}: ${err.ifBlank { response.message }}"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

data class OllamaPullProgress(
    val modelTag: String,
    val status: String,
    val completedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progressFraction: Float = -1f,
    val isDone: Boolean = false
)
