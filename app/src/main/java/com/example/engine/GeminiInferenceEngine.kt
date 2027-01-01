package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.cloud.CrashlyticsLogger
import com.example.cloud.FirebaseRuntimeConfig
import com.example.cloud.GeminiAccess
import com.example.cloud.GeminiRoute
import com.example.data.DEFAULT_GEMINI_MODEL
import com.example.data.JarvisSettings
import com.example.data.MemoryEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.RetrievalConfig
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiInferenceEngine"
private const val PRIMARY_TIMEOUT_MS = 26_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val FALLBACK_GEMINI_MODEL = "gemini-2.5-flash-lite"

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val MAPS_INTENT_KEYWORDS = listOf(
    "perto de mim",
    "próximo de mim",
    "proximo de mim",
    "onde fica",
    "endereço de",
    "endereco de",
    "restaurante",
    "cafeteria",
    "farmácia",
    "farmacia",
    "hospital",
    "posto de gasolina",
    "hotel",
    "mercado",
    "padaria",
    "rota para",
    "como chegar",
    "google maps",
    "no mapa",
    "lugares para"
)

data class GeminiApiProbeResult(
    val isSuccess: Boolean,
    val modelName: String,
    val latencyMs: Long,
    val message: String,
    val checkedAt: Long = System.currentTimeMillis()
)

class GeminiInferenceEngine(private val appContext: Context? = null) {

    private fun ensureFirebaseReady(): String? {
        val ctx = appContext ?: return null
        return if (FirebaseRuntimeConfig.ensureFirebaseInitialized(ctx)) {
            null
        } else {
            "Firebase não está inicializado neste APK. Abra Configurações > Conta Firebase e importe seu google-services.json."
        }
    }

    private fun resolveThinkingLevel(modelName: String): ThinkingLevel {
        val lower = modelName.lowercase()
        return if (lower.contains("flash-lite")) {
            ThinkingLevel.MINIMAL
        } else {
            // gemini-2.5-flash, gemini-2.5-flash and gemini-2.5-pro require LOW or higher (MINIMAL throws HTTP 400)
            ThinkingLevel.LOW
        }
    }

    private fun shouldEnableMapsGrounding(prompt: String): Boolean {
        val lower = prompt.lowercase()
        return MAPS_INTENT_KEYWORDS.any { lower.contains(it) }
    }

    @SuppressLint("MissingPermission")
    private fun readDeviceLatLngSafely(): LatLng? {
        val ctx = appContext ?: return null
        val hasFine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null
        return runCatching {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val best: Location = lm.getProviders(true)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .minByOrNull { it.accuracy } ?: return null
            LatLng(best.latitude, best.longitude)
        }.getOrNull()
    }

