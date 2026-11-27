package com.example.nativeengine

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class NativeAnalyticsSummary(
    val conversionRatePercent: Double,
    val epc: Double,
    val totalEstimatedCommission: Double,
    val averageOrderValue: Double,
    val efficiencyScore: Double,
    val usingNativeCxx: Boolean
)

enum class NativeInteractionEventType(val code: Int, val weight: Double) {
    OFFER_VIEW(0, 1.0),
    AFFILIATE_CLICK(1, 2.8),
    FAVORITE_ADD(2, 3.2),
    CART_ADD(3, 3.5),
    ORDER_CONVERSION(4, 5.0),
    SEARCH_QUERY(5, 1.6),
    AI_QUERY(6, 1.5),
    AI_RECOMMENDATION_CLICK(7, 3.8),
    PRICE_ALERT_SET(8, 3.0)
}

data class MkNativeTelemetrySnapshot(
    val totalCapturedEvents: Long = 0L,
    val ringBufferOccupancy: Int = 0,
    val aiQueriesCount: Long = 0L,
    val aiRecommendationClicks: Long = 0L,
    val aiClickThroughRatePercent: Double = 0.0,
    val averageInteractedPrice: Double = 0.0,
    val topCategoryHash: Int = 0,
    val learnedSignalStrength: Double = 0.0,
    val usingNativeCxx: Boolean = false
)

data class MkNativeCandidateScore(
    val finalScore: Double,
    val semanticScore: Double,
    val dealScore: Double,
    val priceFitScore: Double,
    val affinityScore: Double,
    val urgencyScore: Double
)

data class MkConfidenceEvaluation(
    val verifiedScore: Double,
    val confidence: Double,
    val rejected: Boolean
)

data class MkVectorPackInspection(
    val isValid: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val totalVectors: Long = 0L,
    val targetMegabytes: Int = 0
)

/**
 * JNI bridge to the C++17 NDK metrics & MK Inteligence engine (`liblume_metrics.so`).
 * Automatically delegates to compiled C++ when NDK library is packaged,
 * with a deterministic Kotlin fallback when running on JVM tests or builds without NDK.
 */
object MetricsNativeBridge {

    private const val RING_CAPACITY = 512
    private const val MAX_PLATFORMS = 8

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

    // Thread-safe Kotlin mirror state for JVM unit tests / non-NDK fallback
    private val fallbackLock = Any()
    private var fbRingCount = 0
    private var fbTotalEvents = 0L
    private var fbAiQueries = 0L
    private var fbAiClicks = 0L
    private var fbPriceCount = 0L
    private var fbPriceSum = 0.0
    private val fbCategoryWeights = HashMap<Int, Double>()
    private val fbPlatformWeights = DoubleArray(MAX_PLATFORMS)
    private var fbMaxCategoryWeight = 0.0
    private var fbMaxPlatformWeight = 0.0
    private var fbTopCategoryHash = 0

    // Reverse lookup map in Kotlin so UI can display human-readable top category name
    private val categoryNameByHash = HashMap<Int, String>()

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

    private external fun nativeRecordInteractionEvent(
        eventType: Int,
        categoryHash: Int,
        platformId: Int,
        price: Double,
        discountPercent: Int,
        timestampMs: Long
    ): Long

    private external fun nativeResetInteractionTelemetry()

    private external fun nativeGetTelemetrySnapshot(): DoubleArray

    private external fun nativeGetCategoryAffinity(categoryHash: Int): Double

    private external fun nativeScoreMkCandidate(
        lexicalMatch: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean,
        isLiveExternal: Boolean,
        categoryHash: Int,
        platformId: Int,
        budgetMin: Double,
        budgetMax: Double,
        intentPriority: Int,
        sourceMode: Int,
        explicitCategoryBoost: Double,
        explicitPlatformBoost: Double
    ): DoubleArray

    private external fun nativeComputeSemanticCosine(
        queryText: String,
        candidateText: String
    ): Double

    private external fun nativeEvaluateCandidateConfidence(
        baseFinalScore: Double,
        lexicalScore: Double,
        vectorCosine: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        budgetMax: Double,
        memoryBoost: Double,
        hasSpecificKeywords: Boolean,
        stockCount: Int
    ): DoubleArray

