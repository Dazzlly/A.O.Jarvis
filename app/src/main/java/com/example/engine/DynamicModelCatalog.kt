package com.example.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Catálogo dinâmico de modelos (decisão do Lucas, ponto 4 — 2026-12-31).
 *
 * Como no Copilot/VS Code: os nomes dos modelos vêm da API do provedor,
 * usando a chave que o usuário cadastrou — nunca de uma lista inventada.
 * Atualiza ao abrir o app e ao abrir o seletor de modelo, com cache local.
 * Sem chave ou offline, cai para uma lista embutida mínima de modelos reais
 * (fallback honesto, marcado como tal na UI).
 *
 * Regra (.ai-crules): modelo só é chamado pelo nome retornado pela API
 * do provedor (ou pelo fallback mínimo documentado).
 */
object DynamicModelCatalog {

    private const val TAG = "DynamicModelCatalog"
    private const val PREFS = "jarvis_dynamic_model_catalog"
    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L // 6h

    /** Fallback mínimo de modelos reais, usado só sem chave/offline. */
    val GEMINI_FALLBACK_MODELS = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.5-pro"
    )

    data class CatalogResult(
        val models: List<String>,
        val fromApi: Boolean,
        val fetchedAt: Long
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // ------------------------------------------------------------------ cache

    private fun readCache(context: Context, key: String): CatalogResult? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("models_$key", null) ?: return null
        val fetchedAt = prefs.getLong("fetched_$key", 0L)
        val models = runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        if (models.isEmpty()) return null
        return CatalogResult(models, fromApi = true, fetchedAt = fetchedAt)
    }

    private fun writeCache(context: Context, key: String, models: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("models_$key", JSONArray(models).toString())
            .putLong("fetched_$key", System.currentTimeMillis())
            .apply()
    }

    fun cachedModels(context: Context, key: String): CatalogResult? = readCache(context, key)

    private fun isFresh(result: CatalogResult?): Boolean =
        result != null && System.currentTimeMillis() - result.fetchedAt < CACHE_TTL_MS

    // ------------------------------------------------------------------ Gemini

    /**
     * Lista modelos reais da Gemini API: GET /v1beta/models com a chave do
     * usuário. Filtra os que suportam generateContent.
     */
    suspend fun refreshGeminiModels(
        context: Context,
        apiKey: String?,
        force: Boolean = false
    ): CatalogResult = withContext(Dispatchers.IO) {
        val cached = readCache(context, "gemini")
        if (!force && isFresh(cached)) return@withContext cached!!
        if (apiKey.isNullOrBlank()) {
            return@withContext cached
                ?: CatalogResult(GEMINI_FALLBACK_MODELS, fromApi = false, fetchedAt = 0L)
        }
        runCatching {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
                .header("x-goog-api-key", apiKey.trim())
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Gemini models HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                val models = parseGeminiModels(body)
                if (models.isEmpty()) error("Gemini models: lista vazia")
                writeCache(context, "gemini", models)
                CatalogResult(models, fromApi = true, fetchedAt = System.currentTimeMillis())
            }
        }.getOrElse { err ->
            Log.w(TAG, "refreshGeminiModels falhou: ${err.message}")
            cached ?: CatalogResult(GEMINI_FALLBACK_MODELS, fromApi = false, fetchedAt = 0L)
        }
    }

    /** Parser puro (testável): extrai ids "models/<id>" com generateContent. */
    fun parseGeminiModels(json: String): List<String> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("models") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name").removePrefix("models/").trim()
            if (name.isBlank()) continue
            val methods = item.optJSONArray("supportedGenerationMethods")
            val supportsGenerate = methods == null || (0 until methods.length()).any {
                methods.optString(it) == "generateContent"
            }
            if (supportsGenerate) out += name
        }
        return out.distinct()
    }

    // ------------------------------------------------- provedores externos

    /**
     * Lista modelos reais de um provedor externo cadastrado:
     * - Anthropic: GET {base}/v1/models (x-api-key + anthropic-version)
     * - OpenAI-compatível (OpenAI, DeepSeek, OpenRouter, Groq, custom):
     *   GET {base}/models (Bearer)
     */
    suspend fun refreshExternalModels(
        context: Context,
        config: ExternalAiProviderConfig,
        apiKey: String?,
        force: Boolean = false
    ): CatalogResult = withContext(Dispatchers.IO) {
        val cacheKey = "ext_${config.id}"
        val cached = readCache(context, cacheKey)
        if (!force && isFresh(cached)) return@withContext cached!!
        if (apiKey.isNullOrBlank()) {
            return@withContext cached
                ?: CatalogResult(config.platform.suggestedModels, fromApi = false, fetchedAt = 0L)
        }
        runCatching {
            val base = config.baseUrl.trim().trimEnd('/')
            val builder = Request.Builder().get()
            when (config.platform.protocol) {
                ExternalAiProtocol.ANTHROPIC -> {
                    val url = if (base.endsWith("/v1")) "$base/models" else "$base/v1/models"
                    builder.url(url)
                        .header("x-api-key", apiKey.trim())
                        .header("anthropic-version", "2023-06-01")
                }
                ExternalAiProtocol.OPENAI_COMPATIBLE -> {
                    val url = when {
                        base.endsWith("/models") -> base
                        base.endsWith("/v1") || base.endsWith("/openai/v1") -> "$base/models"
                        else -> "$base/v1/models"
                    }
                    builder.url(url).header("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) error("${config.platform.displayName} models HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                val models = parseOpenAiStyleModels(body)
                if (models.isEmpty()) error("${config.platform.displayName} models: lista vazia")
                writeCache(context, cacheKey, models)
                CatalogResult(models, fromApi = true, fetchedAt = System.currentTimeMillis())
            }
        }.getOrElse { err ->
            Log.w(TAG, "refreshExternalModels(${config.id}) falhou: ${err.message}")
            cached ?: CatalogResult(config.platform.suggestedModels, fromApi = false, fetchedAt = 0L)
        }
    }

    /** Parser puro (testável): formato OpenAI/Anthropic {data:[{id}]}. */
    fun parseOpenAiStyleModels(json: String): List<String> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.optString("id")?.trim().orEmpty()
            if (id.isNotBlank()) out += id
        }
        return out.distinct()
    }
}
