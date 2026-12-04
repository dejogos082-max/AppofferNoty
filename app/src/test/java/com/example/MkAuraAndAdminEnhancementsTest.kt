package com.example

import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.PromoCampaign
import com.example.data.model.ValidCategoryIconKeys
import com.example.ui.components.CategoryIconGroup
import com.example.ui.components.CategoryIconOptions
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.computeMkAuraLobePoints
import com.example.ui.components.computeMkAuraWavePoints
import com.example.ui.components.filterCategoryIconOptions
import com.example.ui.components.resolveMkAuraColorSet
import com.example.domain.intelligence.MkLocalToolType
import com.example.ui.screens.AdminCampaignTemplates
import com.example.ui.screens.MkAuraDockStage
import com.example.ui.screens.estimateCampaignReach
import com.example.ui.screens.filterAdminCampaigns
import com.example.ui.screens.formatMkBubbleStatusLabel
import com.example.ui.screens.formatMkMessageClockTime
import com.example.ui.screens.formatMkToolChipTitle
import com.example.ui.screens.resolveMkAuraDockStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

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
    fun `high definition crystalline wave aura generates organic non-circular contours and respects reduced motion`() {
        val waveA = computeMkAuraWavePoints(
            centerX = 100f,
            centerY = 100f,
            baseRadius = 40f,
            primaryPhaseRad = 0f,
            secondaryPhaseRad = 0.8f,
            sampleCount = 36,
            reducedMotion = false
        )
        val waveB = computeMkAuraWavePoints(
            centerX = 100f,
            centerY = 100f,
            baseRadius = 40f,
            primaryPhaseRad = 1.4f,
            secondaryPhaseRad = 2.1f,
            sampleCount = 36,
            reducedMotion = false
        )

        assertEquals(36, waveA.size)
        val radii = waveA.map { hypot((it.x - 100f).toDouble(), (it.y - 100f).toDouble()) }
        val spread = (radii.maxOrNull() ?: 0.0) - (radii.minOrNull() ?: 0.0)
        assertTrue("Expected organic wave modulation rather than a rigid circle", spread > 6.0)
        assertNotEquals(waveA[0].x, waveB[0].x, 0.05f)

        val reducedA = computeMkAuraWavePoints(
            centerX = 100f,
            centerY = 100f,
            baseRadius = 40f,
            primaryPhaseRad = 0.2f,
            secondaryPhaseRad = 1.1f,
            reducedMotion = true
        )
        val reducedB = computeMkAuraWavePoints(
            centerX = 100f,
            centerY = 100f,
            baseRadius = 40f,
            primaryPhaseRad = 2.9f,
            secondaryPhaseRad = 3.7f,
            reducedMotion = true
        )
        assertEquals(reducedA, reducedB)
    }

    @Test
    fun `aura dock stage enforces single presence in active message while thinking and returns to header when idle`() {
        assertEquals(
            MkAuraDockStage.HERO,
            resolveMkAuraDockStage(isHeroMode = true, isAnalyzing = false, hasActiveStreamingText = false)
        )
        assertEquals(
            MkAuraDockStage.HEADER,
            resolveMkAuraDockStage(isHeroMode = false, isAnalyzing = false, hasActiveStreamingText = false)
        )
        assertEquals(
            MkAuraDockStage.ACTIVE_MESSAGE,
            resolveMkAuraDockStage(isHeroMode = false, isAnalyzing = true, hasActiveStreamingText = false)
        )
        assertEquals(
            MkAuraDockStage.ACTIVE_MESSAGE,
            resolveMkAuraDockStage(isHeroMode = false, isAnalyzing = true, hasActiveStreamingText = true)
        )
    }

    @Test
    fun `thinking pulse color interpolation smoothly shifts between original crystalline blue and crimson red`() {
        val calm = resolveMkAuraColorSet(0f)
        assertEquals(MkAuraPalette.Sapphire, calm.primary)
        assertEquals(MkAuraPalette.Cyan, calm.secondary)
        assertEquals(MkAuraPalette.Violet, calm.tertiary)

        val peakRed = resolveMkAuraColorSet(1f)
        assertEquals(MkAuraPalette.ThinkingRuby, peakRed.primary)
        assertEquals(MkAuraPalette.ThinkingCrimson, peakRed.secondary)
        assertEquals(MkAuraPalette.ThinkingRose, peakRed.tertiary)

        val midpoint = resolveMkAuraColorSet(0.5f)
        assertTrue(midpoint.primary.red > calm.primary.red && midpoint.primary.red < peakRed.primary.red)
        assertTrue(midpoint.primary.blue < calm.primary.blue && midpoint.primary.blue > peakRed.primary.blue)
        assertEquals(calm, resolveMkAuraColorSet(-0.4f))
        assertEquals(peakRed, resolveMkAuraColorSet(1.6f))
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

    @Test
    fun `bubble status label displays only message time without technical model or provider details`() {
        val workersLabel = formatMkBubbleStatusLabel(
            modelBackendUsed = "Granite 4.0 Micro (Cloudflare Workers AI)",
            tokensPerSecond = 0.0,
            formattedTime = "07:16"
        )
        assertEquals("07:16", workersLabel)
        assertFalse(workersLabel.contains("Workers", ignoreCase = true))
        assertFalse(workersLabel.contains("Granite", ignoreCase = true))

        val tokPerSecLabel = formatMkBubbleStatusLabel(
            modelBackendUsed = "Granite 4.0 Micro (Cloudflare Workers AI)",
            tokensPerSecond = 28.4,
            formattedTime = "07:16"
        )
        assertEquals("07:16", tokPerSecLabel)
        assertFalse(tokPerSecLabel.contains("tok/s", ignoreCase = true))

        val blankTime = formatMkBubbleStatusLabel(
            modelBackendUsed = "Granite 4.0 Micro",
            tokensPerSecond = 15.0,
            formattedTime = ""
        )
        assertEquals("", blankTime)
    }

    @Test
    fun `tool chip titles are concise and non-blank for every tool`() {
        MkLocalToolType.entries.forEach { tool ->
            val label = formatMkToolChipTitle(tool)
            assertTrue("Expected non-blank label for $tool", label.isNotBlank())
            assertFalse("Expected human-readable label without underscores for $tool", label.contains("_"))
        }
    }
}
