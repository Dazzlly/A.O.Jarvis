package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Gemini direto pela API do Google com a chave do próprio usuário
 * (decisão do Lucas, ponto 10 — 2027-01-01). Sem Firebase no meio:
 * funciona com Firebase desligado. Modelo pelo nome do catálogo dinâmico
 * (ponto 4). Chave vai no header x-goog-api-key, nunca em log/URL.
 */
object GeminiDirectApiEngine {

    private const val TAG = "GeminiDirectApi"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun probe(apiKey: String, modelName: String): GeminiApiProbeResult {
        val startMs = System.currentTimeMillis()
        return try {
            val reply = generate(
                apiKey = apiKey,
                modelName = modelName,
                systemInstruction = null,
                contents = JSONArray().put(userContent("Responda apenas: OK")),
                temperature = 0f
            )
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (reply.isNotBlank()) {
                GeminiApiProbeResult(true, modelName, elapsed,
                    "Gemini (minha chave) conectado ($modelName · ${elapsed}ms): \"$reply\"")
            } else {
                GeminiApiProbeResult(false, modelName, elapsed,
                    "A API Gemini respondeu vazia para $modelName.")
            }
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            Log.w(TAG, "probe falhou: ${e.message}")
            GeminiApiProbeResult(false, modelName, elapsed, formatError(e, modelName))
        }
    }

    fun streamResponse(
        apiKey: String,
        modelName: String,
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null,
        attachedDocument: AttachedDocumentPayload? = null
    ): Flow<InferenceStreamEvent> = flow {
        val startMs = System.currentTimeMillis()
        try {
            val memoryBlock = if (memories.isNotEmpty()) {
                "\n\nMemórias locais do usuário (use como contexto persistente):\n" +
                    memories.take(15).joinToString("\n") { "- [${it.category}] ${it.key}: ${it.content}" }
            } else ""
            val baseInstruction = settings.systemPrompt.ifBlank {
                "Você é o A.O.Jarvis, um assistente pessoal inteligente em português do Brasil."
            }
            val contents = JSONArray()
            sanitizeHistory(history).forEach { (role, text) ->
                contents.put(JSONObject().put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", text))))
            }
            contents.put(currentUserContent(prompt, attachedBitmap, attachedDocument))

            val text = generate(
                apiKey = apiKey,
                modelName = modelName,
                systemInstruction = baseInstruction + selfAwarenessContext + memoryBlock,
                contents = contents,
                temperature = settings.temperature
            ).trim()
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (text.isEmpty()) {
                emit(InferenceStreamEvent.Error(
                    "O modelo Gemini retornou uma resposta vazia.",
                    EngineType.GEMINI, modelName, elapsedMs))
            } else {
                emit(InferenceStreamEvent.Chunk(text, EngineType.GEMINI, modelName))
                val approxTokens = (text.length / 4.0).coerceAtLeast(1.0)
                emit(InferenceStreamEvent.Completed(
                    text, EngineType.GEMINI, modelName, elapsedMs,
                    approxTokens / (elapsedMs / 1000.0)))
            }
        } catch (e: Exception) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            Log.w(TAG, "stream falhou: ${e.message}")
            emit(InferenceStreamEvent.Error(
                formatError(e, modelName), EngineType.GEMINI, modelName, elapsedMs))
        }
    }.flowOn(Dispatchers.IO)

    private fun generate(
        apiKey: String,
        modelName: String,
        systemInstruction: String?,
        contents: JSONArray,
        temperature: Float
    ): String {
        val body = JSONObject()
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", temperature.toDouble()))
        if (!systemInstruction.isNullOrBlank()) {
            body.put("systemInstruction", JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
        }
        val request = Request.Builder()
            .url("$BASE/$modelName:generateContent")
            .header("x-goog-api-key", apiKey.trim())
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMessage = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                error("HTTP ${response.code}${if (apiMessage.isNotBlank()) ": $apiMessage" else ""}")
            }
            return parseGenerateContentText(raw)
        }
    }

    /** Parser puro (testável): texto de candidates[0].content.parts[].text. */
    fun parseGenerateContentText(json: String): String {
        val candidates = JSONObject(json).optJSONArray("candidates") ?: return ""
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return buildString {
            for (i in 0 until parts.length()) {
                append(parts.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }

    private fun userContent(text: String): JSONObject = JSONObject()
        .put("role", "user")
        .put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun currentUserContent(
        prompt: String,
        bitmap: Bitmap?,
        document: AttachedDocumentPayload?
    ): JSONObject {
        val parts = JSONArray()
        val hasBitmap = bitmap != null && !bitmap.isRecycled
        if (hasBitmap && bitmap != null) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))))
        }
        val pdfBytes = document?.inlinePdfBytes
        if (document != null && document.isReady && pdfBytes != null && pdfBytes.isNotEmpty()) {
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "application/pdf")
                .put("data", Base64.encodeToString(pdfBytes, Base64.NO_WRAP))))
        }
        val combinedPrompt = buildString {
            if (hasBitmap) {
                append("[IMAGEM DA TELA DO USUÁRIO COMPARTILHADA EM TEMPO REAL]\n")
                append("Analise atentamente o conteúdo visível na tela anexada.\n\n")
            }
            if (document != null && document.isReady && pdfBytes == null) {
                append("[DOCUMENTO ANEXADO: ${document.displayName} (${document.kind.label})]\n")
                append(document.extractedText.take(26_000))
                append("\n\n")
            }
            append(prompt)
        }
        parts.put(JSONObject().put("text", combinedPrompt))
        return JSONObject().put("role", "user").put("parts", parts)
    }

    private fun sanitizeHistory(history: List<ConversationTurn>): List<Pair<String, String>> {
        val merged = mutableListOf<Pair<String, String>>()
        for (turn in history) {
            val text = turn.content.trim()
            if (text.isEmpty()) continue
            val role = if (turn.role == "user") "user" else "model"
            when {
                merged.isEmpty() -> if (role == "user") merged.add(role to text)
                merged.last().first == role ->
                    merged[merged.lastIndex] = role to "${merged.last().second}\n$text"
                else -> merged.add(role to text)
            }
        }
        while (merged.isNotEmpty() && merged.last().first != "model") {
            merged.removeAt(merged.lastIndex)
        }
        val trimmed = if (merged.size > 12) merged.takeLast(12).toMutableList() else merged
        while (trimmed.isNotEmpty() && trimmed.first().first != "user") trimmed.removeAt(0)
        return trimmed
    }

    private fun formatError(error: Throwable, modelName: String): String {
        val raw = error.message ?: error.javaClass.simpleName
        return when {
            raw.contains("400") && raw.contains("API key", ignoreCase = true) ->
                "Chave Gemini inválida (HTTP 400). Confira a chave em Configurações > Chave Gemini."
            raw.contains("403") ->
                "API Gemini bloqueou a chave (HTTP 403): $raw"
            raw.contains("404") ->
                "Modelo \"$modelName\" não encontrado na API do Google ($raw)."
            raw.contains("429") ->
                "Limite de cota da sua chave Gemini atingido ($raw)."
            else -> "Erro Gemini API (minha chave, $modelName): $raw"
        }
    }
}
