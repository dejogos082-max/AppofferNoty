package com.example.domain.usecases

import com.example.core.model.ComponentPriceIndexEntry
import com.example.core.model.MarketIndicatorsSnapshot
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.ProductMarketSnapshot
import java.text.Normalizer
import java.util.Locale

/**
 * Pure domain use case that merges official app/link price history with silent background
 * historical data while strictly preserving absolute precedence of app-registered and
 * official-link records.
 *
 * Precedence order per calendar day (UTC day bucket):
 * 1. Official offer current price / Firestore recorded snapshots
 * 2. Local Room cached snapshots
 * 3. External background daily points (fills ONLY missing historical days, up to 90 days)
 */
class MergePriceHistoryWithPrecedenceUseCase {

    fun mergeHistory(
        offerId: String,
        officialPromoPrice: Double,
        officialOriginalPrice: Double,
        officialDiscountPercent: Int,
        officialUpdatedAtMillis: Long,
        firestorePoints: List<PriceHistoryPoint>,
        roomPoints: List<PriceHistoryPoint>,
        externalPoints: List<PriceHistoryPoint>,
        nowMillis: Long = System.currentTimeMillis(),
        maxWindowDays: Int = 90
    ): List<PriceHistoryPoint> {
        val windowStartMillis = nowMillis - (maxWindowDays.toLong() * DAY_MILLIS)
        val mergedByDay = LinkedHashMap<Long, PriceHistoryPoint>()

        // Layer 3 (lowest precedence): External background points within 90-day window
        externalPoints
            .filter { it.promoPrice > 0.0 && it.recordedAtMillis >= windowStartMillis && it.recordedAtMillis <= nowMillis + DAY_MILLIS }
            .sortedBy { it.recordedAtMillis }
            .forEach { ext ->
                val dayBucket = ext.recordedAtMillis / DAY_MILLIS
                mergedByDay[dayBucket] = ext.copy(offerId = offerId)
            }

        // Layer 2: Local Room points override external points on the same calendar day
        roomPoints
            .filter { it.promoPrice > 0.0 && it.recordedAtMillis > 0L }
            .sortedBy { it.recordedAtMillis }
            .forEach { local ->
                val dayBucket = local.recordedAtMillis / DAY_MILLIS
                mergedByDay[dayBucket] = local
            }

        // Layer 1: Firestore / official app points override both Room and external points
        firestorePoints
            .filter { it.promoPrice > 0.0 && it.recordedAtMillis > 0L }
            .sortedBy { it.recordedAtMillis }
            .forEach { remote ->
                val dayBucket = remote.recordedAtMillis / DAY_MILLIS
                mergedByDay[dayBucket] = remote
            }

        // Anchor current day with the offer's official promoPrice so app/official link ALWAYS prevails
        if (officialPromoPrice > 0.0) {
            val anchorTimestamp = if (officialUpdatedAtMillis > 0L) officialUpdatedAtMillis else nowMillis
            val anchorDay = anchorTimestamp / DAY_MILLIS
            val todayBucket = nowMillis / DAY_MILLIS
            val effectiveAnchorMillis = if (todayBucket >= anchorDay) nowMillis else anchorTimestamp
            val effectiveAnchorDay = effectiveAnchorMillis / DAY_MILLIS

            mergedByDay[effectiveAnchorDay] = PriceHistoryPoint(
                id = "${offerId}_official_current",
                offerId = offerId,
                promoPrice = officialPromoPrice,
                originalPrice = officialOriginalPrice.coerceAtLeast(officialPromoPrice),
                discountPercent = officialDiscountPercent,
                source = "OFFICIAL_APP",
                recordedAtMillis = effectiveAnchorMillis
            )
        }

        return mergedByDay.values.sortedBy { it.recordedAtMillis }
    }

