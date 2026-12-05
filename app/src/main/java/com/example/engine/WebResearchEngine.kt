package com.example.engine

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val TAG = "WebResearchEngine"

data class WebSearchItem(
    val title: String,
    val url: String,
    val snippet: String
)

data class WebSearchResult(
    val query: String,
    val items: List<WebSearchItem>,
    val latencyMs: Long,
    val errorMessage: String? = null
) {
    val hasResults: Boolean get() = items.isNotEmpty()

    fun formatForAiContext(): String = buildString {
        append("[PESQUISA NA INTERNET EM TEMPO REAL — Consulta: \"$query\"]\n")
        if (items.isEmpty()) {
            append("Nenhum resultado direto encontrado (${errorMessage ?: "sem correspondências"}).\n")
        } else {
            items.forEachIndexed { idx, item ->
                append("${idx + 1}. ${item.title}\n")
                if (item.snippet.isNotBlank()) append("   Resumo: ${item.snippet}\n")
                if (item.url.isNotBlank()) append("   Fonte: ${item.url}\n")
            }
        }
        append("Use os dados acima para responder com precisão e atualidade em português do Brasil, citando as fontes quando útil.\n")
    }
}

data class WebPageFetchResult(
    val url: String,
    val title: String,
    val contentText: String,
    val latencyMs: Long,
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = errorMessage == null && contentText.isNotBlank()

    fun formatForAiContext(): String = buildString {
        append("[CONTEÚDO DA PÁGINA WEB LIDO EM TEMPO REAL — URL: $url]\n")
        if (title.isNotBlank()) append("Título: $title\n")
        if (isSuccess) {
            append(contentText.take(3600))
            append("\n")
        } else {
            append("Não foi possível ler o conteúdo (${errorMessage ?: "erro desconhecido"}).\n")
        }
    }
}

/**
 * Motor universal de acesso à Internet e pesquisa na Web em tempo real para o A.O.Jarvis.
 * Funciona integrado com TODOS os motores de IA (Gemini Cloud, Claude, OpenAI, DeepSeek, Groq e Ollama Local/LAN),
 * permitindo pesquisa aberta na rede e leitura direta de páginas HTTPS.
 */
class WebResearchEngine {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun searchWeb(rawQuery: String, maxResults: Int = 5): WebSearchResult = withContext(Dispatchers.IO) {
        val query = WebResearchHelper.extractSearchQuery(rawQuery)
        val startMs = System.currentTimeMillis()
        if (query.isBlank()) {
            return@withContext WebSearchResult(query = "", items = emptyList(), latencyMs = 0L, errorMessage = "Consulta vazia.")
        }

        val collected = mutableListOf<WebSearchItem>()
        var lastError: String? = null

        // 1. Live Web Search via DuckDuckGo HTML endpoint
        runCatching {
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$encoded&kl=br-pt")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.7")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val html = resp.body?.string().orEmpty()
                    collected.addAll(WebResearchHelper.parseDuckDuckGoHtml(html, maxResults))
                } else {
                    lastError = "Busca web retornou HTTP ${resp.code}"
                }
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "DDG web search failed: ${err.message}")
            lastError = err.localizedMessage
        }

        // 2. Fallback / Enrichment via Wikipedia PT OpenSearch if fewer than 2 results
        if (collected.size < 2) {
            runCatching {
                val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
                val req = Request.Builder()
                    .url("https://pt.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=3&namespace=0&format=json")
                    .header("User-Agent", "A.O.Jarvis-Android/1.8")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        val titles = arr.optJSONArray(1)
                        val descs = arr.optJSONArray(2)
                        val links = arr.optJSONArray(3)
                        if (titles != null && links != null) {
                            for (i in 0 until titles.length()) {
                                val t = titles.optString(i).trim()
                                val u = links.optString(i).trim()
                                val d = descs?.optString(i)?.trim().orEmpty()
                                if (t.isNotBlank() && u.isNotBlank() && collected.none { it.url == u }) {
                                    collected.add(WebSearchItem(title = "$t (Wikipédia)", url = u, snippet = d))
                                }
                            }
                        }
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Wikipedia search fallback failed: ${err.message}")
            }
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        WebSearchResult(
            query = query,
            items = collected.take(maxResults),
            latencyMs = elapsed,
            errorMessage = if (collected.isEmpty()) lastError else null
        )
    }

    suspend fun fetchWebPageText(rawUrl: String): WebPageFetchResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(rawUrl).getOrElse { err ->
            return@withContext WebPageFetchResult(
                url = rawUrl,
                title = "",
                contentText = "",
                latencyMs = 0L,
                errorMessage = err.message ?: "URL inválida."
            )
        }

        try {
            val req = Request.Builder()
                .url(validUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,text/plain,application/json;q=0.9")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (!resp.isSuccessful) {
                    return@withContext WebPageFetchResult(
                        url = validUrl,
                        title = "",
                        contentText = "",
                        latencyMs = elapsed,
                        errorMessage = "HTTP ${resp.code}: ${resp.message}"
                    )
                }
                val rawBytes = resp.body?.byteStream()?.use { stream ->
                    val buffer = ByteArray(180 * 1024)
                    var totalRead = 0
                    while (totalRead < buffer.size) {
                        val read = stream.read(buffer, totalRead, buffer.size - totalRead)
                        if (read == -1) break
                        totalRead += read
                    }
                    String(buffer, 0, totalRead, StandardCharsets.UTF_8)
                }.orEmpty()

                val title = WebResearchHelper.extractHtmlTitle(rawBytes)
                val cleanText = WebResearchHelper.stripHtmlToPlainText(rawBytes).take(4000)
                WebPageFetchResult(
                    url = validUrl,
                    title = title,
                    contentText = cleanText,
                    latencyMs = elapsed,
                    errorMessage = if (cleanText.isBlank()) "Página sem texto legível." else null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WebPageFetchResult(
                url = validUrl,
                title = "",
                contentText = "",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                errorMessage = e.localizedMessage ?: "Erro de rede ao acessar página."
            )
        }
    }
}

