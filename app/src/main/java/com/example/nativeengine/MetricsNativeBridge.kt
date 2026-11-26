package com.example.nativeengine

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

data class NativeAnalyticsSummary(
    val conversionRatePercent: Double,
    val epc: Double,
    val totalEstimatedCommission: Double,
    val averageOrderValue: Double,
    val efficiencyScore: Double,
    val usingNativeCxx: Boolean
)

/**
 * JNI bridge to the C++17 NDK metrics engine (`liblume_metrics.so`).
 * Automatically delegates to compiled C++ when NDK library is packaged,
 * with a deterministic Kotlin fallback when running on JVM tests or builds without NDK.
 */
object MetricsNativeBridge {

    private val nativeLoaded: Boolean = try {
        System.loadLibrary("lume_metrics")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    val isNativeCxxActive: Boolean
        get() = nativeLoaded

    private external fun nativeComputeMetrics(
        eventTypes: IntArray,
        prices: DoubleArray,
        commissions: DoubleArray
    ): DoubleArray

    private external fun nativeComputeMovingAverage(
        values: DoubleArray,
        windowSize: Int
    ): DoubleArray

    private external fun nativeComputeDealScore(
        discountPercent: Int,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean
    ): Double

    private external fun nativeComputePriceStats(
        prices: DoubleArray,
        currentPrice: Double
    ): DoubleArray

    private external fun nativeComputePersonalizedScore(
        discountPercent: Int,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean,
        categoryAffinity: Double
    ): Double

    fun computeMetrics(
        eventTypes: IntArray,
        prices: DoubleArray,
        commissions: DoubleArray
    ): NativeAnalyticsSummary {
        if (eventTypes.isEmpty()) {
            return NativeAnalyticsSummary(0.0, 0.0, 0.0, 0.0, 0.0, nativeLoaded)
        }
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        val raw = if (nativeLoaded) {
            nativeComputeMetrics(eventTypes, prices, commissions)
        } else {
            computeMetricsFallback(eventTypes, prices, commissions)
        }
        return NativeAnalyticsSummary(
            conversionRatePercent = raw.getOrElse(0) { 0.0 },
            epc = raw.getOrElse(1) { 0.0 },
            totalEstimatedCommission = raw.getOrElse(2) { 0.0 },
            averageOrderValue = raw.getOrElse(3) { 0.0 },
            efficiencyScore = raw.getOrElse(4) { 0.0 },
            usingNativeCxx = nativeLoaded
        )
    }

    fun computeMovingAverage(values: DoubleArray, windowSize: Int = 3): DoubleArray {
        if (values.isEmpty()) return DoubleArray(0)
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        return if (nativeLoaded) {
            nativeComputeMovingAverage(values, windowSize)
        } else {
            val w = max(1, windowSize)
            val result = DoubleArray(values.size)
            var sum = 0.0
            for (i in values.indices) {
                sum += values[i]
                if (i >= w) sum -= values[i - w]
                val count = min(i + 1, w)
                result[i] = sum / count.toDouble()
            }
            result
        }
    }

    fun computeDealScore(
        discountPercent: Int,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean
    ): Double {
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        return if (nativeLoaded) {
            nativeComputeDealScore(discountPercent, stockCount, clickCount, isFlashDeal)
        } else {
            val discountComponent = min(1.0, max(0, discountPercent) / 70.0) * 50.0
            val scarcityComponent = when {
                stockCount in 1..25 -> (1.0 - (stockCount / 26.0)) * 20.0
                stockCount == 0 -> 0.0
                else -> 5.0
            }
            val velocityComponent = min(20.0, ln(1.0 + max(0L, clickCount).toDouble()) * 4.5)
            val flashBonus = if (isFlashDeal) 10.0 else 0.0
            min(100.0, discountComponent + scarcityComponent + velocityComponent + flashBonus)
        }
    }

    fun computePriceStats(prices: DoubleArray, currentPrice: Double): DoubleArray {
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        if (prices.isEmpty()) return doubleArrayOf(currentPrice, currentPrice, currentPrice, 0.0, 1.0)
        return if (nativeLoaded) {
            nativeComputePriceStats(prices, currentPrice)
        } else {
            var minP = Double.MAX_VALUE
            var maxP = 0.0
            var sum = 0.0
            for (p in prices) {
                val safe = max(0.0, p)
                if (safe < minP) minP = safe
                if (safe > maxP) maxP = safe
                sum += safe
            }
            val avg = sum / prices.size
            val delta = if (avg > 0.0) ((currentPrice - avg) / avg) * 100.0 else 0.0
            val isLow = if (currentPrice <= minP + 0.01) 1.0 else 0.0
            doubleArrayOf(minP, maxP, avg, delta, isLow)
        }
    }

    fun computePersonalizedScore(
        discountPercent: Int,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean,
        categoryAffinity: Double
    ): Double {
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        return if (nativeLoaded) {
            nativeComputePersonalizedScore(discountPercent, stockCount, clickCount, isFlashDeal, categoryAffinity)
        } else {
            val clampedAffinity = categoryAffinity.coerceIn(0.0, 1.0)
            val discountPart = (discountPercent.coerceIn(0, 90) / 90.0) * 35.0
            val affinityPart = clampedAffinity * 38.0
            val flashPart = if (isFlashDeal) 12.0 else 0.0
            val stockPart = if (stockCount in 1..10) 8.0 else if (stockCount > 10) 3.0 else 0.0
            val engagementPart = (clickCount.coerceIn(0L, 200L) / 200.0) * 7.0
            (discountPart + affinityPart + flashPart + stockPart + engagementPart).coerceIn(0.0, 100.0)
        }
    }

    private fun computeMetricsFallback(
        eventTypes: IntArray,
        prices: DoubleArray,
        commissions: DoubleArray
    ): DoubleArray {
        var clicks = 0L
        var conversions = 0L
        var totalCommission = 0.0
        var conversionVolume = 0.0

        for (i in eventTypes.indices) {
            if (eventTypes[i] == 1) {
                conversions++
                totalCommission += max(0.0, commissions.getOrElse(i) { 0.0 })
                conversionVolume += max(0.0, prices.getOrElse(i) { 0.0 })
            } else {
                clicks++
            }
        }

        val totalInteractions = (clicks + conversions).toDouble()
        val conversionRate = when {
            clicks > 0 -> (conversions.toDouble() / clicks.toDouble()) * 100.0
            conversions > 0 -> 100.0
            else -> 0.0
        }
        val epc = if (clicks > 0) totalCommission / clicks.toDouble() else totalCommission
        val aov = if (conversions > 0) conversionVolume / conversions.toDouble() else 0.0
        val volumeFactor = min(1.0, ln(1.0 + totalInteractions) / ln(101.0))
        val efficiencyScore = min(
            100.0,
            (min(conversionRate, 35.0) / 35.0) * 65.0 + volumeFactor * 35.0
        )
        return doubleArrayOf(conversionRate, epc, totalCommission, aov, efficiencyScore)
    }
}