    fun resolveOfferContext(
        offerTitle: String,
        offerCategory: String,
        officialPromoPrice: Double,
        productSnapshot: ProductMarketSnapshot?,
        indicators: MarketIndicatorsSnapshot
    ): OfferMarketContext? {
        val normalizedCategory = normalizeKey(offerCategory)
        val matchedCategory = indicators.categoryIndex[normalizedCategory]
            ?: indicators.categoryIndex.values.firstOrNull { entry ->
                normalizedCategory.isNotBlank() && (
                    entry.normalizedKey.contains(normalizedCategory) ||
                        normalizedCategory.contains(entry.normalizedKey)
                    )
            }

        val matchedComponent = detectHardwareComponent(offerTitle, offerCategory, indicators.componentIndices)

        val effectiveLowest = productSnapshot?.lowestAcrossStores?.takeIf { it > 0.0 }?.let { extLowest ->
            if (officialPromoPrice > 0.0) minOf(officialPromoPrice, extLowest) else extLowest
        }
        val effectiveStoreCount = productSnapshot?.storeCount?.coerceAtLeast(0) ?: 0
        val checkedDate = productSnapshot?.checkedDateLabel.orEmpty()
        val checkedPrice = productSnapshot?.checkedPrice?.takeIf { it > 0.0 }

        val context = OfferMarketContext(
            checkedPrice = checkedPrice,
            lowestAcrossStores = effectiveLowest,
            storeCount = effectiveStoreCount,
            hasHistoricalData = productSnapshot?.hasHistory == true ||
                (productSnapshot?.dailyHistoryPoints?.isNotEmpty() == true),
            checkedDateLabel = checkedDate,
            categoryVariation30dPercent = matchedCategory?.variation30dPercent,
            categoryReferenceDate = matchedCategory?.referenceDateLabel.orEmpty(),
            componentLabel = matchedComponent?.label,
            componentIndexBase100 = matchedComponent?.latestIndexBase100,
            componentChangePercent = matchedComponent?.changePercent30d,
            catalogActiveCount = indicators.catalogIndicators.activeProductsCount
        )

        return if (context.hasAnyVisibleContext) context else null
    }

    /**
     * Subtle positive boost (0.0 .. 0.12) for personalized feed ranking when an offer's
     * category shows recent price drops in weekly radar or 30d category index.
     */
    fun computeMarketDropAffinityBoost(
        offerCategory: String,
        indicators: MarketIndicatorsSnapshot
    ): Double {
        val norm = normalizeKey(offerCategory)
        if (norm.isBlank()) return 0.0

        val radarDrop = indicators.weeklyRadar.firstOrNull { entry ->
            val key = normalizeKey(entry.categoryName)
            key.isNotBlank() && (key == norm || key.contains(norm) || norm.contains(key))
        }?.variationPercent

        val categoryDrop = indicators.categoryIndex[norm]?.variation30dPercent

        val negativeDrop = listOfNotNull(radarDrop, categoryDrop).filter { it < 0.0 }.minOrNull() ?: return 0.0
        return ((-negativeDrop) / 100.0).coerceIn(0.0, 0.12)
    }

    private fun detectHardwareComponent(
        title: String,
        category: String,
        componentIndices: Map<String, ComponentPriceIndexEntry>
    ): ComponentPriceIndexEntry? {
        if (componentIndices.isEmpty()) return null
        val haystack = normalizeKey("$title $category")
        return when {
            haystack.contains("ssd") || haystack.contains("nvme") || haystack.contains("m 2") ->
                componentIndices["SSD"]
            haystack.contains("memoria ram") || haystack.contains("ddr4") || haystack.contains("ddr5") ||
                haystack.contains("ram ") || haystack.endsWith(" ram") ->
                componentIndices["RAM"]
            haystack.contains("placa de video") || haystack.contains("rtx ") || haystack.contains("rx ") ||
                haystack.contains("geforce") || haystack.contains("radeon") || haystack.contains("gpu") ->
                componentIndices["GPU"]
            else -> null
        }
    }

    companion object {
        const val DAY_MILLIS = 86_400_000L

        fun normalizeKey(raw: String): String {
            if (raw.isBlank()) return ""
            val noDiacritics = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            return noDiacritics
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
        }
    }
}
