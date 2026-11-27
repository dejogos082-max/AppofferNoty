package com.example.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Calibrated Material 3 Expressive motion physics:
 * balanced editorial springs without chaotic overshoot.
 */
object LumeMotionTokens {
    fun <T> fastSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 520f
    )

    fun <T> defaultSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 340f
    )

    fun <T> slowSpatial(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = 220f
    )

    fun <T> gentleEffects(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 300f
    )

    fun <T> tactilePress(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 680f
    )

    fun <T> navPillSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.74f,
        stiffness = 410f
    )

    fun <T> iconPopSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.54f,
        stiffness = 560f
    )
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
