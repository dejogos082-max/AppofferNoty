package com.example.domain.usecases

/**
 * Pure domain use case that ranks and organizes offers for both the top Personalized Feed
 * ("Para Você") and the main Vitrine product grid.
 *
 * Combines explicit interest categories, favorite categories, cart & alert purchase intent,
 * recent search keywords, preferred store platforms, market-drop boosts, discount, stock urgency,
 * and click velocity via an injected C++17 NDK or Kotlin scoring function, followed by soft
 * category-diversity interleaving so top interests lead without repeating identical categories.
 */
class RankPersonalizedFeedUseCase {

    data class OfferRankInput(
        val id: String,
        val category: String,
        val discountPercent: Int,
        val stockCount: Int,
        val clickCount: Long,
        val isFlashDeal: Boolean,
        val title: String = "",
        val description: String = "",
        val platform: String = ""
    )

    data class RankedOfferId(
        val offerId: String,
        val score: Double,
        val matchedInterest: Boolean,
        val matchReason: String = ""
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
        scorer: PersonalizedScorer = defaultScorer,
        cartCategories: Set<String> = emptySet(),
        alertCategories: Set<String> = emptySet(),
        recentSearchQueries: List<String> = emptyList(),
        preferredPlatforms: Set<String> = emptySet(),
        marketBoostByOfferId: Map<String, Double> = emptyMap(),
        diversifyByCategory: Boolean = true
    ): List<RankedOfferId> {
        if (offers.isEmpty()) return emptyList()

        val normalizedInterests = interestCategories.mapNotNull { it.normalizeToken() }.toSet()
        val normalizedFavorites = favoriteCategories.mapNotNull { it.normalizeToken() }.toSet()
        val normalizedCart = cartCategories.mapNotNull { it.normalizeToken() }.toSet()
        val normalizedAlerts = alertCategories.mapNotNull { it.normalizeToken() }.toSet()
        val normalizedPlatforms = preferredPlatforms.mapNotNull { it.normalizeToken() }.toSet()
        val searchTokens = recentSearchQueries
            .take(8)
            .flatMap { query ->
                query.lowercase()
                    .split(Regex("[^\\p{L}\\p{N}]+"))
                    .filter { it.length >= 3 }
            }
            .distinct()

        val hasAnySignal = normalizedInterests.isNotEmpty() ||
            normalizedFavorites.isNotEmpty() ||
            normalizedCart.isNotEmpty() ||
            normalizedAlerts.isNotEmpty() ||
            searchTokens.isNotEmpty()

        val scored = offers.map { item ->
            val catNorm = item.category.trim().lowercase()
            val platNorm = item.platform.trim().lowercase()
            val searchableText = buildString {
                append(item.title.lowercase())
                append(' ')
                append(catNorm)
                if (item.description.isNotBlank()) {
                    append(' ')
                    append(item.description.lowercase())
                }
            }

            val isDirectInterest = catNorm.isNotBlank() && normalizedInterests.contains(catNorm)
            val isFavoriteCat = catNorm.isNotBlank() && normalizedFavorites.contains(catNorm)
            val isCartOrAlertCat = catNorm.isNotBlank() &&
                (normalizedCart.contains(catNorm) || normalizedAlerts.contains(catNorm))
            val searchMatchCount = if (searchTokens.isEmpty()) 0 else {
                searchTokens.count { token -> searchableText.contains(token) }
            }
            val matchesSearch = searchMatchCount > 0
            val isPreferredPlatform = platNorm.isNotBlank() && normalizedPlatforms.contains(platNorm)

            val affinity = if (!hasAnySignal) {
                0.35
            } else {
                var sum = 0.12
                if (isDirectInterest) sum += 0.62
                if (isCartOrAlertCat) sum += 0.26
                if (isFavoriteCat) sum += 0.22
                if (matchesSearch) sum += (0.24 + (searchMatchCount.coerceAtMost(3) - 1) * 0.06)
                if (isPreferredPlatform) sum += 0.07
                sum.coerceIn(0.12, 1.0)
            }

            val baseScore = scorer.score(
                discountPercent = item.discountPercent,
                stockCount = item.stockCount,
                clickCount = item.clickCount,
                isFlashDeal = item.isFlashDeal,
                categoryAffinity = affinity
            )

            // Explicit interest tier guarantee + subtle market drop boost
            val priorityBonus = when {
                isDirectInterest && (isFavoriteCat || isCartOrAlertCat || matchesSearch) -> 22.0
                isDirectInterest -> 16.0
                matchesSearch && (isFavoriteCat || isCartOrAlertCat) -> 13.0
                isCartOrAlertCat -> 10.0
                matchesSearch -> 9.0
                isFavoriteCat -> 7.0
                else -> 0.0
            }
            val marketBoost = (marketBoostByOfferId[item.id] ?: 0.0) * 18.0
            val finalScore = baseScore + priorityBonus + marketBoost

            val matched = isDirectInterest || isFavoriteCat || isCartOrAlertCat || matchesSearch
            val reason = when {
                isDirectInterest -> "Interesse: ${item.category}"
                matchesSearch -> "Sua busca recente"
                isCartOrAlertCat -> "No seu radar"
                isFavoriteCat -> "Baseado nos favoritos"
                else -> ""
            }

            ScoredOffer(
                ranked = RankedOfferId(
                    offerId = item.id,
                    score = finalScore,
                    matchedInterest = matched,
                    matchReason = reason
                ),
                categoryKey = catNorm.ifBlank { "outros" }
            )
        }.sortedByDescending { it.ranked.score }

        if (!diversifyByCategory || scored.size <= 3) {
            return scored.map { it.ranked }
        }

        // Preserve matched-interest priority ahead of general discovery, while softly
        // interleaving within each tier so at most 2 consecutive items share a category.
        val matchedTier = scored.filter { it.ranked.matchedInterest }
        val discoveryTier = scored.filterNot { it.ranked.matchedInterest }
        return interleaveCategoryDiversity(matchedTier, maxConsecutiveSameCategory = 2) +
            interleaveCategoryDiversity(discoveryTier, maxConsecutiveSameCategory = 2)
    }

    private data class ScoredOffer(
        val ranked: RankedOfferId,
        val categoryKey: String
    )

    private fun interleaveCategoryDiversity(
        items: List<ScoredOffer>,
        maxConsecutiveSameCategory: Int
    ): List<RankedOfferId> {
        if (items.size <= maxConsecutiveSameCategory) return items.map { it.ranked }
        val remaining = items.toMutableList()
        val result = ArrayList<RankedOfferId>(items.size)
        var lastCategory: String? = null
        var consecutiveCount = 0

        while (remaining.isNotEmpty()) {
            val pickIndex = if (consecutiveCount >= maxConsecutiveSameCategory && lastCategory != null) {
                val alternateIdx = remaining.indexOfFirst { it.categoryKey != lastCategory }
                if (alternateIdx >= 0) alternateIdx else 0
            } else {
                0
            }
            val chosen = remaining.removeAt(pickIndex)
            result.add(chosen.ranked)
            if (chosen.categoryKey == lastCategory) {
                consecutiveCount++
            } else {
                lastCategory = chosen.categoryKey
                consecutiveCount = 1
            }
        }
        return result
    }

    private fun String.normalizeToken(): String? {
        val trimmed = trim().lowercase()
        return trimmed.ifBlank { null }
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
