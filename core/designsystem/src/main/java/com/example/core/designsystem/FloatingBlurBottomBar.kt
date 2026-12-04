package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Descriptor for a destination item rendered inside [FloatingBlurBottomBar].
 */
@Immutable
data class FloatingNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String
)

/**
 * Mutable coordinate holder read exclusively during the Draw phase so layout position updates
 * never trigger unnecessary recompositions across the root scaffold.
 */
private class BackdropCoordsHolder {
    var rootOffset: Offset = Offset.Zero
    var barOffset: Offset = Offset.Zero
    @Volatile
    var hasRecorded: Boolean = false
}

/**
 * Full-bleed container that overlays a scroll-coupled, elastic 3D frosted-glass bottom navigation
 * capsule with continuous 1:1 finger tracking, velocity-aware spring settling, center-outward
 * choreographed icon entrance, and continuous live blur during the full transition.
 *
 * Performance modes:
 * - **Modo Fluido GPU (`realtimeBlurEnabled = false`, default)**: Zero full-screen `GraphicsLayer.record`
 *   and zero off-screen `RenderEffect` blur passes — preserves the frosted-glass pill visual
 *   at ~0.1ms GPU cost for locked 60–120 FPS scrolling and animations.
 * - **Blur Total em Tempo Real (`realtimeBlurEnabled = true`)**: Cached `RenderEffect` blur (API 31+)
 *   recorded smoothly throughout the entire visible/transition window (`barProgress > 0.01f`),
 *   using draw-phase coordinates with zero recomposition leaks.
 */
