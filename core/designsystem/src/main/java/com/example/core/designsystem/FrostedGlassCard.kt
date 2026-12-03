package com.example.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean Studio card surface engineered for 60–120 FPS LazyColumn scrolling.
 *
 * Uses a single container Box with GPU-deferred press scaling (only allocated when [onClick]
 * is non-null), direct border modifier, and zero redundant `matchParentSize()` overlay boxes.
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
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    val borderWidth = if (isSelected) 1.5.dp else 1.dp
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) primaryColor.copy(alpha = 0.85f) else outlineColor,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "card_selection_border"
    )

    val pressModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScaleState = animateFloatAsState(
            targetValue = if (isPressed) 0.978f else 1f,
            animationSpec = LumeMotionTokens.tactilePress(),
            label = "white_card_press_scale"
        )
        Modifier
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(surfaceColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = primaryColor),
                onClick = onClick
            )
    } else {
        Modifier
            .clip(shape)
            .background(surfaceColor)
    }

    val selectionOverlayModifier = if (isSelected) {
        val tintBrush = remember(primaryColor) {
            Brush.linearGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.055f),
                    Color.Transparent
                )
            )
        }
        Modifier.drawBehind {
            drawRect(brush = tintBrush)
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(pressModifier)
            .then(selectionOverlayModifier)
            .border(width = borderWidth, color = borderColor, shape = shape),
        content = content
    )
}

/**
 * Spring-popping stateful icon with:
 * - Material 3 Expressive icon crossfade + spring overshoot on activation.
 * - Finite 420ms GPU Canvas radial micro-spark burst (`drawBehind`) on false -> true transition.
 * - Optional pendulum bell wiggle (`bellWiggle = true`) for alert bells.
 * - Light haptic confirmation strictly on real user state transitions.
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
    enableBurst: Boolean = true,
    bellWiggle: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotionEnabled()
    var previousActive by remember { mutableStateOf(isActive) }
    var pulseTarget by remember { mutableFloatStateOf(1f) }
    val burstProgress = remember { Animatable(0f) }
    val bellRotation = remember { Animatable(0f) }

    LaunchedEffect(isActive) {
        if (previousActive == isActive) return@LaunchedEffect
        previousActive = isActive
        if (isActive) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (!reducedMotion) {
                if (enableBurst) {
                    launch {
                        burstProgress.snapTo(0.01f)
                        burstProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                        burstProgress.snapTo(0f)
                    }
                }
                if (bellWiggle) {
                    launch {
                        bellRotation.snapTo(-16f)
                        bellRotation.animateTo(14f, tween(80))
                        bellRotation.animateTo(-8f, tween(75))
                        bellRotation.animateTo(0f, LumeMotionTokens.bellSwingSpring())
                    }
                }
            }
            pulseTarget = 1.26f
            delay(130L)
            pulseTarget = 1f
        } else {
            pulseTarget = 0.88f
            delay(90L)
            pulseTarget = 1f
        }
    }

    val animatedScaleState = animateFloatAsState(
        targetValue = pulseTarget,
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "action_icon_spring_scale"
    )
    val animatedTint by animateColorAsState(
        targetValue = if (isActive) activeTint else inactiveTint,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "action_icon_tint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.drawBehind {
            val p = burstProgress.value
            if (p > 0.01f && p < 0.99f) {
                val alpha = (1f - p).coerceIn(0f, 1f)
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = (size.minDimension * 0.78f).coerceAtLeast(16.dp.toPx())
                val ringRadius = maxRadius * (0.35f + p * 0.72f)
                // Soft expanding accent halo
                drawCircle(
                    color = activeTint.copy(alpha = alpha * 0.28f),
                    radius = ringRadius * 0.82f,
                    center = center
                )
                // 6 crisp radial micro-sparks
                val sparkRadius = (2.6.dp.toPx() * (1f - p * 0.55f)).coerceAtLeast(0.8.dp.toPx())
                for (i in 0 until 6) {
                    val angleRad = (i * 60.0 + 15.0) * PI / 180.0
                    val sx = center.x + (cos(angleRad) * ringRadius).toFloat()
                    val sy = center.y + (sin(angleRad) * ringRadius).toFloat()
                    drawCircle(
                        color = activeTint.copy(alpha = alpha * 0.92f),
                        radius = sparkRadius,
                        center = Offset(sx, sy)
                    )
                }
            }
        }
    ) {
        AnimatedContent(
            targetState = isActive,
            transitionSpec = {
                (scaleIn(initialScale = 0.70f, animationSpec = LumeMotionTokens.iconPopSpring()) +
                    fadeIn(LumeMotionTokens.gentleEffects()))
                    .togetherWith(
                        scaleOut(targetScale = 0.70f, animationSpec = LumeMotionTokens.fastSpatial()) +
                            fadeOut(LumeMotionTokens.gentleEffects())
                    )
            },
            modifier = Modifier.graphicsLayer {
                val s = animatedScaleState.value
                scaleX = s
                scaleY = s
                rotationZ = bellRotation.value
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
}
