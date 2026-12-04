package com.example

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.core.database.CachedOfferEntity
import com.example.core.designsystem.FrontMkMotionMath
import com.example.core.model.PriceHistoryPoint
import com.example.data.cache.FrontMkProductImagePreloader
import com.example.data.paging.computeOfferCacheDiff
import com.example.domain.intelligence.MkGeminiBackendChannel
import com.example.domain.intelligence.MkGeminiCloudBridge
import com.example.domain.intelligence.MkGeminiTransportMode
import com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase
import com.example.data.model.AffiliatePlatform
import com.example.domain.usecases.RankPersonalizedFeedUseCase
import com.example.ui.components.FrontMkActiveFilterKind
import com.example.ui.components.FrontMkAuthPasswordStrength
import com.example.ui.components.FrontMkFlashThemeHarmonics
import com.example.ui.components.FrontMkFlashVisualStyle
import com.example.ui.components.FrontMkImageNegativeCache
import com.example.ui.components.FrontMkPrismaticGlassMath
import com.example.ui.components.FrontMkRedirectTimerMath
import com.example.ui.components.FrontMkSearchFilterSummary
import com.example.viewmodel.OfferSortOption
import com.example.viewmodel.SearchFilterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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
    fun redirectTimerMath_computesAccurateTenSecondCountdownAndProgress() {
        assertEquals(10, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 0L))
        assertEquals(1.0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 0L), 0.001f)

        assertEquals(9, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 1_000L))
        assertEquals(0.9f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 1_000L), 0.001f)

        assertEquals(5, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 5_000L))
        assertEquals(0.5f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 5_000L), 0.001f)

        assertEquals(1, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 9_999L))
        assertTrue(FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 9_999L) > 0f)

        assertEquals(0, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 10_000L))
        assertEquals(0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 10_000L), 0.001f)

        assertEquals(0, FrontMkRedirectTimerMath.remainingSeconds(elapsedMs = 12_000L))
        assertEquals(0f, FrontMkRedirectTimerMath.remainingFraction(elapsedMs = 12_000L), 0.001f)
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

    @Test
    fun motionMath_computesDirectionalSlideStretchAndReducedMotionCorrectly() {
        assertEquals(1, FrontMkMotionMath.tabSlideDirection(fromIndex = 0, toIndex = 2))
        assertEquals(-1, FrontMkMotionMath.tabSlideDirection(fromIndex = 3, toIndex = 1))
        assertEquals(0, FrontMkMotionMath.tabSlideDirection(fromIndex = 2, toIndex = 2))

        assertEquals(1.0f, FrontMkMotionMath.navPillStretchFactor(travelProgress = 0f), 0.001f)
        assertEquals(1.0f, FrontMkMotionMath.navPillStretchFactor(travelProgress = 1f), 0.001f)
        val midFlightStretch = FrontMkMotionMath.navPillStretchFactor(travelProgress = 0.5f)
        assertEquals(1.14f, midFlightStretch, 0.001f)

        assertTrue(FrontMkMotionMath.isReducedMotionScale(0f))
        assertFalse(FrontMkMotionMath.isReducedMotionScale(1f))
    }

    @Test
    fun flashHeroThemeHarmonics_adaptsAllFourStylesToDarkAndLightSchemesWithContrast() {
        val darkScheme = darkColorScheme(
            primary = Color(0xFF4F8BFF),
            secondary = Color(0xFF34D399),
            tertiary = Color(0xFFF59E0B),
            background = Color(0xFF000000),
            surface = Color(0xFF0B0E14)
        )
        val lightScheme = lightColorScheme(
            primary = Color(0xFF2563EB),
            secondary = Color(0xFF10B981),
            tertiary = Color(0xFFD97706),
            background = Color(0xFFF7F9FC),
            surface = Color(0xFFFFFFFF)
        )

        FrontMkFlashVisualStyle.entries.forEach { style ->
            val darkPalette = FrontMkFlashThemeHarmonics.buildPalette(
                style = style,
                scheme = darkScheme,
                isDarkTheme = true
            )
            assertTrue(
                "Dark theme slide $style should stay dark (bgStart lum=${darkPalette.bgStart.luminance()})",
                darkPalette.bgStart.luminance() < 0.45f
            )
            assertTrue(
                "Dark theme slide $style needs strong title contrast",
                abs(darkPalette.titleColor.luminance() - darkPalette.bgStart.luminance()) > 0.35f
            )

            val lightPalette = FrontMkFlashThemeHarmonics.buildPalette(
                style = style,
                scheme = lightScheme,
                isDarkTheme = false
            )
            assertTrue(
                "Light theme slide $style needs strong title contrast",
                abs(lightPalette.titleColor.luminance() - lightPalette.bgStart.luminance()) > 0.35f
            )
        }
    }

    @Test
    fun bottomBarScrollMotion_tracksDragRespectsDeadZoneSnapsByVelocityAndCascadesCenterOut() {
        // Scrolling down (negative deltaY) tracks 1:1 with travel distance
        val tucked = FrontMkMotionMath.nextBottomBarProgress(
            currentProgress = 1f,
            deltaY = -50f,
            travelDistancePx = 100f,
            upwardAccumulatedPx = 0f,
            upwardDeadZonePx = 20f
        )
        assertEquals(0.5f, tucked.progress, 0.001f)
        assertEquals(0f, tucked.upwardAccumulatedPx, 0.001f)

        // When hidden, small upward scroll inside dead-zone keeps bar tucked without flicker
        val insideDeadZone = FrontMkMotionMath.nextBottomBarProgress(
            currentProgress = 0f,
            deltaY = 12f,
            travelDistancePx = 100f,
            upwardAccumulatedPx = 0f,
            upwardDeadZonePx = 20f
        )
        assertEquals(0f, insideDeadZone.progress, 0.001f)
        assertEquals(12f, insideDeadZone.upwardAccumulatedPx, 0.001f)

        // Crossing dead-zone smoothly reveals excess delta
        val pastDeadZone = FrontMkMotionMath.nextBottomBarProgress(
            currentProgress = 0f,
            deltaY = 28f,
            travelDistancePx = 100f,
            upwardAccumulatedPx = insideDeadZone.upwardAccumulatedPx,
            upwardDeadZonePx = 20f
        )
        assertEquals(0.20f, pastDeadZone.progress, 0.001f)

        // Velocity-aware elastic snap
        assertEquals(1f, FrontMkMotionMath.resolveBottomBarSnapTarget(currentProgress = 0.2f, flingVelocityY = 700f), 0.001f)
        assertEquals(0f, FrontMkMotionMath.resolveBottomBarSnapTarget(currentProgress = 0.8f, flingVelocityY = -700f), 0.001f)
        assertEquals(1f, FrontMkMotionMath.resolveBottomBarSnapTarget(currentProgress = 0.55f, flingVelocityY = 0f), 0.001f)
        assertEquals(0f, FrontMkMotionMath.resolveBottomBarSnapTarget(currentProgress = 0.25f, flingVelocityY = 0f), 0.001f)

        // Center-outward stagger leads in the middle and completes cleanly at 1f
        val centerMid = FrontMkMotionMath.staggeredNavItemProgress(barProgress = 0.5f, itemIndex = 2, totalCount = 5)
        val edgeMid = FrontMkMotionMath.staggeredNavItemProgress(barProgress = 0.5f, itemIndex = 0, totalCount = 5)
        assertTrue("Center nav slot should lead outer slots during rise", centerMid > edgeMid)
        assertEquals(1f, FrontMkMotionMath.staggeredNavItemProgress(barProgress = 1f, itemIndex = 0, totalCount = 5), 0.001f)
    }

    @Test
    fun searchFilterSummary_countsAndBuildsRemovableActiveChipsAccurately() {
        val emptyFilters = SearchFilterState()
        assertEquals(0, FrontMkSearchFilterSummary.countActiveFilters(emptyFilters))
        assertTrue(FrontMkSearchFilterSummary.buildActiveChips(emptyFilters).isEmpty())

        val richFilters = SearchFilterState(
            query = "fone",
            selectedCategory = "Áudio",
            selectedPlatform = AffiliatePlatform.MERCADO_LIVRE,
            minPrice = 100f,
            maxPrice = 1500f,
            minDiscount = 30,
            flashOnly = true,
            sortOption = OfferSortOption.LOWEST_PRICE
        )
        val chips = FrontMkSearchFilterSummary.buildActiveChips(richFilters)
        assertEquals(6, chips.size)
        assertEquals(
            setOf(
                FrontMkActiveFilterKind.CATEGORY,
                FrontMkActiveFilterKind.PLATFORM,
                FrontMkActiveFilterKind.PRICE_RANGE,
                FrontMkActiveFilterKind.MIN_DISCOUNT,
                FrontMkActiveFilterKind.FLASH_ONLY,
                FrontMkActiveFilterKind.SORT
            ),
            chips.map { it.kind }.toSet()
        )
    }

    @Test
    fun prismaticGlassMath_computesParallaxDepthAndRespectsReducedMotion() {
        val neutral = FrontMkPrismaticGlassMath.computeFrame(
            primaryPhaseRad = 0.5f,
            secondaryPhaseRad = 1.2f,
            pageOffset = 0f,
            reducedMotion = false
        )
        val swipedRight = FrontMkPrismaticGlassMath.computeFrame(
            primaryPhaseRad = 0.5f,
            secondaryPhaseRad = 1.2f,
            pageOffset = 0.65f,
            reducedMotion = false
        )
        assertTrue(
            "Far caustic should parallax oppositely to mid facet on swipe",
            swipedRight.farOrbOffsetXFraction < neutral.farOrbOffsetXFraction &&
                swipedRight.primaryFacetShiftXFraction > neutral.primaryFacetShiftXFraction
        )
        assertTrue(
            "Tilting the card should gently boost glass rim highlight",
            swipedRight.rimHighlightAlpha > neutral.rimHighlightAlpha
        )

        val staticA = FrontMkPrismaticGlassMath.computeFrame(0.1f, 0.2f, 0.5f, reducedMotion = true)
        val staticB = FrontMkPrismaticGlassMath.computeFrame(3.1f, 4.7f, -0.8f, reducedMotion = true)
        assertEquals(staticA, staticB)
        assertEquals(0.24f, FrontMkPrismaticGlassMath.sparkAlpha(2, 1.8f, reducedMotion = true), 0.001f)
    }

    @Test
    fun interestRanking_combinesInterestsCartSearchAndInterleavesCategories() {
        val useCase = RankPersonalizedFeedUseCase()
        val offers = listOf(
            RankPersonalizedFeedUseCase.OfferRankInput("t1", "Tecnologia", 25, 10, 40, false, title = "Notebook Gamer RTX"),
            RankPersonalizedFeedUseCase.OfferRankInput("t2", "Tecnologia", 30, 8, 50, false, title = "Monitor 4K IPS"),
            RankPersonalizedFeedUseCase.OfferRankInput("t3", "Tecnologia", 28, 9, 45, false, title = "Teclado Mecânico"),
            RankPersonalizedFeedUseCase.OfferRankInput("a1", "Áudio", 22, 12, 30, false, title = "Fone Bluetooth ANC"),
            RankPersonalizedFeedUseCase.OfferRankInput("c1", "Casa", 35, 6, 80, true, title = "Cafeteira Espresso"),
            RankPersonalizedFeedUseCase.OfferRankInput("m1", "Moda", 45, 5, 90, true, title = "Tênis Corrida Pro")
        )

        val ranked = useCase.rank(
            offers = offers,
            interestCategories = setOf("Tecnologia", "Áudio"),
            favoriteCategories = emptySet(),
            cartCategories = setOf("Casa"),
            recentSearchQueries = listOf("fone bluetooth"),
            diversifyByCategory = true
        )

        // All matched items (Tecnologia, Áudio, Casa) must precede unmatched Moda even with Moda's higher discount
        val modaIndex = ranked.indexOfFirst { it.offerId == "m1" }
        assertEquals("Unmatched discovery offer should trail matched interest items", ranked.lastIndex, modaIndex)

        // Diversity interleaving prevents 3 consecutive Tecnologia items before showing Áudio/Casa
        val topThreeIds = ranked.take(3).map { it.offerId }
        val techInTopThree = topThreeIds.count { it.startsWith("t") }
        assertTrue("Expected at most 2 consecutive Tecnologia items in top 3, got $topThreeIds", techInTopThree <= 2)
    }

    @Test
    fun authPasswordStrength_classifiesWeakMediumGoodAndStrongPasswords() {
        assertEquals(0, FrontMkAuthPasswordStrength.evaluate("").level)
        assertEquals(1, FrontMkAuthPasswordStrength.evaluate("12345").level)
        assertEquals(2, FrontMkAuthPasswordStrength.evaluate("abcdef12").level)
        assertEquals(3, FrontMkAuthPasswordStrength.evaluate("Abcdef12").level)
        assertEquals(4, FrontMkAuthPasswordStrength.evaluate("FrontMk#2026!").level)
    }
}
