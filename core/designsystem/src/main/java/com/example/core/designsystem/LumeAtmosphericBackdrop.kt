package com.example.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Calibrated white-studio visual postures for [LumeAtmosphericBackdrop].
 * All postures stay bright and clean so white-background product photos blend naturally.
 */
enum class AtmosphericPosture {
    PURE_WHITE_MINIMAL,
    PURE_WHITE_ACCENT,
    ICE_WHITE_ELEVATED,
    MIDNIGHT_DARK
}

/**
 * Chromatic recipe for the full-bleed white backdrop paired with the active white posture
 * and accent color preset.
 */
@Immutable
data class AtmosphericPalette(
    val baseTop: Color,
    val baseMid: Color,
    val baseBottom: Color,
    val primaryHaloCore: Color,
    val primaryHaloMid: Color,
    val secondaryHaloCore: Color,
    val secondaryHaloMid: Color,
    val bottomMistCore: Color
)

/**
 * Default crisp white palette fallback when no explicit [AtmosphericPalette] is supplied.
 */
@Composable
fun defaultWarmAtmosphericPalette(posture: AtmosphericPosture): AtmosphericPalette {
    val accentPrimary = MaterialTheme.colorScheme.primary
    return when (posture) {
        AtmosphericPosture.PURE_WHITE_MINIMAL -> AtmosphericPalette(
            baseTop = Color(0xFFFFFFFF),
            baseMid = Color(0xFFFFFFFF),
            baseBottom = Color(0xFFFFFFFF),
            primaryHaloCore = Color.Transparent,
            primaryHaloMid = Color.Transparent,
            secondaryHaloCore = Color.Transparent,
            secondaryHaloMid = Color.Transparent,
            bottomMistCore = Color.Transparent
        )

        AtmosphericPosture.PURE_WHITE_ACCENT -> AtmosphericPalette(
            baseTop = Color(0xFFFFFFFF),
            baseMid = Color(0xFFFFFFFF),
            baseBottom = Color(0xFFFFFFFF),
            primaryHaloCore = accentPrimary.copy(alpha = 0.065f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.018f),
            secondaryHaloCore = Color.Transparent,
            secondaryHaloMid = Color.Transparent,
            bottomMistCore = accentPrimary.copy(alpha = 0.035f)
        )

        AtmosphericPosture.ICE_WHITE_ELEVATED -> AtmosphericPalette(
            baseTop = Color(0xFFF6F8FB),
            baseMid = Color(0xFFF3F6FA),
            baseBottom = Color(0xFFEFF3F8),
            primaryHaloCore = accentPrimary.copy(alpha = 0.055f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.015f),
            secondaryHaloCore = Color(0xFFFFFFFF).copy(alpha = 0.55f),
            secondaryHaloMid = Color(0xFFFFFFFF).copy(alpha = 0.18f),
            bottomMistCore = Color(0xFFE6ECF5).copy(alpha = 0.35f)
        )

        AtmosphericPosture.MIDNIGHT_DARK -> AtmosphericPalette(
            baseTop = Color(0xFF101420),
            baseMid = Color(0xFF0E111A),
            baseBottom = Color(0xFF0A0D15),
            primaryHaloCore = accentPrimary.copy(alpha = 0.14f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.04f),
            secondaryHaloCore = Color(0xFF3B4D82).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFF283459).copy(alpha = 0.04f),
            bottomMistCore = Color(0xFF1A2238).copy(alpha = 0.28f)
        )
    }
}

/**
 * Lightweight GPU-drawn white studio backdrop optimized for pure white product photography.
 * All animated states are deferred to the Draw phase (`drawBehind`) so tab switches and
 * theme transitions cause ZERO recompositions.
 */
