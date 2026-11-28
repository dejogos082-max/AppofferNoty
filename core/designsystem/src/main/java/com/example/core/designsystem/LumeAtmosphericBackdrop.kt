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
 * Calibrated white-studio visual postures for [LumeAtmosphericBackdrop].
 * All postures stay bright and clean so white-background product photos blend naturally.
 */
enum class AtmosphericPosture {
    PURE_WHITE_MINIMAL,
    PURE_WHITE_ACCENT,
    ICE_WHITE_ELEVATED
}

/**
 * Chromatic recipe for the full-bleed white backdrop paired with the active white posture
 * and accent color preset.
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
    }
}

/**
 * Lightweight GPU-drawn white studio backdrop optimized for pure white product photography
 * and crisp white cards with zero dark/beige artifacts.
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
    val targetSecondaryY = 0.44f
    val targetBottomX = when (tabSlot) {
        0 -> 0.72f
        1 -> 0.30f
        2 -> 0.60f
        else -> 0.78f
    }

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
    val bottomX by animateFloatAsState(
        targetValue = targetBottomX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_bottom_x"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val maxDim = size.maxDimension.coerceAtLeast(1f)

                drawRect(
                    brush = Brush.verticalGradient(
                        0f to baseTop,
                        0.52f to baseMid,
                        1f to baseBottom
                    )
                )

                if (primaryCore.alpha > 0.002f) {
                    val primaryCenter = Offset(size.width * primaryX, size.height * primaryY)
                    val primaryRadius = maxDim * 0.52f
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
                }

                if (secondaryCore.alpha > 0.002f) {
                    val secondaryCenter = Offset(size.width * secondaryX, size.height * targetSecondaryY)
                    val secondaryRadius = maxDim * 0.46f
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
                }

                if (bottomMistCore.alpha > 0.002f) {
                    val bottomCenter = Offset(size.width * bottomX, size.height * 0.94f)
                    val bottomRadius = maxDim * 0.44f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to bottomMistCore,
                            0.55f to bottomMistCore.copy(alpha = bottomMistCore.alpha * 0.25f),
                            1f to Color.Transparent,
                            center = bottomCenter,
                            radius = bottomRadius
                        ),
                        radius = bottomRadius,
                        center = bottomCenter
                    )
                }
            }
    )
}
