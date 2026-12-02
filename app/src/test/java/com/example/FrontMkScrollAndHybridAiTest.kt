package com.example

import com.example.core.database.CachedOfferEntity
import com.example.data.paging.computeOfferCacheDiff
import com.example.domain.intelligence.MkGeminiBackendChannel
import com.example.domain.intelligence.MkGeminiCloudBridge
import com.example.domain.intelligence.MkGeminiTransportMode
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
}