    private fun buildModel(
        modelName: String,
        settings: JarvisSettings,
        memories: List<MemoryEntity>,
        selfAwarenessContext: String,
        enableGoogleSearch: Boolean,
        enableGoogleMaps: Boolean
    ): GenerativeModel {
        val memoryBlock = if (memories.isNotEmpty()) {
            buildString {
                append("\n\nMemórias locais do usuário (use como contexto persistente):\n")
                memories.take(15).forEach { mem ->
                    append("- [${mem.category}] ${mem.key}: ${mem.content}\n")
                }
            }
        } else ""

        val baseInstruction = settings.systemPrompt.ifBlank {
            "Você é o A.O.Jarvis, um assistente pessoal inteligente em português do Brasil."
        }
        val fullInstruction = baseInstruction + selfAwarenessContext + memoryBlock

        val toolsList = buildList {
            if (enableGoogleSearch) add(Tool.googleSearch())
            if (enableGoogleMaps) add(Tool.googleMaps())
        }.takeIf { it.isNotEmpty() }

        val toolConfig = if (enableGoogleMaps) {
            ToolConfig(
                retrievalConfig = RetrievalConfig.builder()
                    .setLatLng(readDeviceLatLngSafely())
                    .setLanguageCode("pt-BR")
                    .build()
            )
        } else {
            null
        }

        val level = resolveThinkingLevel(modelName)
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = settings.temperature
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = toolsList,
            toolConfig = toolConfig,
            systemInstruction = content { text(fullInstruction) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    /**
     * Testa a conectividade real com o Gemini via Firebase AI Logic (incluindo App Check).
     */
    suspend fun probeConnectivity(modelNameOverride: String = DEFAULT_GEMINI_MODEL): GeminiApiProbeResult {
        val modelName = com.example.data.normalizeSupportedGeminiModel(modelNameOverride)
        // Ponto 10: via escolhida pelo usuário (chave própria ou Firebase).
        appContext?.let { ctx ->
            when (GeminiAccess.resolveRoute(ctx)) {
                GeminiRoute.OWN_API_KEY ->
                    return GeminiDirectApiEngine.probe(GeminiAccess.ownApiKey(ctx).orEmpty(), modelName)
                GeminiRoute.UNAVAILABLE ->
                    return GeminiApiProbeResult(false, modelName, 0L, GeminiAccess.unavailableMessage())
                GeminiRoute.FIREBASE -> Unit
            }
        }
        val startMs = System.currentTimeMillis()
        val initError = ensureFirebaseReady()
        if (initError != null) {
            return GeminiApiProbeResult(
                isSuccess = false,
                modelName = modelName,
                latencyMs = 0L,
                message = initError
            )
        }

        return try {
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = resolveThinkingLevel(modelName)
                    }
                }
            )
            val response = withTimeout(25_000L) {
                model.generateContent("Responda apenas: OK")
            }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val reply = response.text.orEmpty().trim()
            if (reply.isNotBlank()) {
                GeminiApiProbeResult(
                    isSuccess = true,
                    modelName = modelName,
                    latencyMs = elapsed,
                    message = "Gemini API conectada ($modelName · ${elapsed}ms): \"$reply\""
                )
            } else {
                GeminiApiProbeResult(
                    isSuccess = false,
                    modelName = modelName,
                    latencyMs = elapsed,
                    message = "A API Gemini respondeu vazia para $modelName."
                )
            }
        } catch (e: TimeoutCancellationException) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            GeminiApiProbeResult(
                isSuccess = false,
                modelName = modelName,
                latencyMs = elapsed,
                message = "Tempo limite excedido (25s) ao testar a API Gemini."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            Log.e(TAG, "Gemini connectivity probe failed", e)
            CrashlyticsLogger.recordNonFatal(
                tag = "GeminiAPI.Probe",
                throwable = e,
                metadata = mapOf("model" to modelName)
            )
            GeminiApiProbeResult(
                isSuccess = false,
                modelName = modelName,
                latencyMs = elapsed,
                message = formatGeminiApiError(e, modelName)
            )
        }
    }

    /**
     * Sanitiza o histórico para a API do Gemini:
     * - Sempre inicia com turno "user"
     * - Alterna estritamente "user" -> "model" -> "user" -> "model"
     * - Nunca termina em "user" (pois o prompt atual será enviado logo em seguida)
     */
    private fun sanitizeChatHistory(history: List<ConversationTurn>): List<Content> {
        val merged = mutableListOf<Pair<String, String>>()
        for (turn in history) {
            val text = turn.content.trim()
            if (text.isEmpty()) continue
            val role = if (turn.role == "user") "user" else "model"
            if (merged.isEmpty()) {
                if (role == "user") {
                    merged.add(role to text)
                }
            } else {
                val last = merged.last()
                if (last.first == role) {
                    merged[merged.lastIndex] = role to "${last.second}\n$text"
                } else {
                    merged.add(role to text)
                }
            }
        }

        // History sent to startChat must end with a "model" turn so sendMessageStream(prompt) alternates cleanly
        while (merged.isNotEmpty() && merged.last().first != "model") {
            merged.removeAt(merged.lastIndex)
        }

        // Limit to 12 most recent turns while keeping leading role == "user"
        val trimmed = if (merged.size > 12) merged.takeLast(12).toMutableList() else merged
        while (trimmed.isNotEmpty() && trimmed.first().first != "user") {
            trimmed.removeAt(0)
        }

        return trimmed.map { (role, text) ->
            content(role = role) { text(text) }
        }
    }

    fun streamResponse(
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null,
        attachedDocument: AttachedDocumentPayload? = null,
        modelOverride: String? = null
    ): Flow<InferenceStreamEvent> {
        // Ponto 10: chave própria fala direto com a API do Google, sem Firebase.
        val ctx = appContext
        if (ctx != null) {
            val routeModel = com.example.data.normalizeSupportedGeminiModel(
                modelOverride?.takeIf { it.isNotBlank() } ?: settings.geminiModel
            )
            when (GeminiAccess.resolveRoute(ctx)) {
                GeminiRoute.OWN_API_KEY -> return GeminiDirectApiEngine.streamResponse(
                    apiKey = GeminiAccess.ownApiKey(ctx).orEmpty(),
                    modelName = routeModel,
                    prompt = prompt,
                    history = history,
                    memories = memories,
                    settings = settings,
                    selfAwarenessContext = selfAwarenessContext,
                    attachedBitmap = attachedBitmap,
                    attachedDocument = attachedDocument
                )
                GeminiRoute.UNAVAILABLE -> return flow {
                    emit(InferenceStreamEvent.Error(
                        GeminiAccess.unavailableMessage(), EngineType.GEMINI, routeModel, 0L))
                }
                GeminiRoute.FIREBASE -> Unit
            }
        }
        return streamViaFirebase(prompt, history, memories, settings,
            selfAwarenessContext, attachedBitmap, attachedDocument, modelOverride)
    }

    private fun streamViaFirebase(
        prompt: String,
        history: List<ConversationTurn>,
        memories: List<MemoryEntity>,
        settings: JarvisSettings,
        selfAwarenessContext: String = "",
        attachedBitmap: Bitmap? = null,
        attachedDocument: AttachedDocumentPayload? = null,
        modelOverride: String? = null
    ): Flow<InferenceStreamEvent> = flow {
        val startMs = System.currentTimeMillis()
        val primaryModelName = com.example.data.normalizeSupportedGeminiModel(
            modelOverride?.takeIf { it.isNotBlank() } ?: settings.geminiModel
        )
        var usedModelName = primaryModelName
        val accumulated = StringBuilder()
        val groundedSources = linkedMapOf<String, String>() // uri -> label

        val initError = ensureFirebaseReady()
        if (initError != null) {
            emit(
                InferenceStreamEvent.Error(
                    message = initError,
                    engineType = EngineType.GEMINI,
                    modelName = primaryModelName,
                    latencyMs = 0L
                )
            )
            return@flow
        }

        val chatHistory = sanitizeChatHistory(history)
        val wantMapsTool = attachedDocument == null && shouldEnableMapsGrounding(prompt)

        suspend fun runStreamAttempt(
            targetModel: String,
            timeoutMs: Long,
            useGoogleSearch: Boolean,
            useGoogleMaps: Boolean
        ) {
            accumulated.clear()
            groundedSources.clear()
            usedModelName = targetModel
            val model = buildModel(
                modelName = targetModel,
                settings = settings,
                memories = memories,
                selfAwarenessContext = selfAwarenessContext,
                enableGoogleSearch = useGoogleSearch,
                enableGoogleMaps = useGoogleMaps
            )
            withTimeout(timeoutMs) {
                val chat = model.startChat(history = chatHistory)
                val hasBitmap = attachedBitmap != null && !attachedBitmap.isRecycled
                val hasDoc = attachedDocument != null && attachedDocument.isReady

                val streamFlow = if (hasBitmap || hasDoc) {
                    chat.sendMessageStream(
                        content(role = "user") {
                            if (hasBitmap && attachedBitmap != null) {
                                image(attachedBitmap)
                            }
                            if (hasDoc && attachedDocument != null) {
                                val pdfBytes = attachedDocument.inlinePdfBytes
                                if (pdfBytes != null && pdfBytes.isNotEmpty()) {
                                    inlineData(pdfBytes, "application/pdf")
                                }
                            }
                            val combinedPrompt = buildString {
                                if (hasBitmap) {
                                    append("[IMAGEM DA TELA DO USUÁRIO COMPARTILHADA EM TEMPO REAL]\n")
                                    append("Analise atentamente o conteúdo visível na tela anexada (textos, apps, botões, imagens, erros ou contexto) para responder ao pedido do usuário.\n\n")
                                }
                                if (hasDoc && attachedDocument != null && attachedDocument.inlinePdfBytes == null) {
                                    append("[DOCUMENTO ANEXADO: ${attachedDocument.displayName} (${attachedDocument.kind.label})]\n")
                                    append(attachedDocument.extractedText.take(26_000))
                                    append("\n\n")
                                }
                                append(prompt)
                            }
                            text(combinedPrompt)
                        }
                    )
                } else {
                    chat.sendMessageStream(prompt)
                }

                streamFlow.collect { chunk ->
                    // Collect grounding citations from Google Search & Google Maps metadata
                    chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                        val web = gChunk.web
                        if (web != null && !web.uri.isNullOrBlank()) {
                            val title = web.title?.takeIf { it.isNotBlank() } ?: web.domain.orEmpty()
                            groundedSources[web.uri.orEmpty()] = title.ifBlank { web.uri.orEmpty() }
                        }
                        val maps = gChunk.maps
                        if (maps != null && !maps.uri.isNullOrBlank()) {
                            val title = maps.title?.takeIf { it.isNotBlank() } ?: "Google Maps"
                            groundedSources[maps.uri.orEmpty()] = "📍 $title"
                        }
                    }

                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        val visiblePreview = OllamaInferenceEngine.stripInternalTagsForPreview(accumulated.toString())
                        emit(
                            InferenceStreamEvent.Chunk(
                                accumulatedText = visiblePreview,
                                engineType = EngineType.GEMINI,
                                modelName = targetModel
                            )
                        )
                    }
                }
            }
        }

        try {
            var succeeded = false
            try {
                // Primary attempt with live Google Search (+ Google Maps when location/places intent detected)
                runStreamAttempt(
                    targetModel = primaryModelName,
                    timeoutMs = PRIMARY_TIMEOUT_MS,
                    useGoogleSearch = true,
                    useGoogleMaps = wantMapsTool
                )
                succeeded = true
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_GEMINI_MODEL", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msgLower = e.message.orEmpty().lowercase()
                val isToolUnsupported = msgLower.contains("google_search") ||
                    msgLower.contains("google_maps") ||
                    msgLower.contains("search grounding") ||
                    msgLower.contains("maps grounding") ||
                    (msgLower.contains("400") && msgLower.contains("tool"))
                if (isToolUnsupported && accumulated.isEmpty()) {
                    Log.w(TAG, "Grounding tool unsupported on $primaryModelName, retrying without grounding tools", e)
                    runStreamAttempt(
                        targetModel = primaryModelName,
                        timeoutMs = PRIMARY_TIMEOUT_MS,
                        useGoogleSearch = false,
                        useGoogleMaps = false
                    )
                    succeeded = true
                } else if (isTransientAiFailure(e) && !primaryModelName.equals(FALLBACK_GEMINI_MODEL, ignoreCase = true) && accumulated.isEmpty()) {
                    Log.w(TAG, "Transient Gemini error on $primaryModelName; failing over to $FALLBACK_GEMINI_MODEL", e)
                } else {
                    throw e
                }
            }

            if (!succeeded) {
                runStreamAttempt(
                    targetModel = FALLBACK_GEMINI_MODEL,
                    timeoutMs = FALLBACK_TIMEOUT_MS,
                    useGoogleSearch = false,
                    useGoogleMaps = false
                )
            }

            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val baseText = accumulated.toString().trim()
            val finalText = if (baseText.isNotEmpty() && groundedSources.isNotEmpty() && !baseText.contains("[[ACTION:")) {
                buildString {
                    append(baseText)
                    append("\n\nFontes verificadas:")
                    groundedSources.entries.take(4).forEach { (uri, label) ->
                        append("\n• $label — $uri")
                    }
                }
            } else {
                baseText
            }

            if (finalText.isNotEmpty()) {
                val approxTokens = (finalText.length / 4.0).coerceAtLeast(1.0)
                val tokPerSec = approxTokens / (elapsedMs / 1000.0)
                emit(
                    InferenceStreamEvent.Completed(
                        fullText = finalText,
                        engineType = EngineType.GEMINI,
                        modelName = usedModelName,
                        latencyMs = elapsedMs,
                        tokensPerSec = tokPerSec
                    )
                )
            } else {
                emit(
                    InferenceStreamEvent.Error(
                        message = "O modelo Gemini retornou uma resposta vazia.",
                        engineType = EngineType.GEMINI,
                        modelName = usedModelName,
                        latencyMs = elapsedMs
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.e(TAG, "Gemini streaming timed out", e)
            emit(
                InferenceStreamEvent.Error(
                    message = "Tempo limite excedido ao consultar o Gemini. Tente novamente.",
                    engineType = EngineType.GEMINI,
                    modelName = usedModelName,
                    latencyMs = elapsedMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.e(TAG, "Gemini streaming failed", e)
            CrashlyticsLogger.recordNonFatal(
                tag = "GeminiAPI.Stream",
                throwable = e,
                metadata = mapOf("model" to usedModelName)
            )
            emit(
                InferenceStreamEvent.Error(
                    message = formatGeminiApiError(e, usedModelName),
                    engineType = EngineType.GEMINI,
                    modelName = usedModelName,
                    latencyMs = elapsedMs
                )
            )
        }
    }

    private fun formatGeminiApiError(error: Throwable, modelName: String): String {
        val raw = error.localizedMessage ?: error.message ?: error.javaClass.simpleName
        val lower = raw.lowercase()
        val debugTokenHint = if (BuildConfig.DEBUG && appContext != null) {
            val token = FirebaseRuntimeConfig.getAppCheckDebugToken(appContext)
            if (!token.isNullOrBlank()) {
                " Em APK Debug, cadastre o App Check Debug Token (copiável em Motores > Diagnóstico Firebase) no Firebase Console."
            } else {
                " Em APK Debug, verifique o Firebase App Check no Firebase Console."
            }
        } else {
            ""
        }

        return when {
            lower.contains("default firebaseapp is not initialized") ->
                "Firebase não inicializado. Importe google-services.json na aba Motores."
            lower.contains("app check") || lower.contains("403") || lower.contains("attestation") ->
                "API Gemini bloqueada (HTTP 403 / App Check): $raw.$debugTokenHint"
            lower.contains("api has not been used") || lower.contains("firebasevertexai") || lower.contains("generative language") ->
                "Firebase AI Logic (Gemini Developer API) não está habilitado no projeto Firebase atual. Ative Firebase AI Logic no Firebase Console ($raw)."
            lower.contains("404") || lower.contains("not found") ->
                "Modelo \"$modelName\" não encontrado no backend Firebase AI Logic ($raw)."
            lower.contains("429") || lower.contains("quota") || lower.contains("resource_exhausted") ->
                "Limite de cota da API Gemini atingido no projeto Firebase ($raw)."
            else ->
                "Erro Gemini API ($modelName): $raw"
        }
    }
}