@Composable
fun FloatingBlurScaffold(
    items: List<FloatingNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    realtimeBlurEnabled: Boolean = false,
    snackbarHost: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotionEnabled()
    val supportsRealtimeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useRealtimeBackdrop = realtimeBlurEnabled && supportsRealtimeBlur
    val backdropLayer = if (useRealtimeBackdrop) rememberGraphicsLayer() else null
    val coordsHolder = remember { BackdropCoordsHolder() }

    // Continuous GPU visibility progress: 1f = fully visible, 0f = tucked cleanly off-screen.
    // Never unmounts FloatingBlurBottomBar so RenderEffect & animators incur zero recreation cost.
    val barProgress = remember { Animatable(1f) }
    var upwardAccumulatedPx by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val dragTravelPx = remember(density) { with(density) { 104.dp.toPx() } }
    val slideTravelPx = remember(density) { with(density) { 116.dp.toPx() } }
    val upwardDeadZonePx = remember(density) { with(density) { 16.dp.toPx() } }
    val snackbarLiftRangePx = remember(density) { with(density) { 80.dp.toPx() } }

    fun animateBarTo(target: Float, initialVelocity: Float = 0f) {
        settleJob?.cancel()
        settleJob = scope.launch {
            if (reducedMotion) {
                barProgress.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 120)
                )
            } else {
                val spec = if (target > 0.5f) {
                    LumeMotionTokens.barRiseSpring<Float>()
                } else {
                    LumeMotionTokens.barTuckSpring<Float>()
                }
                barProgress.animateTo(
                    targetValue = target,
                    initialVelocity = initialVelocity,
                    animationSpec = spec
                )
            }
        }
    }

    // Reveal elastically on tab switch (when IME is closed)
    LaunchedEffect(selectedId) {
        upwardAccumulatedPx = 0f
        if (!isImeVisible) {
            animateBarTo(1f)
        }
    }

    // Smoothly tuck away when the soft keyboard opens and rise back when dismissed
    LaunchedEffect(isImeVisible) {
        upwardAccumulatedPx = 0f
        animateBarTo(if (isImeVisible) 0f else 1f)
    }

    val smartScrollConnection = remember(dragTravelPx, upwardDeadZonePx, isImeVisible, reducedMotion) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (isImeVisible) return Offset.Zero

                // Reached top (available.y > 0) OR bottom (available.y < 0) overscroll boundary:
                // smoothly reveal the floating bar with an elastic spring.
                if (abs(available.y) > 4f && abs(available.y) >= abs(available.x)) {
                    upwardAccumulatedPx = 0f
                    if (barProgress.targetValue < 0.99f || barProgress.value < 0.95f) {
                        animateBarTo(1f)
                    }
                    return Offset.Zero
                }

                val dy = consumed.y
                if (abs(dy) < 0.5f || abs(dy) < abs(consumed.x)) {
                    return Offset.Zero
                }

                val update = FrontMkMotionMath.nextBottomBarProgress(
                    currentProgress = barProgress.value,
                    deltaY = dy,
                    travelDistancePx = dragTravelPx,
                    upwardAccumulatedPx = upwardAccumulatedPx,
                    upwardDeadZonePx = upwardDeadZonePx
                )
                upwardAccumulatedPx = update.upwardAccumulatedPx

                if (abs(update.progress - barProgress.value) > 0.0005f) {
                    settleJob?.cancel()
                    scope.launch {
                        barProgress.snapTo(update.progress)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (isImeVisible) return Velocity.Zero
                val current = barProgress.value
                // If user flung strongly into top or bottom edge, keep/bring bar visible
                val hitEdge = abs(available.y) > 120f
                val target = if (hitEdge) {
                    1f
                } else {
                    FrontMkMotionMath.resolveBottomBarSnapTarget(
                        currentProgress = current,
                        flingVelocityY = consumed.y
                    )
                }
                val normalizedVelocity = (consumed.y / dragTravelPx).coerceIn(-4f, 4f)
                if (abs(current - target) > 0.002f || barProgress.isRunning) {
                    animateBarTo(target = target, initialVelocity = normalizedVelocity)
                }
                upwardAccumulatedPx = 0f
                return Velocity.Zero
            }
        }
    }

    val isBarInteractive by remember(isImeVisible) {
        derivedStateOf { !isImeVisible && barProgress.value > 0.14f }
    }

    // Keep live backdrop blur recording smoothly through the entire exit animation (> 0.01f)
    val contentCaptureModifier = if (useRealtimeBackdrop && backdropLayer != null) {
        Modifier
            .onGloballyPositioned { coords ->
                coordsHolder.rootOffset = coords.positionInRoot()
            }
            .drawWithContent {
                if (barProgress.value > 0.01f && size.width > 0f && size.height > 0f) {
                    backdropLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    coordsHolder.hasRecorded = true
                    drawLayer(backdropLayer)
                } else {
                    drawContent()
                }
            }
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(smartScrollConnection)
                .then(contentCaptureModifier)
        ) {
            content()
        }

        // Snackbar smoothly tracks the floating capsule 1:1 in real time via GPU translation
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .graphicsLayer {
                    val p = barProgress.value.coerceIn(0f, 1.06f)
                    translationY = -(p * snackbarLiftRangePx)
                }
                .widthIn(max = 520.dp)
        ) {
            snackbarHost()
        }

        // Scroll-coupled elastic 3D floating frosted-glass capsule (zero unmount/remount cost)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    val p = barProgress.value
                    val clampedP = p.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    translationY = (1f - p) * slideTravelPx
                    if (reducedMotion) {
                        scaleX = 1f
                        scaleY = 1f
                        rotationX = 0f
                        alpha = clampedP
                    } else {
                        val scale = (0.90f + (0.10f * p)).coerceIn(0.88f, 1.035f)
                        scaleX = scale
                        scaleY = scale
                        rotationX = (1f - clampedP) * 14f
                        cameraDistance = 14f * density.density
                        alpha = ((clampedP - 0.05f) / 0.95f).coerceIn(0f, 1f)
                    }
                }
        ) {
            FloatingBlurBottomBar(
                items = items,
                selectedId = selectedId,
                onSelect = onSelect,
                isInteractive = isBarInteractive,
                barProgressProvider = { barProgress.value },
                reducedMotion = reducedMotion,
                useRealtimeBackdrop = useRealtimeBackdrop,
                backdropLayer = backdropLayer,
                coordsHolder = coordsHolder,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
            )
        }
    }
}

private val NavPillShape = RoundedCornerShape(30.dp)
private val ActiveIndicatorShape = RoundedCornerShape(22.dp)

