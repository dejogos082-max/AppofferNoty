package com.example.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Calibrated visual posture for [LumeAtmosphericBackdrop].
 */
enum class AtmosphericPosture {
    LIGHT,
    DARK_GRAPHITE,
    DARK_AMOLED
}

/**
 * Complete chromatic recipe for the full-bleed atmospheric backdrop, dynamically paired
 * with the active accent color preset and Light / Dark Graphite / AMOLED posture.
 */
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
 * Default warm Coral & Amber palette fallback when no explicit [AtmosphericPalette] is supplied.
 */
@Composable
fun defaultWarmAtmosphericPalette(posture: AtmosphericPosture): AtmosphericPalette {
    val accentPrimary = MaterialTheme.colorScheme.primary
    return when (posture) {
        AtmosphericPosture.LIGHT -> AtmosphericPalette(
            baseTop = Color(0xFFFBF5EE),
            baseMid = Color(0xFFF5EAE0),
            baseBottom = Color(0xFFEFE2D5),
            primaryHaloCore = accentPrimary.copy(alpha = 0.21f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.07f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.19f),
            secondaryHaloMid = Color(0xFFF2B05E).copy(alpha = 0.06f),
            bottomMistCore = Color(0xFFF39C7B).copy(alpha = 0.18f)
        )

        AtmosphericPosture.DARK_GRAPHITE -> AtmosphericPalette(
            baseTop = Color(0xFF131012),
            baseMid = Color(0xFF181316),
            baseBottom = Color(0xFF111014),
            primaryHaloCore = accentPrimary.copy(alpha = 0.25f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.08f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.16f),
            secondaryHaloMid = Color(0xFFD97706).copy(alpha = 0.045f),
            bottomMistCore = Color(0xFFE06A4B).copy(alpha = 0.17f)
        )

        AtmosphericPosture.DARK_AMOLED -> AtmosphericPalette(
            baseTop = Color(0xFF000000),
            baseMid = Color(0xFF000000),
            baseBottom = Color(0xFF000000),
            primaryHaloCore = accentPrimary.copy(alpha = 0.16f),
            primaryHaloMid = accentPrimary.copy(alpha = 0.04f),
            secondaryHaloCore = Color(0xFFF5A623).copy(alpha = 0.10f),
            secondaryHaloMid = Color(0xFFD97706).copy(alpha = 0.025f),
            bottomMistCore = accentPrimary.copy(alpha = 0.13f)
        )
    }
}

/**
 * GPU-drawn multi-layer atmospheric backdrop tailored for sculpted frosted-glass cards
 * and the live-blurred floating bottom bar.
 *
 * Adapts smoothly to both [AtmosphericPosture] (Light, Dark Graphite, Pure AMOLED) and
 * the active [AtmosphericPalette] derived from the user's chosen accent color, shifting halo
 * focal geometry gently on tab navigation with zero infinite GPU loops.
 */