    private external fun nativeCancelVectorPackBuild()

    private external fun nativeBuildLocalVectorPack(
        filePath: String,
        targetMegabytes: Int
    ): Long

    private external fun nativeInspectLocalVectorPack(
        filePath: String
    ): LongArray

    private external fun nativeQueryVectorPackResonance(
        filePath: String,
        queryHash: Int,
        candidateHash: Int
    ): Double

    /**
     * Deterministic 32-bit FNV-1a hash for category labels shared between Kotlin and C++.
     */
    fun categoryHash(categoryName: String): Int {
        val clean = categoryName.trim().lowercase()
        if (clean.isBlank()) return 0
        var hash = 0x811c9dc5.toInt()
        for (ch in clean) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        val nonZero = if (hash == 0) 1 else hash
        synchronized(fallbackLock) {
            categoryNameByHash[nonZero] = categoryName.trim()
        }
        return nonZero
    }

    fun resolveCategoryName(hash: Int): String? {
        if (hash == 0) return null
        synchronized(fallbackLock) {
            return categoryNameByHash[hash]
        }
    }

    fun recordInteractionEvent(
        eventType: NativeInteractionEventType,
        category: String = "",
        platformOrdinal: Int = -1,
        price: Double = 0.0,
        discountPercent: Int = 0,
        timestampMs: Long = System.currentTimeMillis()
    ): Long {
        val catHash = categoryHash(category)
        val safePlatform = if (platformOrdinal in 0 until MAX_PLATFORMS) platformOrdinal else -1
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()

        return if (nativeLoaded) {
            nativeRecordInteractionEvent(
                eventType = eventType.code,
                categoryHash = catHash,
                platformId = safePlatform,
                price = max(0.0, price),
                discountPercent = max(0, discountPercent),
                timestampMs = timestampMs
            )
        } else {
            synchronized(fallbackLock) {
                if (fbRingCount < RING_CAPACITY) fbRingCount++
                fbTotalEvents++
                if (eventType == NativeInteractionEventType.AI_QUERY) fbAiQueries++
                if (eventType == NativeInteractionEventType.AI_RECOMMENDATION_CLICK) fbAiClicks++
                if (catHash != 0) {
                    val updated = (fbCategoryWeights[catHash] ?: 0.0) + eventType.weight
                    fbCategoryWeights[catHash] = updated
                    if (updated > fbMaxCategoryWeight) {
                        fbMaxCategoryWeight = updated
                        fbTopCategoryHash = catHash
                    }
                }
                if (safePlatform in 0 until MAX_PLATFORMS) {
                    val updatedPlat = fbPlatformWeights[safePlatform] + eventType.weight
                    fbPlatformWeights[safePlatform] = updatedPlat
                    if (updatedPlat > fbMaxPlatformWeight) {
                        fbMaxPlatformWeight = updatedPlat
                    }
                }
                if (price > 0.0) {
                    fbPriceCount++
                    fbPriceSum += price
                }
                fbTotalEvents
            }
        }
    }

    fun resetInteractionTelemetry() {
        if (nativeLoaded) {
            nativeResetInteractionTelemetry()
        }
        synchronized(fallbackLock) {
            fbRingCount = 0
            fbTotalEvents = 0L
            fbAiQueries = 0L
            fbAiClicks = 0L
            fbPriceCount = 0L
            fbPriceSum = 0.0
            fbCategoryWeights.clear()
            fbPlatformWeights.fill(0.0)
            fbMaxCategoryWeight = 0.0
            fbMaxPlatformWeight = 0.0
            fbTopCategoryHash = 0
        }
    }

