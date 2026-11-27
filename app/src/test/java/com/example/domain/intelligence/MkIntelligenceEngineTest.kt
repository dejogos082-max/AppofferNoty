package com.example.domain.intelligence

import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.LiveMercadoLivreItem
import com.example.nativeengine.MetricsNativeBridge
import com.example.nativeengine.NativeInteractionEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MkIntelligenceEngineTest {

    @Before
    fun setUp() {
        MetricsNativeBridge.resetInteractionTelemetry()
    }

    @Test
    fun parseNotebookPromoIntent_extractsKeywordsCategoryAndPriority() {
        val intent = MkIntelligenceIntentParser.parse(
            rawQuery = "Quero o Melhor notebook com a melhor Promoções até R$ 3.500",
            availableCategoryNames = listOf("Tecnologia", "Games", "Casa")
        )

        assertTrue(intent.coreKeywords.contains("notebook"))
        assertEquals("Tecnologia", intent.detectedCategory)
        assertEquals(3500.0, intent.maxBudget, 0.01)
        assertEquals(MkIntentPriority.BEST_VALUE, intent.priority)
        assertTrue(intent.expandedTerms.contains("laptop"))
    }

    @Test
    fun parseBrazilianBudgetFormats_handlesMilAndRanges() {
        val milIntent = MkIntelligenceIntentParser.parse("Celular bom menos de 2 mil")
        assertEquals(2000.0, milIntent.maxBudget, 0.01)

        val rangeIntent = MkIntelligenceIntentParser.parse("Monitor gamer entre 900 e 1800 na Amazon")
        assertEquals(900.0, rangeIntent.minBudget, 0.01)
        assertEquals(1800.0, rangeIntent.maxBudget, 0.01)
        assertEquals(AffiliatePlatform.AMAZON, rangeIntent.detectedPlatform)
    }

    @Test
    fun parseFollowUpRefinement_preservesPreviousProductTopic() {
        val first = MkIntelligenceIntentParser.parse("Quero o melhor notebook em promoção")
        val followUp = MkIntelligenceIntentParser.parse(
            rawQuery = "mais barato até 2500",
            previousIntent = first
        )

        assertTrue(followUp.isFollowUpRefinement)
        assertTrue(followUp.coreKeywords.contains("notebook"))
        assertEquals(2500.0, followUp.maxBudget, 0.01)
        assertEquals(MkIntentPriority.LOWEST_PRICE, followUp.priority)
    }

    @Test
    fun nativeTelemetryRingBuffer_learnsCategoryAffinityAndTracksCtr() {
        MetricsNativeBridge.recordInteractionEvent(
            eventType = NativeInteractionEventType.OFFER_VIEW,
            category = "Tecnologia",
            platformOrdinal = AffiliatePlatform.AMAZON.ordinal,
            price = 2899.0,
            discountPercent = 32
        )
        MetricsNativeBridge.recordInteractionEvent(
            eventType = NativeInteractionEventType.AI_QUERY,
            category = "Tecnologia",
            platformOrdinal = AffiliatePlatform.AMAZON.ordinal,
            price = 3000.0
        )
        MetricsNativeBridge.recordInteractionEvent(
            eventType = NativeInteractionEventType.AI_RECOMMENDATION_CLICK,
            category = "Tecnologia",
            platformOrdinal = AffiliatePlatform.AMAZON.ordinal,
            price = 2899.0,
            discountPercent = 32
        )

        val snap = MetricsNativeBridge.getTelemetrySnapshot()
        assertEquals(3L, snap.totalCapturedEvents)
        assertEquals(1L, snap.aiQueriesCount)
        assertEquals(1L, snap.aiRecommendationClicks)
        assertEquals(100.0, snap.aiClickThroughRatePercent, 0.01)
        assertTrue(MetricsNativeBridge.getCategoryAffinity("Tecnologia") > 0.9)
        assertEquals("Tecnologia", MetricsNativeBridge.resolveCategoryName(snap.topCategoryHash))
    }

    @Test
    fun recommend_ranksBestDiscountedNotebookFirstWithExplanation() {
        val offers = listOf(
            AffiliateOffer(
                id = "nb_best",
                title = "Notebook Lenovo IdeaPad Slim Ryzen 7 16GB SSD 512GB",
                category = "Tecnologia",
                platform = AffiliatePlatform.AMAZON.name,
                originalPrice = 4499.0,
                promoPrice = 2899.0,
                discountPercent = 36L,
                stockCount = 8L,
                flashDeal = true,
                active = true
            ),
            AffiliateOffer(
                id = "nb_exp",
                title = "Notebook Gamer Pro 32GB RTX",
                category = "Tecnologia",
                platform = AffiliatePlatform.MERCADO_LIVRE.name,
                originalPrice = 7999.0,
                promoPrice = 7499.0,
                discountPercent = 6L,
                stockCount = 20L,
                flashDeal = false,
                active = true
            ),
            AffiliateOffer(
                id = "air_fryer",
                title = "Fritadeira Air Fryer 5L Digital",
                category = "Casa",
                platform = AffiliatePlatform.MAGALU.name,
                originalPrice = 599.0,
                promoPrice = 299.0,
                discountPercent = 50L,
                stockCount = 15L,
                flashDeal = true,
                active = true
            )
        )

        val batch = MkIntelligenceEngine.recommend(
            rawQuery = "Quero o Melhor notebook com a melhor Promoções",
            catalogOffers = offers,
            liveMercadoLivreItems = listOf(
                LiveMercadoLivreItem(
                    id = "MLB999",
                    title = "Notebook Acer Aspire 5 8GB SSD 256GB",
                    price = 2599.0,
                    originalPrice = 3199.0,
                    discountPercent = 19,
                    thumbnailUrl = "",
                    permalink = "https://mercadolivre.com.br/item/MLB999",
                    categoryId = "MLB1652",
                    availableQuantity = 12,
                    freeShipping = true
                )
            ),
            sourceMode = MkSourceMode.ALL_SOURCES,
            favoriteCategories = setOf("Tecnologia"),
            interestCategories = setOf("Tecnologia"),
            availableCategoryNames = listOf("Tecnologia", "Casa", "Games")
        )

        assertTrue(batch.rankedProducts.isNotEmpty())
        assertEquals("nb_best", batch.rankedProducts.first().offer.id)
        assertTrue(batch.rankedProducts.first().explanationChips.isNotEmpty())
        assertNotNull(batch.assistantSummary)
        assertFalse(batch.rankedProducts.first().explanationHeadline.isBlank())
        assertTrue(batch.thinkingSteps.size >= 3)
        // Verify zero technical jargon leaks into user-facing summaries
        assertFalse(batch.intentSummaryLine.contains("C++"))
        assertFalse(batch.intentSummaryLine.contains("JNI"))
        assertFalse(batch.assistantSummary.contains("C++"))
    }

    @Test
    fun quickFilterChips_buildCombinedNaturalLanguageQuery() {
        val single = MkDefaultQuickFilterChips.buildNaturalQuery(setOf("gamer_notebooks"))
        assertTrue(single.lowercase().contains("notebook gamer"))

        val combined = MkDefaultQuickFilterChips.buildNaturalQuery(setOf("gamer_notebooks", "best_prices"))
        assertTrue(combined.lowercase().contains("notebook gamer"))
        assertTrue(combined.lowercase().contains("melhores preços"))
    }

    @Test
    fun selfCritique_rejectsRandomUnrelatedProductsInsteadOfGuessing() {
        val unrelatedCatalog = listOf(
            AffiliateOffer(
                id = "panela_1",
                title = "Jogo de Panelas Antiaderente 5 Peças",
                category = "Casa",
                platform = AffiliatePlatform.MAGALU.name,
                originalPrice = 399.0,
                promoPrice = 199.0,
                discountPercent = 50L,
                stockCount = 20L,
                active = true
            )
        )

        val batch = MkIntelligenceEngine.recommend(
            rawQuery = "Quero placa de video RTX 4090",
            catalogOffers = unrelatedCatalog,
            liveMercadoLivreItems = emptyList(),
            sourceMode = MkSourceMode.CATALOG_MAX_DISCOUNT,
            favoriteCategories = emptySet(),
            interestCategories = emptySet(),
            availableCategoryNames = listOf("Tecnologia", "Casa", "Games")
        )

        // Should NOT blindly recommend a frying pan for an RTX 4090 request
        assertTrue(batch.rankedProducts.isEmpty())
        assertTrue(batch.thinkingSteps.any { it.id == "step_critique" })
    }

    @Test
    fun collectiveAndPersonalMemories_boostMatchingOfferAndRespectTaughtRule() {
        val offers = listOf(
            AffiliateOffer(
                id = "nb_a",
                title = "Notebook Acer Aspire 8GB SSD 256GB",
                category = "Tecnologia",
                platform = AffiliatePlatform.AMAZON.name,
                originalPrice = 3200.0,
                promoPrice = 2699.0,
                discountPercent = 16L,
                stockCount = 10L,
                active = true
            ),
            AffiliateOffer(
                id = "nb_b",
                title = "Notebook Lenovo 16GB RAM SSD 512GB",
                category = "Tecnologia",
                platform = AffiliatePlatform.AMAZON.name,
                originalPrice = 3500.0,
                promoPrice = 2899.0,
                discountPercent = 17L,
                stockCount = 10L,
                active = true
            )
        )

        val taught = listOf(
            MkPersonalMemoryItem(
                id = "taught_1",
                memoryType = "TAUGHT_FACT",
                title = "Preferência em Tecnologia",
                content = "Prefiro notebooks com 16GB de RAM",
                category = "Tecnologia",
                keywords = listOf("notebook", "16gb", "ram")
            )
        )
        val collective = listOf(
            MkGlobalMemoryItem(
                id = "g_1",
                topicKey = "notebook",
                displayLabel = "Notebooks 16GB",
                category = "Tecnologia",
                preferredTerms = listOf("notebook", "16gb", "ssd"),
                winningOfferId = "nb_b",
                winningOfferTitle = "Notebook Lenovo 16GB RAM SSD 512GB",
                usageCount = 12,
                confidenceScore = 94.0
            )
        )

        val batch = MkIntelligenceEngine.recommend(
            rawQuery = "Quero um notebook bom",
            catalogOffers = offers,
            liveMercadoLivreItems = emptyList(),
            sourceMode = MkSourceMode.ALL_SOURCES,
            favoriteCategories = emptySet(),
            interestCategories = emptySet(),
            availableCategoryNames = listOf("Tecnologia"),
            globalMemories = collective,
            personalMemories = taught
        )

        assertTrue(batch.rankedProducts.isNotEmpty())
        assertEquals("nb_b", batch.rankedProducts.first().offer.id)
        assertTrue(batch.rankedProducts.first().memoryMatched)
        assertTrue(batch.memoryHighlightsCount >= 2)
    }

    @Test
    fun vectorCosineAndBinaryKnowledgePack_buildInspectAndQueryCleanly() {
        val highSim = MetricsNativeBridge.computeSemanticCosine(
            "notebook gamer rtx 16gb ssd",
            "Notebook Gamer RTX 4050 16GB RAM SSD 512GB"
        )
        val lowSim = MetricsNativeBridge.computeSemanticCosine(
            "notebook gamer rtx 16gb ssd",
            "Cafeteira Expresso Vermelha 220V"
        )
        assertTrue(highSim > lowSim)

        val tempFile = java.io.File.createTempFile("mk_pack_test_", ".bin")
        try {
            val written = MetricsNativeBridge.buildLocalVectorPack(tempFile.absolutePath, 1)
            assertEquals(1024L * 1024L, written)

            val inspection = MetricsNativeBridge.inspectLocalVectorPack(tempFile.absolutePath)
            assertTrue(inspection.isValid)
            assertEquals(1, inspection.targetMegabytes)
            assertTrue(inspection.totalVectors > 10_000L)

            val resonance = MetricsNativeBridge.queryVectorPackResonance(tempFile.absolutePath, 12345, 67890)
            assertTrue(resonance >= 0.0 && resonance <= 0.12)
        } finally {
            tempFile.delete()
        }
    }
}