@Composable
fun LumeAtmosphericBackdrop(
    posture: AtmosphericPosture,
    activeTabIndex: Int = 0,
    palette: AtmosphericPalette? = null,
    modifier: Modifier = Modifier
) {
    val resolvedPalette = palette ?: defaultWarmAtmosphericPalette(posture)

    val baseTop by animateColorAsState(
        targetValue = resolvedPalette.baseTop,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_top"
    )
    val baseMid by animateColorAsState(
        targetValue = resolvedPalette.baseMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_mid"
    )
    val baseBottom by animateColorAsState(
        targetValue = resolvedPalette.baseBottom,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_bottom"
    )
    val primaryCore by animateColorAsState(
        targetValue = resolvedPalette.primaryHaloCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_primary_core"
    )
    val primaryMid by animateColorAsState(
        targetValue = resolvedPalette.primaryHaloMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_primary_mid"
    )
    val secondaryCore by animateColorAsState(
        targetValue = resolvedPalette.secondaryHaloCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_secondary_core"
    )
    val secondaryMid by animateColorAsState(
        targetValue = resolvedPalette.secondaryHaloMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_secondary_mid"
    )
    val bottomMistCore by animateColorAsState(
        targetValue = resolvedPalette.bottomMistCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_bottom_mist"
    )

    // Subtle event-driven focal shift across top-level tabs (0..3)
    val tabSlot = activeTabIndex.coerceIn(0, 3)
    val isAmoled = posture == AtmosphericPosture.DARK_AMOLED

    val targetPrimaryX = when (tabSlot) {
        0 -> 0.86f
        1 -> 0.22f
        2 -> 0.78f
        else -> 0.50f
    }
    val targetPrimaryY = if (isAmoled) {
        0.03f
    } else {
        when (tabSlot) {
            0 -> 0.10f
            1 -> 0.12f
            2 -> 0.14f
            else -> 0.09f
        }
    }

    val targetSecondaryX = if (isAmoled) {
        if (tabSlot % 2 == 0) 0.04f else 0.96f
    } else {
        when (tabSlot) {
            0 -> 0.11f
            1 -> 0.88f
            2 -> 0.16f
            else -> 0.18f
        }
    }
    val targetSecondaryY = when (tabSlot) {
        0 -> 0.44f
        1 -> 0.40f
        2 -> 0.56f
        else -> 0.48f
    }

    val targetBottomX = when (tabSlot) {
        0 -> 0.74f
        1 -> 0.28f
        2 -> 0.62f
        else -> 0.80f
    }
    val targetBottomY = if (isAmoled) 0.97f else 0.91f

    val primaryX by animateFloatAsState(
        targetValue = targetPrimaryX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_primary_x"
    )
    val primaryY by animateFloatAsState(
        targetValue = targetPrimaryY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_primary_y"
    )
    val secondaryX by animateFloatAsState(
        targetValue = targetSecondaryX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_secondary_x"
    )
    val secondaryY by animateFloatAsState(
        targetValue = targetSecondaryY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_secondary_y"
    )
    val bottomX by animateFloatAsState(
        targetValue = targetBottomX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_bottom_x"
    )
    val bottomY by animateFloatAsState(
        targetValue = targetBottomY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_bottom_y"
    )

    val primaryRadiusScale = if (isAmoled) 0.44f else 0.66f
    val secondaryRadiusScale = if (isAmoled) 0.36f else 0.60f
    val bottomRadiusScale = if (isAmoled) 0.40f else 0.58f

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val maxDim = size.maxDimension.coerceAtLeast(1f)

                // Layer 1: Accent-matched multi-stop canvas gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to baseTop,
                        0.52f to baseMid,
                        1f to baseBottom
                    )
                )

                // Layer 2: Upper primary diffused halo
                val primaryCenter = Offset(size.width * primaryX, size.height * primaryY)
                val primaryRadius = maxDim * primaryRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to primaryCore,
                        0.48f to primaryMid,
                        1f to Color.Transparent,
                        center = primaryCenter,
                        radius = primaryRadius
                    ),
                    radius = primaryRadius,
                    center = primaryCenter
                )

                // Layer 3: Mid-lateral complementary halo
                val secondaryCenter = Offset(size.width * secondaryX, size.height * secondaryY)
                val secondaryRadius = maxDim * secondaryRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to secondaryCore,
                        0.46f to secondaryMid,
                        1f to Color.Transparent,
                        center = secondaryCenter,
                        radius = secondaryRadius
                    ),
                    radius = secondaryRadius,
                    center = secondaryCenter
                )

                // Layer 4: Lower atmospheric mist feeding the live-blurred bottom bar
                val bottomCenter = Offset(size.width * bottomX, size.height * bottomY)
                val bottomRadius = maxDim * bottomRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to bottomMistCore,
                        0.55f to bottomMistCore.copy(alpha = bottomMistCore.alpha * 0.28f),
                        1f to Color.Transparent,
                        center = bottomCenter,
                        radius = bottomRadius
                    ),
                    radius = bottomRadius,
                    center = bottomCenter
                )
            }
    )
}
