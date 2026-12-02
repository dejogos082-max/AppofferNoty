package com.example

import com.example.core.database.CachedOfferEntity
import com.example.core.model.PriceHistoryPoint
import com.example.data.cache.FrontMkProductImagePreloader
import com.example.data.paging.computeOfferCacheDiff
import com.example.domain.intelligence.MkGeminiBackendChannel
import com.example.domain.intelligence.MkGeminiCloudBridge
import com.example.domain.intelligence.MkGeminiTransportMode
import com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase
import com.example.ui.components.FrontMkImageNegativeCache
import com.example.ui.components.FrontMkRedirectTimerMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontMkScrollAndHybridAiTest {

    private fun sampleEntity(
        id: String,
        title: String = "Produto $id",
        promoPrice: Double = 199.90,
        cachedAtMillis: Long = 1_000L
    ): CachedOfferEntity = CachedOfferEntity(
        id = id,
        title = title,
        description = "Descricao $id",
        platform = "MERCADO_LIVRE",
        category = "Eletrônicos",
        originalPrice = 299.90,
        promoPrice = promoPrice,
        discountPercent = 33L,
        imageUrl = "https://cdn.frontmk.example/$id.jpg",
        videoUrl = "",
        affiliateUrl = "https://frontmk.example/go/$id",
        couponCode = "",
        stockCount = 12L,
        flashDeal = false,
        flashEndsAtMillis = 0L,
        targetSegment = "ALL",
        active = true,
        clickCount = 10L,
        conversionCount = 2L,
        commissionRate = 5.0,
        externalId = "ext_$id",
        createdBy = "uid_1",
        createdAtMillis = 500L,
        updatedAtMillis = 900L,
        cachedAtMillis = cachedAtMillis
    )

    @Test
    fun offerCacheDiff_skipsWriteWhenOnlyCachedTimestampChanges() {
        val existing = listOf(
            sampleEntity("a", cachedAtMillis = 1_000L),
            sampleEntity("b", cachedAtMillis = 1_000L)
        )
        val incoming = listOf(
            sampleEntity("a", cachedAtMillis = 9_999L),
            sampleEntity("b", cachedAtMillis = 9_999L)
        )

        val diff = computeOfferCacheDiff(existing = existing, incoming = incoming)

        assertFalse(diff.hasChanges)
        assertTrue(diff.toUpsert.isEmpty())
        assertTrue(diff.toDeleteIds.isEmpty())
    }

    @Test
    fun offerCacheDiff_computesExactIncrementalUpsertsAndDeletes() {
        val existing = listOf(
            sampleEntity("keep_same", promoPrice = 150.0),
            sampleEntity("update_price", promoPrice = 200.0),
            sampleEntity("remove_old", promoPrice = 99.0)
        )
        val incoming = listOf(
            sampleEntity("keep_same", promoPrice = 150.0, cachedAtMillis = 5_000L),
            sampleEntity("update_price", promoPrice = 179.90, cachedAtMillis = 5_000L),
            sampleEntity("brand_new", promoPrice = 310.0, cachedAtMillis = 5_000L)
        )

        val diff = computeOfferCacheDiff(existing = existing, incoming = incoming)

        assertTrue(diff.hasChanges)
        assertEquals(listOf("update_price", "brand_new"), diff.toUpsert.map { it.id })
        assertEquals(listOf("remove_old"), diff.toDeleteIds)
    }

    @Test
    fun negativeImageCache_respectsTtlAndBoundedCapacity() {
        val cache = FrontMkImageNegativeCache(ttlMillis = 5_000L, maxEntries = 2)

        cache.markFailed("https://frontmk.example/broken-1.jpg", nowMillis = 1_000L)
        assertTrue(cache.isFailed("https://frontmk.example/broken-1.jpg", nowMillis = 5_500L))
        assertFalse(cache.isFailed("https://frontmk.example/broken-1.jpg", nowMillis = 6_500L))

        cache.markFailed("https://frontmk.example/a.jpg", nowMillis = 10_000L)
        cache.markFailed("https://frontmk.example/b.jpg", nowMillis = 10_100L)
        // Inserting a 3rd entry within TTL when maxEntries=2 clears old slots and retains the new key
        cache.markFailed("https://frontmk.example/c.jpg", nowMillis = 10_200L)
        assertTrue(cache.isFailed("https://frontmk.example/c.jpg", nowMillis = 10_300L))
    }

    @Test
    fun hybridGeminiPlan_buildsExpectedChannelOrderPerTransportMode() {
        assertEquals(
            listOf(
                MkGeminiBackendChannel.FIREBASE_DEVELOPER_API,
                MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY
            ),
            MkGeminiCloudBridge.buildTransportExecutionPlan(
                mode = MkGeminiTransportMode.AUTO,
                hasGatewayUrl = true
            )
        )

        assertEquals(
            listOf(MkGeminiBackendChannel.FIREBASE_DEVELOPER_API),
            MkGeminiCloudBridge.buildTransportExecutionPlan(
                mode = MkGeminiTransportMode.AUTO,
                hasGatewayUrl = false
            )
        )

        assertEquals(
            listOf(MkGeminiBackendChannel.FIREBASE_DEVELOPER_API),
            MkGeminiCloudBridge.buildTransportExecutionPlan(
                mode = MkGeminiTransportMode.FIREBASE_AI_LOGIC,
                hasGatewayUrl = true
            )
        )

        assertEquals(
            listOf(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY),
            MkGeminiCloudBridge.buildTransportExecutionPlan(
                mode = MkGeminiTransportMode.FRONTMK_GATEWAY,
                hasGatewayUrl = true
            )
        )
    }

    @Test
    fun hybridGeminiSseParser_extractsTextDeltaAndModelSafely() {
        val parsed = MkGeminiCloudBridge.extractTextFromSsePayload(
            """{"text":"Olá! Oferta confirmada.","model":"gemini-2.5-flash"}"""
        )
        assertNotNull(parsed)
        assertEquals("Olá! Oferta confirmada.", parsed?.textDelta)
        assertEquals("gemini-2.5-flash", parsed?.modelName)

        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload("[DONE]"))
        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload(""))
        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload("{invalid"))
    }

    @Test
    fun redirectTimerMath_computesAccurateFiveSecondCountdownAndProgress() {
        assertEquals(5, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 0L))
        assertEquals(1.0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 0L), 0.001f)

        assertEquals(4, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 1_000L))
        assertEquals(0.8f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 1_000L), 0.001f)

        assertEquals(1, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 4_999L))
        assertTrue(FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 4_999L) > 0f)

        assertEquals(0, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 5_000L))
        assertEquals(0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 5_000L), 0.001f)

        assertEquals(0, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 6_500L))
        assertEquals(0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 6_500L), 0.001f)
    }

    @Test
    fun priceHistoryMerge_preservesMultipleSameDayDistinctPriceEditsChronologically() {
        val useCase = MergePriceHistoryWithPrecedenceUseCase()
        val dayMs = MergePriceHistoryWithPrecedenceUseCase.DAY_MILLIS
        val dayStart = 20_500L * dayMs + 3_600_000L
        val firestorePoints = listOf(
            PriceHistoryPoint(
                id = "fs_1",
                offerId = "offer_99",
                promoPrice = 500.0,
                originalPrice = 600.0,
                discountPercent = 17,
                recordedAtMillis = dayStart + 60_000L,
                source = "FIRESTORE"
            ),
            PriceHistoryPoint(
                id = "fs_2",
                offerId = "offer_99",
                promoPrice = 420.0,
                originalPrice = 600.0,
                discountPercent = 30,
                recordedAtMillis = dayStart + 120_000L,
                source = "FIRESTORE"
            )
        )
        val localPoints = listOf(
            PriceHistoryPoint(
                id = "local_3",
                offerId = "offer_99",
                promoPrice = 380.0,
                originalPrice = 600.0,
                discountPercent = 37,
                recordedAtMillis = dayStart + 180_000L,
                source = "ADMIN_UPDATE"
            )
        )

        val merged = useCase.mergeHistory(
            offerId = "offer_99",
            officialPromoPrice = 380.0,
            officialOriginalPrice = 600.0,
            officialDiscountPercent = 37,
            officialUpdatedAtMillis = dayStart + 240_000L,
            firestorePoints = firestorePoints,
            roomPoints = localPoints,
            externalPoints = emptyList(),
            nowMillis = dayStart + 300_000L,
            maxWindowDays = 90
        )

        assertEquals(listOf(500.0, 420.0, 380.0), merged.map { it.promoPrice })
        assertEquals("OFFICIAL_APP", merged.last().source)
    }

    @Test
    fun priceHistoryMerge_preservesEarlierRoomBaselineWhenLaterFirestoreEditOccursSameDay() {
        val useCase = MergePriceHistoryWithPrecedenceUseCase()
        val dayMs = MergePriceHistoryWithPrecedenceUseCase.DAY_MILLIS
        val dayStart = 20_500L * dayMs + 3_600_000L
        val roomPoints = listOf(
            PriceHistoryPoint(
                id = "room_baseline",
                offerId = "offer_100",
                promoPrice = 500.0,
                originalPrice = 600.0,
                discountPercent = 17,
                recordedAtMillis = dayStart + 60_000L,
                source = "SYNC"
            )
        )
        val firestorePoints = listOf(
            PriceHistoryPoint(
                id = "fs_edit",
                offerId = "offer_100",
                promoPrice = 420.0,
                originalPrice = 600.0,
                discountPercent = 30,
                recordedAtMillis = dayStart + 300_000L,
                source = "ADMIN_UPDATE"
            )
        )

        val merged = useCase.mergeHistory(
            offerId = "offer_100",
            officialPromoPrice = 420.0,
            officialOriginalPrice = 600.0,
            officialDiscountPercent = 30,
            officialUpdatedAtMillis = dayStart + 300_000L,
            firestorePoints = firestorePoints,
            roomPoints = roomPoints,
            externalPoints = emptyList(),
            nowMillis = dayStart + 360_000L,
            maxWindowDays = 90
        )

        assertEquals(listOf(500.0, 420.0), merged.map { it.promoPrice })
        assertEquals("OFFICIAL_APP", merged.last().source)
    }

    @Test
    fun productImagePreloader_deduplicatesAndSkipsFailedAndCachedUrls() {
        val negativeCache = FrontMkImageNegativeCache(ttlMillis = 60_000L, maxEntries = 10)
        negativeCache.markFailed("https://cdn.frontmk.example/broken.jpg", nowMillis = 1_000L)

        val alreadyCached = setOf(
            FrontMkProductImagePreloader.canonicalDiskCacheKey("https://cdn.frontmk.example/already.jpg")
        )

        val selected = FrontMkProductImagePreloader.selectHttpsUrlsToPrefetch(
            rawUrls = listOf(
                "https://cdn.frontmk.example/prod1.jpg",
                "  https://cdn.frontmk.example/prod1.jpg  ",
                "https://cdn.frontmk.example/broken.jpg",
                "https://cdn.frontmk.example/already.jpg",
                "cutout://local-asset",
                "http://insecure.example/a.jpg",
                "",
                "https://cdn.frontmk.example/prod2.jpg"
            ),
            negativeCache = negativeCache,
            alreadyCachedKeys = alreadyCached,
            nowMillis = 2_000L
        )

        assertEquals(
            listOf(
                "https://cdn.frontmk.example/prod1.jpg",
                "https://cdn.frontmk.example/prod2.jpg"
            ),
            selected
        )
    }
}
