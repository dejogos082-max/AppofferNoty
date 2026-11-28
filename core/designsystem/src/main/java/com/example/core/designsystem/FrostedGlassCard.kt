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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Clean Pure-White Studio card surface engineered to harmonize seamlessly with white-background
 * product photos across all three white themes (Branco Puro, Branco + Cor, Gelo Claro).
 *
 * Zero dark shadow plates, zero beige translucency, and crisp hairline borders with
 * smooth tactile press feedback.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = MaterialTheme.colorScheme.primary,
    isSelected: Boolean = false,
    @Suppress("UNUSED_PARAMETER") blurRadius: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") ambientBackdrop: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.985f else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "white_card_press_scale"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 1.5.dp else 1.dp,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "white_card_border_width"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            primaryColor.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "white_card_border_color"
    )

    val selectionTintBrush = if (isSelected) {
        Brush.linearGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.055f),
                Color.Transparent
            )
        )
    } else {
        null
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(Color.White)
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
        if (selectionTintBrush != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(selectionTintBrush)
            )
        }

        // Crisp hairline border separating pure white cards cleanly on both pure white & ice white canvases
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(width = borderWidth, color = borderColor, shape = shape)
        )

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