@Composable
private fun FloatingBlurBottomBar(
    items: List<FloatingNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    isInteractive: Boolean,
    barProgressProvider: () -> Float,
    reducedMotion: Boolean,
    useRealtimeBackdrop: Boolean,
    backdropLayer: GraphicsLayer?,
    coordsHolder: BackdropCoordsHolder,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val blurRadiusPx = remember(density) { with(density) { 18.dp.toPx() } }
    val cachedBlurRenderEffect = remember(useRealtimeBackdrop, blurRadiusPx) {
        if (useRealtimeBackdrop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RenderEffect.createBlurEffect(
                blurRadiusPx,
                blurRadiusPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        } else {
            null
        }
    }

    val selectedIndex = remember(items, selectedId) {
        items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    }

    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceLowColor = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    val glassGradient = remember(useRealtimeBackdrop, surfaceColor, surfaceLowColor) {
        val tintAlpha = if (useRealtimeBackdrop) 0.84f else 0.95f
        Brush.verticalGradient(
            colors = listOf(
                surfaceColor.copy(alpha = if (useRealtimeBackdrop) 0.92f else 0.98f),
                surfaceColor.copy(alpha = tintAlpha),
                surfaceLowColor.copy(alpha = (tintAlpha + 0.03f).coerceAtMost(0.98f))
            )
        )
    }
    val borderBrush = remember(outlineColor, outlineVariantColor) {
        Brush.verticalGradient(
            colors = listOf(
                outlineColor.copy(alpha = 0.92f),
                outlineVariantColor.copy(alpha = 0.78f)
            )
        )
    }
    val activeCapsuleBrush = remember(primaryColor) {
        Brush.verticalGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.14f),
                primaryColor.copy(alpha = 0.08f)
            )
        )
    }
    val activeCapsuleBorder = remember(primaryColor) {
        Brush.verticalGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.34f),
                primaryColor.copy(alpha = 0.14f)
            )
        )
    }

    val positionTrackModifier = if (useRealtimeBackdrop) {
        Modifier.onGloballyPositioned { coords ->
            coordsHolder.barOffset = coords.positionInRoot()
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(positionTrackModifier)
            .shadow(
                elevation = 10.dp,
                shape = NavPillShape,
                ambientColor = Color(0xFF0F172A).copy(alpha = 0.07f),
                spotColor = Color(0xFF0F172A).copy(alpha = 0.11f)
            )
            .clip(NavPillShape)
            .background(glassGradient)
            .border(width = 1.dp, brush = borderBrush, shape = NavPillShape)
            .testTag("floating_blur_bottom_bar")
    ) {
        // Optional Layer 1: Cached live GPU backdrop blur (preserved 100%)
        if (useRealtimeBackdrop && backdropLayer != null && cachedBlurRenderEffect != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        shape = NavPillShape
                        renderEffect = cachedBlurRenderEffect
                    }
                    .drawBehind {
                        if (coordsHolder.hasRecorded) {
                            val relX = coordsHolder.barOffset.x - coordsHolder.rootOffset.x
                            val relY = coordsHolder.barOffset.y - coordsHolder.rootOffset.y
                            translate(left = -relX, top = -relY) {
                                drawLayer(backdropLayer)
                            }
                        }
                    }
            )
            // Translucent glass veil over blurred backdrop
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(glassGradient)
                    .border(width = 1.dp, brush = borderBrush, shape = NavPillShape)
            )
        }

        // Layer 2: Continuous spring-sliding active indicator capsule (GPU-only, zero relayout)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            val count = items.size.coerceAtLeast(1)
            val slotSpacing = 4.dp
            val totalSpacing = slotSpacing * (count - 1)
            val slotWidth = ((maxWidth - totalSpacing) / count).coerceAtLeast(48.dp)
            val targetOffsetX = (slotWidth + slotSpacing) * selectedIndex

            val animatedIndicatorXState = animateDpAsState(
                targetValue = targetOffsetX,
                animationSpec = LumeMotionTokens.navPillSpring(),
                label = "sliding_nav_pill_x"
            )

            // Expressive horizontal squash & stretch while the pill glides between tabs (GPU-only)
            val pillFlightProgress = remember { Animatable(0f) }
            var lastSelectedIdx by remember { mutableStateOf(selectedIndex) }
            LaunchedEffect(selectedIndex) {
                if (selectedIndex != lastSelectedIdx) {
                    lastSelectedIdx = selectedIndex
                    pillFlightProgress.snapTo(0f)
                    pillFlightProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    )
                    pillFlightProgress.snapTo(0f)
                }
            }

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val barP = barProgressProvider().coerceIn(0f, 1.05f)
                        val bloom = if (reducedMotion) 1f else (0.84f + 0.16f * barP).coerceIn(0.82f, 1.04f)
                        val stretchX = FrontMkMotionMath.navPillStretchFactor(
                            travelProgress = pillFlightProgress.value,
                            maxStretch = 0.14f
                        )
                        val squashY = 1f - ((stretchX - 1f) * 0.38f)
                        translationX = animatedIndicatorXState.value.toPx()
                        scaleX = stretchX * bloom
                        scaleY = squashY * bloom
                        alpha = barP.coerceIn(0f, 1f)
                    }
                    .width(slotWidth)
                    .height(50.dp)
                    .clip(ActiveIndicatorShape)
                    .background(activeCapsuleBrush)
                    .border(
                        width = 1.dp,
                        brush = activeCapsuleBorder,
                        shape = ActiveIndicatorShape
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(slotSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { idx, item ->
                    val selected = item.id == selectedId
                    FloatingNavDestinationButton(
                        item = item,
                        itemIndex = idx,
                        totalCount = count,
                        selected = selected,
                        enabled = isInteractive,
                        barProgressProvider = barProgressProvider,
                        reducedMotion = reducedMotion,
                        onClick = {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(item.id)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavDestinationButton(
    item: FloatingNavItem,
    itemIndex: Int,
    totalCount: Int,
    selected: Boolean,
    enabled: Boolean,
    barProgressProvider: () -> Float,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    val contentColor by animateColorAsState(
        targetValue = if (selected) primaryColor else inactiveColor,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "floating_nav_color_${item.id}"
    )
    val iconScaleState = animateFloatAsState(
        targetValue = when {
            isPressed -> 0.88f
            selected -> 1.12f
            else -> 0.98f
        },
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "floating_nav_scale_${item.id}"
    )
    val iconLiftState = animateDpAsState(
        targetValue = if (selected) (-1.5).dp else 0.dp,
        animationSpec = LumeMotionTokens.navPillSpring(),
        label = "floating_nav_lift_${item.id}"
    )
    val labelAlphaState = animateFloatAsState(
        targetValue = if (selected) 1f else 0.78f,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "floating_nav_label_alpha_${item.id}"
    )
    val dotScaleState = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "floating_nav_dot_scale_${item.id}"
    )

    Column(
        modifier = modifier
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                if (!reducedMotion) {
                    val itemP = FrontMkMotionMath.staggeredNavItemProgress(
                        barProgress = barProgressProvider(),
                        itemIndex = itemIndex,
                        totalCount = totalCount
                    )
                    translationY = (1f - itemP) * 10.dp.toPx()
                    val s = 0.84f + (0.16f * itemP)
                    scaleX = s
                    scaleY = s
                    alpha = itemP
                }
            }
            .clip(ActiveIndicatorShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = primaryColor),
                onClick = onClick
            )
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val iconModifier = Modifier
            .size(21.dp)
            .graphicsLayer {
                val s = iconScaleState.value
                scaleX = s
                scaleY = s
                translationY = iconLiftState.value.toPx()
            }

        val animatedIcon: @Composable () -> Unit = {
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (scaleIn(initialScale = 0.78f, animationSpec = LumeMotionTokens.iconPopSpring()) +
                        fadeIn(LumeMotionTokens.gentleEffects()))
                        .togetherWith(
                            scaleOut(targetScale = 0.78f, animationSpec = LumeMotionTokens.fastSpatial()) +
                                fadeOut(LumeMotionTokens.gentleEffects())
                        )
                },
                label = "nav_icon_morph_${item.id}"
            ) { isSelected ->
                Icon(
                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = iconModifier
                )
            }
        }

        val badgePopScale = remember { Animatable(1f) }
        var lastBadgeCount by remember { mutableStateOf(item.badgeCount) }
        LaunchedEffect(item.badgeCount) {
            if (item.badgeCount != lastBadgeCount && item.badgeCount > 0) {
                lastBadgeCount = item.badgeCount
                badgePopScale.snapTo(1.36f)
                badgePopScale.animateTo(
                    targetValue = 1f,
                    animationSpec = LumeMotionTokens.badgePopSpring()
                )
            } else {
                lastBadgeCount = item.badgeCount
            }
        }

        if (item.badgeCount > 0) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = primaryColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.graphicsLayer {
                            val bs = badgePopScale.value
                            scaleX = bs
                            scaleY = bs
                        }
                    ) {
                        RollingNumericText(
                            text = item.badgeCount.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            ) {
                animatedIcon()
            }
        } else {
            animatedIcon()
        }

        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                alpha = labelAlphaState.value
            }
        )

        Box(
            modifier = Modifier
                .size(width = 12.dp, height = 2.dp)
                .graphicsLayer {
                    val ds = dotScaleState.value
                    scaleX = ds
                    scaleY = ds
                    alpha = ds
                }
                .clip(CircleShape)
                .background(primaryColor)
        )
    }
}
