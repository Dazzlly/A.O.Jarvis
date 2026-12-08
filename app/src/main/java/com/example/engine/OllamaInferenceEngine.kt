package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.example.localmodels.LocalModelCatalogHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val TAG = "OllamaInferenceEngine"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val OCTET_MEDIA_TYPE = "application/octet-stream".toMediaType()

data class OllamaModelTestResult(
    val isSuccess: Boolean,
    val modelTag: String,
    val baseUrl: String,
    val latencyMs: Long,
    val tokensPerSec: Double = 0.0,
    val replyPreview: String = "",
    val errorMessage: String? = null,
    val checkedAt: Long = System.currentTimeMillis()
)

class OllamaInferenceEngine {

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return "http://127.0.0.1:11434"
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
                                    name = item.optString("name", "").ifBlank { item.optString("model", "") },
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
                    errorMessage = e.localizedMessage ?: "Servidor Ollama inacessível em $baseUrl",
                    checkedAt = System.currentTimeMillis()
                )
            }
        }

    /**
     * Executa um teste real de inferência (`POST /api/chat`) no modelo local escolhido
     * para confirmar que o modelo está baixado, carregável em RAM e respondendo corretamente.
     */
    suspend fun testModelInference(rawBaseUrl: String, modelTag: String): OllamaModelTestResult =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val cleanModel = modelTag.trim().ifBlank { "gemma3n:e2b" }
            val startMs = System.currentTimeMillis()
            try {
                val payload = JSONObject().apply {
                    put("model", cleanModel)
                    put("stream", false)
                    put("keep_alive", "5m")
                    put(
                        "messages",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("content", "Responda apenas: OK, modelo local operacional.")
                        )
                    )
                    put(
                        "options",
                        JSONObject()
                            .put("temperature", 0.1)
                            .put("num_predict", 28)
                    )
                }
                val request = Request.Builder()
                    .url("$baseUrl/api/chat")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                streamClient.newCall(request).execute().use { resp ->
                    val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val hint = if (resp.code == 404 || body.contains("not found", ignoreCase = true)) {
                            "Modelo '$cleanModel' não encontrado no Ollama ($baseUrl). Clique em 'Baixar' ou importe um arquivo .gguf primeiro."
                        } else {
                            "HTTP ${resp.code}: ${body.take(220).ifBlank { resp.message }}"
                        }
                        return@withContext OllamaModelTestResult(
                            isSuccess = false,
                            modelTag = cleanModel,
                            baseUrl = baseUrl,
                            latencyMs = elapsed,
                            errorMessage = hint
                        )
                    }
                    val json = JSONObject(body)
                    val errField = json.optString("error", "")
                    if (errField.isNotBlank()) {
                        return@withContext OllamaModelTestResult(
                            isSuccess = false,
                            modelTag = cleanModel,
                            baseUrl = baseUrl,
                            latencyMs = elapsed,
                            errorMessage = errField
                        )
                    }
                    val reply = json.optJSONObject("message")?.optString("content", "").orEmpty().trim()
                    val evalCount = json.optLong("eval_count", 0L)
                    val evalDurationNs = json.optLong("eval_duration", 0L)
                    val tps = if (evalCount > 0L && evalDurationNs > 0L) {
                        evalCount / (evalDurationNs / 1_000_000_000.0)
                    } else {
                        0.0
                    }
                    if (reply.isBlank()) {
                        OllamaModelTestResult(
                            isSuccess = false,
                            modelTag = cleanModel,
                            baseUrl = baseUrl,
                            latencyMs = elapsed,
                            errorMessage = "O modelo '$cleanModel' respondeu vazio."
                        )
                    } else {
                        OllamaModelTestResult(
                            isSuccess = true,
                            modelTag = cleanModel,
                            baseUrl = baseUrl,
                            latencyMs = elapsed,
                            tokensPerSec = tps,
                            replyPreview = reply.take(120)
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val isLocal = baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost")
                val hint = if (isLocal) {
                    "Ollama local offline em $baseUrl. Inicie `ollama serve` (ex: no Termux) ou troque para o IP do PC na LAN."
                } else {
                    "Ollama LAN inacessível em $baseUrl. Verifique Wi-Fi e `OLLAMA_HOST=0.0.0.0 ollama serve` no PC."
                }
                OllamaModelTestResult(
                    isSuccess = false,
                    modelTag = cleanModel,
                    baseUrl = baseUrl,
                    latencyMs = elapsed,
                    errorMessage = "$hint (${e.localizedMessage ?: "sem resposta"})"
                )
            }
        }

    fun streamChat(
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null,
        modelOverride: String? = null
    ): Flow<InferenceStreamEvent> = flow {
        val baseUrl = normalizeBaseUrl(settings.ollamaBaseUrl)
        val modelName = modelOverride?.takeIf { it.isNotBlank() }
            ?: settings.ollamaModel.ifBlank { "gemma3n:e2b" }
        val startMs = System.currentTimeMillis()
        val accumulated = StringBuilder()

        try {
            val memoryContext = if (memories.isNotEmpty()) {
                "\n\nMemórias salvas localmente:\n" +
                    memories.take(12).joinToString("\n") { "- [${it.category}] ${it.key}: ${it.content}" }
            } else ""

            // Only attach images to models that actually support vision to avoid HTTP 400 crashes during screen sharing
            val canAttachImage = attachedBitmap != null &&
                !attachedBitmap.isRecycled &&
                LocalModelCatalogHelper.supportsVisionTag(modelName)
            val encodedImageBase64 = if (canAttachImage && attachedBitmap != null) {
                encodeBitmapToBase64Jpeg(attachedBitmap)
            } else {
                null
            }

            fun buildChatPayload(includeImageBase64: String?): String {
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
                            if (!includeImageBase64.isNullOrBlank()) {
                                put("images", JSONArray().put(includeImageBase64))
                            }
                        }
                    )
                }
                return JSONObject().apply {
                    put("model", modelName)
                    put("stream", true)
                    put("keep_alive", "5m")
                    put("messages", messages)
                    put(
                        "options",
                        JSONObject().apply {
                            put("temperature", settings.temperature.toDouble())
                        }
                    )
                }.toString()
            }

            var tokensPerSec = 0.0
            var imagePayloadToTry = encodedImageBase64
            var attempt = 0

            while (attempt < 2) {
                attempt++
                val request = Request.Builder()
                    .url("$baseUrl/api/chat")
                    .post(buildChatPayload(imagePayloadToTry).toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val call = streamClient.newCall(request)
                var retryWithoutImage = false
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val errText = response.body?.string()?.take(280).orEmpty()
                            val errLower = errText.lowercase()
                            val isImageUnsupported = response.code == 400 &&
                                !imagePayloadToTry.isNullOrBlank() &&
                                (errLower.contains("image") || errLower.contains("vision") ||
                                    errLower.contains("multimodal") || errLower.contains("projector") ||
                                    errLower.contains("clip"))
                            if (isImageUnsupported && attempt == 1) {
                                Log.w(TAG, "Model $modelName rejected image attachment; retrying text-only")
                                imagePayloadToTry = null
                                retryWithoutImage = true
                                return@use
                            }
                            val elapsed = System.currentTimeMillis() - startMs
                            val friendlyMessage = if (response.code == 404 || errLower.contains("not found")) {
                                "O modelo '$modelName' ainda não está instalado no Ollama ($baseUrl). Abra a aba Modelos Locais para baixar '$modelName' ou selecione um modelo já instalado."
                            } else {
                                "Ollama retornou HTTP ${response.code}: ${errText.ifBlank { response.message }}"
                            }
                            emit(
                                InferenceStreamEvent.Error(
                                    message = friendlyMessage,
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
                                    val errField = obj.optString("error", "")
                                    if (errField.isNotBlank()) {
                                        throw IllegalStateException(errField)
                                    }
                                    val msgObj = obj.optJSONObject("message")
                                    val delta = msgObj?.optString("content", "").orEmpty()
                                    if (delta.isNotEmpty()) {
                                        accumulated.append(delta)
                                        val visiblePreview = stripInternalTagsForPreview(accumulated.toString())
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
                } catch (e: CancellationException) {
                    call.cancel()
                    throw e
                }
                if (!retryWithoutImage) break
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
            val isLocalhost = baseUrl.contains("127.0.0.1") || baseUrl.contains("localhost")
            val hint = if (isLocalhost) {
                "Certifique-se de que o serviço Ollama local está em execução no aparelho (ex.: Termux `ollama serve`) ou alterne para Rede/LAN ou Online/Cloud na aba Modelos Locais."
            } else {
                "Verifique se o PC está na mesma rede Wi-Fi com `OLLAMA_HOST=0.0.0.0 ollama serve`, ou alterne para Online/Cloud."
            }
            emit(
                InferenceStreamEvent.Error(
                    message = "Não foi possível conectar ao Ollama em $baseUrl (${e.localizedMessage ?: "conexão recusada"}). $hint",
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
     * Envia tanto `model` (Ollama >=0.5) quanto `name` (legado) e valida o status `success`.
     */
    fun pullModel(
        rawBaseUrl: String,
        modelTag: String,
        onCallCreated: ((okhttp3.Call) -> Unit)? = null
    ): Flow<OllamaPullProgress> = flow {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val cleanTag = modelTag.trim()
        require(cleanTag.isNotEmpty()) { "Informe a tag do modelo Ollama (ex: gemma3n:e2b)." }

        val pullClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS) // streaming pull can take several minutes
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        val payload = JSONObject()
            .put("model", cleanTag)
            .put("name", cleanTag)
            .put("stream", true)
            .toString()

        val request = Request.Builder()
            .url("$baseUrl/api/pull")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        emit(OllamaPullProgress(modelTag = cleanTag, status = "Conectando ao Ollama ($baseUrl)…"))

        val call = pullClient.newCall(request)
        onCallCreated?.invoke(call)

        var receivedSuccess = false
        var lastStatus = ""
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty().take(240)
                    val friendly = if (response.code == 404 || errBody.contains("manifest", ignoreCase = true)) {
                        "Tag '$cleanTag' não encontrada no registro do Ollama ou versão do servidor desatualizada. Tente atualizar o Ollama ou baixar 'gemma3n:e2b', 'gemma3:1b' ou 'llama3.2:1b'."
                    } else {
                        "Ollama HTTP ${response.code}: ${errBody.ifBlank { response.message }}"
                    }
                    throw IllegalStateException(friendly)
                }
                val stream = response.body?.byteStream()
                    ?: throw IllegalStateException("Resposta vazia do Ollama ao baixar $cleanTag.")

                BufferedReader(InputStreamReader(stream)).use { reader ->
                    var line = reader.readLine()
                    var lastEmitMs = 0L
                    while (line != null) {
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val obj = JSONObject(trimmed)
                            val error = obj.optString("error", "")
                            if (error.isNotBlank()) {
                                val friendly = if (error.contains("manifest", ignoreCase = true) || error.contains("file does not exist", ignoreCase = true)) {
                                    "Manifesto de '$cleanTag' não disponível neste servidor Ollama ($error). Atualize o Ollama ou teste 'gemma3n:e2b', 'gemma3:1b' ou 'llama3.2:1b'."
                                } else {
                                    error
                                }
                                throw IllegalStateException(friendly)
                            }
                            val status = obj.optString("status", "Baixando…")
                            lastStatus = status
                            val completed = obj.optLong("completed", 0L)
                            val total = obj.optLong("total", 0L)
                            val isDone = status.equals("success", ignoreCase = true)
                            if (isDone) receivedSuccess = true

                            val now = System.currentTimeMillis()
                            if (isDone || total <= 0L || now - lastEmitMs >= 160L || completed >= total) {
                                lastEmitMs = now
                                val progress = if (total > 0L) {
                                    (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else if (isDone) {
                                    1f
                                } else {
                                    -1f
                                }
                                emit(
                                    OllamaPullProgress(
                                        modelTag = cleanTag,
                                        status = if (isDone) "Concluído" else status,
                                        completedBytes = completed,
                                        totalBytes = total,
                                        progressFraction = progress,
                                        isDone = isDone
                                    )
                                )
                            }
                        }
                        line = reader.readLine()
                    }
                }
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }

        if (!receivedSuccess) {
            throw IllegalStateException(
                "O download de '$cleanTag' foi interrompido antes de concluir (último estado: ${lastStatus.ifBlank { "sem resposta" }})."
            )
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Registra um arquivo `.gguf` baixado offline diretamente no servidor Ollama via
     * `POST /api/blobs/sha256:<digest>` + `POST /api/create` (streaming sem carregar o arquivo inteiro em RAM).
     */
    fun importGgufModel(
        rawBaseUrl: String,
        modelTag: String,
        ggufFile: File,
        onCallCreated: ((okhttp3.Call) -> Unit)? = null
    ): Flow<OllamaPullProgress> = flow {
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val cleanTag = modelTag.trim().ifBlank { ggufFile.nameWithoutExtension.lowercase() }
        require(ggufFile.exists() && ggufFile.length() > 0L) {
            "Arquivo GGUF não encontrado no armazenamento do app."
        }

        val uploadClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(0, TimeUnit.SECONDS)
            .build()

        emit(OllamaPullProgress(modelTag = cleanTag, status = "Calculando SHA-256 do arquivo .gguf…", totalBytes = ggufFile.length()))
        val digestHex = computeFileSha256(ggufFile)
        val shaRef = "sha256:$digestHex"

        // 1. Check if blob already exists in Ollama
        val headReq = Request.Builder()
            .url("$baseUrl/api/blobs/$shaRef")
            .head()
            .build()
        val blobExists = runCatching {
            probeClient.newCall(headReq).execute().use { it.isSuccessful }
        }.getOrDefault(false)

        if (!blobExists) {
            emit(
                OllamaPullProgress(
                    modelTag = cleanTag,
                    status = "Enviando peso .gguf para o Ollama…",
                    completedBytes = 0L,
                    totalBytes = ggufFile.length(),
                    progressFraction = 0.1f
                )
            )
            val streamingBody = object : RequestBody() {
                override fun contentType(): MediaType = OCTET_MEDIA_TYPE
                override fun contentLength(): Long = ggufFile.length()
                override fun writeTo(sink: BufferedSink) {
                    ggufFile.source().use { src -> sink.writeAll(src) }
                }
            }
            val uploadReq = Request.Builder()
                .url("$baseUrl/api/blobs/$shaRef")
                .post(streamingBody)
                .build()
            val uploadCall = uploadClient.newCall(uploadReq)
            onCallCreated?.invoke(uploadCall)
            try {
                uploadCall.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val err = resp.body?.string().orEmpty().take(200)
                        throw IllegalStateException("Falha ao enviar blob GGUF (HTTP ${resp.code}): ${err.ifBlank { resp.message }}")
                    }
                }
            } catch (e: CancellationException) {
                uploadCall.cancel()
                throw e
            }
        }

        // 2. Register model in Ollama via POST /api/create
        emit(
            OllamaPullProgress(
                modelTag = cleanTag,
                status = "Registrando modelo '$cleanTag' no Ollama…",
                completedBytes = ggufFile.length(),
                totalBytes = ggufFile.length(),
                progressFraction = 0.85f
            )
        )
        val filesObj = JSONObject().put(ggufFile.name, shaRef)
        val createPayload = JSONObject()
            .put("model", cleanTag)
            .put("files", filesObj)
            .put("stream", true)
            .toString()

        val createReq = Request.Builder()
            .url("$baseUrl/api/create")
            .post(createPayload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val createCall = uploadClient.newCall(createReq)
        onCallCreated?.invoke(createCall)
        var succeeded = false
        try {
            createCall.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty().take(220)
                    throw IllegalStateException("Falha ao criar modelo no Ollama (HTTP ${resp.code}): ${err.ifBlank { resp.message }}")
                }
                val stream = resp.body?.byteStream() ?: throw IllegalStateException("Resposta vazia de /api/create.")
                BufferedReader(InputStreamReader(stream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val obj = JSONObject(trimmed)
                            val err = obj.optString("error", "")
                            if (err.isNotBlank()) throw IllegalStateException(err)
                            val status = obj.optString("status", "Criando modelo…")
                            val done = status.equals("success", ignoreCase = true)
                            if (done) succeeded = true
                            emit(
                                OllamaPullProgress(
                                    modelTag = cleanTag,
                                    status = if (done) "Importado no Ollama!" else status,
                                    completedBytes = ggufFile.length(),
                                    totalBytes = ggufFile.length(),
                                    progressFraction = if (done) 1f else 0.92f,
                                    isDone = done
                                )
                            )
                        }
                        line = reader.readLine()
                    }
                }
            }
        } catch (e: CancellationException) {
            createCall.cancel()
            throw e
        }
        if (!succeeded) {
            throw IllegalStateException("Importação de '$cleanTag' não confirmou conclusão no servidor Ollama.")
        }
    }.flowOn(Dispatchers.IO)

    private fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read == -1) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Remove um modelo instalado do servidor Ollama (`DELETE /api/delete`).
     * Envia `model` e `name` para compatibilidade total entre versões do Ollama.
     */
    suspend fun deleteModel(rawBaseUrl: String, modelTag: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val cleanTag = modelTag.trim()
            val payload = JSONObject()
                .put("model", cleanTag)
                .put("name", cleanTag)
                .toString()
            val request = Request.Builder()
                .url("$baseUrl/api/delete")
                .delete(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            probeClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("Modelo '$cleanTag' apagado do Ollama.")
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

    companion object {
        fun stripInternalTagsForPreview(raw: String): String {
            return raw
                .substringBefore("[[ACTION")
                .substringBefore("[[PLUGIN")
                .trimEnd()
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
