package com.example

import com.example.core.model.PriceHistoryPoint
import com.example.data.remote.FarejaPrecoParsers
import com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketIntelligencePrecedenceTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    private val mergeUseCase = MergePriceHistoryWithPrecedenceUseCase()

    @Test
    fun `app and official link prices always override external API on the same day and current day`() {
        val dayMs = MergePriceHistoryWithPrecedenceUseCase.DAY_MILLIS
        val now = 20_500L * dayMs + 3_600_000L

        val externalPoints = listOf(
            // 10 days ago (missing in app -> should be kept)
            PriceHistoryPoint("ext_10", "offer_1", promoPrice = 1499.0, source = "MARKET_BG", recordedAtMillis = now - 10 * dayMs),
            // 2 days ago (conflicts with Firestore -> Firestore MUST win)
            PriceHistoryPoint("ext_2", "offer_1", promoPrice = 1799.0, source = "MARKET_BG", recordedAtMillis = now - 2 * dayMs),
            // Today (conflicts with official offer promoPrice -> official MUST win)
            PriceHistoryPoint("ext_0", "offer_1", promoPrice = 1650.0, source = "MARKET_BG", recordedAtMillis = now - 1_000L),
            // 120 days ago (outside 90-day window -> must be excluded)
            PriceHistoryPoint("ext_120", "offer_1", promoPrice = 999.0, source = "MARKET_BG", recordedAtMillis = now - 120 * dayMs)
        )

        val roomPoints = listOf(
            // 5 days ago (Room overrides nothing, fills day 5)
            PriceHistoryPoint("room_5", "offer_1", promoPrice = 1420.0, source = "ROOM", recordedAtMillis = now - 5 * dayMs),
            // 2 days ago (lower priority than Firestore)
            PriceHistoryPoint("room_2", "offer_1", promoPrice = 1410.0, source = "ROOM", recordedAtMillis = now - 2 * dayMs)
        )

        val firestorePoints = listOf(
            // 2 days ago (highest historical priority -> MUST beat both Room and External)
            PriceHistoryPoint("fs_2", "offer_1", promoPrice = 1350.0, source = "FIRESTORE", recordedAtMillis = now - 2 * dayMs)
        )

        val merged = mergeUseCase.mergeHistory(
            offerId = "offer_1",
            officialPromoPrice = 1199.90,
            officialOriginalPrice = 1899.90,
            officialDiscountPercent = 37,
            officialUpdatedAtMillis = now,
            firestorePoints = firestorePoints,
            roomPoints = roomPoints,
            externalPoints = externalPoints,
            nowMillis = now,
            maxWindowDays = 90
        )

        assertEquals(4, merged.size)
        assertEquals(1499.0, merged[0].promoPrice, 0.01) // day -10 external
        assertEquals(1420.0, merged[1].promoPrice, 0.01) // day -5 room
        assertEquals(1350.0, merged[2].promoPrice, 0.01) // day -2 firestore won
        assertEquals(1199.90, merged[3].promoPrice, 0.01) // today official won
        assertEquals("OFFICIAL_APP", merged[3].source)
    }

    @Test
    fun `conservative product matcher accepts true match and rejects variant false positives`() {
        assertTrue(
            FarejaPrecoParsers.isReliableProductMatch(
                offerTitle = "SSD NVMe Kingston NV2 1TB M.2 PCIe 4.0",
                offerPromoPrice = 349.90,
                candidateTitle = "SSD Kingston NV2 1TB M.2 NVMe",
                candidatePrice = 369.00
            )
        )

        // Reject different capacity (500GB vs 1TB)
        assertFalse(
            FarejaPrecoParsers.isReliableProductMatch(
                offerTitle = "SSD NVMe Kingston NV2 1TB M.2",
                offerPromoPrice = 349.90,
                candidateTitle = "SSD Kingston NV2 500GB M.2",
                candidatePrice = 249.00
            )
        )

        // Reject completely different product / wildly different price
        assertFalse(
            FarejaPrecoParsers.isReliableProductMatch(
                offerTitle = "Placa de Vídeo RTX 4060 8GB GDDR6",
                offerPromoPrice = 1899.0,
                candidateTitle = "Cabo HDMI 2.1 2 metros 4K",
                candidatePrice = 49.90
            )
        )
    }

    @Test
    fun `extracts stable Mercado Livre identifier from affiliate URL`() {
        val ids = FarejaPrecoParsers.extractStableIdentifiers(
            externalId = "",
            affiliateUrl = "https://produto.mercadolivre.com.br/MLB-3948127364-ssd-kingston-1tb-_JM",
            title = "SSD Kingston 1TB"
        )
        assertEquals("mercadolivre-MLB3948127364", ids.mercadoLivreId)
    }

    @Test
    fun `parses product snapshot, 90d history, category index CSV, component index CSV, radar, indicators and entities`() {
        val productJson = """
            {
              "id": "mercadolivre-MLB12345678",
              "nome": "SSD NVMe Kingston 1TB",
              "preco_conferido": 359.90,
              "menor_preco": 339.90,
              "numero_lojas": 7,
              "tem_historico": true,
              "data_conferencia": "2026-11-27"
            }
        """.trimIndent()
        val product = FarejaPrecoParsers.parseProductPayload(productJson, json)
        assertNotNull(product)
        assertEquals(359.90, product!!.checkedPrice!!, 0.01)
        assertEquals(339.90, product.lowestAcrossStores!!, 0.01)
        assertEquals(7, product.storeCount)
        assertTrue(product.hasHistory)
        assertEquals("27/11", product.checkedDateLabel)

        val historyJson = """
            {
              "historico": [
                {"data": "2026-11-10", "preco": 389.0},
                {"data": "2026-11-20", "preco": 359.0}
              ]
            }
        """.trimIndent()
        val history = FarejaPrecoParsers.parsePriceHistoryPayload(historyJson, "offer_ssd", json)
        assertEquals(2, history.size)
        assertEquals(389.0, history[0].promoPrice, 0.01)
        assertEquals(359.0, history[1].promoPrice, 0.01)

        val categoryCsv = """
            categoria;variacao_30d;data
            Tecnologia;-4,2;2026-11-27
            Informática;-6,5;2026-11-27
        """.trimIndent()
        val catMap = FarejaPrecoParsers.parseCategoryIndex(categoryCsv, json)
        assertEquals(-4.2, catMap["tecnologia"]!!.variation30dPercent, 0.01)
        assertEquals(-6.5, catMap["informatica"]!!.variation30dPercent, 0.01)

        val componentCsv = """
            data,ssd,memoria_ram,placa_de_video
            2026-11-01,100.0,100.0,100.0
            2026-11-27,94.5,102.3,97.8
        """.trimIndent()
        val compMap = FarejaPrecoParsers.parseComponentIndex(componentCsv, json)
        assertEquals(94.5, compMap["SSD"]!!.latestIndexBase100, 0.01)
        assertEquals(102.3, compMap["RAM"]!!.latestIndexBase100, 0.01)
        assertEquals(97.8, compMap["GPU"]!!.latestIndexBase100, 0.01)

        val radarJson = """
            {
              "edicao": "2026-S46",
              "destaques": [
                {"categoria": "Tecnologia", "resumo": "Queda em SSDs NVMe", "variacao": -5.4}
              ]
            }
        """.trimIndent()
        val radar = FarejaPrecoParsers.parseWeeklyRadar(radarJson, json)
        assertEquals(1, radar.size)
        assertEquals("2026-S46", radar.first().edition)

        val indicatorsJson = """
            {"produtos_ativos": 120889, "atualizado_em": "2026-11-27T11:33:00Z"}
        """.trimIndent()
        val indicators = FarejaPrecoParsers.parseCatalogIndicators(indicatorsJson, json)
        assertEquals(120889L, indicators.activeProductsCount)

        val entities = FarejaPrecoParsers.parseEntities(
            rawCategories = """{"categorias": [{"nome": "Hardware"}, {"nome": "Smartphones"}]}""",
            rawStores = """{"lojas": ["Mercado Livre", "Amazon", "Kabum"]}""",
            json = json
        )
        assertEquals(listOf("Hardware", "Smartphones"), entities.categories)
        assertEquals(listOf("Mercado Livre", "Amazon", "Kabum"), entities.stores)

        // Context resolution checks SSD component & official price precedence for lowest price
        val context = mergeUseCase.resolveOfferContext(
            offerTitle = "SSD NVMe Kingston 1TB",
            offerCategory = "Tecnologia",
            officialPromoPrice = 319.90, // lower than external 339.90 -> official wins
            productSnapshot = product,
            indicators = com.example.core.model.MarketIndicatorsSnapshot(
                categoryIndex = catMap,
                componentIndices = compMap,
                weeklyRadar = radar,
                catalogIndicators = indicators,
                entities = entities
            )
        )
        assertNotNull(context)
        assertEquals(319.90, context!!.lowestAcrossStores!!, 0.01)
        assertEquals(7, context.storeCount)
        assertEquals(-4.2, context.categoryVariation30dPercent!!, 0.01)
        assertEquals("SSD", context.componentLabel)
        assertEquals(94.5, context.componentIndexBase100!!, 0.01)
    }
}
