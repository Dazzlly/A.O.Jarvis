package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.cloud.CrashlyticsLogger
import com.example.cloud.FirebaseRuntimeConfig
import com.example.data.DEFAULT_GEMINI_MODEL
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.RetrievalConfig
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import kotlin.math.sqrt

private const val EI_TAG = "EverydayIntelligence"
private const val EI_PRIMARY_TIMEOUT_MS = 26_000L
private const val EI_FALLBACK_TIMEOUT_MS = 35_000L
private const val EI_LITE_MODEL = "gemini-2.5-flash-lite"

// --- 1. Grounded Google Maps & Local Places ---

data class GroundedPlaceLink(
    val title: String,
    val uri: String,
    val placeId: String = "",
    val isMapsPlace: Boolean = true
)

data class PlacesSearchResult(
    val isSuccess: Boolean,
    val query: String,
    val summaryText: String,
    val places: List<GroundedPlaceLink>,
    val usedDeviceGps: Boolean,
    val modelUsed: String,
    val latencyMs: Long,
    val errorMessage: String? = null
)

// --- 2. Autonomous Deep Research ---

data class DeepResearchSource(
    val title: String,
    val url: String,
    val snippet: String = ""
)

sealed interface DeepResearchUpdate {
    data class Progress(
        val stepIndex: Int,
        val totalSteps: Int,
        val stageLabel: String,
        val subQueries: List<String> = emptyList(),
        val sourcesFound: Int = 0
    ) : DeepResearchUpdate

    data class Completed(
        val topic: String,
        val reportMarkdown: String,
        val subQueries: List<String>,
        val sources: List<DeepResearchSource>,
        val modelUsed: String,
        val latencyMs: Long
    ) : DeepResearchUpdate

    data class Failed(val message: String) : DeepResearchUpdate
}

// --- 3. Sort, Score & Decide ---

data class DecisionCriterionScore(
    val name: String,
    val score: Int,
    val note: String
)

