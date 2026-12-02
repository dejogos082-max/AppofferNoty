package com.example.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val baseTop = baseTopState.value
                val baseMid = baseMidState.value
                val baseBottom = baseBottomState.value
                val primaryCore = primaryCoreState.value
                val secondaryCore = secondaryCoreState.value
                val bottomMistCore = bottomMistCoreState.value

                // Fast-path solid fill when all base colors match (PURE_WHITE_MINIMAL)
                if (baseTop == baseMid && baseMid == baseBottom) {
                    drawRect(color = baseTop)
                } else {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to baseTop,
                            0.52f to baseMid,
                            1f to baseBottom
                        )
                    )
                }

                val maxDim = size.maxDimension.coerceAtLeast(1f)

                if (primaryCore.alpha > 0.002f) {
                    val primaryCenter = Offset(size.width * primaryXState.value, size.height * primaryYState.value)
                    val primaryRadius = maxDim * 0.52f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to primaryCore,
                            0.48f to primaryMidState.value,
                            1f to Color.Transparent,
                            center = primaryCenter,
                            radius = primaryRadius
                        ),
                        radius = primaryRadius,
                        center = primaryCenter
                    )
                }

                if (secondaryCore.alpha > 0.002f) {
                    val secondaryCenter = Offset(size.width * secondaryXState.value, size.height * 0.44f)
                    val secondaryRadius = maxDim * 0.46f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to secondaryCore,
                            0.46f to secondaryMidState.value,
                            1f to Color.Transparent,
                            center = secondaryCenter,
                            radius = secondaryRadius
                        ),
                        radius = secondaryRadius,
                        center = secondaryCenter
                    )
                }

                if (bottomMistCore.alpha > 0.002f) {
                    val bottomCenter = Offset(size.width * bottomXState.value, size.height * 0.94f)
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
