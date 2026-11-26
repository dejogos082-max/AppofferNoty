package com.example.domain.usecases

/**
 * Pure domain use case that ranks offers for the Personalized Feed ("Para Você")
 * combining user interest categories, favorite category affinity, discount, stock urgency,
 * and click velocity via an injected C++17 NDK or Kotlin scoring function.
 */
class RankPersonalizedFeedUseCase {

    data class OfferRankInput(
        val id: String,
        val category: String,
        val discountPercent: Int,
        val stockCount: Int,
        val clickCount: Long,
        val isFlashDeal: Boolean
    )

    data class RankedOfferId(
        val offerId: String,
        val score: Double,
        val matchedInterest: Boolean
    )

    fun interface PersonalizedScorer {
        fun score(
            discountPercent: Int,
            stockCount: Int,
            clickCount: Long,
            isFlashDeal: Boolean,
            categoryAffinity: Double
        ): Double
    }

    fun rank(
        offers: List<OfferRankInput>,
        interestCategories: Set<String>,
        favoriteCategories: Set<String>,
        scorer: PersonalizedScorer = defaultScorer
    ): List<RankedOfferId> {
        val normalizedInterests = interestCategories.map { it.trim().lowercase() }.toSet()
        val normalizedFavorites = favoriteCategories.map { it.trim().lowercase() }.toSet()

        return offers.map { item ->
            val catNorm = item.category.trim().lowercase()
            val isDirectInterest = normalizedInterests.contains(catNorm)
            val isFavoriteCat = normalizedFavorites.contains(catNorm)
            val affinity = when {
                isDirectInterest && isFavoriteCat -> 1.0
                isDirectInterest -> 0.85
                isFavoriteCat -> 0.60
                normalizedInterests.isEmpty() && normalizedFavorites.isEmpty() -> 0.35
                else -> 0.15
            }
            val score = scorer.score(
                discountPercent = item.discountPercent,
                stockCount = item.stockCount,
                clickCount = item.clickCount,
                isFlashDeal = item.isFlashDeal,
                categoryAffinity = affinity
            )
            RankedOfferId(
                offerId = item.id,
                score = score,
                matchedInterest = isDirectInterest || isFavoriteCat
            )
        }.sortedByDescending { it.score }
    }

    companion object {
        val defaultScorer = PersonalizedScorer { discount, stock, clicks, isFlash, affinity ->
            val discountPart = (discount.coerceIn(0, 90) / 90.0) * 35.0
            val affinityPart = affinity.coerceIn(0.0, 1.0) * 38.0
            val flashPart = if (isFlash) 12.0 else 0.0
            val stockPart = if (stock in 1..10) 8.0 else if (stock > 10) 3.0 else 0.0
            val engagementPart = (clicks.coerceAtMost(200L) / 200.0) * 7.0
            (discountPart + affinityPart + flashPart + stockPart + engagementPart).coerceIn(0.0, 100.0)
        }
    }
}
