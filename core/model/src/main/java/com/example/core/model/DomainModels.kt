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
