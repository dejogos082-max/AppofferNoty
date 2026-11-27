package com.example.data.remote

import android.util.Log
import com.example.core.model.CatalogIndicatorsSummary
import com.example.core.model.CategoryPriceIndexEntry
import com.example.core.model.ComponentPriceIndexEntry
import com.example.core.model.MarketEntitySummary
import com.example.core.model.MarketIndicatorsSnapshot
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.ProductMarketSnapshot
import com.example.core.model.WeeklyRadarEntry
import com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Silent background client for the public FarejaPreço Open Data & v1 JSON/CSV endpoints.
 * Includes built-in rate-limit throttling (~30 req/min general, ~10 req/min search),
 * dynamic open-data URL discovery, and resilient JSON + CSV parsing.
 */
@Singleton
class FarejaPrecoOpenDataClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val rateLimitMutex = Mutex()
    private val recentGeneralRequests = ArrayDeque<Long>()
    private val recentSearchRequests = ArrayDeque<Long>()

    suspend fun fetchProductById(productId: String): ProductMarketSnapshot? = withContext(Dispatchers.IO) {
        val cleanId = productId.trim()
        if (cleanId.isBlank()) return@withContext null
        val url = "$API_BASE_URL/produtos/$cleanId"
        val body = executeGet(url, isSearch = false) ?: return@withContext null
        FarejaPrecoParsers.parseProductPayload(body, json)
    }

    suspend fun searchProductsByGtin(gtin: String): List<ProductMarketSnapshot> = withContext(Dispatchers.IO) {
        val digits = gtin.filter { it.isDigit() }
        if (digits.length !in 8..14) return@withContext emptyList()
        val url = "$API_BASE_URL/produtos".toHttpUrl().newBuilder()
            .addQueryParameter("gtin", digits)
            .build()
            .toString()
        val body = executeGet(url, isSearch = true) ?: return@withContext emptyList()
        FarejaPrecoParsers.parseProductSearchList(body, json)
    }

    suspend fun searchProductsByQuery(query: String, limit: Int = 5): List<ProductMarketSnapshot> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim().take(80)
        if (cleanQuery.length < 3) return@withContext emptyList()
        val url = "$API_BASE_URL/produtos".toHttpUrl().newBuilder()
            .addQueryParameter("q", cleanQuery)
            .addQueryParameter("limite", limit.coerceIn(1, 10).toString())
            .build()
            .toString()
        val body = executeGet(url, isSearch = true) ?: return@withContext emptyList()
        FarejaPrecoParsers.parseProductSearchList(body, json)
    }

    suspend fun fetchProductHistory(
        productId: String,
        offerId: String,
        days: Int = 90
    ): List<PriceHistoryPoint> = withContext(Dispatchers.IO) {
        val cleanId = productId.trim()
        if (cleanId.isBlank()) return@withContext emptyList()
        val url = "$API_BASE_URL/produtos/$cleanId/historico".toHttpUrl().newBuilder()
            .addQueryParameter("dias", days.coerceIn(7, 90).toString())
            .build()
            .toString()
        val body = executeGet(url, isSearch = false) ?: return@withContext emptyList()
        FarejaPrecoParsers.parsePriceHistoryPayload(body, offerId, json)
    }

    /**
     * Loads all open-data datasets (Índice FarejaPreço 30d, Índice por Componente SSD/RAM/GPU,
     * Radar Semanal, Indicadores do Catálogo, and Entidades) by discovering links published on
     * /dados-abertos with resilient fallbacks to canonical API routes.
     */
    suspend fun fetchMarketIndicators(): MarketIndicatorsSnapshot = withContext(Dispatchers.IO) {
        val discoveredLinks = discoverOpenDataUrls()

        val categoryIndexRaw = fetchFirstAvailable(
            discoveredLinks.categoryIndexUrls + listOf(
                "$API_BASE_URL/indice",
                "$API_BASE_URL/indice-farejapreco",
                "$OPEN_DATA_BASE_URL/indice.json",
                "$OPEN_DATA_BASE_URL/indice-farejapreco.json",
                "$OPEN_DATA_BASE_URL/indice.csv"
            )
        )
        val componentIndexRaw = fetchFirstAvailable(
            discoveredLinks.componentIndexUrls + listOf(
                "$API_BASE_URL/indice/componentes",
                "$API_BASE_URL/indice-componentes",
                "$OPEN_DATA_BASE_URL/indice-componentes.json",
                "$OPEN_DATA_BASE_URL/componentes.json",
                "$OPEN_DATA_BASE_URL/indice-componentes.csv"
            )
        )
        val radarRaw = fetchFirstAvailable(
            discoveredLinks.radarUrls + listOf(
                "$API_BASE_URL/radar",
                "$API_BASE_URL/radar-de-precos",
                "$OPEN_DATA_BASE_URL/radar.json",
                "$OPEN_DATA_BASE_URL/radar-de-precos.json",
                "$OPEN_DATA_BASE_URL/radar.csv"
            )
        )
        val indicatorsRaw = fetchFirstAvailable(
            discoveredLinks.catalogIndicatorUrls + listOf(
                "$API_BASE_URL/indicadores",
                "$API_BASE_URL/catalogo/indicadores",
                "$OPEN_DATA_BASE_URL/indicadores.json"
            )
        )
        val categoriesEntityRaw = fetchFirstAvailable(
            discoveredLinks.categoryEntityUrls + listOf(
                "$API_BASE_URL/categorias",
                "$OPEN_DATA_BASE_URL/categorias.json"
            )
        )
        val storesEntityRaw = fetchFirstAvailable(
            discoveredLinks.storeEntityUrls + listOf(
                "$API_BASE_URL/lojas",
                "$OPEN_DATA_BASE_URL/lojas.json"
            )
        )

        val categoryIndex = categoryIndexRaw?.let { FarejaPrecoParsers.parseCategoryIndex(it, json) }.orEmpty()
        val componentIndices = componentIndexRaw?.let { FarejaPrecoParsers.parseComponentIndex(it, json) }.orEmpty()
        val weeklyRadar = radarRaw?.let { FarejaPrecoParsers.parseWeeklyRadar(it, json) }.orEmpty()
        val catalogSummary = indicatorsRaw?.let { FarejaPrecoParsers.parseCatalogIndicators(it, json) }
            ?: CatalogIndicatorsSummary()
        val entities = FarejaPrecoParsers.parseEntities(
            rawCategories = categoriesEntityRaw,
            rawStores = storesEntityRaw,
            json = json
        )

        MarketIndicatorsSnapshot(
            categoryIndex = categoryIndex,
            componentIndices = componentIndices,
            weeklyRadar = weeklyRadar,
            catalogIndicators = catalogSummary,
            entities = entities,
            loadedAtMillis = System.currentTimeMillis()
        )
    }

    private data class DiscoveredOpenDataUrls(
        val categoryIndexUrls: List<String> = emptyList(),
        val componentIndexUrls: List<String> = emptyList(),
        val radarUrls: List<String> = emptyList(),
        val catalogIndicatorUrls: List<String> = emptyList(),
        val categoryEntityUrls: List<String> = emptyList(),
        val storeEntityUrls: List<String> = emptyList()
    )

    private suspend fun discoverOpenDataUrls(): DiscoveredOpenDataUrls {
        val html = executeGet(OPEN_DATA_PAGE_URL, isSearch = false, acceptHeader = "text/html,application/json,*/*")
            ?: return DiscoveredOpenDataUrls()
        val hrefRegex = Regex("""(?:href|src)=["']([^"'#]+(?:\.json|\.csv|/api/v1/[^"'#]+))["']""", RegexOption.IGNORE_CASE)
        val urls = hrefRegex.findAll(html)
            .map { match -> resolveAbsoluteUrl(match.groupValues[1]) }
            .filter { it.startsWith("https://farejapreco.com.br") }
            .distinct()
            .toList()

        // Prefer JSON over CSV when both are listed for the same dataset
        val prioritized = urls.sortedBy { if (it.endsWith(".json", ignoreCase = true) || it.contains("/api/")) 0 else 1 }

        return DiscoveredOpenDataUrls(
            categoryIndexUrls = prioritized.filter {
                val lower = it.lowercase(Locale.ROOT)
                (lower.contains("indice") || lower.contains("index")) &&
                    !lower.contains("componente") && !lower.contains("ssd") && !lower.contains("ram") && !lower.contains("gpu")
            },
            componentIndexUrls = prioritized.filter {
                val lower = it.lowercase(Locale.ROOT)
                lower.contains("componente") || lower.contains("hardware") || lower.contains("ssd")
            },
            radarUrls = prioritized.filter { it.lowercase(Locale.ROOT).contains("radar") },
            catalogIndicatorUrls = prioritized.filter {
                val lower = it.lowercase(Locale.ROOT)
                lower.contains("indicador") || lower.contains("catalogo") || lower.contains("status")
            },
            categoryEntityUrls = prioritized.filter { it.lowercase(Locale.ROOT).contains("categoria") },
            storeEntityUrls = prioritized.filter { it.lowercase(Locale.ROOT).contains("loja") }
        )
    }

    private suspend fun fetchFirstAvailable(candidates: List<String>): String? {
        for (url in candidates.distinct()) {
            val body = executeGet(url, isSearch = false)
            if (!body.isNullOrBlank()) {
                return body
            }
        }
        return null
    }

    private suspend fun executeGet(
        url: String,
        isSearch: Boolean,
        acceptHeader: String = "application/json, text/csv;q=0.9, text/plain;q=0.5"
    ): String? {
        if (!acquireRateLimitSlot(isSearch)) {
            Log.d(TAG, "Rate-limit budget reached; skipping background request safely")
            return null
        }

        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", acceptHeader)
            .build()

        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d(TAG, "Background open-data HTTP ${response.code} for $url")
                    return@use null
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                val bodyStr = response.body?.string().orEmpty()
                if (bodyStr.isBlank()) return@use null
                if (!acceptHeader.contains("text/html") && contentType.contains("text/html")) {
                    // Avoid parsing HTML 404/landing pages as JSON or CSV
                    return@use null
                }
                bodyStr
            }
        }.onFailure { err ->
            Log.d(TAG, "Silent background fetch failed for $url: ${err.javaClass.simpleName}")
        }.getOrNull()
    }

    private suspend fun acquireRateLimitSlot(isSearch: Boolean): Boolean = rateLimitMutex.withLock {
        val now = System.currentTimeMillis()
        val windowStart = now - 60_000L

        while (recentGeneralRequests.isNotEmpty() && recentGeneralRequests.first() < windowStart) {
            recentGeneralRequests.removeFirst()
        }
        while (recentSearchRequests.isNotEmpty() && recentSearchRequests.first() < windowStart) {
            recentSearchRequests.removeFirst()
        }

        if (recentGeneralRequests.size >= MAX_GENERAL_REQ_PER_MIN) return@withLock false
        if (isSearch && recentSearchRequests.size >= MAX_SEARCH_REQ_PER_MIN) return@withLock false

        recentGeneralRequests.addLast(now)
        if (isSearch) recentSearchRequests.addLast(now)
        true
    }

    private fun resolveAbsoluteUrl(href: String): String {
        val trimmed = href.trim()
        return when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("/") -> "https://farejapreco.com.br$trimmed"
            else -> "https://farejapreco.com.br/$trimmed"
        }
    }

    companion object {
        private const val TAG = "MarketOpenDataClient"
        private const val API_BASE_URL = "https://farejapreco.com.br/api/v1"
        private const val OPEN_DATA_BASE_URL = "https://farejapreco.com.br/dados-abertos"
        private const val OPEN_DATA_PAGE_URL = "https://farejapreco.com.br/dados-abertos"

        // Conservative headroom beneath documented public limits (30/min general, 10/min search)
        private const val MAX_GENERAL_REQ_PER_MIN = 24
        private const val MAX_SEARCH_REQ_PER_MIN = 8
    }
}