@Composable
fun LumeAtmosphericBackdrop(
    posture: AtmosphericPosture,
    activeTabIndex: Int = 0,
    palette: AtmosphericPalette? = null,
    modifier: Modifier = Modifier
) {
    val resolvedPalette = palette ?: defaultWarmAtmosphericPalette(posture)

    val baseTopState = animateColorAsState(
        targetValue = resolvedPalette.baseTop,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_top"
    )
    val baseMidState = animateColorAsState(
        targetValue = resolvedPalette.baseMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_mid"
    )
    val baseBottomState = animateColorAsState(
        targetValue = resolvedPalette.baseBottom,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_bottom"
    )
    val primaryCoreState = animateColorAsState(
        targetValue = resolvedPalette.primaryHaloCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_primary_core"
    )
    val primaryMidState = animateColorAsState(
        targetValue = resolvedPalette.primaryHaloMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_primary_mid"
    )
    val secondaryCoreState = animateColorAsState(
        targetValue = resolvedPalette.secondaryHaloCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_secondary_core"
    )
    val secondaryMidState = animateColorAsState(
        targetValue = resolvedPalette.secondaryHaloMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_secondary_mid"
    )
    val bottomMistCoreState = animateColorAsState(
        targetValue = resolvedPalette.bottomMistCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_bottom_mist"
    )

    val tabSlot = activeTabIndex.coerceIn(0, 4)
    val targetPrimaryX = when (tabSlot) {
        0 -> 0.86f
        1 -> 0.24f
        2 -> 0.78f
        else -> 0.50f
    }
    val targetPrimaryY = when (tabSlot) {
        0 -> 0.06f
        1 -> 0.08f
        2 -> 0.07f
        else -> 0.05f
    }
    val targetSecondaryX = when (tabSlot) {
        0 -> 0.14f
        1 -> 0.86f
        2 -> 0.18f
        else -> 0.22f
    }
    val targetBottomX = when (tabSlot) {
        0 -> 0.72f
        1 -> 0.30f
        2 -> 0.60f
        else -> 0.78f
    }

    val primaryXState = animateFloatAsState(
        targetValue = targetPrimaryX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_primary_x"
    )
    val primaryYState = animateFloatAsState(
        targetValue = targetPrimaryY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_primary_y"
    )
    val secondaryXState = animateFloatAsState(
        targetValue = targetSecondaryX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_secondary_x"
    )
    val bottomXState = animateFloatAsState(
        targetValue = targetBottomX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_bottom_x"
    )

    val brushCache = remember { AtmosphericBrushCache() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val baseTop = baseTopState.value
                val baseMid = baseMidState.value
                val baseBottom = baseBottomState.value
                val primaryCore = primaryCoreState.value
                val primaryMid = primaryMidState.value
                val secondaryCore = secondaryCoreState.value
                val secondaryMid = secondaryMidState.value
                val bottomMistCore = bottomMistCoreState.value
                val w = size.width
                val h = size.height

                // Fast-path solid fill when all base colors match (PURE_WHITE_MINIMAL)
                if (baseTop == baseMid && baseMid == baseBottom) {
                    drawRect(color = baseTop)
                } else {
                    val baseBrush = brushCache.verticalBase(baseTop, baseMid, baseBottom, h)
                    drawRect(brush = baseBrush)
                }

                val maxDim = size.maxDimension.coerceAtLeast(1f)

                if (primaryCore.alpha > 0.002f) {
                    val primaryCenter = Offset(w * primaryXState.value, h * primaryYState.value)
                    val primaryRadius = maxDim * 0.52f
                    val primaryBrush = brushCache.primaryHalo(
                        core = primaryCore,
                        mid = primaryMid,
                        center = primaryCenter,
                        radius = primaryRadius
                    )
                    drawCircle(
                        brush = primaryBrush,
                        radius = primaryRadius,
                        center = primaryCenter
                    )
                }

                if (secondaryCore.alpha > 0.002f) {
                    val secondaryCenter = Offset(w * secondaryXState.value, h * 0.44f)
                    val secondaryRadius = maxDim * 0.46f
                    val secondaryBrush = brushCache.secondaryHalo(
                        core = secondaryCore,
                        mid = secondaryMid,
                        center = secondaryCenter,
                        radius = secondaryRadius
                    )
                    drawCircle(
                        brush = secondaryBrush,
                        radius = secondaryRadius,
                        center = secondaryCenter
                    )
                }

                if (bottomMistCore.alpha > 0.002f) {
                    val bottomCenter = Offset(w * bottomXState.value, h * 0.94f)
                    val bottomRadius = maxDim * 0.44f
                    val bottomBrush = brushCache.bottomMist(
                        core = bottomMistCore,
                        center = bottomCenter,
                        radius = bottomRadius
                    )
                    drawCircle(
                        brush = bottomBrush,
                        radius = bottomRadius,
                        center = bottomCenter
                    )
                }
            }
    )
}

private class AtmosphericBrushCache {
    private var baseTop = Color.Unspecified
    private var baseMid = Color.Unspecified
    private var baseBottom = Color.Unspecified
    private var baseHeight = -1f
    private var baseBrush: Brush? = null

    private var pCore = Color.Unspecified
    private var pMid = Color.Unspecified
    private var pCenter = Offset.Unspecified
    private var pRadius = -1f
    private var pBrush: Brush? = null

    private var sCore = Color.Unspecified
    private var sMid = Color.Unspecified
    private var sCenter = Offset.Unspecified
    private var sRadius = -1f
    private var sBrush: Brush? = null

    private var bCore = Color.Unspecified
    private var bCenter = Offset.Unspecified
    private var bRadius = -1f
    private var bBrush: Brush? = null

    fun verticalBase(top: Color, mid: Color, bottom: Color, height: Float): Brush {
        val cached = baseBrush
        if (cached != null && baseTop == top && baseMid == mid && baseBottom == bottom && baseHeight == height) {
            return cached
        }
        val created = Brush.verticalGradient(
            0f to top,
            0.52f to mid,
            1f to bottom,
            startY = 0f,
            endY = height
        )
        baseTop = top
        baseMid = mid
        baseBottom = bottom
        baseHeight = height
        baseBrush = created
        return created
    }

    fun primaryHalo(core: Color, mid: Color, center: Offset, radius: Float): Brush {
        val cached = pBrush
        if (cached != null && pCore == core && pMid == mid && pCenter == center && pRadius == radius) {
            return cached
        }
        val created = Brush.radialGradient(
            0f to core,
            0.48f to mid,
            1f to Color.Transparent,
            center = center,
            radius = radius
        )
        pCore = core
        pMid = mid
        pCenter = center
        pRadius = radius
        pBrush = created
        return created
    }

    fun secondaryHalo(core: Color, mid: Color, center: Offset, radius: Float): Brush {
        val cached = sBrush
        if (cached != null && sCore == core && sMid == mid && sCenter == center && sRadius == radius) {
            return cached
        }
        val created = Brush.radialGradient(
            0f to core,
            0.46f to mid,
            1f to Color.Transparent,
            center = center,
            radius = radius
        )
        sCore = core
        sMid = mid
        sCenter = center
        sRadius = radius
        sBrush = created
        return created
    }

    fun bottomMist(core: Color, center: Offset, radius: Float): Brush {
        val cached = bBrush
        if (cached != null && bCore == core && bCenter == center && bRadius == radius) {
            return cached
        }
        val created = Brush.radialGradient(
            0f to core,
            0.55f to core.copy(alpha = core.alpha * 0.25f),
            1f to Color.Transparent,
            center = center,
            radius = radius
        )
        bCore = core
        bCenter = center
        bRadius = radius
        bBrush = created
        return created
    }
}
