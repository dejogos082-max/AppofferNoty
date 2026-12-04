package com.example

import com.example.data.ads.FrontMkAdConfig
import com.example.ui.components.computeMkAuraSweepDegrees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontMkAdsAndAuraBorderTest {

    @Test
    fun adConfig_matchesConfirmedProductionIdentifiersAndBannerDimensions() {
        assertEquals("cdea3df7-d716-46ba-a00c-e2c3aed5a0a2", FrontMkAdConfig.projectId)
        assertEquals("6238657", FrontMkAdConfig.gameId)
        assertTrue(FrontMkAdConfig.gameId.all { it.isDigit() })
        assertEquals("Banner_Android", FrontMkAdConfig.bannerPlacementId)
        assertEquals("Interstitial_Android", FrontMkAdConfig.interstitialPlacementId)
        assertEquals("Rewarded_Android", FrontMkAdConfig.rewardedPlacementId)
        assertEquals(320, FrontMkAdConfig.BANNER_WIDTH_DP)
        assertEquals(50, FrontMkAdConfig.BANNER_HEIGHT_DP)
    }

    @Test
    fun adConfig_resolveTestMode_followsBuildTypeUnlessOverridden() {
        assertTrue(FrontMkAdConfig.resolveTestMode(isDebugBuild = true))
        assertFalse(FrontMkAdConfig.resolveTestMode(isDebugBuild = false))
        assertTrue(FrontMkAdConfig.resolveTestMode(isDebugBuild = false, forceTestOverride = true))
        assertFalse(FrontMkAdConfig.resolveTestMode(isDebugBuild = true, forceTestOverride = false))
    }

    @Test
    fun adConfig_canShowInterstitial_enforcesCooldownWindow() {
        assertTrue(
            FrontMkAdConfig.canShowInterstitial(
                lastShownAtMs = 0L,
                nowMs = 1_000L,
                cooldownMs = 90_000L
            )
        )
        assertFalse(
            FrontMkAdConfig.canShowInterstitial(
                lastShownAtMs = 10_000L,
                nowMs = 55_000L,
                cooldownMs = 90_000L
            )
        )
        assertTrue(
            FrontMkAdConfig.canShowInterstitial(
                lastShownAtMs = 10_000L,
                nowMs = 100_000L,
                cooldownMs = 90_000L
            )
        )
    }

    @Test
    fun mkAuraSweepDegrees_normalizesAnglesAndRespectsReducedMotion() {
        assertEquals(0f, computeMkAuraSweepDegrees(0f, reducedMotion = false), 0.001f)
        assertEquals(45f, computeMkAuraSweepDegrees(405f, reducedMotion = false), 0.001f)
        assertEquals(330f, computeMkAuraSweepDegrees(-30f, reducedMotion = false), 0.001f)
        assertEquals(32f, computeMkAuraSweepDegrees(180f, reducedMotion = true), 0.001f)
        assertEquals(32f, computeMkAuraSweepDegrees(Float.NaN, reducedMotion = false), 0.001f)
        assertEquals(32f, computeMkAuraSweepDegrees(Float.POSITIVE_INFINITY, reducedMotion = false), 0.001f)
    }
}