/**
 * Pure, deterministic parsers and product-matching validators for FarejaPreço JSON & CSV datasets.
 */
object FarejaPrecoParsers {

    private val mlbRegex = Regex("""MLB-?(\d{6,14})""", RegexOption.IGNORE_CASE)
    private val gtinRegex = Regex("""\b(\d{13}|\d{12}|\d{8})\b""")
    private val stopWords = setOf(
        "de", "da", "do", "das", "dos", "para", "com", "sem", "em", "na", "no", "por",
        "e", "a", "o", "as", "os", "um", "uma", "kit", "novo", "nova", "original", "oficial"
    )

    data class ExtractedIdentifiers(
        val mercadoLivreId: String? = null,
        val gtin: String? = null
    )

    fun extractStableIdentifiers(
        externalId: String,
        affiliateUrl: String,
        title: String
    ): ExtractedIdentifiers {
        val mlbMatch = mlbRegex.find(externalId) ?: mlbRegex.find(affiliateUrl)
        val mlbId = mlbMatch?.let { "mercadolivre-MLB${it.groupValues[1]}" }
        val gtinMatch = gtinRegex.find(externalId) ?: gtinRegex.find(title)
        val gtin = gtinMatch?.groupValues?.getOrNull(1)?.takeIf { isValidGtinChecksum(it) }
        return ExtractedIdentifiers(mercadoLivreId = mlbId, gtin = gtin)
    }

