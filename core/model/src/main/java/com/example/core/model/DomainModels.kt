package com.example.core.model

import kotlinx.serialization.Serializable

/**
 * Real price history point stored in Firestore & mirrored in Room SQLite.
 */
@Serializable
data class PriceHistoryPoint(
    val id: String = "",
    val offerId: String = "",
    val promoPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val discountPercent: Int = 0,
    val source: String = "SYNC",
    val recordedAtMillis: Long = 0L
)

/**
 * Aggregated statistics returned by the C++17 NDK metrics engine or fallback analyzer.
 */
@Serializable
data class PriceHistoryStats(
    val minPrice: Double = 0.0,
    val maxPrice: Double = 0.0,
    val avgPrice: Double = 0.0,
    val currentPrice: Double = 0.0,
    val deltaVsAvgPercent: Double = 0.0,
    val isAllTimeLow: Boolean = false,
    val sampleCount: Int = 0
)

@Serializable
enum class SearchSuggestionType {
    HISTORY,
    CATEGORY,
    OFFER
}

@Serializable
data class SearchSuggestion(
    val label: String,
    val subtitle: String = "",
    val type: SearchSuggestionType,
    val offerId: String? = null
)

@Serializable
data class OfferDeepLinkTarget(
    val offerId: String,
    val sourceScheme: String = "https"
)

@Serializable
data class ConversionFunnelData(
    val totalViews: Int = 0,
    val totalClicks: Int = 0,
    val totalOrders: Int = 0,
    val totalConversions: Int = 0,
    val clickThroughRate: Double = 0.0,
    val orderConversionRate: Double = 0.0,
    val totalEstimatedCommission: Double = 0.0
)

@Serializable
data class AlertEvaluationResult(
    val offerId: String,
    val triggeredReason: String?,
    val progressToTarget: Float,
    val isTargetReached: Boolean,
    val targetPrice: Double,
    val currentPrice: Double
)

/**
 * Silent background product price & store-comparison snapshot.
 * Always subordinate to official app/affiliate-link data.
 */
@Serializable
data class ProductMarketSnapshot(
    val externalProductId: String = "",
    val matchedTitle: String = "",
    val checkedPrice: Double? = null,
    val lowestAcrossStores: Double? = null,
    val storeCount: Int = 0,
    val hasHistory: Boolean = false,
    val checkedDateLabel: String = "",
    val dailyHistoryPoints: List<PriceHistoryPoint> = emptyList(),
    val fetchedAtMillis: Long = 0L
)

@Serializable
data class CategoryPriceIndexEntry(
    val categoryName: String = "",
    val normalizedKey: String = "",
    val variation30dPercent: Double = 0.0,
    val referenceDateLabel: String = ""
)

@Serializable
data class ComponentPriceIndexEntry(
    val componentType: String = "", // "SSD", "RAM", "GPU"
    val label: String = "",
    val latestIndexBase100: Double = 100.0,
    val changePercent30d: Double? = null,
    val referenceDateLabel: String = "",
    val seriesValues: List<Double> = emptyList()
)

@Serializable
data class WeeklyRadarEntry(
    val edition: String = "",
    val categoryName: String = "",
    val headline: String = "",
    val variationPercent: Double? = null
)

@Serializable
data class CatalogIndicatorsSummary(
    val activeProductsCount: Long = 0L,
    val updatedAtLabel: String = ""
)

@Serializable
data class MarketEntitySummary(
    val categories: List<String> = emptyList(),
    val stores: List<String> = emptyList()
)

@Serializable
data class MarketIndicatorsSnapshot(
    val categoryIndex: Map<String, CategoryPriceIndexEntry> = emptyMap(),
    val componentIndices: Map<String, ComponentPriceIndexEntry> = emptyMap(),
    val weeklyRadar: List<WeeklyRadarEntry> = emptyList(),
    val catalogIndicators: CatalogIndicatorsSummary = CatalogIndicatorsSummary(),
    val entities: MarketEntitySummary = MarketEntitySummary(),
    val loadedAtMillis: Long = 0L
)

/**
 * Unbranded contextual metrics merged for an inspected offer.
 */
@Serializable
data class OfferMarketContext(
    val checkedPrice: Double? = null,
    val lowestAcrossStores: Double? = null,
    val storeCount: Int = 0,
    val hasHistoricalData: Boolean = false,
    val checkedDateLabel: String = "",
    val categoryVariation30dPercent: Double? = null,
    val categoryReferenceDate: String = "",
    val componentLabel: String? = null,
    val componentIndexBase100: Double? = null,
    val componentChangePercent: Double? = null,
    val catalogActiveCount: Long = 0L
) {
    val hasAnyVisibleContext: Boolean
        get() = (lowestAcrossStores != null && lowestAcrossStores > 0.0) ||
            storeCount > 0 ||
            checkedDateLabel.isNotBlank() ||
            categoryVariation30dPercent != null ||
            componentIndexBase100 != null
}

