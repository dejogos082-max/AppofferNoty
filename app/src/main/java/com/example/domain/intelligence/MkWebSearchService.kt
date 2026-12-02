package com.example.domain.intelligence

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class MkWebSnippet(
    val title: String,
    val snippet: String,
    val sourceDomain: String,
    val url: String
)

data class MkWebSearchResult(
    val query: String,
    val snippets: List<MkWebSnippet>,
    val durationMillis: Long,
    val errorMessage: String? = null
)

/**
 * Real zero-API-key live internet search service for MK Intelligence's on-device local AI
 * (and cloud Gemini bridge).
 *
 * Queries real public web endpoints (DuckDuckGo HTML Lite, DuckDuckGo Instant Answer API,
 * and Portuguese Wikipedia Search API) in parallel with strict short timeouts so local
 * `.litertlm` models can answer up-to-date real-world questions with verified web facts.
 */
@Singleton
class MkWebSearchService @Inject constructor() {

    private val webClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Executes a real live web search across DuckDuckGo and Portuguese Wikipedia, returning
     * compact, HTML-cleaned snippets ready for injection into the local LLM context window.
     */
    suspend fun searchWeb(query: String, maxSnippets: Int = 4): MkWebSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().take(180)
        if (cleanQuery.isBlank()) {
            return@withContext MkWebSearchResult(query = "", snippets = emptyList(), durationMillis = 0L)
        }