    /**
     * Conservative matcher ensuring we never attach history from a wrong product variant/model.
     */
    fun isReliableProductMatch(
        offerTitle: String,
        offerPromoPrice: Double,
        candidateTitle: String,
        candidatePrice: Double?
    ): Boolean {
        val offerTokens = tokenizeTitle(offerTitle)
        val candTokens = tokenizeTitle(candidateTitle)
        if (offerTokens.isEmpty() || candTokens.isEmpty()) return false

        // Reject if price diverges wildly (> 3.2x or < 0.28x)
        if (offerPromoPrice > 0.0 && candidatePrice != null && candidatePrice > 0.0) {
            val ratio = candidatePrice / offerPromoPrice
            if (ratio < 0.28 || ratio > 3.2) return false
        }

        // Numeric/model spec tokens (e.g. "256gb", "16gb", "rtx4060", "55") must not directly conflict
        val offerSpecs = offerTokens.filter { token -> token.any { it.isDigit() } }
        val candSpecs = candTokens.filter { token -> token.any { it.isDigit() } }
        if (offerSpecs.isNotEmpty() && candSpecs.isNotEmpty()) {
            val specOverlap = offerSpecs.count { candSpecs.contains(it) }
            if (specOverlap == 0) return false
        }

        // Reject conflicting variant dimensions (storage/memory gb/tb, power w, refresh hz, etc.)
        val offerDims = extractDimensionalSpecs(offerTokens)
        val candDims = extractDimensionalSpecs(candTokens)
        for ((dimension, offerValues) in offerDims) {
            val candValues = candDims[dimension] ?: continue
            if (offerValues.intersect(candValues).isEmpty()) return false
        }

        val intersection = offerTokens.intersect(candTokens).size
        val union = offerTokens.union(candTokens).size.coerceAtLeast(1)
        val jaccard = intersection.toDouble() / union.toDouble()
        val offerCoverage = intersection.toDouble() / offerTokens.size.coerceAtLeast(1).toDouble()

        return (jaccard >= 0.42 && intersection >= 2) || (offerCoverage >= 0.65 && intersection >= 2)
    }