object WebResearchHelper {

    private val urlRegex = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)

    private val webIntentKeywords = listOf(
        "pesquise na internet",
        "pesquisa na internet",
        "pesquise na web",
        "busque na internet",
        "busca na internet",
        "busque na web",
        "procure na internet",
        "procure na web",
        "procure no google",
        "pesquise no google",
        "ultimas noticias",
        "últimas notícias",
        "noticias de hoje",
        "notícias de hoje",
        "noticias sobre",
        "notícias sobre",
        "previsao do tempo",
        "previsão do tempo",
        "cotacao do",
        "cotação do",
        "preco do",
        "preço do",
        "valor do dolar",
        "valor do dólar",
        "valor do bitcoin",
        "placar do jogo",
        "quem ganhou",
        "tempo real",
        "atualizado hoje",
        "search the web",
        "latest news"
    )

    fun extractUrls(text: String): List<String> {
        return urlRegex.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']') }
            .distinct()
            .toList()
    }

    fun shouldAutoResearchPrompt(prompt: String): Boolean {
        val lower = prompt.trim().lowercase()
        if (lower.length < 4) return false
        if (extractUrls(prompt).isNotEmpty()) return true
        return webIntentKeywords.any { lower.contains(it) }
    }

    fun extractSearchQuery(rawPrompt: String): String {
        var cleaned = rawPrompt.trim()
        val prefixes = listOf(
            "jarvis,", "jarvis ", "hey jarvis",
            "pesquise na internet sobre ", "pesquise na internet ",
            "pesquise na web sobre ", "pesquise na web ",
            "busque na internet sobre ", "busque na internet ",
            "busque na web sobre ", "busque na web ",
            "procure na internet sobre ", "procure na internet ",
            "procure no google sobre ", "procure no google ",
            "pesquise no google sobre ", "pesquise no google ",
            "pesquise sobre ", "pesquisa sobre "
        )
        var changed = true
        while (changed) {
            changed = false
            for (prefix in prefixes) {
                if (cleaned.startsWith(prefix, ignoreCase = true)) {
                    cleaned = cleaned.substring(prefix.length).trim()
                    changed = true
                }
            }
        }
        return cleaned.take(180)
    }

    fun extractHtmlTitle(html: String): String {
        val match = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html) ?: return ""
        return decodeHtmlEntities(match.groupValues[1]).replace(Regex("\\s+"), " ").trim()
    }

    fun stripHtmlToPlainText(html: String): String {
        if (html.isBlank()) return ""
        val withoutScripts = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<[^>]+>"), " ")
        return decodeHtmlEntities(withoutScripts)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun parseDuckDuckGoHtml(html: String, maxResults: Int = 5): List<WebSearchItem> {
        if (html.isBlank()) return emptyList()
        val results = mutableListOf<WebSearchItem>()
        val titleLinkRegex = Regex(
            "<a[^>]*class=\"[^\"]*result__a[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val snippetRegex = Regex(
            "class=\"[^\"]*result__snippet[^\"]*\"[^>]*>(.*?)</(?:a|div|span)>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val titleMatches = titleLinkRegex.findAll(html).toList()
        val snippetMatches = snippetRegex.findAll(html).toList()

        for (i in titleMatches.indices) {
            if (results.size >= maxResults) break
            val match = titleMatches[i]
            val rawHref = decodeHtmlEntities(match.groupValues[1])
            val resolvedUrl = unwrapDuckDuckGoUrl(rawHref)
            val title = stripHtmlToPlainText(match.groupValues[2])
            val snippet = snippetMatches.getOrNull(i)?.groupValues?.getOrNull(1)
                ?.let { stripHtmlToPlainText(it) }
                .orEmpty()
            if (title.isNotBlank() && resolvedUrl.startsWith("http")) {
                results.add(WebSearchItem(title = title, url = resolvedUrl, snippet = snippet))
            }
        }
        return results
    }

    private fun unwrapDuckDuckGoUrl(href: String): String {
        val uddgIdx = href.indexOf("uddg=")
        if (uddgIdx >= 0) {
            val encoded = href.substring(uddgIdx + 5).substringBefore('&')
            return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }.getOrDefault(href)
        }
        return if (href.startsWith("//")) "https:$href" else href
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
    }
}
