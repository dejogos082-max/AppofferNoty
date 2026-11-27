package com.example.core.designsystem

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Clean crystal-clear frosted glass ("Vidro Cristalino") card surface engineered for smooth
 * 60/120fps scrolling over dynamic atmospheric backdrops without dark shadow-plate artifacts
 * or blurred rectangular image boxes behind the translucent glass.
 *
 * Optical Layers:
 * 1. Crystal-clear translucent vertical veil preserving WCAG AA readability in Light, Dark, and AMOLED.
 * 2. Subtle top Fresnel glaze + diagonal crystalline light refraction sweep that responds on press.
 * 3. Crisp dual beveled Fresnel glass rim (outer directional highlight + soft inner hairline).
 * 4. Tactile spring press scale + Material ripple.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isSelected: Boolean = false,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 32.dp,
    onClick: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") ambientBackdrop: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.98f else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "frosted_card_press_scale"
    )
    val sheenBoost by animateFloatAsState(
        targetValue = when {
            isPressed && onClick != null -> 1.4f
            isSelected -> 1.22f
            else -> 1f
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_sheen_boost"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.5.dp else 1.dp,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "frosted_card_border_width"
    )

    val primaryColor = MaterialTheme.colorScheme.primary

    val topLeftBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.92f)
            isDark -> Color.White.copy(alpha = 0.28f)
            else -> Color.White.copy(alpha = 0.92f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_top_left_border"
    )
    val midBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.42f)
            isDark -> Color.White.copy(alpha = 0.11f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.44f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "frosted_card_mid_border"
    )
    val bottomRightBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> primaryColor.copy(alpha = 0.58f)
            isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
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
        isSelected && isDark -> 0.20f
        isSelected && !isDark -> 0.30f
        isDark -> 0.17f
        else -> 0.26f
    }
    val midVeilAlpha = when {
        isSelected && isDark -> 0.24f
        isSelected && !isDark -> 0.34f
        isDark -> 0.21f
        else -> 0.30f
    }
    val bottomVeilAlpha = when {
        isSelected && isDark -> 0.28f
        isSelected && !isDark -> 0.38f
        isDark -> 0.25f
        else -> 0.34f
    }

    val glassVeilBrush = Brush.verticalGradient(
        0f to (if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.38f)),
        0.24f to glassBase.copy(alpha = topVeilAlpha),
        0.66f to glassBase.copy(alpha = midVeilAlpha),
        1f to glassBase.copy(alpha = bottomVeilAlpha)
    )
    val selectionTintBrush = if (isSelected) {
        Brush.linearGradient(
            colors = listOf(
                primaryColor.copy(alpha = if (isDark) 0.14f else 0.09f),
                accentColor.copy(alpha = if (isDark) 0.04f else 0.025f),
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
            Color.White.copy(alpha = if (isDark) 0.14f else 0.54f),
            Color.Transparent,
            if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.24f)
        )
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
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
        // Layer 1: Crystal-clear frosted glass veil (no dark shadow plate or blurred photo box behind)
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

        // Layer 2: Top Fresnel glaze + subtle diagonal crystalline reflection sweep
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val topSheenAlpha = ((if (isDark) 0.10f else 0.42f) * sheenBoost).coerceAtMost(0.58f)
                    val sweepAlpha = ((if (isDark) 0.07f else 0.24f) * sheenBoost).coerceAtMost(0.38f)
                    val sheenHeight = (size.height * 0.26f).coerceAtMost(46.dp.toPx())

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

                    drawRect(
                        brush = Brush.linearGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.20f to Color.White.copy(alpha = sweepAlpha),
                                0.38f to Color.White.copy(alpha = sweepAlpha * 0.22f),
                                0.58f to Color.Transparent,
                                1.0f to Color.Transparent
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width * 0.90f, size.height * 0.78f)
                        )
                    )
                }
        )

        // Layer 3: Dual beveled Fresnel glass rim (outer directional bevel + recessed inner hairline)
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
