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
 * GPU-drawn warm Coral & soft Amber atmospheric backdrop tailored for frosted-glass cards
 * and the live-blurred floating bottom bar.
 *
 * Adapts dynamically to [AtmosphericPosture] (Light Porcelain/Peach, Dark Warm Obsidian,
 * and Pure AMOLED with restrained edge halos), reacts to the active theme accent (`primary`),
 * and smoothly shifts halo focal geometry when switching top-level tabs without infinite loops.
 */
@Composable
fun LumeAtmosphericBackdrop(
    posture: AtmosphericPosture,
    activeTabIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val accentPrimary = MaterialTheme.colorScheme.primary

    // Base vertical canvas stops calibrated per theme posture
    val targetBaseTop = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFFBF5EE)        // Porcelana Quente
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFF131012) // Obsidiana Quente
        AtmosphericPosture.DARK_AMOLED -> Color(0xFF000000)   // Preto Puro AMOLED
    }
    val targetBaseMid = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFF5EAE0)        // Marfim Pêssego
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFF181316) // Carvão Espresso
        AtmosphericPosture.DARK_AMOLED -> Color(0xFF000000)
    }
    val targetBaseBottom = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFEFE2D5)        // Areia Suave
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFF111014) // Grafite Sombra
        AtmosphericPosture.DARK_AMOLED -> Color(0xFF000000)
    }

    // Warm Coral, Amber, and Peach-Terracotta halo colors calibrated for balanced depth
    val targetCoralCore = when (posture) {
        AtmosphericPosture.LIGHT -> accentPrimary.copy(alpha = 0.21f)
        AtmosphericPosture.DARK_GRAPHITE -> accentPrimary.copy(alpha = 0.25f)
        AtmosphericPosture.DARK_AMOLED -> accentPrimary.copy(alpha = 0.16f)
    }
    val targetCoralMid = when (posture) {
        AtmosphericPosture.LIGHT -> accentPrimary.copy(alpha = 0.07f)
        AtmosphericPosture.DARK_GRAPHITE -> accentPrimary.copy(alpha = 0.08f)
        AtmosphericPosture.DARK_AMOLED -> accentPrimary.copy(alpha = 0.04f)
    }

    val targetAmberCore = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFF5A623).copy(alpha = 0.19f)
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFFF5A623).copy(alpha = 0.16f)
        AtmosphericPosture.DARK_AMOLED -> Color(0xFFF5A623).copy(alpha = 0.10f)
    }
    val targetAmberMid = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFF2B05E).copy(alpha = 0.06f)
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFFD97706).copy(alpha = 0.045f)
        AtmosphericPosture.DARK_AMOLED -> Color(0xFFD97706).copy(alpha = 0.025f)
    }

    val targetBottomMistCore = when (posture) {
        AtmosphericPosture.LIGHT -> Color(0xFFF39C7B).copy(alpha = 0.18f)
        AtmosphericPosture.DARK_GRAPHITE -> Color(0xFFE06A4B).copy(alpha = 0.17f)
        AtmosphericPosture.DARK_AMOLED -> accentPrimary.copy(alpha = 0.13f)
    }

    val baseTop by animateColorAsState(
        targetValue = targetBaseTop,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_top"
    )
    val baseMid by animateColorAsState(
        targetValue = targetBaseMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_mid"
    )
    val baseBottom by animateColorAsState(
        targetValue = targetBaseBottom,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_base_bottom"
    )
    val coralCore by animateColorAsState(
        targetValue = targetCoralCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_coral_core"
    )
    val coralMid by animateColorAsState(
        targetValue = targetCoralMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_coral_mid"
    )
    val amberCore by animateColorAsState(
        targetValue = targetAmberCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_amber_core"
    )
    val amberMid by animateColorAsState(
        targetValue = targetAmberMid,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_amber_mid"
    )
    val bottomMistCore by animateColorAsState(
        targetValue = targetBottomMistCore,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "backdrop_bottom_mist"
    )

    // Subtle event-driven focal shift across top-level tabs (0..3)
    val tabSlot = activeTabIndex.coerceIn(0, 3)
    val isAmoled = posture == AtmosphericPosture.DARK_AMOLED

    val targetCoralX = when (tabSlot) {
        0 -> 0.86f
        1 -> 0.22f
        2 -> 0.78f
        else -> 0.50f
    }
    val targetCoralY = if (isAmoled) {
        0.03f
    } else {
        when (tabSlot) {
            0 -> 0.10f
            1 -> 0.12f
            2 -> 0.14f
            else -> 0.09f
        }
    }

    val targetAmberX = if (isAmoled) {
        if (tabSlot % 2 == 0) 0.04f else 0.96f
    } else {
        when (tabSlot) {
            0 -> 0.11f
            1 -> 0.88f
            2 -> 0.16f
            else -> 0.18f
        }
    }
    val targetAmberY = when (tabSlot) {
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

    val coralX by animateFloatAsState(
        targetValue = targetCoralX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_coral_x"
    )
    val coralY by animateFloatAsState(
        targetValue = targetCoralY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_coral_y"
    )
    val amberX by animateFloatAsState(
        targetValue = targetAmberX,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_amber_x"
    )
    val amberY by animateFloatAsState(
        targetValue = targetAmberY,
        animationSpec = LumeMotionTokens.slowSpatial(),
        label = "backdrop_amber_y"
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

    val coralRadiusScale = if (isAmoled) 0.42f else 0.64f
    val amberRadiusScale = if (isAmoled) 0.34f else 0.58f
    val bottomRadiusScale = if (isAmoled) 0.38f else 0.56f

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val maxDim = size.maxDimension.coerceAtLeast(1f)

                // Layer 1: Warm multi-stop editorial canvas gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to baseTop,
                        0.52f to baseMid,
                        1f to baseBottom
                    )
                )

                // Layer 2: Upper Coral diffused halo
                val coralCenter = Offset(size.width * coralX, size.height * coralY)
                val coralRadius = maxDim * coralRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to coralCore,
                        0.48f to coralMid,
                        1f to Color.Transparent,
                        center = coralCenter,
                        radius = coralRadius
                    ),
                    radius = coralRadius,
                    center = coralCenter
                )

                // Layer 3: Mid-lateral Golden Amber diffused halo
                val amberCenter = Offset(size.width * amberX, size.height * amberY)
                val amberRadius = maxDim * amberRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to amberCore,
                        0.46f to amberMid,
                        1f to Color.Transparent,
                        center = amberCenter,
                        radius = amberRadius
                    ),
                    radius = amberRadius,
                    center = amberCenter
                )

                // Layer 4: Lower Peach-Coral atmospheric mist feeding the live-blurred bottom bar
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