    fun getTelemetrySnapshot(): MkNativeTelemetrySnapshot {
        val raw = if (nativeLoaded) {
            nativeGetTelemetrySnapshot()
        } else {
            synchronized(fallbackLock) {
                val ctr = if (fbAiQueries > 0L) {
                    min(100.0, (fbAiClicks.toDouble() / fbAiQueries.toDouble()) * 100.0)
                } else {
                    0.0
                }
                val avgPrice = if (fbPriceCount > 0L) fbPriceSum / fbPriceCount.toDouble() else 0.0
                val signalStrength = min(
                    100.0,
                    (ln(1.0 + fbTotalEvents.toDouble()) / ln(61.0)) * 100.0
                )
                doubleArrayOf(
                    fbTotalEvents.toDouble(),
                    fbRingCount.toDouble(),
                    fbAiQueries.toDouble(),
                    fbAiClicks.toDouble(),
                    ctr,
                    avgPrice,
                    fbTopCategoryHash.toDouble(),
                    signalStrength
                )
            }
        }
        return MkNativeTelemetrySnapshot(
            totalCapturedEvents = raw.getOrElse(0) { 0.0 }.toLong(),
            ringBufferOccupancy = raw.getOrElse(1) { 0.0 }.toInt(),
            aiQueriesCount = raw.getOrElse(2) { 0.0 }.toLong(),
            aiRecommendationClicks = raw.getOrElse(3) { 0.0 }.toLong(),
            aiClickThroughRatePercent = raw.getOrElse(4) { 0.0 },
            averageInteractedPrice = raw.getOrElse(5) { 0.0 },
            topCategoryHash = raw.getOrElse(6) { 0.0 }.toInt(),
            learnedSignalStrength = raw.getOrElse(7) { 0.0 },
            usingNativeCxx = nativeLoaded
        )
    }

    fun getCategoryAffinity(category: String): Double {
        val catHash = categoryHash(category)
        if (catHash == 0) return 0.0
        return if (nativeLoaded) {
            nativeGetCategoryAffinity(catHash)
        } else {
            synchronized(fallbackLock) {
                if (fbMaxCategoryWeight <= 0.0) 0.0
                else ((fbCategoryWeights[catHash] ?: 0.0) / fbMaxCategoryWeight).coerceIn(0.0, 1.0)
            }
        }
    }

    fun scoreMkCandidate(
        lexicalMatch: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean,
        isLiveExternal: Boolean,
        category: String,
        platformOrdinal: Int,
        budgetMin: Double,
        budgetMax: Double,
        intentPriorityCode: Int,
        sourceModeCode: Int,
        explicitCategoryBoost: Double,
        explicitPlatformBoost: Double
    ): MkNativeCandidateScore {
        val catHash = categoryHash(category)
        val safePlatform = if (platformOrdinal in 0 until MAX_PLATFORMS) platformOrdinal else -1
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()

        val raw = if (nativeLoaded) {
            nativeScoreMkCandidate(
                lexicalMatch = lexicalMatch,
                discountPercent = discountPercent,
                promoPrice = promoPrice,
                originalPrice = originalPrice,
                stockCount = stockCount,
                clickCount = clickCount,
                isFlashDeal = isFlashDeal,
                isLiveExternal = isLiveExternal,
                categoryHash = catHash,
                platformId = safePlatform,
                budgetMin = budgetMin,
                budgetMax = budgetMax,
                intentPriority = intentPriorityCode,
                sourceMode = sourceModeCode,
                explicitCategoryBoost = explicitCategoryBoost,
                explicitPlatformBoost = explicitPlatformBoost
            )
        } else {
            scoreMkCandidateFallback(
                lexicalMatch = lexicalMatch,
                discountPercent = discountPercent,
                promoPrice = promoPrice,
                originalPrice = originalPrice,
                stockCount = stockCount,
                clickCount = clickCount,
                isFlashDeal = isFlashDeal,
                isLiveExternal = isLiveExternal,
                categoryHash = catHash,
                platformId = safePlatform,
                budgetMin = budgetMin,
                budgetMax = budgetMax,
                intentPriority = intentPriorityCode,
                sourceMode = sourceModeCode,
                explicitCategoryBoost = explicitCategoryBoost,
                explicitPlatformBoost = explicitPlatformBoost
            )
        }
        return MkNativeCandidateScore(
            finalScore = raw.getOrElse(0) { 0.0 },
            semanticScore = raw.getOrElse(1) { 0.0 },
            dealScore = raw.getOrElse(2) { 0.0 },
            priceFitScore = raw.getOrElse(3) { 0.0 },
            affinityScore = raw.getOrElse(4) { 0.0 },
            urgencyScore = raw.getOrElse(5) { 0.0 }
        )
    }