    fun buildCleanSearchQuery(rawTitle: String): String {
        val tokens = tokenizeTitle(rawTitle)
        return tokens.take(6).joinToString(" ")
    }

    fun parseProductPayload(rawJson: String, json: Json): ProductMarketSnapshot? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        val obj = unwrapObject(root, listOf("produto", "data", "item")) ?: return null
        return parseProductObject(obj)
    }

    fun parseProductSearchList(rawJson: String, json: Json): List<ProductMarketSnapshot> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array = unwrapArray(root, listOf("produtos", "resultados", "items", "data")) ?: return emptyList()
        return array.mapNotNull { el -> (el as? JsonObject)?.let { parseProductObject(it) } }
    }

    fun parsePriceHistoryPayload(
        rawJson: String,
        offerId: String,
        json: Json
    ): List<PriceHistoryPoint> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array = unwrapArray(root, listOf("historico", "precos", "serie", "pontos", "data", "items"))
            ?: return emptyList()

        return array.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val price = obj.doubleField(
                "preco", "menor_preco", "preco_conferido", "valor", "price", "min_price"
            ) ?: return@mapIndexedNotNull null
            if (price <= 0.0) return@mapIndexedNotNull null

            val dateStr = obj.stringField("data", "date", "dia", "timestamp", "coletado_em")
            val timestamp = parseIsoDateMillis(dateStr) ?: obj.longField("timestamp_ms", "ts")
                ?: return@mapIndexedNotNull null

            PriceHistoryPoint(
                id = "${offerId}_bg_$idx",
                offerId = offerId,
                promoPrice = price,
                originalPrice = price,
                discountPercent = 0,
                source = "MARKET_BG",
                recordedAtMillis = timestamp
            )
        }.sortedBy { it.recordedAtMillis }
    }

    fun parseCategoryIndex(raw: String, json: Json): Map<String, CategoryPriceIndexEntry> {
        val trimmed = raw.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyMap()

        val entries = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseCategoryIndexJson(trimmed, json)
        } else {
            parseCategoryIndexCsv(trimmed)
        }

        return entries
            .filter { it.normalizedKey.isNotBlank() }
            .associateBy { it.normalizedKey }
    }

    fun parseComponentIndex(raw: String, json: Json): Map<String, ComponentPriceIndexEntry> {
        val trimmed = raw.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyMap()

        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseComponentIndexJson(trimmed, json)
        } else {
            parseComponentIndexCsv(trimmed)
        }
    }

    fun parseWeeklyRadar(raw: String, json: Json): List<WeeklyRadarEntry> {
        val trimmed = raw.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyList()

        return if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseWeeklyRadarJson(trimmed, json)
        } else {
            parseWeeklyRadarCsv(trimmed)
        }
    }

    fun parseCatalogIndicators(raw: String, json: Json): CatalogIndicatorsSummary {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return CatalogIndicatorsSummary()
        val obj = unwrapObject(root, listOf("indicadores", "catalogo", "data")) ?: return CatalogIndicatorsSummary()
        val activeCount = obj.longField(
            "produtos_ativos", "ativos", "total_produtos_ativos", "active_products", "total_ativos"
        ) ?: 0L
        val updatedRaw = obj.stringField(
            "atualizado_em", "ultima_coleta", "data_coleta", "updated_at", "data"
        ).orEmpty()
        return CatalogIndicatorsSummary(
            activeProductsCount = activeCount,
            updatedAtLabel = formatShortDate(updatedRaw)
        )
    }

    fun parseEntities(
        rawCategories: String?,
        rawStores: String?,
        json: Json
    ): MarketEntitySummary {
        val categories = rawCategories?.let { parseEntityNameList(it, listOf("categorias", "data", "items"), json) }.orEmpty()
        val stores = rawStores?.let { parseEntityNameList(it, listOf("lojas", "data", "items"), json) }.orEmpty()
        return MarketEntitySummary(
            categories = categories.distinct(),
            stores = stores.distinct()
        )
    }

    fun parseCsvRows(csv: String): List<Map<String, String>> {
        val lines = csv.trimStart('\uFEFF')
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) return emptyList()

        val delimiter = detectCsvDelimiter(lines.first())
        val headers = splitCsvLine(lines.first(), delimiter).map {
            MergePriceHistoryWithPrecedenceUseCase.normalizeKey(it).replace(" ", "_")
        }
        return lines.drop(1).mapNotNull { line ->
            val values = splitCsvLine(line, delimiter)
            if (values.isEmpty()) return@mapNotNull null
            buildMap {
                headers.forEachIndexed { idx, header ->
                    if (header.isNotBlank()) {
                        put(header, values.getOrNull(idx)?.trim().orEmpty())
                    }
                }
            }
        }
    }

    private fun parseProductObject(obj: JsonObject): ProductMarketSnapshot {
        val id = obj.stringField("id", "produto_id", "slug").orEmpty()
        val title = obj.stringField("nome", "titulo", "title", "produto").orEmpty()
        val checkedPrice = obj.doubleField("preco_conferido", "preco", "preco_atual", "checked_price")
        val lowestPrice = obj.doubleField("menor_preco", "menor_preco_lojas", "min_price", "preco_minimo")
            ?: checkedPrice
        val storeCount = obj.intField("numero_lojas", "num_lojas", "lojas_count", "qtd_lojas", "total_lojas")
            ?: (obj["lojas"] as? JsonArray)?.size
            ?: 0
        val hasHistory = obj.booleanField("tem_historico", "possui_historico", "has_history")
            ?: ((obj.intField("dias_historico", "pontos_historico") ?: 0) > 0)
        val checkedDateRaw = obj.stringField(
            "data_conferencia", "conferido_em", "atualizado_em", "data", "ultima_coleta", "checked_at"
        ).orEmpty()

        return ProductMarketSnapshot(
            externalProductId = id,
            matchedTitle = title,
            checkedPrice = checkedPrice,
            lowestAcrossStores = lowestPrice,
            storeCount = storeCount.coerceAtLeast(0),
            hasHistory = hasHistory,
            checkedDateLabel = formatShortDate(checkedDateRaw),
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    private fun parseCategoryIndexJson(raw: String, json: Json): List<CategoryPriceIndexEntry> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val rootDate = (root as? JsonObject)?.stringField("ultima_leitura", "data", "referencia", "atualizado_em").orEmpty()
        val array = unwrapArray(root, listOf("categorias", "indice", "series", "dados", "data", "items"))
            ?: return emptyList()

        return array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj.stringField("categoria", "nome", "category", "label") ?: return@mapNotNull null
            val variation = obj.doubleField(
                "variacao_30d", "variacao_media_30d", "variacao_pct", "variacao", "variation_30d", "delta_30d"
            ) ?: return@mapNotNull null
            val date = formatShortDate(obj.stringField("data", "ultima_leitura", "referencia") ?: rootDate)
            CategoryPriceIndexEntry(
                categoryName = name,
                normalizedKey = MergePriceHistoryWithPrecedenceUseCase.normalizeKey(name),
                variation30dPercent = variation,
                referenceDateLabel = date
            )
        }
    }

    private fun parseCategoryIndexCsv(raw: String): List<CategoryPriceIndexEntry> {
        return parseCsvRows(raw).mapNotNull { row ->
            val name = row.firstValue("categoria", "nome", "category") ?: return@mapNotNull null
            val variation = parseFlexibleDouble(
                row.firstValue("variacao_30d", "variacao_media_30d", "variacao_pct", "variacao", "delta_30d")
            ) ?: return@mapNotNull null
            val date = formatShortDate(row.firstValue("data", "ultima_leitura", "referencia").orEmpty())
            CategoryPriceIndexEntry(
                categoryName = name,
                normalizedKey = MergePriceHistoryWithPrecedenceUseCase.normalizeKey(name),
                variation30dPercent = variation,
                referenceDateLabel = date
            )
        }
    }

    private fun parseComponentIndexJson(raw: String, json: Json): Map<String, ComponentPriceIndexEntry> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyMap()
        val byType = mutableMapOf<String, MutableList<Pair<String, Double>>>()

        when (root) {
            is JsonArray -> collectComponentSeriesFromArray(root, byType)
            is JsonObject -> {
                val arr = unwrapArray(root, listOf("series", "componentes", "dados", "data", "items"))
                if (arr != null) {
                    collectComponentSeriesFromArray(arr, byType)
                } else {
                    // Map format: { "ssd": [...], "memoria_ram": [...], "placa_de_video": [...] }
                    root.entries.forEach { (key, value) ->
                        val type = classifyComponentKey(key) ?: return@forEach
                        val points = (value as? JsonArray).orEmpty().mapNotNull { item ->
                            when (item) {
                                is JsonPrimitive -> item.doubleOrNull?.let { "" to it }
                                is JsonObject -> {
                                    val v = item.doubleField("indice", "valor", "base_100", "index", "value")
                                    val d = item.stringField("data", "date").orEmpty()
                                    v?.let { d to it }
                                }
                                else -> null
                            }
                        }
                        if (points.isNotEmpty()) {
                            byType.getOrPut(type) { mutableListOf() }.addAll(points)
                        }
                    }
                }
            }
            else -> Unit
        }

        return buildComponentEntries(byType)
    }

    private fun collectComponentSeriesFromArray(
        arr: JsonArray,
        target: MutableMap<String, MutableList<Pair<String, Double>>>
    ) {
        arr.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val date = obj.stringField("data", "date", "dia").orEmpty()
            val explicitComp = obj.stringField("componente", "tipo", "categoria", "nome", "component")
            if (explicitComp != null) {
                val type = classifyComponentKey(explicitComp)
                val value = obj.doubleField("indice", "valor", "base_100", "index", "value")
                if (type != null && value != null) {
                    target.getOrPut(type) { mutableListOf() }.add(date to value)
                }
            } else {
                // Wide daily row: { "data": "2026-11-27", "ssd": 96.4, "ram": 103.1, "gpu": 98.2 }
                obj.entries.forEach { (k, v) ->
                    val type = classifyComponentKey(k) ?: return@forEach
                    val num = (v as? JsonPrimitive)?.doubleOrNull ?: return@forEach
                    target.getOrPut(type) { mutableListOf() }.add(date to num)
                }
            }
        }
    }

    private fun parseComponentIndexCsv(raw: String): Map<String, ComponentPriceIndexEntry> {
        val byType = mutableMapOf<String, MutableList<Pair<String, Double>>>()
        parseCsvRows(raw).forEach { row ->
            val date = row.firstValue("data", "date", "dia").orEmpty()
            val explicitComp = row.firstValue("componente", "tipo", "categoria", "nome")
            if (explicitComp != null) {
                val type = classifyComponentKey(explicitComp)
                val value = parseFlexibleDouble(row.firstValue("indice", "valor", "base_100", "index", "value"))
                if (type != null && value != null) {
                    byType.getOrPut(type) { mutableListOf() }.add(date to value)
                }
            } else {
                row.entries.forEach { (k, v) ->
                    val type = classifyComponentKey(k) ?: return@forEach
                    val num = parseFlexibleDouble(v) ?: return@forEach
                    byType.getOrPut(type) { mutableListOf() }.add(date to num)
                }
            }
        }
        return buildComponentEntries(byType)
    }

    private fun buildComponentEntries(
        byType: Map<String, List<Pair<String, Double>>>
    ): Map<String, ComponentPriceIndexEntry> {
        return byType.mapValues { (type, rawPoints) ->
            val sorted = rawPoints.sortedBy { it.first }
            val values = sorted.map { it.second }.takeLast(90)
            val latest = values.lastOrNull() ?: 100.0
            val baseline30 = values.dropLast(1).takeLast(30).firstOrNull()
            val change30 = if (baseline30 != null && baseline30 > 0.0) {
                ((latest - baseline30) / baseline30) * 100.0
            } else {
                null
            }
            val label = when (type) {
                "SSD" -> "SSD"
                "RAM" -> "Memória RAM"
                "GPU" -> "Placa de vídeo"
                else -> type
            }
            ComponentPriceIndexEntry(
                componentType = type,
                label = label,
                latestIndexBase100 = latest,
                changePercent30d = change30,
                referenceDateLabel = formatShortDate(sorted.lastOrNull()?.first.orEmpty()),
                seriesValues = values
            )
        }
    }

    private fun parseWeeklyRadarJson(raw: String, json: Json): List<WeeklyRadarEntry> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val edition = (root as? JsonObject)?.stringField("edicao", "semana", "edition").orEmpty()
        val array = unwrapArray(root, listOf("destaques", "itens", "categorias", "radar", "relatorio", "data"))
            ?: return emptyList()

        return array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val cat = obj.stringField("categoria", "segmento", "category", "titulo").orEmpty()
            val headline = obj.stringField("resumo", "titulo", "destaque", "descricao", "headline").orEmpty()
            if (cat.isBlank() && headline.isBlank()) return@mapNotNull null
            WeeklyRadarEntry(
                edition = obj.stringField("edicao", "semana", "edition") ?: edition,
                categoryName = cat.ifBlank { headline },
                headline = headline,
                variationPercent = obj.doubleField("variacao", "variacao_pct", "delta", "variation")
            )
        }
    }

    private fun parseWeeklyRadarCsv(raw: String): List<WeeklyRadarEntry> {
        return parseCsvRows(raw).mapNotNull { row ->
            val cat = row.firstValue("categoria", "segmento", "category").orEmpty()
            val headline = row.firstValue("resumo", "titulo", "destaque", "descricao").orEmpty()
            if (cat.isBlank() && headline.isBlank()) return@mapNotNull null
            WeeklyRadarEntry(
                edition = row.firstValue("edicao", "semana", "edition").orEmpty(),
                categoryName = cat.ifBlank { headline },
                headline = headline,
                variationPercent = parseFlexibleDouble(row.firstValue("variacao", "variacao_pct", "delta"))
            )
        }
    }

    private fun parseEntityNameList(raw: String, keys: List<String>, json: Json): List<String> {
        val trimmed = raw.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
            val array = unwrapArray(root, keys) ?: return emptyList()
            return array.mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    is JsonObject -> el.stringField("nome", "name", "titulo", "label", "categoria", "loja")
                    else -> null
                }
            }
        }
        return parseCsvRows(trimmed).mapNotNull { row ->
            row.firstValue("nome", "name", "categoria", "loja", "titulo", "label")
        }
    }

    private fun classifyComponentKey(raw: String): String? {
        val key = MergePriceHistoryWithPrecedenceUseCase.normalizeKey(raw)
        return when {
            key.contains("ssd") || key.contains("nvme") -> "SSD"
            key.contains("ram") || key.contains("memoria") -> "RAM"
            key.contains("gpu") || key.contains("placa de video") || key.contains("video") -> "GPU"
            else -> null
        }
    }

    private fun tokenizeTitle(raw: String): Set<String> {
        return MergePriceHistoryWithPrecedenceUseCase.normalizeKey(raw)
            .split(" ")
            .filter { it.length >= 2 && !stopWords.contains(it) }
            .toSet()
    }

    private fun extractDimensionalSpecs(tokens: Set<String>): Map<String, Set<String>> {
        val result = mutableMapOf<String, MutableSet<String>>()
        val regex = Regex("""^(\d+)(tb|gb|mb|mah|hz|w|pol|v)$""")
        tokens.forEach { token ->
            val match = regex.matchEntire(token) ?: return@forEach
            val amount = match.groupValues[1].toLongOrNull() ?: return@forEach
            val unit = match.groupValues[2]
            val (dimension, normalizedValue) = when (unit) {
                "tb" -> "STORAGE_MB" to "${amount * 1024L * 1024L}"
                "gb" -> "STORAGE_MB" to "${amount * 1024L}"
                "mb" -> "STORAGE_MB" to "$amount"
                "hz" -> "HZ" to "$amount"
                "w" -> "WATT" to "$amount"
                "mah" -> "BATTERY" to "$amount"
                "pol" -> "SCREEN" to "$amount"
                "v" -> "VOLT" to "$amount"
                else -> return@forEach
            }
            result.getOrPut(dimension) { mutableSetOf() }.add(normalizedValue)
        }
        return result
    }

    private fun isValidGtinChecksum(digits: String): Boolean {
        if (digits.length !in setOf(8, 12, 13, 14)) return false
        val nums = digits.map { it - '0' }
        val check = nums.last()
        var sum = 0
        val body = nums.dropLast(1).reversed()
        body.forEachIndexed { idx, digit ->
            sum += digit * if (idx % 2 == 0) 3 else 1
        }
        val expected = (10 - (sum % 10)) % 10
        return check == expected
    }

    private fun unwrapObject(root: JsonElement, keys: List<String>): JsonObject? {
        val obj = root as? JsonObject ?: return null
        for (key in keys) {
            val child = obj[key]
            if (child is JsonObject) return child
        }
        return obj
    }

    private fun unwrapArray(root: JsonElement, keys: List<String>): JsonArray? {
        if (root is JsonArray) return root
        val obj = root as? JsonObject ?: return null
        for (key in keys) {
            val child = obj[key]
            if (child is JsonArray) return child
        }
        return obj.values.firstOrNull { it is JsonArray } as? JsonArray
    }

    private fun JsonObject.stringField(vararg keys: String): String? {
        for (key in keys) {
            val value = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun JsonObject.doubleField(vararg keys: String): Double? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            prim.doubleOrNull?.let { return it }
            parseFlexibleDouble(prim.contentOrNull)?.let { return it }
        }
        return null
    }

    private fun JsonObject.intField(vararg keys: String): Int? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            prim.intOrNull?.let { return it }
            prim.doubleOrNull?.toInt()?.let { return it }
        }
        return null
    }

    private fun JsonObject.longField(vararg keys: String): Long? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            prim.longOrNull?.let { return it }
            prim.contentOrNull?.replace(".", "")?.replace(",", "")?.toLongOrNull()?.let { return it }
        }
        return null
    }

    private fun JsonObject.booleanField(vararg keys: String): Boolean? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            prim.booleanOrNull?.let { return it }
        }
        return null
    }

    private fun Map<String, String>.firstValue(vararg keys: String): String? {
        for (key in keys) {
            val v = this[key]?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun parseFlexibleDouble(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("R$", "")
            .replace("%", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        // Handle Brazilian decimal comma (e.g. "1.299,90" or "-4,2") vs dot decimal
        val normalized = if (cleaned.contains(",") && cleaned.contains(".")) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(",")) {
            cleaned.replace(",", ".")
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() && abs(it) < 1e9 }
    }

    private fun parseIsoDateMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd",
            "dd/MM/yyyy"
        )
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(clean.take(pattern.replace("'", "").length))
            }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return null
    }

    fun formatShortDate(raw: String): String {
        if (raw.isBlank()) return ""
        val millis = parseIsoDateMillis(raw) ?: return raw.take(10)
        return SimpleDateFormat("dd/MM", Locale.forLanguageTag("pt-BR")).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(java.util.Date(millis))
    }

    private fun detectCsvDelimiter(headerLine: String): Char {
        val semicolons = headerLine.count { it == ';' }
        val commas = headerLine.count { it == ',' }
        return if (semicolons > commas) ';' else ','
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
