package com.example.core.designsystem

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure JVM-testable motion math helpers powering directional tab transitions,
 * floating nav pill squash-and-stretch physics, scroll-coupled bottom bar kinematics,
 * and reduced-motion accessibility.
 */
data class FrontMkBottomBarDragUpdate(
    val progress: Float,
    val upwardAccumulatedPx: Float
)

object FrontMkMotionMath {
    fun tabSlideDirection(fromIndex: Int, toIndex: Int): Int = when {
        toIndex > fromIndex -> 1
        toIndex < fromIndex -> -1
        else -> 0
    }

    /**
     * Smooth sinusoidal stretch peak in [1.0f, 1.0f + maxStretch] as a sliding indicator
     * travels from 0f -> 1f (peaks at 0.5f mid-flight, returns cleanly to 1f at rest).
     */
    fun navPillStretchFactor(
        travelProgress: Float,
        maxStretch: Float = 0.14f
    ): Float {
        val clamped = travelProgress.coerceIn(0f, 1f)
        val wave = sin(clamped * PI).toFloat().coerceAtLeast(0f)
        return 1f + (wave * maxStretch.coerceIn(0f, 0.30f))
    }

    /**
     * Maps vertical scroll delta (Compose NestedScroll `consumed.y`: negative = scrolling down
     * to hide, positive = scrolling up to reveal) into continuous bottom-bar progress in [0f, 1f],
     * applying a gentle upward dead-zone when hidden so thumb micro-jitters never cause flicker.
     */
    fun nextBottomBarProgress(
        currentProgress: Float,
        deltaY: Float,
        travelDistancePx: Float,
        upwardAccumulatedPx: Float,
        upwardDeadZonePx: Float
    ): FrontMkBottomBarDragUpdate {
        val safeTravel = travelDistancePx.coerceAtLeast(1f)
        val safeCurrent = currentProgress.coerceIn(0f, 1f)
        val safeDeadZone = upwardDeadZonePx.coerceAtLeast(0f)

        if (deltaY < 0f) {
            val next = (safeCurrent + (deltaY / safeTravel)).coerceIn(0f, 1f)
            return FrontMkBottomBarDragUpdate(progress = next, upwardAccumulatedPx = 0f)
        }

        if (deltaY > 0f) {
            // Once already rising past a tiny threshold, track 1:1 with the finger immediately
            if (safeCurrent > 0.05f) {
                val next = (safeCurrent + (deltaY / safeTravel)).coerceIn(0f, 1f)
                return FrontMkBottomBarDragUpdate(progress = next, upwardAccumulatedPx = safeDeadZone)
            }

            val accumulated = upwardAccumulatedPx + deltaY
            if (accumulated <= safeDeadZone) {
                return FrontMkBottomBarDragUpdate(
                    progress = safeCurrent,
                    upwardAccumulatedPx = accumulated
                )
            }
            val effectiveDelta = accumulated - safeDeadZone
            val next = (safeCurrent + (effectiveDelta / safeTravel)).coerceIn(0f, 1f)
            return FrontMkBottomBarDragUpdate(
                progress = next,
                upwardAccumulatedPx = safeDeadZone
            )
        }

        return FrontMkBottomBarDragUpdate(
            progress = safeCurrent,
            upwardAccumulatedPx = upwardAccumulatedPx
        )
    }

    /**
     * Resolves the elastic spring target (`1f` visible vs `0f` tucked) when a scroll gesture ends,
     * factoring in vertical fling velocity (`> 0` = upward reveal, `< 0` = downward tuck) and
     * current visibility progress.
     */
    fun resolveBottomBarSnapTarget(
        currentProgress: Float,
        flingVelocityY: Float,
        velocityThresholdPxPerSec: Float = 420f
    ): Float {
        if (flingVelocityY >= velocityThresholdPxPerSec) return 1f
        if (flingVelocityY <= -velocityThresholdPxPerSec) return 0f
        return if (currentProgress >= 0.42f) 1f else 0f
    }

    /**
     * Computes a center-outward choreographed entrance progress in [0f, 1f] for each nav slot
     * as the floating bar rises from 0f -> 1f.
     */
    fun staggeredNavItemProgress(
        barProgress: Float,
        itemIndex: Int,
        totalCount: Int
    ): Float {
        val safeCount = totalCount.coerceAtLeast(1)
        val center = (safeCount - 1) / 2f
        val distFromCenter = kotlin.math.abs(itemIndex.coerceIn(0, safeCount - 1) - center)
        val startThreshold = (0.12f + distFromCenter * 0.08f).coerceAtMost(0.45f)
        val span = (1f - startThreshold).coerceAtLeast(0.25f)
        return ((barProgress - startThreshold) / span).coerceIn(0f, 1f)
    }

    fun isReducedMotionScale(animatorDurationScale: Float): Boolean =
        animatorDurationScale <= 0.05f
}

/**
 * Calibrated Material 3 Expressive motion physics:
 * lively tactile springs for spatial movement and crisp no-bounce springs for opacity/color.
 */
object LumeMotionTokens {
    fun <T> fastSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.76f,
        stiffness = 540f
    )

    fun <T> expressiveSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.74f,
        stiffness = 380f
    )

    fun <T> defaultSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = 340f
    )

    fun <T> slowSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 230f
    )

    fun <T> overlaySpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 340f
    )

    fun <T> tabSlideSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 460f
    )

    fun <T> gentleEffects(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 320f
    )

    fun <T> tactilePress(): SpringSpec<T> = spring(
        dampingRatio = 0.68f,
        stiffness = 680f
    )

    fun <T> navPillSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 410f
    )

    fun <T> barRiseSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.68f,
        stiffness = 380f
    )

    fun <T> barTuckSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 460f
    )

    fun <T> iconPopSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.52f,
        stiffness = 560f
    )

    fun <T> badgePopSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.48f,
        stiffness = 520f
    )

    fun <T> bellSwingSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.42f,
        stiffness = 480f
    )
}

/**
 * Reads system animator duration scale so spatial motion gracefully simplifies when
 * the user disables animations in Android Accessibility settings.
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        FrontMkMotionMath.isReducedMotionScale(scale)
    }
}

/**
 * GPU-only elastic press scale modifier (reads scale strictly inside `graphicsLayer`,
 * triggering zero layout relayout or child recompositions).
 */
fun Modifier.frontMkElasticPress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedScale else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "frontmk_elastic_press"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Gentle GPU-only entrance wrapper for empty-state cards (Lottie badge + copy).
 * Runs once on composition and stops cleanly with zero continuous GPU cost.
 */
@Composable
fun FrontMkEmptyStateEntrance(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = LumeMotionTokens.expressiveSpatial()
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            val s = 0.95f + (0.05f * p)
            scaleX = s
            scaleY = s
            translationY = (1f - p) * 18.dp.toPx()
        }
    ) {
        content()
    }
}

/**
 * Contrasting Material 3 Expressive shape grammar:
 * crisp pills for primary CTAs and generous editorial curves for hero & detail surfaces.
 */
val LumeExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun RollingNumericText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(animationSpec = LumeMotionTokens.fastSpatial()) { height -> height / 2 } +
                fadeIn(animationSpec = LumeMotionTokens.gentleEffects()))
                .togetherWith(
                    slideOutVertically(animationSpec = LumeMotionTokens.fastSpatial()) { height -> -height / 2 } +
                        fadeOut(animationSpec = LumeMotionTokens.gentleEffects())
                )
                .using(SizeTransform(clip = false))
        },
        modifier = modifier,
        label = "rollingNumericText"
    ) { value ->
        Text(
            text = value,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}