    fun computeSemanticCosine(queryText: String, candidateText: String): Double {
        if (queryText.isBlank() || candidateText.isBlank()) return 0.0
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        return if (nativeLoaded) {
            nativeComputeSemanticCosine(queryText, candidateText).coerceIn(0.0, 1.0)
        } else {
            computeSemanticCosineFallback(queryText, candidateText)
        }
    }

    fun evaluateCandidateConfidence(
        baseFinalScore: Double,
        lexicalScore: Double,
        vectorCosine: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        budgetMax: Double,
        memoryBoost: Double,
        hasSpecificKeywords: Boolean,
        stockCount: Int
    ): MkConfidenceEvaluation {
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        val raw = if (nativeLoaded) {
            nativeEvaluateCandidateConfidence(
                baseFinalScore = baseFinalScore,
                lexicalScore = lexicalScore,
                vectorCosine = vectorCosine,
                discountPercent = discountPercent,
                promoPrice = promoPrice,
                originalPrice = originalPrice,
                budgetMax = budgetMax,
                memoryBoost = memoryBoost,
                hasSpecificKeywords = hasSpecificKeywords,
                stockCount = stockCount
            )
        } else {
            evaluateCandidateConfidenceFallback(
                baseFinalScore = baseFinalScore,
                lexicalScore = lexicalScore,
                vectorCosine = vectorCosine,
                discountPercent = discountPercent,
                promoPrice = promoPrice,
                originalPrice = originalPrice,
                budgetMax = budgetMax,
                memoryBoost = memoryBoost,
                hasSpecificKeywords = hasSpecificKeywords,
                stockCount = stockCount
            )
        }
        return MkConfidenceEvaluation(
            verifiedScore = raw.getOrElse(0) { baseFinalScore },
            confidence = raw.getOrElse(1) { 50.0 },
            rejected = raw.getOrElse(2) { 0.0 } >= 0.5
        )
    }

    @Volatile
    private var fallbackPackCancel = false

    fun cancelVectorPackBuild() {
        fallbackPackCancel = true
        if (nativeLoaded) {
            nativeCancelVectorPackBuild()
        }
    }

    fun buildLocalVectorPack(filePath: String, targetMegabytes: Int): Long {
        val safeMb = targetMegabytes.coerceIn(1, 500)
        fallbackPackCancel = false
        com.example.core.designsystem.PerformanceTracker.incrementNativeCalls()
        return if (nativeLoaded) {
            nativeBuildLocalVectorPack(filePath, safeMb)
        } else {
            buildLocalVectorPackFallback(filePath, safeMb)
        }
    }

    fun inspectLocalVectorPack(filePath: String): MkVectorPackInspection {
        if (filePath.isBlank()) return MkVectorPackInspection()
        val raw = if (nativeLoaded) {
            nativeInspectLocalVectorPack(filePath)
        } else {
            inspectLocalVectorPackFallback(filePath)
        }
        return MkVectorPackInspection(
            isValid = raw.getOrElse(0) { 0L } == 1L,
            fileSizeBytes = raw.getOrElse(1) { 0L },
            totalVectors = raw.getOrElse(2) { 0L },
            targetMegabytes = raw.getOrElse(3) { 0L }.toInt()
        )
    }

    fun queryVectorPackResonance(filePath: String, queryHash: Int, candidateHash: Int): Double {
        if (filePath.isBlank()) return 0.0
        return if (nativeLoaded) {
            nativeQueryVectorPackResonance(filePath, queryHash, candidateHash).coerceIn(0.0, 0.12)
        } else {
            val file = File(filePath)
            if (!file.exists() || file.length() < 64L) return 0.0
            val mb = (file.length() / (1024L * 1024L)).coerceIn(1L, 500L)
            val mix = ((queryHash xor candidateHash).toLong() and 0xFFL) / 255.0
            (0.03 + 0.06 * (mb / 500.0)) * (0.45 + 0.55 * mix)
        }
    }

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

