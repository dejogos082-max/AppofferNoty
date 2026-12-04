package com.example

import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.PromoCampaign
import com.example.data.model.ValidCategoryIconKeys
import com.example.ui.components.CategoryIconGroup
import com.example.ui.components.CategoryIconOptions
import com.example.ui.components.computeMkAuraLobePoints
import com.example.ui.components.filterCategoryIconOptions
import com.example.ui.screens.AdminCampaignTemplates
import com.example.ui.screens.estimateCampaignReach
import com.example.ui.screens.filterAdminCampaigns
import com.example.ui.screens.formatMkMessageClockTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MkAuraAndAdminEnhancementsTest {

    @Test
    fun `mk fluid aura produces 5 orbiting lobes and deterministic reduced motion`() {
        val frameA = computeMkAuraLobePoints(
            orbitAngleRad = 0f,
            counterOrbitRad = 1.5f,
            width = 200f,
            height = 200f,
            reducedMotion = false
        )
        val frameB = computeMkAuraLobePoints(
            orbitAngleRad = 1.2f,
            counterOrbitRad = 0.4f,
            width = 200f,
            height = 200f,
            reducedMotion = false
        )

        assertEquals(5, frameA.size)
        assertEquals(5, frameB.size)
        assertNotEquals(frameA[0].x, frameB[0].x, 0.01f)

        val reducedA = computeMkAuraLobePoints(
            orbitAngleRad = 0.1f,
            counterOrbitRad = 4.2f,
            width = 200f,
            height = 200f,
            reducedMotion = true
        )
        val reducedB = computeMkAuraLobePoints(
            orbitAngleRad = 2.7f,
            counterOrbitRad = 0.9f,
            width = 200f,
            height = 200f,
            reducedMotion = true
        )
        assertEquals(reducedA, reducedB)
    }

    @Test
    fun `category icon registry has more than 30 unique icons synchronized with model validation`() {
        assertTrue("Expected > 30 category icons", CategoryIconOptions.size >= 36)
        val optionKeys = CategoryIconOptions.map { it.key }
        assertEquals("Icon keys must be unique", optionKeys.size, optionKeys.toSet().size)
        assertEquals(
            "CategoryIconOptions keys must match ValidCategoryIconKeys 1:1",
            ValidCategoryIconKeys,
            optionKeys.toSet()
        )
    }

    @Test
    fun `category icon search and group filters find expected icons`() {
        val coffeeMatches = filterCategoryIconOptions("café", CategoryIconGroup.ALL)
        assertTrue(coffeeMatches.any { it.key == "COFFEE" })

        val bikeMatches = filterCategoryIconOptions("bike", CategoryIconGroup.LEISURE)
        assertTrue(bikeMatches.any { it.key == "BIKE" })

        val techGroup = filterCategoryIconOptions("", CategoryIconGroup.TECH)
        assertTrue(techGroup.size >= 8)
        assertTrue(techGroup.all { it.group == CategoryIconGroup.TECH })
    }

    @Test
    fun `campaign reach estimation, templates and filters behave accurately`() {
        assertTrue(AdminCampaignTemplates.size >= 4)
        assertTrue(AdminCampaignTemplates.all { it.title.length >= 4 && it.message.length >= 10 })

        val counts = mapOf(
            CustomerSegment.VIP to 14,
            CustomerSegment.TECH to 22,
            CustomerSegment.GENERAL to 40
        )
        assertEquals(76, estimateCampaignReach(CustomerSegment.ALL, counts))
        assertEquals(14, estimateCampaignReach(CustomerSegment.VIP, counts))
        assertEquals(0, estimateCampaignReach(CustomerSegment.NEW, counts))

        val campaigns = listOf(
            PromoCampaign(
                id = "c1",
                title = "Cupom VIP Tech",
                message = "Notebook com desconto especial",
                targetSegment = CustomerSegment.VIP.name,
                platform = AffiliatePlatform.MERCADO_LIVRE.name
            ),
            PromoCampaign(
                id = "c2",
                title = "Oferta Casa",
                message = "Cafeteira em promoção",
                targetSegment = CustomerSegment.GENERAL.name,
                platform = AffiliatePlatform.AMAZON.name
            )
        )

        val filtered = filterAdminCampaigns(
            campaigns = campaigns,
            query = "notebook",
            segmentFilter = CustomerSegment.VIP,
            platformFilter = AffiliatePlatform.MERCADO_LIVRE
        )
        assertEquals(1, filtered.size)
        assertEquals("c1", filtered.first().id)
    }

    @Test
    fun `message clock formatter handles valid and invalid timestamps`() {
        assertEquals("", formatMkMessageClockTime(0L))
        assertEquals("", formatMkMessageClockTime(-50L))
        val formatted = formatMkMessageClockTime(1_733_280_000_000L)
        assertTrue(formatted.matches(Regex("\\d{2}:\\d{2}")))
    }
}
