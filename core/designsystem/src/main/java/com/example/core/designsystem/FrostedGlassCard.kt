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
 * Multi-layer frosted-glass ("Vidro Blur") card surface engineered for fluid 60/120fps scrolling.
 *
 * Layers:
 * 1. Soft blurred ambient chromatic orbs (+ optional blurred product thumbnail wash on API 31+ via GPU RenderEffect).
 * 2. Translucent frosted glass veil calibrated for Light, Dark, and AMOLED themes to guarantee readable contrast.
 * 3. Luminous top specular highlight sheen + animated vertical hairline glass border gradient.
 * 4. Tactile spring press scale + shadow elevation response + Material ripple.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isSelected: Boolean = false,
    blurRadius: Dp = 28.dp,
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
    val shadowElevation by animateDpAsState(
        targetValue = when {
            isPressed && onClick != null -> 3.dp
            isSelected -> 12.dp
            else -> if (isDark) 8.dp else 6.dp
        },
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "frosted_card_elevation"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.75.dp else 1.dp,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "frosted_card_border_width"
    )
    val topBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
            isDark -> Color(0xFFFFF8F2).copy(alpha = 0.24f)
            else -> Color(0xFFFFFCF9).copy(alpha = 0.92f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_top_border"
    )
    val bottomBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.52f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_bottom_border"
    )

    val glassBase = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val topVeilAlpha = when {
        isSelected && isDark -> 0.54f
        isSelected && !isDark -> 0.66f
        isDark -> 0.58f
        else -> 0.68f
    }
    val bottomVeilAlpha = when {
        isSelected && isDark -> 0.72f
        isSelected && !isDark -> 0.80f
        isDark -> 0.76f
        else -> 0.82f
    }

    val glassVeilBrush = Brush.verticalGradient(
        colors = listOf(
            if (isDark) Color(0xFFFFF6EE).copy(alpha = 0.09f) else Color(0xFFFFFDFA).copy(alpha = 0.54f),
            glassBase.copy(alpha = topVeilAlpha),
            glassBase.copy(alpha = bottomVeilAlpha)
        )
    )
    val selectionTintBrush = if (isSelected) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.11f),
                Color.Transparent
            )
        )
    } else {
        null
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val borderBrush = Brush.verticalGradient(
        colors = listOf(topBorderColor, bottomBorderColor)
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
                    primaryColor.copy(alpha = if (isDark) 0.38f else 0.24f)
                } else {
                    Color(0xFF3A1F14).copy(alpha = if (isDark) 0.44f else 0.11f)
                },
                spotColor = if (isSelected) {
                    primaryColor.copy(alpha = if (isDark) 0.46f else 0.28f)
                } else {
                    Color(0xFF24120C).copy(alpha = if (isDark) 0.50f else 0.15f)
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
        // Layer 1: Translucent ambient blurred backdrop so the warm Coral & Amber canvas breathes through
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(
                        alpha = if (isDark) 0.42f else 0.52f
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
                    val primaryOrbRadius = size.maxDimension * 0.65f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.16f),
                            radius = primaryOrbRadius
                        ),
                        radius = primaryOrbRadius,
                        center = Offset(size.width * 0.14f, size.height * 0.16f)
                    )
                    val secondaryOrbRadius = size.maxDimension * 0.58f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (isDark) 0.22f else 0.12f),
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
                        .graphicsLayer { alpha = if (isDark) 0.22f else 0.14f }
                ) {
                    ambientBackdrop()
                }
            }
        }

        // Layer 2: Calibrated translucent frosted glass veil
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

        // Layer 3: Subtle warm top glass specular reflection strip + crisp hairline border
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val sheenHeight = (size.height * 0.26f).coerceAtMost(46.dp.toPx())
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFFBF7).copy(alpha = if (isDark) 0.10f else 0.44f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = sheenHeight
                        )
                    )
                }
                .border(width = borderWidth, brush = borderBrush, shape = shape)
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