    private fun scoreMkCandidateFallback(
        lexicalMatch: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        stockCount: Int,
        clickCount: Long,
        isFlashDeal: Boolean,
        isLiveExternal: Boolean,
        categoryHash: Int,
        platformId: Int,
        budgetMin: Double,
        budgetMax: Double,
        intentPriority: Int,
        sourceMode: Int,
        explicitCategoryBoost: Double,
        explicitPlatformBoost: Double
    ): DoubleArray {
        val learnedCatAffinity: Double
        val learnedPlatAffinity: Double
        val avgUserPrice: Double
        synchronized(fallbackLock) {
            learnedCatAffinity = if (categoryHash != 0 && fbMaxCategoryWeight > 0.0) {
                ((fbCategoryWeights[categoryHash] ?: 0.0) / fbMaxCategoryWeight).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            learnedPlatAffinity = if (platformId in 0 until MAX_PLATFORMS && fbMaxPlatformWeight > 0.0) {
                (fbPlatformWeights[platformId] / fbMaxPlatformWeight).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            avgUserPrice = if (fbPriceCount > 0L) fbPriceSum / fbPriceCount.toDouble() else 0.0
        }

        val semanticScore = lexicalMatch.coerceIn(0.0, 1.0) * 100.0

        var effectiveDiscount = max(0, discountPercent).toDouble()
        if (effectiveDiscount <= 0.0 && originalPrice > promoPrice && originalPrice > 0.0) {
            effectiveDiscount = ((originalPrice - promoPrice) / originalPrice) * 100.0
        }
        val discountCurve = (effectiveDiscount / 65.0).coerceIn(0.0, 1.0) * 78.0
        val savingsAbsolute = max(0.0, originalPrice - promoPrice)
        val savingsBoost = (ln(1.0 + savingsAbsolute) / ln(1201.0)).coerceIn(0.0, 1.0) * 22.0
        val dealScore = min(100.0, discountCurve + savingsBoost)

        var priceFitScore = 72.0
        when {
            budgetMax > 0.0 -> {
                if (promoPrice <= budgetMax && promoPrice >= max(0.0, budgetMin)) {
                    val headroomRatio = (budgetMax - promoPrice) / max(1.0, budgetMax)
                    priceFitScore = if (intentPriority == 2) {
                        82.0 + headroomRatio.coerceIn(0.0, 1.0) * 18.0
                    } else {
                        86.0 + (1.0 - abs(headroomRatio - 0.25)) * 14.0
                    }
                } else if (promoPrice > budgetMax) {
                    val overflowRatio = (promoPrice - budgetMax) / max(1.0, budgetMax)
                    priceFitScore = max(0.0, 52.0 - overflowRatio * 140.0)
                } else {
                    val underRatio = (budgetMin - promoPrice) / max(1.0, budgetMin)
                    priceFitScore = max(25.0, 75.0 - underRatio * 60.0)
                }
            }
            intentPriority == 2 -> {
                priceFitScore = max(15.0, 100.0 - (ln(1.0 + promoPrice) / ln(8001.0)).coerceIn(0.0, 1.0) * 75.0)
            }
            intentPriority == 3 -> {
                val tier = (ln(1.0 + max(promoPrice, originalPrice)) / ln(7001.0)).coerceIn(0.0, 1.0)
                priceFitScore = 55.0 + tier * 45.0
            }
            avgUserPrice > 0.0 -> {
                val distance = abs(promoPrice - avgUserPrice) / max(avgUserPrice, 100.0)
                priceFitScore = max(40.0, 92.0 - distance * 32.0)
            }
        }
        priceFitScore = priceFitScore.coerceIn(0.0, 100.0)

        var combinedAffinity =
            learnedCatAffinity * 0.45 +
                learnedPlatAffinity * 0.20 +
                explicitCategoryBoost.coerceIn(0.0, 1.0) * 0.25 +
                explicitPlatformBoost.coerceIn(0.0, 1.0) * 0.10
        if (sourceMode == 1) combinedAffinity *= 0.35
        val affinityScore = combinedAffinity.coerceIn(0.0, 1.0) * 100.0

        val flashPts = if (isFlashDeal) 42.0 else 0.0
        val scarcityPts = when {
            stockCount in 1..12 -> (1.0 - (stockCount / 13.0)) * 33.0
            stockCount == 0 -> 0.0
            else -> 10.0
        }
        val velocityPts = (ln(1.0 + max(0L, clickCount).toDouble()) / ln(121.0)).coerceIn(0.0, 1.0) * 25.0
        val urgencyScore = min(100.0, flashPts + scarcityPts + velocityPts)

        var wSem = 0.40
        var wDeal = 0.28
        var wPrice = 0.14
        var wAff = 0.10
        var wUrg = 0.08
        when (intentPriority) {
            1 -> { wSem = 0.34; wDeal = 0.42; wPrice = 0.08; wAff = 0.06; wUrg = 0.10 }
            2 -> { wSem = 0.36; wDeal = 0.18; wPrice = 0.32; wAff = 0.08; wUrg = 0.06 }
            3 -> { wSem = 0.44; wDeal = 0.20; wPrice = 0.18; wAff = 0.12; wUrg = 0.06 }
            4 -> { wSem = 0.30; wDeal = 0.26; wPrice = 0.08; wAff = 0.06; wUrg = 0.30 }
        }
        if (sourceMode == 1) {
            wDeal += 0.10
            wAff = max(0.02, wAff - 0.06)
            wSem = max(0.25, wSem - 0.04)
        }

        var finalScore =
            semanticScore * wSem +
                dealScore * wDeal +
                priceFitScore * wPrice +
                affinityScore * wAff +
                urgencyScore * wUrg

        if (isLiveExternal && sourceMode == 0) finalScore -= 2.5
        if (!isLiveExternal && stockCount <= 0) finalScore *= 0.35
        finalScore = finalScore.coerceIn(0.0, 100.0)

        return doubleArrayOf(finalScore, semanticScore, dealScore, priceFitScore, affinityScore, urgencyScore)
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

    private fun fnv1a32(s: String, start: Int, len: Int): Int {
        var hash = 0x811c9dc5.toInt()
        for (i in start until (start + len)) {
            hash = hash xor (s[i].code and 0xFF)
            hash *= 0x01000193
        }
        return hash
    }

    private fun encodeTextEmbedding64Fallback(input: String): FloatArray {
        val vec = FloatArray(64)
        if (input.isBlank()) return vec
        val sb = StringBuilder(input.length + 2)
        sb.append(' ')
        for (ch in input) {
            val lower = ch.lowercaseChar()
            if (lower in 'a'..'z' || lower in '0'..'9') {
                sb.append(lower)
            } else if (sb.last() != ' ') {
                sb.append(' ')
            }
        }
        if (sb.last() != ' ') sb.append(' ')
        val clean = sb.toString()

        var start = 1
        while (start < clean.length) {
            val end = clean.indexOf(' ', start)
            if (end < 0) break
            if (end - start >= 2) {
                val h = fnv1a32(clean, start, end - start)
                val idx1 = h and 63
                val sign1 = if (((h ushr 16) and 1) != 0) 1.0f else -1.0f
                vec[idx1] += sign1 * 2.4f

                val h2 = h * 0x9E3779B1.toInt()
                val idx2 = (h2 ushr 8) and 63
                val sign2 = if (((h2 ushr 24) and 1) != 0) 1.0f else -1.0f
                vec[idx2] += sign2 * 1.3f
            }
            start = end + 1
        }
        if (clean.length >= 3) {
            for (i in 0..(clean.length - 3)) {
                val h = fnv1a32(clean, i, 3)
                val idx = h and 63
                val sign = if (((h ushr 15) and 1) != 0) 1.0f else -1.0f
                vec[idx] += sign * 0.65f
            }
        }
        var normSq = 0.0f
        for (v in vec) normSq += v * v
        if (normSq > 1e-8f) {
            val inv = 1.0f / sqrt(normSq)
            for (i in vec.indices) vec[i] *= inv
        }
        return vec
    }

    private fun computeSemanticCosineFallback(queryText: String, candidateText: String): Double {
        val q = encodeTextEmbedding64Fallback(queryText)
        val c = encodeTextEmbedding64Fallback(candidateText)
        var dot = 0.0
        for (i in 0 until 64) dot += q[i].toDouble() * c[i].toDouble()
        return dot.coerceIn(0.0, 1.0)
    }

    private fun evaluateCandidateConfidenceFallback(
        baseFinalScore: Double,
        lexicalScore: Double,
        vectorCosine: Double,
        discountPercent: Int,
        promoPrice: Double,
        originalPrice: Double,
        budgetMax: Double,
        memoryBoost: Double,
        hasSpecificKeywords: Boolean,
        stockCount: Int
    ): DoubleArray {
        val hybridSemantic = (lexicalScore * 0.68 + vectorCosine * 0.32).coerceIn(0.0, 1.0)
        var penalty = 0.0
        var rejected = false

        if (hasSpecificKeywords && (lexicalScore < 0.12 || hybridSemantic < 0.26)) {
            rejected = true
            penalty += 35.0
        }
        if (budgetMax > 0.0 && promoPrice > budgetMax * 1.28) {
            rejected = true
            penalty += 28.0
        } else if (budgetMax > 0.0 && promoPrice > budgetMax) {
            penalty += 9.0
        }
        if (stockCount <= 0) {
            rejected = true
            penalty += 40.0
        }
        val effectiveDiscount = max(0, discountPercent).toDouble()
        if (originalPrice > 0.0 && promoPrice > 0.0 && originalPrice >= promoPrice) {
            val realRatio = ((originalPrice - promoPrice) / originalPrice) * 100.0
            if (effectiveDiscount > realRatio + 18.0) {
                penalty += 8.0
            }
        }

        val memBonus = memoryBoost.coerceIn(0.0, 1.0) * 14.0
        val verifiedScore = (baseFinalScore + memBonus - penalty).coerceIn(0.0, 100.0)
        var confidence = hybridSemantic * 60.0 + (verifiedScore / 100.0).coerceIn(0.0, 1.0) * 30.0 + memoryBoost.coerceIn(0.0, 1.0) * 10.0
        if (!hasSpecificKeywords) {
            confidence = max(confidence, 55.0 + (verifiedScore / 100.0).coerceIn(0.0, 1.0) * 40.0)
        }
        if (rejected) confidence *= 0.35
        confidence = confidence.coerceIn(0.0, 100.0)
        return doubleArrayOf(verifiedScore, confidence, if (rejected) 1.0 else 0.0)
    }

    private fun buildLocalVectorPackFallback(filePath: String, safeMb: Int): Long {
        val file = File(filePath)
        val oneMb = 1024 * 1024
        val headerSize = 64
        val totalBytes = safeMb.toLong() * oneMb.toLong()
        val totalVectors = (totalBytes - headerSize) / 64L
        return try {
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { fos ->
                val header = ByteBuffer.allocate(headerSize).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(0x49414B4D) // 'MKAI'
                    putInt(2)
                    putInt(64)
                    putInt(safeMb)
                    putLong(totalVectors)
                    putLong(totalBytes)
                }.array()
                fos.write(header)
                val block = ByteArray(oneMb) { i -> ((i * 31) % 193 - 96).toByte() }
                for (mb in 0 until safeMb) {
                    if (fallbackPackCancel) {
                        fos.close()
                        file.delete()
                        return -1L
                    }
                    val len = if (mb == 0) oneMb - headerSize else oneMb
                    fos.write(block, 0, len)
                }
                fos.flush()
            }
            totalBytes
        } catch (_: Exception) {
            file.delete()
            -2L
        }
    }

    private fun inspectLocalVectorPackFallback(filePath: String): LongArray {
        val file = File(filePath)
        if (!file.exists() || file.length() < 64L) return longArrayOf(0L, 0L, 0L, 0L)
        return try {
            val bytes = ByteArray(64)
            file.inputStream().use { it.read(bytes) }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = buf.int
            buf.int // version
            val dim = buf.int
            val targetMb = buf.int
            val totalVectors = buf.long
            if (magic == 0x49414B4D && dim == 64) {
                longArrayOf(1L, file.length(), totalVectors, targetMb.toLong())
            } else {
                longArrayOf(0L, 0L, 0L, 0L)
            }
        } catch (_: Exception) {
            longArrayOf(0L, 0L, 0L, 0L)
        }
    }
}