data class DecisionEvaluationResult(
    val isSuccess: Boolean,
    val verdict: String = "DEPENDE",
    val category: String = "Geral",
    val score: Int = 50,
    val confidencePercent: Int = 70,
    val summary: String = "",
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val criteria: List<DecisionCriterionScore> = emptyList(),
    val nextAction: String = "",
    val modelUsed: String = EI_LITE_MODEL,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

// --- 4. Smart Search & Match ---

data class SemanticCandidateItem(
    val id: String,
    val title: String,
    val body: String,
    val sourceLabel: String
)

data class SemanticMatchHit(
    val item: SemanticCandidateItem,
    val similarityPercent: Int,
    val matchReason: String
)

data class SemanticSearchResult(
    val query: String,
    val hits: List<SemanticMatchHit>,
    val usedAiRerank: Boolean,
    val latencyMs: Long,
    val note: String = ""
)

/**
 * Motor de Inteligência Cotidiana do A.O.Jarvis via Firebase AI Logic:
 * 1) Google Maps & Locais com Grounding real + GPS do aparelho
 * 2) Pesquisa Profunda Autônoma (planejamento → múltiplas buscas → leitura de páginas → síntese citada)
 * 3) Decidir, Classificar & Pontuar (JSON estruturado via Schema.obj)
 * 4) Busca Semântica & Similaridade (híbrido cosseno offline + reranking semântico Gemini)
 */
class EverydayIntelligenceEngine(
    private val appContext: Context,
    private val webResearchEngine: WebResearchEngine
) {

    // -------------------------------------------------------------------------
    // 1. GOOGLE MAPS & LOCAL PLACES GROUNDING
    // -------------------------------------------------------------------------

    suspend fun searchPlacesGrounded(
        query: String,
        preferredModel: String = DEFAULT_GEMINI_MODEL
    ): PlacesSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val startMs = System.currentTimeMillis()
        val primaryModel = com.example.data.normalizeSupportedGeminiModel(preferredModel)

        if (cleanQuery.isBlank()) {
            return@withContext PlacesSearchResult(
                isSuccess = false,
                query = "",
                summaryText = "",
                places = emptyList(),
                usedDeviceGps = false,
                modelUsed = primaryModel,
                latencyMs = 0L,
                errorMessage = "Digite o lugar, serviço ou rota que deseja procurar."
            )
        }
        if (!FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            return@withContext PlacesSearchResult(
                isSuccess = false,
                query = cleanQuery,
                summaryText = "",
                places = emptyList(),
                usedDeviceGps = false,
                modelUsed = primaryModel,
                latencyMs = 0L,
                errorMessage = "Firebase não inicializado neste APK. Importe google-services.json em Motores."
            )
        }

        val gps = readLastKnownLocationSafely()
        val latLng = gps?.let { LatLng(it.latitude, it.longitude) }
        val retrieval = RetrievalConfig.builder()
            .setLatLng(latLng)
            .setLanguageCode("pt-BR")
            .build()

        val prompt = buildString {
            append("O usuário procura locais ou informações geográficas no Google Maps:\n")
            append("\"$cleanQuery\"\n")
            if (gps != null) {
                append("Coordenadas atuais do dispositivo: lat=${gps.latitude}, lng=${gps.longitude}.\n")
            }
            append("Liste as melhores opções reais encontradas com endereço aproximado, destaque principal, horários/dicas úteis e orientação prática em português do Brasil.")
        }

        suspend fun runMapsAttempt(modelName: String, useMapsTool: Boolean, timeoutMs: Long): PlacesSearchResult {
            val thinking = if (modelName.contains("flash-lite", ignoreCase = true)) {
                ThinkingLevel.MINIMAL
            } else {
                ThinkingLevel.LOW
            }
            val toolsList = if (useMapsTool) {
                listOf(Tool.googleMaps(), Tool.googleSearch())
            } else {
                listOf(Tool.googleSearch())
            }
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    temperature = 0.2f
                    thinkingConfig = thinkingConfig { thinkingLevel = thinking }
                },
                tools = toolsList,
                toolConfig = if (useMapsTool) ToolConfig(retrievalConfig = retrieval) else null,
                systemInstruction = content {
                    text("Você é o guia local do A.O.Jarvis com Google Maps e Pesquisa Google. Priorize locais reais, endereços claros e respostas úteis em português do Brasil.")
                }
            )
            val response = withTimeout(timeoutMs) { model.generateContent(prompt) }
            val text = response.text.orEmpty().trim()
            val groundingChunks = response.candidates.firstOrNull()?.groundingMetadata?.groundingChunks.orEmpty()
            val extractedPlaces = groundingChunks.mapNotNull { chunk ->
                val mapChunk = chunk.maps
                val webChunk = chunk.web
                when {
                    mapChunk != null && !mapChunk.title.isNullOrBlank() -> GroundedPlaceLink(
                        title = mapChunk.title.orEmpty(),
                        uri = mapChunk.uri.orEmpty(),
                        placeId = mapChunk.placeId.orEmpty(),
                        isMapsPlace = true
                    )
                    webChunk != null && !webChunk.uri.isNullOrBlank() -> GroundedPlaceLink(
                        title = webChunk.title?.takeIf { it.isNotBlank() } ?: webChunk.domain.orEmpty(),
                        uri = webChunk.uri.orEmpty(),
                        isMapsPlace = false
                    )
                    else -> null
                }
            }.distinctBy { it.title.lowercase() + "|" + it.uri }

            return PlacesSearchResult(
                isSuccess = text.isNotBlank(),
                query = cleanQuery,
                summaryText = text,
                places = extractedPlaces,
                usedDeviceGps = gps != null,
                modelUsed = modelName,
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                errorMessage = if (text.isBlank()) "Nenhuma informação retornada para essa busca." else null
            )
        }

        return@withContext try {
            try {
                runMapsAttempt(primaryModel, useMapsTool = true, timeoutMs = EI_PRIMARY_TIMEOUT_MS)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                runMapsAttempt(EI_LITE_MODEL, useMapsTool = false, timeoutMs = EI_FALLBACK_TIMEOUT_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(EI_TAG, "Maps grounding attempt fallback (${e.message}), retrying with Search Grounding")
                runMapsAttempt(primaryModel, useMapsTool = false, timeoutMs = EI_PRIMARY_TIMEOUT_MS)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(EI_TAG, "Grounded places search failed", e)
            CrashlyticsLogger.recordNonFatal("EverydayIntelligence.Maps", e)
            PlacesSearchResult(
                isSuccess = false,
                query = cleanQuery,
                summaryText = "",
                places = emptyList(),
                usedDeviceGps = gps != null,
                modelUsed = primaryModel,
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                errorMessage = e.localizedMessage ?: "Não foi possível consultar o Google Maps agora."
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun readLastKnownLocationSafely(): Location? {
        val hasFine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null
        return runCatching {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = lm.getProviders(true)
            providers.mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
                .minByOrNull { it.accuracy }
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // 2. AUTONOMOUS MULTI-STEP DEEP RESEARCH
    // -------------------------------------------------------------------------

    fun runDeepResearch(
        topic: String,
        preferredModel: String = DEFAULT_GEMINI_MODEL
    ): Flow<DeepResearchUpdate> = flow {
        val cleanTopic = topic.trim()
        val startMs = System.currentTimeMillis()
        if (cleanTopic.length < 3) {
            emit(DeepResearchUpdate.Failed("Informe um tema ou pergunta mais detalhada para a Pesquisa Profunda."))
            return@flow
        }
        if (!FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            emit(DeepResearchUpdate.Failed("Firebase não inicializado neste APK. Importe google-services.json em Motores."))
            return@flow
        }

        val primaryModel = com.example.data.normalizeSupportedGeminiModel(preferredModel)
        try {
            // STEP 1: Plan targeted sub-queries with fast structured output
            emit(DeepResearchUpdate.Progress(1, 4, "Planejando consultas de pesquisa…"))
            val plannedQueries = planResearchQueries(cleanTopic).ifEmpty { listOf(cleanTopic) }

            // STEP 2: Execute multi-query web search via WebResearchEngine
            val allItems = linkedMapOf<String, WebSearchItem>()
            plannedQueries.forEachIndexed { idx, q ->
                emit(
                    DeepResearchUpdate.Progress(
                        stepIndex = 2,
                        totalSteps = 4,
                        stageLabel = "Pesquisando na web (${idx + 1}/${plannedQueries.size}): $q",
                        subQueries = plannedQueries,
                        sourcesFound = allItems.size
                    )
                )
                val searchRes = webResearchEngine.searchWeb(q, maxResults = 4)
                searchRes.items.forEach { item ->
                    if (item.url.isNotBlank() && !allItems.containsKey(item.url)) {
                        allItems[item.url] = item
                    }
                }
            }

            // STEP 3: Fetch full text of top 3 unique pages for deep evidence
            val topUrls = allItems.values.take(3)
            val fetchedPages = mutableListOf<WebPageFetchResult>()
            topUrls.forEachIndexed { idx, item ->
                emit(
                    DeepResearchUpdate.Progress(
                        stepIndex = 3,
                        totalSteps = 4,
                        stageLabel = "Lendo fonte (${idx + 1}/${topUrls.size}): ${item.title.take(42)}",
                        subQueries = plannedQueries,
                        sourcesFound = allItems.size
                    )
                )
                val page = webResearchEngine.fetchWebPageText(item.url)
                if (page.isSuccess) {
                    fetchedPages.add(page)
                }
            }

            // STEP 4: Synthesize cited executive report with Gemini (modelo da API) + Google Search Grounding
            emit(
                DeepResearchUpdate.Progress(
                    stepIndex = 4,
                    totalSteps = 4,
                    stageLabel = "Sintetizando relatório completo com citações…",
                    subQueries = plannedQueries,
                    sourcesFound = allItems.size
                )
            )

            val evidenceBlock = buildString {
                append("Tema central da Pesquisa Profunda: $cleanTopic\n")
                append("Subconsultas investigadas: ${plannedQueries.joinToString(" | ")}\n\n")
                if (allItems.isNotEmpty()) {
                    append("=== RESULTADOS ENCONTRADOS NA WEB ===\n")
                    allItems.values.take(10).forEachIndexed { i, item ->
                        append("[${i + 1}] ${item.title} (${item.url})\n")
                        if (item.snippet.isNotBlank()) append("Resumo: ${item.snippet}\n")
                    }
                    append("\n")
                }
                if (fetchedPages.isNotEmpty()) {
                    append("=== CONTEÚDO INTEGRAL LIDO DAS PRINCIPAIS FONTES ===\n")
                    fetchedPages.forEachIndexed { i, page ->
                        append("Fonte Lida ${i + 1}: ${page.title} (${page.url})\n")
                        append(page.contentText.take(2_800))
                        append("\n\n")
                    }
                }
                append(
                    "Crie um relatório aprofundado, bem estruturado e confiável em português do Brasil com:\n" +
                        "1. Resumo Executivo\n" +
                        "2. Principais Descobertas & Dados (com referências [1], [2]...)\n" +
                        "3. Comparativo / Perspectivas ou Riscos\n" +
                        "4. Conclusão Prática\n"
                )
            }

            var usedModel = primaryModel
            val sourcesList = allItems.values.map { DeepResearchSource(it.title, it.url, it.snippet) }.toMutableList()

            suspend fun synthesize(modelName: String, useGoogleSearch: Boolean, timeoutMs: Long): String {
                val thinking = if (modelName.contains("flash-lite", ignoreCase = true)) {
                    ThinkingLevel.MINIMAL
                } else {
                    ThinkingLevel.LOW
                }
                val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        temperature = 0.3f
                        thinkingConfig = thinkingConfig { thinkingLevel = thinking }
                    },
                    tools = if (useGoogleSearch) listOf(Tool.googleSearch()) else null,
                    systemInstruction = content {
                        text("Você é o agente de Pesquisa Profunda do A.O.Jarvis. Sintetize múltiplas fontes com rigor factual, clareza e citações em português do Brasil.")
                    }
                )
                val resp = withTimeout(timeoutMs) { model.generateContent(evidenceBlock) }
                resp.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { chunk ->
                    val w = chunk.web
                    if (w != null && !w.uri.isNullOrBlank() && sourcesList.none { it.url == w.uri }) {
                        sourcesList.add(
                            DeepResearchSource(
                                title = w.title?.takeIf { it.isNotBlank() } ?: w.domain.orEmpty(),
                                url = w.uri.orEmpty()
                            )
                        )
                    }
                }
                return resp.text.orEmpty().trim()
            }

            val report = try {
                synthesize(primaryModel, useGoogleSearch = true, timeoutMs = 34_000L)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                usedModel = EI_LITE_MODEL
                synthesize(EI_LITE_MODEL, useGoogleSearch = false, timeoutMs = EI_FALLBACK_TIMEOUT_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(EI_TAG, "DeepResearch primary synth fallback: ${e.message}")
                usedModel = EI_LITE_MODEL
                synthesize(EI_LITE_MODEL, useGoogleSearch = false, timeoutMs = EI_FALLBACK_TIMEOUT_MS)
            }

            if (report.isBlank()) {
                emit(DeepResearchUpdate.Failed("A síntese da pesquisa retornou vazia. Tente reformular o tema."))
            } else {
                emit(
                    DeepResearchUpdate.Completed(
                        topic = cleanTopic,
                        reportMarkdown = report,
                        subQueries = plannedQueries,
                        sources = sourcesList.take(12),
                        modelUsed = usedModel,
                        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(EI_TAG, "Deep research failed", e)
            CrashlyticsLogger.recordNonFatal("EverydayIntelligence.DeepResearch", e)
            emit(DeepResearchUpdate.Failed(e.localizedMessage ?: "Falha na pesquisa profunda."))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun planResearchQueries(topic: String): List<String> = runCatching {
        val schema = Schema.obj(
            properties = mapOf(
                "queries" to Schema.array(
                    Schema.string("Consulta curta e específica para pesquisar na web")
                )
            )
        )
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = EI_LITE_MODEL,
            generationConfig = generationConfig {
                temperature = 0.2f
                maxOutputTokens = 512
                responseMimeType = "application/json"
                responseSchema = schema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
        val resp = withTimeout(12_000L) {
            model.generateContent(
                "Gere exatamente 3 consultas curtas e complementares em português para investigar profundamente o tema: \"$topic\"."
            )
        }
        val root = Json.parseToJsonElement(resp.text.orEmpty().trim()).jsonObject
        val arr = root["queries"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { q -> q.isNotBlank() } }
            .take(3)
    }.getOrDefault(listOf(topic))

    // -------------------------------------------------------------------------
    // 3. SORT, SCORE & DECIDE (STRUCTURED JSON RUBRIC)
    // -------------------------------------------------------------------------

    suspend fun evaluateDecision(
        scenario: String,
        criteriaHint: String = "",
        useDeepModel: Boolean = false
    ): DecisionEvaluationResult = withContext(Dispatchers.IO) {
        val cleanScenario = scenario.trim()
        val startMs = System.currentTimeMillis()
        if (cleanScenario.length < 4) {
            return@withContext DecisionEvaluationResult(
                isSuccess = false,
                errorMessage = "Descreva a decisão, item ou situação que deseja avaliar e pontuar."
            )
        }
        if (!FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            return@withContext DecisionEvaluationResult(
                isSuccess = false,
                errorMessage = "Firebase não inicializado neste APK. Importe google-services.json em Motores."
            )
        }

        val targetModel = if (useDeepModel) DEFAULT_GEMINI_MODEL else EI_LITE_MODEL
        val schema = Schema.obj(
            properties = mapOf(
                "verdict" to Schema.enumeration(listOf("SIM", "NÃO", "DEPENDE"), "Veredito objetivo"),
                "category" to Schema.string("Categoria curta (ex: Finanças, Carreira, Compra, Produtividade, Saúde)"),
                "score" to Schema.integer("Pontuação geral de 0 a 100"),
                "confidencePercent" to Schema.integer("Confiança da análise de 0 a 100"),
                "summary" to Schema.string("Resumo direto da decisão em 2 a 3 frases"),
                "pros" to Schema.array(Schema.string("Ponto positivo objetivo")),
                "cons" to Schema.array(Schema.string("Risco ou ponto negativo objetivo")),
                "criteria" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string("Nome do critério avaliado"),
                            "score" to Schema.integer("Nota de 0 a 100"),
                            "note" to Schema.string("Justificativa curta")
                        )
                    )
                ),
                "nextAction" to Schema.string("Próximo passo prático recomendado")
            )
        )

        suspend fun runStructured(modelName: String, timeoutMs: Long): String {
            val thinking = if (modelName.contains("flash-lite", ignoreCase = true)) {
                ThinkingLevel.MINIMAL
            } else {
                ThinkingLevel.LOW
            }
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    temperature = 0.2f
                    maxOutputTokens = 4096
                    responseMimeType = "application/json"
                    responseSchema = schema
                    thinkingConfig = thinkingConfig { thinkingLevel = thinking }
                },
                systemInstruction = content {
                    text("Você é o motor de triagem, classificação e pontuação de decisões do A.O.Jarvis. Avalie de forma imparcial, lógica e prática em português do Brasil.")
                }
            )
            val prompt = buildString {
                append("Avalie, classifique e pontue o seguinte cenário ou escolha:\n")
                append(cleanScenario)
                if (criteriaHint.isNotBlank()) {
                    append("\n\nCritérios prioritários do usuário: ${criteriaHint.trim()}")
                }
            }
            val buffer = StringBuilder()
            withTimeout(timeoutMs) {
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
            }
            return buffer.toString().trim()
        }

        var usedModel = targetModel
        try {
            val rawJson = try {
                runStructured(targetModel, EI_PRIMARY_TIMEOUT_MS)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                usedModel = EI_LITE_MODEL
                runStructured(EI_LITE_MODEL, EI_FALLBACK_TIMEOUT_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (targetModel != EI_LITE_MODEL) {
                    usedModel = EI_LITE_MODEL
                    runStructured(EI_LITE_MODEL, EI_FALLBACK_TIMEOUT_MS)
                } else {
                    throw e
                }
            }

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            EverydayIntelligenceParser.parseDecisionJson(rawJson, usedModel, elapsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            Log.e(EI_TAG, "Decision evaluation failed", e)
            CrashlyticsLogger.recordNonFatal("EverydayIntelligence.Decision", e)
            DecisionEvaluationResult(
                isSuccess = false,
                modelUsed = usedModel,
                latencyMs = elapsed,
                errorMessage = e.localizedMessage ?: "Não foi possível pontuar esta decisão."
            )
        }
    }

    // -------------------------------------------------------------------------
    // 4. SMART SEARCH & SEMANTIC MATCHING
    // -------------------------------------------------------------------------

    suspend fun smartSearchAndMatch(
        query: String,
        candidates: List<SemanticCandidateItem>,
        maxResults: Int = 8
    ): SemanticSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val startMs = System.currentTimeMillis()
        if (cleanQuery.isBlank() || candidates.isEmpty()) {
            return@withContext SemanticSearchResult(
                query = cleanQuery,
                hits = emptyList(),
                usedAiRerank = false,
                latencyMs = 0L,
                note = if (candidates.isEmpty()) "Nenhum item disponível para pesquisar nesta fonte." else "Digite o que deseja encontrar."
            )
        }

        // Phase 1: Fast local semantic/lexical vector pre-ranking (always works offline)
        val localRanked = SemanticMatchHelper.rankLocally(cleanQuery, candidates, maxResults = 16)
        val poolForAi = if (localRanked.size >= 4) {
            localRanked.map { it.item }
        } else {
            candidates.take(16)
        }

        // Phase 2: Gemini semantic rerank + similarity percentage when Firebase is available
        if (FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            val aiResult = runCatching {
                val schema = Schema.obj(
                    properties = mapOf(
                        "matches" to Schema.array(
                            Schema.obj(
                                properties = mapOf(
                                    "id" to Schema.string("ID exato do candidato"),
                                    "similarityPercent" to Schema.integer("Similaridade semântica de 0 a 100"),
                                    "reason" to Schema.string("Motivo curto da correspondência em português")
                                )
                            )
                        )
                    )
                )
                val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = EI_LITE_MODEL,
                    generationConfig = generationConfig {
                        temperature = 0.1f
                        maxOutputTokens = 2048
                        responseMimeType = "application/json"
                        responseSchema = schema
                        thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                    }
                )
                val candidatesBlock = buildString {
                    append("Consulta do usuário: \"$cleanQuery\"\n\n")
                    append("Classifique por similaridade semântica (incluindo sinônimos e intenção) os itens abaixo e retorne apenas os relevantes (score >= 20):\n")
                    poolForAi.forEach { item ->
                        append("- id=${item.id} | [${item.sourceLabel}] ${item.title}: ${item.body.take(260)}\n")
                    }
                }
                val resp = withTimeout(16_000L) { model.generateContent(candidatesBlock) }
                EverydayIntelligenceParser.parseSemanticRerankJson(
                    rawJson = resp.text.orEmpty(),
                    candidatesById = poolForAi.associateBy { it.id },
                    maxResults = maxResults
                )
            }.getOrNull()

            if (!aiResult.isNullOrEmpty()) {
                return@withContext SemanticSearchResult(
                    query = cleanQuery,
                    hits = aiResult,
                    usedAiRerank = true,
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    note = "Ranqueado semanticamente via Gemini ($EI_LITE_MODEL)"
                )
            }
        }

        SemanticSearchResult(
            query = cleanQuery,
            hits = localRanked.take(maxResults),
            usedAiRerank = false,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            note = "Ranqueamento local por similaridade vetorial (offline)"
        )
    }
}

/**
 * Pure Kotlin helpers for structured JSON parsing and local cosine/bigram similarity ranking.
 */
object EverydayIntelligenceParser {

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseDecisionJson(
        rawJson: String,
        modelUsed: String,
        latencyMs: Long
    ): DecisionEvaluationResult {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return runCatching {
            val obj = lenientJson.parseToJsonElement(cleaned).jsonObject
            val verdict = obj.optString("verdict", "DEPENDE").uppercase().let {
                when {
                    it.startsWith("SIM") || it == "YES" -> "SIM"
                    it.startsWith("NÃO") || it.startsWith("NAO") || it == "NO" -> "NÃO"
                    else -> "DEPENDE"
                }
            }
            val pros = (obj["pros"] as? JsonArray).toStringList()
            val cons = (obj["cons"] as? JsonArray).toStringList()
            val criteriaArr = (obj["criteria"] as? JsonArray) ?: JsonArray(emptyList())
            val criteria = buildList {
                for (elem in criteriaArr) {
                    val item = elem as? JsonObject ?: continue
                    val name = item.optString("name", "").trim()
                    if (name.isNotBlank()) {
                        add(
                            DecisionCriterionScore(
                                name = name,
                                score = item.optInt("score", 50).coerceIn(0, 100),
                                note = item.optString("note", "").trim()
                            )
                        )
                    }
                }
            }
            DecisionEvaluationResult(
                isSuccess = true,
                verdict = verdict,
                category = obj.optString("category", "Geral").ifBlank { "Geral" },
                score = obj.optInt("score", 50).coerceIn(0, 100),
                confidencePercent = obj.optInt("confidencePercent", 75).coerceIn(0, 100),
                summary = obj.optString("summary", "").trim(),
                pros = pros,
                cons = cons,
                criteria = criteria,
                nextAction = obj.optString("nextAction", "").trim(),
                modelUsed = modelUsed,
                latencyMs = latencyMs
            )
        }.getOrElse { err ->
            DecisionEvaluationResult(
                isSuccess = false,
                modelUsed = modelUsed,
                latencyMs = latencyMs,
                errorMessage = "Não foi possível interpretar o JSON estruturado: ${err.localizedMessage}"
            )
        }
    }

    fun parseSemanticRerankJson(
        rawJson: String,
        candidatesById: Map<String, SemanticCandidateItem>,
        maxResults: Int
    ): List<SemanticMatchHit> {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = lenientJson.parseToJsonElement(cleaned).jsonObject
        val arr = (obj["matches"] as? JsonArray) ?: return emptyList()
        return buildList {
            for (elem in arr) {
                val m = elem as? JsonObject ?: continue
                val id = m.optString("id", "").trim()
                val item = candidatesById[id] ?: continue
                val pct = m.optInt("similarityPercent", 0).coerceIn(0, 100)
                if (pct >= 15) {
                    add(
                        SemanticMatchHit(
                            item = item,
                            similarityPercent = pct,
                            matchReason = m.optString("reason", "Alta relevância semântica").trim()
                        )
                    )
                }
            }
        }.sortedByDescending { it.similarityPercent }.take(maxResults)
    }

    private fun JsonObject.optString(key: String, default: String): String {
        return runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: default
    }

    private fun JsonObject.optInt(key: String, default: Int): Int {
        return runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull() ?: default
    }

    private fun JsonArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return mapNotNull { elem ->
            runCatching { elem.jsonPrimitive.contentOrNull?.trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        }
    }
}

object SemanticMatchHelper {

    fun normalizeTokens(text: String): List<String> {
        val noAccents = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return Regex("[a-z0-9]{2,}")
            .findAll(noAccents)
            .map { it.value }
            .toList()
    }

    fun computeSimilarityPercent(query: String, candidateText: String): Int {
        val qTokens = normalizeTokens(query)
        val cTokens = normalizeTokens(candidateText)
        if (qTokens.isEmpty() || cTokens.isEmpty()) return 0

        val qFreq = qTokens.groupingBy { it }.eachCount()
        val cFreq = cTokens.groupingBy { it }.eachCount()

        var dot = 0.0
        var qNorm = 0.0
        var cNorm = 0.0
        qFreq.forEach { (term, count) ->
            qNorm += count * count
            val cCount = cFreq[term] ?: 0
            if (cCount > 0) {
                dot += count * cCount
            } else {
                // Partial prefix stem credit for Portuguese inflections (e.g. "bateria"/"baterias", "compra"/"comprar")
                val stem = term.take(4)
                if (stem.length >= 4 && cFreq.keys.any { it.startsWith(stem) }) {
                    dot += count * 0.55
                }
            }
        }
        cFreq.values.forEach { cNorm += it * it }
        if (qNorm <= 0.0 || cNorm <= 0.0) return 0

        val cosine = (dot / (sqrt(qNorm) * sqrt(cNorm))).coerceIn(0.0, 1.0)
        val queryNorm = normalizeTokens(query).joinToString(" ")
        val candNorm = normalizeTokens(candidateText).joinToString(" ")
        val phraseBoost = if (queryNorm.length >= 4 && candNorm.contains(queryNorm)) 0.28 else 0.0
        return (((cosine + phraseBoost).coerceIn(0.0, 1.0)) * 100.0).toInt()
    }

    fun rankLocally(
        query: String,
        candidates: List<SemanticCandidateItem>,
        maxResults: Int = 10
    ): List<SemanticMatchHit> {
        return candidates.mapNotNull { item ->
            val combined = "${item.title} ${item.body}"
            val score = computeSimilarityPercent(query, combined)
            if (score <= 0) null
            else SemanticMatchHit(
                item = item,
                similarityPercent = score,
                matchReason = when {
                    score >= 75 -> "Correspondência muito forte"
                    score >= 45 -> "Alta afinidade de termos e contexto"
                    else -> "Correspondência parcial encontrada"
                }
            )
        }.sortedByDescending { it.similarityPercent }.take(maxResults)
    }
}
