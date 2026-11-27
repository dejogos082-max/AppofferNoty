package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Multi-layer sculpted liquid frosted-glass ("Vidro Lapidado") card surface engineered for
 * smooth 60/120fps scrolling over dynamic atmospheric backdrops.
 *
 * Optical Layers:
 * 1. Translucent ambient chromatic glow + GPU-blurred product thumbnail color wash (API 31+ RenderEffect)
 *    calibrated so the accent-matched backdrop visibly refracts through the card.
 * 2. Calibrated frosted glass veil preserving WCAG AA readability in Light, Dark Graphite, and AMOLED.
 * 3. Diagonal crystalline glass specular reflection sweep + top Fresnel sheen that brightens on touch.
 * 4. Dual beveled Fresnel border (directional outer specular highlight + soft recessed inner rim).
 * 5. Tactile spring press scale + shadow elevation response + Material ripple.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isSelected: Boolean = false,
    blurRadius: Dp = 32.dp,
    onClick: (() -> Unit)? = null,
    ambientBackdrop: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsRealtimeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurPx = remember(density, blurRadius) { with(density) { blurRadius.toPx() } }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.976f else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "frosted_card_press_scale"
    )
    val sheenBoost by animateFloatAsState(
        targetValue = when {
            isPressed && onClick != null -> 1.45f
            isSelected -> 1.25f
            else -> 1f
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_sheen_boost"
    )
    val shadowElevation by animateDpAsState(
        targetValue = when {
            isPressed && onClick != null -> 4.dp
            isSelected -> 14.dp
            else -> if (isDark) 10.dp else 7.dp
        },
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "frosted_card_elevation"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.6.dp else 1.dp,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "frosted_card_border_width"
    )

    val primaryColor = MaterialTheme.colorScheme.primary

    val topLeftBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.94f)
            isDark -> Color.White.copy(alpha = 0.34f)
            else -> Color.White.copy(alpha = 0.96f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_top_left_border"
    )
    val midBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.44f)
            isDark -> Color.White.copy(alpha = 0.12f)
            else -> Color.White.copy(alpha = 0.58f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_mid_border"
    )
    val bottomRightBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.62f)
            isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_bottom_right_border"
    )

    val glassBase = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val topVeilAlpha = when {
        isSelected && isDark -> 0.21f
        isSelected && !isDark -> 0.25f
        isDark -> 0.23f
        else -> 0.27f
    }
    val midVeilAlpha = when {
        isSelected && isDark -> 0.27f
        isSelected && !isDark -> 0.31f
        isDark -> 0.29f
        else -> 0.33f
    }
    val bottomVeilAlpha = when {
        isSelected && isDark -> 0.32f
        isSelected && !isDark -> 0.36f
        isDark -> 0.34f
        else -> 0.38f
    }

    val glassVeilBrush = Brush.verticalGradient(
        0f to (if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.32f)),
        0.22f to glassBase.copy(alpha = topVeilAlpha),
        0.65f to glassBase.copy(alpha = midVeilAlpha),
        1f to glassBase.copy(alpha = bottomVeilAlpha)
    )
    val selectionTintBrush = if (isSelected) {
        Brush.linearGradient(
            colors = listOf(
                primaryColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                primaryColor.copy(alpha = if (isDark) 0.04f else 0.025f),
                Color.Transparent
            )
        )
    } else {
        null
    }
    val outerBevelBrush = Brush.linearGradient(
        colors = listOf(topLeftBorderColor, midBorderColor, bottomRightBorderColor)
    )
    val innerRimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.16f else 0.56f),
            Color.Transparent,
            if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.26f)
        )
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = if (isSelected) {
                    primaryColor.copy(alpha = if (isDark) 0.36f else 0.22f)
                } else {
                    Color.Black.copy(alpha = if (isDark) 0.42f else 0.09f)
                },
                spotColor = if (isSelected) {
                    primaryColor.copy(alpha = if (isDark) 0.44f else 0.26f)
                } else {
                    Color.Black.copy(alpha = if (isDark) 0.50f else 0.14f)
                }
            )
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = primaryColor),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        // Layer 1: Ultra-transparent ambient blurred backdrop + diffused product photo chromatic wash
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(
                        alpha = if (isDark) 0.12f else 0.17f
                    )
                )
                .graphicsLayer {
                    clip = true
                    this.shape = shape
                    if (supportsRealtimeBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        renderEffect = RenderEffect.createBlurEffect(
                            blurPx,
                            blurPx,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                }
                .drawBehind {
                    val primaryOrbRadius = size.maxDimension * 0.68f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isDark) 0.18f else 0.11f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.12f, size.height * 0.14f),
                            radius = primaryOrbRadius
                        ),
                        radius = primaryOrbRadius,
                        center = Offset(size.width * 0.12f, size.height * 0.14f)
                    )
                    val secondaryOrbRadius = size.maxDimension * 0.60f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (isDark) 0.14f else 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.90f, size.height * 0.88f),
                            radius = secondaryOrbRadius
                        ),
                        radius = secondaryOrbRadius,
                        center = Offset(size.width * 0.90f, size.height * 0.88f)
                    )
                }
        ) {
            if (ambientBackdrop != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = if (isDark) 0.20f else 0.14f }
                ) {
                    ambientBackdrop()
                }
            }
        }

        // Layer 2: 50% more transparent crystal-clear frosted glass veil
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(glassVeilBrush)
        )

        // Optional selection chromatic wash
        if (selectionTintBrush != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(selectionTintBrush)
            )
        }

        // Layer 3: Diagonal crystalline glass specular reflection + top Fresnel sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val topSheenAlpha = ((if (isDark) 0.13f else 0.50f) * sheenBoost).coerceAtMost(0.70f)
                    val sweepAlpha = ((if (isDark) 0.10f else 0.34f) * sheenBoost).coerceAtMost(0.52f)
                    val sheenHeight = (size.height * 0.28f).coerceAtMost(52.dp.toPx())

                    // Top vertical frosted glaze highlight
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = topSheenAlpha),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = sheenHeight
                        )
                    )

                    // Diagonal crystalline light refraction band
                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.18f to Color.White.copy(alpha = sweepAlpha),
                                0.36f to Color.White.copy(alpha = sweepAlpha * 0.25f),
                                0.56f to Color.Transparent,
                                1.0f to Color.Transparent
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width * 0.92f, size.height * 0.78f)
                        )
                    )
                }
        )

        // Layer 4: Dual beveled Fresnel glass rim (outer directional bevel + recessed inner hairline)
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(width = borderWidth, brush = outerBevelBrush, shape = shape)
                .padding(1.25.dp)
                .border(width = 0.75.dp, brush = innerRimBrush, shape = shape)
        )

        // Foreground card content
        content()
    }
}

