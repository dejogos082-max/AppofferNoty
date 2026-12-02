package com.example.data.remote

import android.net.Uri
import android.text.Html
import android.util.Log
import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.AffiliatePlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Structured metadata and ranked featured product photos extracted automatically
 * from an e-commerce product or affiliate link (including short links).
 */
data class LinkPreviewResult(
    val sourceUrl: String,
    val finalUrl: String,
    val detectedPlatform: AffiliatePlatform?,
    val featuredImageUrl: String?,
    val candidateImages: List<String> = emptyList(),
    val suggestedTitle: String? = null,
    val suggestedPromoPrice: Double? = null,
    val suggestedOriginalPrice: Double? = null,
    val extractionSource: String = ""
)

sealed interface LinkPreviewUiState {
    data object Idle : LinkPreviewUiState
    data object Loading : LinkPreviewUiState
    data class Ready(val result: LinkPreviewResult) : LinkPreviewUiState
    data class Unavailable(
        val message: String,
        val detectedPlatform: AffiliatePlatform? = null
    ) : LinkPreviewUiState
}

@Singleton
class LinkPhotoExtractor @Inject constructor(
    private val json: Json,
    private val themePreferencesRepository: ThemePreferencesRepository
) {
    private val previewCache = ConcurrentHashMap<String, LinkPreviewResult>()
    private val negativeCache = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, Deferred<LinkPreviewResult>>()
    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Dedicated client with manual redirect validation so every hop passes public-HTTPS checks
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    fun peekCached(rawUrl: String): LinkPreviewResult? =
        previewCache[normalizeCacheKey(rawUrl)]

    fun peekCachedFeaturedPhoto(rawUrl: String): String? =
        peekCached(rawUrl)?.featuredImageUrl?.takeIf { it.startsWith("https://") }

    fun isNegativeCached(rawUrl: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val key = normalizeCacheKey(rawUrl)
        if (key.isBlank()) return true
        val failedAt = negativeCache[key] ?: return false
        if (nowMillis - failedAt <= NEGATIVE_CACHE_TTL_MS) return true
        negativeCache.remove(key)
        return false
    }

    suspend fun extract(rawUrl: String, forceRefresh: Boolean = false): LinkPreviewResult {
        val trimmed = rawUrl.trim()
        val key = normalizeCacheKey(trimmed)

        if (!forceRefresh) {
            previewCache[key]?.let { return it }
            if (isNegativeCached(trimmed)) {
                return LinkPreviewResult(
                    sourceUrl = trimmed,
                    finalUrl = trimmed,
                    detectedPlatform = detectPlatform(trimmed),
                    featuredImageUrl = null,
                    extractionSource = "negative_cache"
                )
            }
            inFlight[key]?.let { existing ->
                return existing.await()
            }
        } else {
            negativeCache.remove(key)
        }

        val deferred = resolverScope.async {
            try {
                performExtraction(trimmed)
            } finally {
                inFlight.remove(key)
            }
        }

        if (!forceRefresh) {
            val previous = inFlight.putIfAbsent(key, deferred)
            if (previous != null) {
                deferred.cancel()
                return previous.await()
            }
        }

        val result = deferred.await()
        if (result.featuredImageUrl != null) {
            negativeCache.remove(key)
            previewCache[key] = result
        } else {
            if (negativeCache.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
                negativeCache.clear()
            }
            negativeCache[key] = System.currentTimeMillis()
            if (result.detectedPlatform != null) {
                previewCache[key] = result
            }
        }
        return result
    }

    private suspend fun performExtraction(rawUrl: String): LinkPreviewResult = withContext(Dispatchers.IO) {
        val initialPlatform = detectPlatform(rawUrl)
        if (!isSafePublicHttpsUrl(rawUrl)) {
            return@withContext LinkPreviewResult(
                sourceUrl = rawUrl,
                finalUrl = rawUrl,
                detectedPlatform = initialPlatform,
                featuredImageUrl = null,
                extractionSource = "blocked_url"
            )
        }

        val candidates = LinkedHashSet<String>()
        var suggestedTitle: String? = null
        var suggestedPromoPrice: Double? = null
        var suggestedOriginalPrice: Double? = null
        var sourceLabel = ""

        // Step 1: Resolve short-link redirects safely and fetch bounded HTML
        val fetched = fetchSafeHtml(rawUrl)
        val finalUrl = fetched?.finalUrl ?: rawUrl
        val html = fetched?.html.orEmpty()
        val detectedPlatform = detectPlatform(finalUrl) ?: initialPlatform

        // Step 2: Mercado Livre native item API (highest quality gallery + exact title/prices)
        val mlItemId = extractMercadoLivreItemId(rawUrl)
            ?: extractMercadoLivreItemId(finalUrl)
            ?: extractMercadoLivreItemIdFromHtml(html)
        if (mlItemId != null) {
            fetchMercadoLivreItemMetadata(mlItemId)?.let { mlMeta ->
                mlMeta.images.forEach { addIfValidProductImage(candidates, it, finalUrl) }
                if (suggestedTitle.isNullOrBlank()) suggestedTitle = mlMeta.title
                if (suggestedPromoPrice == null) suggestedPromoPrice = mlMeta.promoPrice
                if (suggestedOriginalPrice == null) suggestedOriginalPrice = mlMeta.originalPrice
                if (mlMeta.images.isNotEmpty()) sourceLabel = "Mercado Livre"
            }
        }

        // Step 3: Platform-specific high-resolution HTML extractors
        if (html.isNotBlank()) {
            when (detectedPlatform) {
                AffiliatePlatform.AMAZON -> {
                    extractAmazonImages(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
                    if (suggestedTitle.isNullOrBlank()) suggestedTitle = extractAmazonTitle(html)
                    val (amzPromo, amzOrig) = extractAmazonPrices(html)
                    if (suggestedPromoPrice == null) suggestedPromoPrice = amzPromo
                    if (suggestedOriginalPrice == null) suggestedOriginalPrice = amzOrig
                    if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "Amazon"
                }

                AffiliatePlatform.MERCADO_LIVRE -> {
                    extractMercadoLivreHtmlImages(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
                    if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "Mercado Livre"
                }

                AffiliatePlatform.MAGALU -> {
                    extractMagaluImages(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
                    if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "Magalu"
                }

                AffiliatePlatform.SHOPEE -> {
                    extractShopeeImages(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
                    if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "Shopee"
                }

                null -> Unit
            }

            // Step 4: Universal JSON-LD Product schema
            val ldData = extractJsonLdProduct(html)
            ldData.images.forEach { addIfValidProductImage(candidates, it, finalUrl) }
            if (suggestedTitle.isNullOrBlank()) suggestedTitle = ldData.title
            if (suggestedPromoPrice == null) suggestedPromoPrice = ldData.promoPrice
            if (suggestedOriginalPrice == null) suggestedOriginalPrice = ldData.originalPrice
            if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "JSON-LD"

            // Step 5: OpenGraph / Twitter Card / link rel=image_src
            extractMetaImages(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
            if (suggestedTitle.isNullOrBlank()) {
                suggestedTitle = extractMetaContent(html, "og:title")
                    ?: extractMetaContent(html, "twitter:title")
                    ?: extractHtmlTitle(html)
            }
            if (suggestedPromoPrice == null) {
                suggestedPromoPrice = parsePriceString(
                    extractMetaContent(html, "product:price:amount")
                        ?: extractMetaContent(html, "og:price:amount")
                )
            }
            if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "OpenGraph"

            // Step 6: High-resolution product <img> fallback if still empty
            if (candidates.isEmpty()) {
                extractFallbackImgTags(html).forEach { addIfValidProductImage(candidates, it, finalUrl) }
                if (candidates.isNotEmpty() && sourceLabel.isBlank()) sourceLabel = "Página"
            }
        }

        val rankedImages = deduplicateByProductImageIdentity(candidates.toList()).take(MAX_CANDIDATES)
        val cleanTitle = suggestedTitle
            ?.let(::cleanExtractedTitle)
            ?.takeIf { it.length >= 3 }
        val normalizedPromo = suggestedPromoPrice?.takeIf { it > 0.0 && it < 500_000.0 }
        val normalizedOrig = suggestedOriginalPrice
            ?.takeIf { it > 0.0 && it < 500_000.0 }
            ?.let { orig -> if (normalizedPromo != null && orig < normalizedPromo) normalizedPromo else orig }

        LinkPreviewResult(
            sourceUrl = rawUrl,
            finalUrl = finalUrl,
            detectedPlatform = detectedPlatform,
            featuredImageUrl = rankedImages.firstOrNull(),
            candidateImages = rankedImages,
            suggestedTitle = cleanTitle,
            suggestedPromoPrice = normalizedPromo,
            suggestedOriginalPrice = normalizedOrig,
            extractionSource = sourceLabel
        )
    }

    private data class FetchedPage(val finalUrl: String, val html: String)

    private fun fetchSafeHtml(startUrl: String): FetchedPage? {
        var currentUrl = startUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!isSafePublicHttpsUrl(currentUrl)) return null
            val request = Request.Builder()
                .url(currentUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code in 300..399) {
                        val location = response.header("Location")?.trim() ?: return FetchedPage(currentUrl, "")
                        val resolved = resolveRelativeUrl(currentUrl, location) ?: return FetchedPage(currentUrl, "")
                        currentUrl = resolved
                        return@use
                    }

                    val body = response.body ?: return FetchedPage(currentUrl, "")
                    val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                    if (contentType.isNotBlank() &&
                        !contentType.contains("html") &&
                        !contentType.contains("xml") &&
                        !contentType.contains("json") &&
                        !contentType.contains("text")
                    ) {
                        return FetchedPage(currentUrl, "")
                    }

                    val bytes = readBoundedBytes(body.byteStream(), MAX_HTML_BYTES)
                    return FetchedPage(currentUrl, bytes.toString(Charsets.UTF_8))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Fetch hop $hop failed for host: ${Uri.parse(currentUrl).host} (${e.javaClass.simpleName})")
                return FetchedPage(currentUrl, "")
            }
        }
        return FetchedPage(currentUrl, "")
    }

    private data class ExtractedMeta(
        val images: List<String> = emptyList(),
        val title: String? = null,
        val promoPrice: Double? = null,
        val originalPrice: Double? = null
    )

    private suspend fun fetchMercadoLivreItemMetadata(itemId: String): ExtractedMeta? {
        val apiUrl = "https://api.mercadolibre.com/items/$itemId"
        if (!isSafePublicHttpsUrl(apiUrl)) return null
        val token = runCatching { themePreferencesRepository.preferencesFlow.first().mercadoLivreBearerToken.trim() }
            .getOrDefault("")
        val requestBuilder = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "FrontMKOffersAndroid/2.0")
        if (token.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        return try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyBytes = response.body?.byteStream()?.let { readBoundedBytes(it, MAX_JSON_BYTES) } ?: return null
                val root = json.parseToJsonElement(bodyBytes.toString(Charsets.UTF_8)).jsonObject
                val images = mutableListOf<String>()
                root["pictures"]?.let { picsEl ->
                    if (picsEl is JsonArray) {
                        picsEl.forEach { pic ->
                            val obj = pic as? JsonObject ?: return@forEach
                            val url = obj["secure_url"]?.jsonPrimitive?.contentOrNull
                                ?: obj["url"]?.jsonPrimitive?.contentOrNull
                            if (!url.isNullOrBlank()) {
                                images.add(upgradeMercadoLivreImage(url))
                            }
                        }
                    }
                }
                val thumb = root["secure_thumbnail"]?.jsonPrimitive?.contentOrNull
                    ?: root["thumbnail"]?.jsonPrimitive?.contentOrNull
                if (!thumb.isNullOrBlank()) {
                    images.add(upgradeMercadoLivreImage(thumb))
                }
                val title = root["title"]?.jsonPrimitive?.contentOrNull
                val price = root["price"]?.jsonPrimitive?.doubleOrNull
                val originalPrice = root["original_price"]?.jsonPrimitive?.doubleOrNull
                ExtractedMeta(
                    images = images,
                    title = title,
                    promoPrice = price,
                    originalPrice = originalPrice
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun extractMercadoLivreItemId(url: String): String? {
        val match = ML_ITEM_ID_REGEX.find(url) ?: return null
        val digits = match.groupValues[1]
        return if (digits.length in 7..14) "MLB$digits" else null
    }

    private fun extractMercadoLivreItemIdFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val match = ML_HTML_ITEM_ID_REGEX.find(html) ?: return null
        val digits = match.groupValues[1]
        return if (digits.length in 7..14) "MLB$digits" else null
    }

    private fun extractMercadoLivreHtmlImages(html: String): List<String> {
        val found = LinkedHashSet<String>()
        ML_STATIC_IMG_REGEX.findAll(html).take(20).forEach { match ->
            found.add(upgradeMercadoLivreImage(match.value))
        }
        return found.toList()
    }

    private fun upgradeMercadoLivreImage(raw: String): String {
        val https = raw.trim().replace("http://", "https://")
        return https.replace(Regex("-([IVS])\\.(jpg|jpeg|webp)$", RegexOption.IGNORE_CASE), "-O.$2")
    }

    private fun extractAmazonImages(html: String): List<String> {
        val found = LinkedHashSet<String>()
        AMAZON_HIRES_REGEX.findAll(html).take(12).forEach { match ->
            found.add(unescapeJsonUrl(match.groupValues[1]))
        }
        AMAZON_LARGE_REGEX.findAll(html).take(12).forEach { match ->
            found.add(unescapeJsonUrl(match.groupValues[1]))
        }
        AMAZON_DYNAMIC_IMG_REGEX.findAll(html).take(12).forEach { match ->
            found.add(unescapeJsonUrl(match.value))
        }
        return found.toList()
    }

    private fun extractAmazonTitle(html: String): String? {
        val match = AMAZON_TITLE_REGEX.find(html) ?: return null
        return match.groupValues[1].trim()
    }

    private fun extractAmazonPrices(html: String): Pair<Double?, Double?> {
        val priceAmount = AMAZON_PRICE_AMOUNT_REGEX.find(html)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val offscreenMatches = AMAZON_BRL_PRICE_REGEX.findAll(html)
            .mapNotNull { parsePriceString(it.groupValues[1]) }
            .filter { it in 1.0..500_000.0 }
            .distinct()
            .take(3)
            .toList()
        val promo = priceAmount ?: offscreenMatches.firstOrNull()
        val original = offscreenMatches.firstOrNull { promo != null && it > promo }
        return promo to original
    }

    private fun extractMagaluImages(html: String): List<String> {
        val found = LinkedHashSet<String>()
        MAGALU_IMG_REGEX.findAll(html).take(24).forEach { match ->
            val url = match.value
            // Upgrade small Magalu thumbnails (e.g. 210x210 or 420x420) to crisp 800x560 product shots
            val upgraded = url.replace(Regex("/\\d{2,3}x\\d{2,3}/"), "/800x560/")
            found.add(upgraded)
        }
        return found.toList()
    }

    private fun extractShopeeImages(html: String): List<String> {
        val found = LinkedHashSet<String>()
        SHOPEE_IMG_REGEX.findAll(html).take(16).forEach { match ->
            found.add(match.value)
        }
        return found.toList()
    }

    private fun extractJsonLdProduct(html: String): ExtractedMeta {
        val images = LinkedHashSet<String>()
        var title: String? = null
        var promoPrice: Double? = null
        var originalPrice: Double? = null

        JSON_LD_SCRIPT_REGEX.findAll(html).take(8).forEach { match ->
            val rawJson = match.groupValues[1].trim()
            if (rawJson.isBlank() || rawJson.length > 120_000) return@forEach
            val parsed = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return@forEach
            collectProductNodes(parsed).forEach { product ->
                if (title.isNullOrBlank()) {
                    title = product["name"]?.jsonPrimitive?.contentOrNull
                }
                product["image"]?.let { imgEl ->
                    extractImagesFromJsonElement(imgEl).forEach { images.add(it) }
                }
                val offersEl = product["offers"]
                if (offersEl != null) {
                    val offerObj = when (offersEl) {
                        is JsonObject -> offersEl
                        is JsonArray -> offersEl.firstOrNull() as? JsonObject
                        else -> null
                    }
                    if (offerObj != null) {
                        val p = parseJsonPrice(offerObj["price"]) ?: parseJsonPrice(offerObj["lowPrice"])
                        val hi = parseJsonPrice(offerObj["highPrice"])
                        if (promoPrice == null && p != null) promoPrice = p
                        if (originalPrice == null && hi != null && (promoPrice == null || hi > promoPrice!!)) {
                            originalPrice = hi
                        }
                    }
                }
            }
        }
        return ExtractedMeta(
            images = images.toList(),
            title = title,
            promoPrice = promoPrice,
            originalPrice = originalPrice
        )
    }

    private fun collectProductNodes(element: JsonElement): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        when (element) {
            is JsonObject -> {
                val typeStr = element["@type"]?.toString().orEmpty()
                if (typeStr.contains("Product", ignoreCase = true)) {
                    out.add(element)
                }
                element["@graph"]?.let { graph ->
                    out.addAll(collectProductNodes(graph))
                }
            }

            is JsonArray -> {
                element.forEach { child ->
                    out.addAll(collectProductNodes(child))
                }
            }

            else -> Unit
        }
        return out
    }

    private fun extractImagesFromJsonElement(el: JsonElement): List<String> = when (el) {
        is JsonPrimitive -> listOfNotNull(el.contentOrNull)
        is JsonArray -> el.flatMap { extractImagesFromJsonElement(it) }
        is JsonObject -> listOfNotNull(
            el["url"]?.jsonPrimitive?.contentOrNull,
            el["contentUrl"]?.jsonPrimitive?.contentOrNull
        )
    }

    private fun parseJsonPrice(el: JsonElement?): Double? {
        val prim = el as? JsonPrimitive ?: return null
        return prim.doubleOrNull ?: parsePriceString(prim.contentOrNull)
    }

    private fun extractMetaImages(html: String): List<String> {
        val keys = listOf(
            "og:image:secure_url",
            "og:image",
            "twitter:image:src",
            "twitter:image",
            "image"
        )
        val found = LinkedHashSet<String>()
        keys.forEach { key ->
            extractAllMetaContents(html, key).forEach { found.add(it) }
        }
        LINK_IMAGE_SRC_REGEX.findAll(html).take(4).forEach { match ->
            match.groupValues[1].takeIf { it.isNotBlank() }?.let { found.add(it) }
        }
        return found.toList()
    }

    private fun extractMetaContent(html: String, key: String): String? =
        extractAllMetaContents(html, key).firstOrNull()

    private fun extractAllMetaContents(html: String, key: String): List<String> {
        val results = mutableListOf<String>()
        META_TAG_REGEX.findAll(html).forEach { tagMatch ->
            val tag = tagMatch.value
            val prop = ATTR_PROPERTY_OR_NAME_REGEX.find(tag)?.groupValues?.getOrNull(2)
            if (prop != null && prop.equals(key, ignoreCase = true)) {
                val content = ATTR_CONTENT_REGEX.find(tag)?.groupValues?.getOrNull(2)
                if (!content.isNullOrBlank()) {
                    results.add(unescapeHtml(content))
                }
            }
        }
        return results
    }

    private fun extractHtmlTitle(html: String): String? =
        HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeHtml)

    private fun extractFallbackImgTags(html: String): List<String> {
        val found = LinkedHashSet<String>()
        IMG_SRC_REGEX.findAll(html).take(30).forEach { match ->
            val candidate = unescapeHtml(match.groupValues[2])
            if (candidate.contains(".jpg", ignoreCase = true) ||
                candidate.contains(".jpeg", ignoreCase = true) ||
                candidate.contains(".webp", ignoreCase = true) ||
                candidate.contains(".png", ignoreCase = true)
            ) {
                found.add(candidate)
            }
        }
        return found.toList()
    }

    private fun addIfValidProductImage(
        target: MutableSet<String>,
        rawCandidate: String,
        baseUrl: String
    ) {
        val cleaned = normalizeImageUrl(rawCandidate, baseUrl) ?: return
        if (!isLikelyProductPhoto(cleaned)) return
        if (!isSafeImageUrlSyntax(cleaned)) return
        target.add(cleaned)
    }

    private fun normalizeImageUrl(raw: String, baseUrl: String): String? {
        val unescaped = unescapeJsonUrl(unescapeHtml(raw)).trim()
        if (unescaped.isBlank() || unescaped.startsWith("data:", ignoreCase = true)) return null
        val resolved = when {
            unescaped.startsWith("https://", ignoreCase = true) -> unescaped
            unescaped.startsWith("http://", ignoreCase = true) -> "https://" + unescaped.removePrefix("http://")
            unescaped.startsWith("//") -> "https:$unescaped"
            else -> resolveRelativeUrl(baseUrl, unescaped) ?: return null
        }
        return resolved.takeIf { it.startsWith("https://") && it.length <= 600 }
    }

    private fun isLikelyProductPhoto(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        if (lower.endsWith(".svg") || lower.contains(".svg?")) return false
        if (lower.endsWith(".ico") || lower.contains("favicon")) return false
        val blockedTokens = listOf(
            "logo",
            "sprite",
            "pixel",
            "1x1",
            "spacer",
            "blank.",
            "placeholder",
            "avatar",
            "icon",
            "badge",
            "flag",
            "doubleclick",
            "facebook.com/tr",
            "google-analytics",
            "googletagmanager",
            "captcha",
            "fls-na.amazon",
            "nav-sprite",
            "prime_logo",
            "mercado-livre-logo",
            "brand"
        )
        return blockedTokens.none { token -> lower.contains(token) }
    }

    private fun deduplicateByProductImageIdentity(urls: List<String>): List<String> {
        val seenKeys = HashSet<String>()
        val result = mutableListOf<String>()
        for (url in urls) {
            val identity = buildImageIdentityKey(url)
            if (seenKeys.add(identity)) {
                result.add(url)
            }
        }
        return result
    }

    private fun buildImageIdentityKey(url: String): String {
        // Deduplicate Amazon resized variants (_SL1500_, _SX300_, etc.) of the same photo
        AMAZON_IMAGE_ID_REGEX.find(url)?.let { return "amz:${it.groupValues[1]}" }
        // Deduplicate Mercado Livre D_NQ_NP_ variants (-I, -O, -V)
        ML_IMAGE_ID_REGEX.find(url)?.let { return "ml:${it.groupValues[1]}" }
        return url.substringBefore("?").lowercase(Locale.US)
    }

    private fun cleanExtractedTitle(raw: String): String {
        val decoded = unescapeHtml(raw).replace(Regex("\\s+"), " ").trim()
        // Strip common trailing store suffixes like " | MercadoLivre", " : Amazon.com.br"
        val stripped = decoded
            .replace(Regex("\\s*[|\\-–:]\\s*(Mercado\\s*Livre.*|Amazon\\.com\\.br.*|Shopee.*|Magazine\\s*Luiza.*|Magalu.*)$", RegexOption.IGNORE_CASE), "")
            .trim()
        return (stripped.ifBlank { decoded }).take(140)
    }

    private fun parsePriceString(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(Regex("[^0-9.,]"), "").trim()
        if (cleaned.isBlank()) return null
        val normalized = when {
            cleaned.contains(",") && cleaned.contains(".") -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    cleaned.replace(".", "").replace(",", ".")
                } else {
                    cleaned.replace(",", "")
                }
            }
            cleaned.contains(",") -> cleaned.replace(",", ".")
            else -> cleaned
        }
        return normalized.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun unescapeJsonUrl(raw: String): String =
        raw.replace("\\/", "/").replace("\\u002F", "/").replace("\\u0026", "&")

    private fun unescapeHtml(raw: String): String =
        runCatching {
            Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
        }.getOrElse {
            raw.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String? = runCatching {
        val base = URI(baseUrl)
        val resolved = base.resolve(relative).toString()
        if (resolved.startsWith("https://", ignoreCase = true)) resolved else null
    }.getOrNull()

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun normalizeCacheKey(rawUrl: String): String =
        rawUrl.trim().lowercase(Locale.US)

    /**
     * Syntactic HTTPS + host guard for image URLs before passing to Coil.
     */
    private fun isSafeImageUrlSyntax(rawUrl: String): Boolean {
        if (rawUrl.length < 12 || rawUrl.length > 600) return false
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (isDisallowedHostName(host)) return false
        return true
    }

    /**
     * Full public-HTTPS validation with DNS IP check to block loopback, link-local,
     * private networks, and cloud metadata endpoints before opening outbound requests.
     */
    fun isSafePublicHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.length < 10 || trimmed.length > 2048) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.US)?.trim() ?: return false
        if (host.isBlank() || isDisallowedHostName(host)) return false

        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.all { addr -> isPublicRoutableAddress(addr) }
        } catch (_: Exception) {
            false
        }
    }

    private fun isDisallowedHostName(host: String): Boolean {
        val clean = host.trim().removePrefix("[").removeSuffix("]")
        return clean == "localhost" ||
            clean.endsWith(".localhost") ||
            clean.endsWith(".local") ||
            clean.endsWith(".internal") ||
            clean == "0.0.0.0" ||
            clean == "::1" ||
            clean.startsWith("127.") ||
            clean.startsWith("10.") ||
            clean.startsWith("192.168.") ||
            clean.startsWith("169.254.") ||
            clean.startsWith("fc", ignoreCase = true) ||
            clean.startsWith("fd", ignoreCase = true) ||
            clean.startsWith("fe80:", ignoreCase = true) ||
            PRIVATE_172_REGEX.matches(clean)
    }

    private fun isPublicRoutableAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return false
        }
        when (addr) {
            is Inet4Address -> {
                val b = addr.address
                val first = b[0].toInt() and 0xFF
                val second = b[1].toInt() and 0xFF
                // Block 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 169.254.0.0/16, 192.0.0.0/24, 198.18.0.0/15
                if (first == 0) return false
                if (first == 100 && second in 64..127) return false
                if (first == 169 && second == 254) return false
                if (first == 198 && (second == 18 || second == 19)) return false
            }

            is Inet6Address -> {
                val b = addr.address
                val first = b[0].toInt() and 0xFF
                // Block Unique Local Addresses (fc00::/7)
                if ((first and 0xFE) == 0xFC) return false
            }
        }
        return true
    }

    companion object {
        private const val TAG = "LinkPhotoExtractor"
        private const val MAX_REDIRECTS = 5
        private const val MAX_HTML_BYTES = 512 * 1024
        private const val MAX_JSON_BYTES = 256 * 1024
        private const val MAX_CANDIDATES = 6
        private const val NEGATIVE_CACHE_TTL_MS = 10 * 60 * 1000L
        private const val MAX_NEGATIVE_CACHE_ENTRIES = 512

        @Volatile
        private var globalInstance: LinkPhotoExtractor? = null

        fun attachGlobal(instance: LinkPhotoExtractor) {
            globalInstance = instance
        }

        fun peekGlobalPhoto(affiliateUrl: String): String? =
            globalInstance?.peekCachedFeaturedPhoto(affiliateUrl)

        fun isGloballyNegativeCached(affiliateUrl: String): Boolean =
            globalInstance?.isNegativeCached(affiliateUrl) ?: false

        suspend fun resolveGlobalPhoto(affiliateUrl: String): String? {
            val extractor = globalInstance ?: return null
            if (affiliateUrl.isBlank()) return null
            if (extractor.isNegativeCached(affiliateUrl)) return null
            return runCatching {
                extractor.extract(affiliateUrl).featuredImageUrl
            }.getOrNull()
        }

        fun detectPlatform(rawUrl: String): AffiliatePlatform? {
            val host = runCatching { Uri.parse(rawUrl.trim()).host?.lowercase(Locale.US) }
                .getOrNull()
                ?: return null
            return when {
                host.contains("mercadolivre") ||
                    host.contains("mercadolibre") ||
                    host == "meli.la" ||
                    host.endsWith(".meli.la") ||
                    host.contains("mlstatic") -> AffiliatePlatform.MERCADO_LIVRE

                host.contains("amazon.") ||
                    host == "amzn.to" ||
                    host.endsWith(".amzn.to") ||
                    host == "amzn.eu" ||
                    host == "a.co" -> AffiliatePlatform.AMAZON

                host.contains("shopee.") ||
                    host == "shope.ee" ||
                    host.endsWith(".shope.ee") ||
                    host.contains("susercontent") -> AffiliatePlatform.SHOPEE

                host.contains("magazineluiza") ||
                    host.contains("magalu") ||
                    host == "mglu.io" ||
                    host.endsWith(".mglu.io") ||
                    host.contains("mlcdn.com.br") -> AffiliatePlatform.MAGALU

                else -> null
            }
        }

        private val ML_ITEM_ID_REGEX = Regex("MLB-?(\\d{7,14})", RegexOption.IGNORE_CASE)
        private val ML_HTML_ITEM_ID_REGEX = Regex("\"(?:item_id|itemId)\"\\s*:\\s*\"MLB(\\d{7,14})\"", RegexOption.IGNORE_CASE)
        private val ML_STATIC_IMG_REGEX = Regex("https?://http2\\.mlstatic\\.com/D_(?:NQ_NP(?:_2X)?|Q_NP)_[A-Za-z0-9_-]+\\.(?:jpg|jpeg|webp)", RegexOption.IGNORE_CASE)
        private val ML_IMAGE_ID_REGEX = Regex("D_(?:NQ_NP(?:_2X)?|Q_NP)_([A-Za-z0-9]+)", RegexOption.IGNORE_CASE)

        private val AMAZON_HIRES_REGEX = Regex("\"hiRes\"\\s*:\\s*\"(https://m\\.media-amazon\\.com/images/I/[^\"]+)\"")
        private val AMAZON_LARGE_REGEX = Regex("\"large\"\\s*:\\s*\"(https://m\\.media-amazon\\.com/images/I/[^\"]+)\"")
        private val AMAZON_DYNAMIC_IMG_REGEX = Regex("https://m\\.media-amazon\\.com/images/I/[A-Za-z0-9%+_-]+\\.(?:jpg|jpeg|png|webp)")
        private val AMAZON_IMAGE_ID_REGEX = Regex("/images/I/([A-Za-z0-9%+_-]+?)(?:\\._|\\.(?:jpg|jpeg|png|webp))", RegexOption.IGNORE_CASE)
        private val AMAZON_TITLE_REGEX = Regex("id=[\"']productTitle[\"'][^>]*>([^<]+)<", RegexOption.IGNORE_CASE)
        private val AMAZON_PRICE_AMOUNT_REGEX = Regex("\"priceAmount\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
        private val AMAZON_BRL_PRICE_REGEX = Regex("R\\$\\s*([0-9]{1,3}(?:\\.[0-9]{3})*,[0-9]{2})")

        private val MAGALU_IMG_REGEX = Regex("https://a-static\\.mlcdn\\.com\\.br/[^\"'\\s)<>]+\\.(?:jpg|jpeg|png|webp)", RegexOption.IGNORE_CASE)
        private val SHOPEE_IMG_REGEX = Regex("https://(?:down-br\\.img\\.susercontent\\.com|cf\\.shopee\\.com\\.br)/file/[A-Za-z0-9_-]+(?:\\.(?:jpg|jpeg|png|webp))?", RegexOption.IGNORE_CASE)

        private val JSON_LD_SCRIPT_REGEX = Regex("<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        private val META_TAG_REGEX = Regex("<meta\\s+[^>]{4,500}>", RegexOption.IGNORE_CASE)
        private val ATTR_PROPERTY_OR_NAME_REGEX = Regex("(?:property|name|itemprop)\\s*=\\s*([\"'])([^\"']+)\\1", RegexOption.IGNORE_CASE)
        private val ATTR_CONTENT_REGEX = Regex("content\\s*=\\s*([\"'])([^\"']+)\\1", RegexOption.IGNORE_CASE)
        private val LINK_IMAGE_SRC_REGEX = Regex("<link[^>]*rel=[\"']image_src[\"'][^>]*href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        private val HTML_TITLE_REGEX = Regex("<title[^>]*>([^<]{3,200})</title>", RegexOption.IGNORE_CASE)
        private val IMG_SRC_REGEX = Regex("<img[^>]*\\s(?:data-src|src)\\s*=\\s*([\"'])([^\"']+)\\1", RegexOption.IGNORE_CASE)
        private val PRIVATE_172_REGEX = Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\..*")
    }
}
