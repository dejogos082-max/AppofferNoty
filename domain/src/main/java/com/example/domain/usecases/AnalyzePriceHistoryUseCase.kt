package com.example.domain.usecases

import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import kotlin.math.abs

/**
 * Pure domain use case that computes historical price stats (lowest recorded price,
 * highest price, average, delta vs average, and all-time-low badge).
 * Delegates math to an injected native/C++ calculator when available.
 */
class AnalyzePriceHistoryUseCase {

    fun interface PriceStatsCalculator {
        /**
         * Returns DoubleArray(5): [minPrice, maxPrice, avgPrice, deltaVsAvgPercent, isAllTimeLow (1.0/0.0)]
         */
        fun compute(prices: DoubleArray, currentPrice: Double): DoubleArray
    }

    fun analyze(
        history: List<PriceHistoryPoint>,
        currentPromoPrice: Double,
        calculator: PriceStatsCalculator = defaultCalculator
    ): PriceHistoryStats {
        val sorted = history.sortedBy { it.recordedAtMillis }
        val prices = buildList {
            sorted.forEach { if (it.promoPrice > 0.0) add(it.promoPrice) }
            if (currentPromoPrice > 0.0 && (isEmpty() || abs(last() - currentPromoPrice) > 0.005)) {
                add(currentPromoPrice)
            }
        }

        if (prices.isEmpty()) {
            return PriceHistoryStats(
                minPrice = currentPromoPrice,
                maxPrice = currentPromoPrice,
                avgPrice = currentPromoPrice,
                currentPrice = currentPromoPrice,
                deltaVsAvgPercent = 0.0,
                isAllTimeLow = currentPromoPrice > 0.0,
                sampleCount = 0
            )
        }

        val raw = calculator.compute(prices.toDoubleArray(), currentPromoPrice)
        val minP = raw.getOrElse(0) { prices.min() }
        val maxP = raw.getOrElse(1) { prices.max() }
        val avgP = raw.getOrElse(2) { prices.average() }
        val delta = raw.getOrElse(3) {
            if (avgP > 0.0) ((currentPromoPrice - avgP) / avgP) * 100.0 else 0.0
        }
        val isAllTimeLow = raw.getOrElse(4) {
            if (currentPromoPrice <= minP + 0.01) 1.0 else 0.0
        } >= 0.5

        return PriceHistoryStats(
            minPrice = minP,
            maxPrice = maxP,
            avgPrice = avgP,
            currentPrice = currentPromoPrice,
            deltaVsAvgPercent = delta,
            isAllTimeLow = isAllTimeLow,
            sampleCount = prices.size
        )
    }

    companion object {
        val defaultCalculator = PriceStatsCalculator { prices, currentPrice ->
            if (prices.isEmpty()) return@PriceStatsCalculator doubleArrayOf(currentPrice, currentPrice, currentPrice, 0.0, 1.0)
            var minP = Double.MAX_VALUE
            var maxP = 0.0
            var sum = 0.0
            for (p in prices) {
                if (p < minP) minP = p
                if (p > maxP) maxP = p
                sum += p
            }
            val avg = sum / prices.size
            val delta = if (avg > 0.0) ((currentPrice - avg) / avg) * 100.0 else 0.0
            val isLow = if (currentPrice <= minP + 0.01) 1.0 else 0.0
            doubleArrayOf(minP, maxP, avg, delta, isLow)
        }
    }
}