        val startMs = System.currentTimeMillis()
        try {
            val combined = coroutineScope {
                val ddgHtmlDeferred = async { fetchDuckDuckGoHtmlSnippets(cleanQuery) }
                val ddgInstantDeferred = async { fetchDuckDuckGoInstantAnswer(cleanQuery) }
                val wikiPtDeferred = async { fetchPortugueseWikipediaSnippets(cleanQuery) }

                val results = mutableListOf<MkWebSnippet>()
                results.addAll(ddgInstantDeferred.await())
                results.addAll(ddgHtmlDeferred.await())
                results.addAll(wikiPtDeferred.await())
                results
            }

            val deduped = LinkedHashMap<String, MkWebSnippet>()
            for (item in combined) {
                val key = "${item.sourceDomain.lowercase()}|${item.title.lowercase().take(48)}"
                if (item.snippet.isNotBlank() && !deduped.containsKey(key)) {
                    deduped[key] = item
                }
                if (deduped.size >= maxSnippets) break
            }

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            MkWebSearchResult(
                query = cleanQuery,
                snippets = deduped.values.toList(),
                durationMillis = elapsed
            )
        } catch (e: Exception) {
            Log.w(TAG, "Live web search failed for query='$cleanQuery'", e)
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            MkWebSearchResult(
                query = cleanQuery,
                snippets = emptyList(),
                durationMillis = elapsed,
                errorMessage = e.localizedMessage ?: "Erro ao consultar a internet"
            )
        }
    }

    private fun fetchDuckDuckGoHtmlSnippets(query: String): List<MkWebSnippet> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$encoded&kl=br-pt"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.7")
                .build()

            webClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return@runCatching emptyList()
                parseDuckDuckGoHtmlResults(html)
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchDuckDuckGoInstantAnswer(query: String): List<MkWebSnippet> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "application/json")
                .build()

            webClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@runCatching emptyList()
                val json = JSONObject(raw)
                val snippets = mutableListOf<MkWebSnippet>()

                val answer = json.optString("Answer").trim()
                if (answer.isNotBlank()) {
                    snippets += MkWebSnippet(
                        title = json.optString("Heading").ifBlank { "Resposta Direta" },
                        snippet = cleanHtmlText(answer).take(260),
                        sourceDomain = "duckduckgo.com",
                        url = json.optString("AbstractURL").ifBlank { "https://duckduckgo.com" }
                    )
                }

                val abstractText = json.optString("AbstractText").trim()
                if (abstractText.isNotBlank()) {
                    val abstractUrl = json.optString("AbstractURL").trim()
                    snippets += MkWebSnippet(
                        title = json.optString("Heading").ifBlank { query.take(60) },
                        snippet = cleanHtmlText(abstractText).take(280),
                        sourceDomain = extractDomain(abstractUrl).ifBlank {
                            json.optString("AbstractSource").ifBlank { "web" }
                        },
                        url = abstractUrl
                    )
                }
                snippets
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchPortugueseWikipediaSnippets(query: String): List<MkWebSnippet> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://pt.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=2&utf8=1&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "FrontMK-Offers-Android/2.0 (Educational Web Grounding)")
                .header("Accept", "application/json")
                .build()

            webClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@runCatching emptyList()
                val queryObj = JSONObject(raw).optJSONObject("query") ?: return@runCatching emptyList()
                val searchArr = queryObj.optJSONArray("search") ?: return@runCatching emptyList()
                val out = mutableListOf<MkWebSnippet>()
                for (i in 0 until searchArr.length()) {
                    val item = searchArr.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val snippet = cleanHtmlText(item.optString("snippet")).take(260)
                    if (title.isNotBlank() && snippet.isNotBlank()) {
                        val wikiSlug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                        out += MkWebSnippet(
                            title = title,
                            snippet = snippet,
                            sourceDomain = "pt.wikipedia.org",
                            url = "https://pt.wikipedia.org/wiki/$wikiSlug"
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val TAG = "MkWebSearchService"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

        private val EXPLICIT_WEB_SIGNALS = listOf(
            "pesquise na internet", "pesquisa na internet", "busca na internet", "busque na internet",
            "pesquise na web", "busca na web", "busque na web", "procura na internet", "procure na internet",
            "no google", "na internet", "na web", "online", "site oficial"
        )

        private val LIVE_WORLD_SIGNALS = listOf(
            "noticia", "noticias", "ultimas", "acontecendo", "aconteceu",
            "dolar", "euro", "bitcoin", "btc", "cotacao", "cambio", "bolsa", "ibovespa", "selic",
            "clima", "previsao do tempo", "temperatura", "vai chover", "tempo em",
            "placar", "jogo de hoje", "campeonato", "brasileirao", "libertadores", "copa", "futebol",
            "presidente", "governador", "prefeito", "eleicao", "quem ganhou", "campeao",
            "lancamento", "quando sai", "data de lancamento", "atualizacao", "versao mais recente",
            "o que e", "quem e", "quem foi", "onde fica", "qual a capital", "populacao de",
            "historia de", "significado de", "como funciona", "diferenca entre", "quanto mede",
            "quantos habitantes", "qual o maior", "qual o menor", "receita de"
        )

        private val SMALL_TALK_EXCLUSIONS = setOf(
            "tudo bem", "tudo bom", "como voce esta", "como vc esta", "voce esta bem",
            "o que voce faz", "o que voce sabe fazer", "quem e voce", "qual seu nome",
            "obrigado", "obrigada", "valeu", "beleza", "ok", "entendi", "legal", "show"
        )

        private val DDG_LINK_REGEX = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val DDG_SNIPPET_REGEX = Regex(
            """<(?:a|div)[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        /**
         * Decides automatically whether the user's message benefits from a real live internet
         * search (user preference: "Buscar na web automaticamente quando precisar").
         */
        fun shouldAutoSearchWeb(
            rawQuery: String,
            convIntent: MkConversationalIntentType,
            isPureGreeting: Boolean
        ): Boolean {
            if (isPureGreeting) return false
            val norm = MkIntelligenceIntentParser.normalizeText(rawQuery)
            if (norm.length < 4) return false
            if (norm in SMALL_TALK_EXCLUSIONS) return false

            // Pure local device clock queries are answered directly from Android system clock
            if (MkLocalContextHelper.isDateOrTimeQuestion(norm) && !EXPLICIT_WEB_SIGNALS.any { norm.contains(it) }) {
                return false
            }

            // Explicit user request to search the web always triggers
            if (EXPLICIT_WEB_SIGNALS.any { norm.contains(it) }) return true

            // App-internal memory / teach / preference / comparison intents don't need web search
            if (convIntent in setOf(
                    MkConversationalIntentType.TEACH_OR_CORRECT_MK,
                    MkConversationalIntentType.CHECK_PREFERENCES_OR_FAVORITES,
                    MkConversationalIntentType.ABOUT_USER_OR_SELF,
                    MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY,
                    MkConversationalIntentType.LAST_LEARNING,
                    MkConversationalIntentType.WHY_RECOMMENDED
                )
            ) {
                return false
            }

            // Pure catalog/shopping turns use the app's real catalog + Mercado Livre unless web explicitly requested
            if (convIntent in setOf(
                    MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
                    MkConversationalIntentType.COMPARE_PRODUCTS,
                    MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF,
                    MkConversationalIntentType.GIFT_DISCOVERY,
                    MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS
                )
            ) {
                return false
            }

            // Live world signals (news, weather, currency, sports, encyclopedic facts)
            if (LIVE_WORLD_SIGNALS.any { norm.contains(it) }) return true

            // General factual question (contains '?' or interrogative word with >= 3 meaningful words)
            val words = norm.split(" ").filter { it.length >= 2 }
            val hasQuestionCue = rawQuery.contains("?") ||
                norm.startsWith("qual ") ||
                norm.startsWith("quais ") ||
                norm.startsWith("quem ") ||
                norm.startsWith("quando ") ||
                norm.startsWith("onde ") ||
                norm.startsWith("como ") ||
                norm.startsWith("por que ") ||
                norm.startsWith("porque ") ||
                norm.startsWith("quanto ") ||
                norm.startsWith("quantos ") ||
                norm.startsWith("me explica") ||
                norm.startsWith("explique ")

            return hasQuestionCue && words.size >= 3 && !MkLocalContextHelper.isCatalogExplorationQuestion(norm)
        }

        internal fun parseDuckDuckGoHtmlResults(html: String): List<MkWebSnippet> {
            val links = DDG_LINK_REGEX.findAll(html).toList()
            val snippets = DDG_SNIPPET_REGEX.findAll(html).toList()
            val out = mutableListOf<MkWebSnippet>()
            val count = minOf(links.size, 4)
            for (i in 0 until count) {
                val rawUrl = cleanHtmlText(links[i].groupValues[1])
                val resolvedUrl = unwrapDuckDuckGoRedirect(rawUrl)
                val title = cleanHtmlText(links[i].groupValues[2]).take(110)
                val snippet = snippets.getOrNull(i)?.groupValues?.getOrNull(1)
                    ?.let { cleanHtmlText(it).take(260) }
                    .orEmpty()
                if (title.isNotBlank() && snippet.isNotBlank()) {
                    out += MkWebSnippet(
                        title = title,
                        snippet = snippet,
                        sourceDomain = extractDomain(resolvedUrl).ifBlank { "web" },
                        url = resolvedUrl
                    )
                }
            }
            return out
        }

        private fun unwrapDuckDuckGoRedirect(rawUrl: String): String {
            val uddgIdx = rawUrl.indexOf("uddg=")
            if (uddgIdx >= 0) {
                val encoded = rawUrl.substring(uddgIdx + 5).substringBefore("&")
                return runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(rawUrl)
            }
            return if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
        }

        private fun extractDomain(url: String): String {
            return runCatching {
                URI(url).host?.removePrefix("www.").orEmpty()
            }.getOrDefault("")
        }

        internal fun cleanHtmlText(raw: String): String {
            return raw
                .replace(Regex("<[^>]+>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