/**
 * Spring-popping stateful icon with smooth crossfade + scale morph between inactive and active icons.
 */
@Composable
fun SpringAnimatedActionIcon(
    isActive: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    contentDescription: String,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    inactiveTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    var pulseTarget by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(isActive) {
        if (isActive) {
            pulseTarget = 1.24f
            delay(130L)
            pulseTarget = 1f
        } else {
            pulseTarget = 0.90f
            delay(90L)
            pulseTarget = 1f
        }
    }

    val animatedScale by animateFloatAsState(
        targetValue = pulseTarget,
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "action_icon_spring_scale"
    )
    val animatedTint by animateColorAsState(
        targetValue = if (isActive) activeTint else inactiveTint,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "action_icon_tint"
    )

    AnimatedContent(
        targetState = isActive,
        transitionSpec = {
            (scaleIn(initialScale = 0.72f, animationSpec = LumeMotionTokens.iconPopSpring()) +
                fadeIn(LumeMotionTokens.gentleEffects()))
                .togetherWith(
                    scaleOut(targetScale = 0.72f, animationSpec = LumeMotionTokens.fastSpatial()) +
                        fadeOut(LumeMotionTokens.gentleEffects())
                )
        },
        modifier = modifier.graphicsLayer {
            scaleX = animatedScale
            scaleY = animatedScale
        },
        label = "action_icon_morph"
    ) { active ->
        Icon(
            imageVector = if (active) activeIcon else inactiveIcon,
            contentDescription = contentDescription,
            tint = animatedTint,
            modifier = Modifier.size(iconSize)
        )
    }
}
