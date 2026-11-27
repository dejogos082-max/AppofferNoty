package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Descriptor for a destination item rendered inside [FloatingBlurBottomBar].
 */
data class FloatingNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String
)

/**
 * Full-bleed container that records live screen content into a Compose [GraphicsLayer] and
 * overlays a smart, auto-hiding rounded frosted-glass bottom navigation capsule with real-time
 * GPU backdrop blur (API 31+), a continuous spring-sliding active glass indicator pill,
 * and expressive icon/label transitions.
 */
@Composable
fun FloatingBlurScaffold(
    items: List<FloatingNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val backdropLayer = rememberGraphicsLayer()
    var rootOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    var barOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    var hasRecordedBackdrop by remember { mutableStateOf(false) }

    var isBarVisible by remember { mutableStateOf(true) }
    var accumulatedScrollY by remember { mutableFloatStateOf(0f) }

    // Always restore bar visibility cleanly when switching top-level tabs
    LaunchedEffect(selectedId) {
        isBarVisible = true
        accumulatedScrollY = 0f
    }

    // Automatically hide the floating bar while the soft keyboard (IME) is open
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val effectiveBarVisible = isBarVisible && !isImeVisible

    val hideThresholdPx = remember(density) { with(density) { 20.dp.toPx() } }
    val showThresholdPx = remember(density) { with(density) { 12.dp.toPx() } }
    val extraSlidePx = remember(density) { with(density) { 44.dp.roundToPx() } }

    val smartScrollConnection = remember(hideThresholdPx, showThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 4f && abs(available.y) >= abs(available.x)) {
                    if (!isBarVisible) {
                        isBarVisible = true
                    }
                    accumulatedScrollY = 0f
                    return Offset.Zero
                }

                val dy = consumed.y
                if (abs(dy) < 0.5f || abs(dy) < abs(consumed.x)) {
                    return Offset.Zero
                }

                if ((accumulatedScrollY < 0f && dy > 0f) || (accumulatedScrollY > 0f && dy < 0f)) {
                    accumulatedScrollY = 0f
                }
                accumulatedScrollY += dy

                if (accumulatedScrollY <= -hideThresholdPx && isBarVisible) {
                    isBarVisible = false
                    accumulatedScrollY = 0f
                } else if (accumulatedScrollY >= showThresholdPx && !isBarVisible) {
                    isBarVisible = true
                    accumulatedScrollY = 0f
                }

                return Offset.Zero
            }
        }
    }

    val snackbarBottomPadding by animateDpAsState(
        targetValue = if (effectiveBarVisible) 96.dp else 16.dp,
        animationSpec = LumeMotionTokens.defaultSpatial(),
        label = "floating_snackbar_bottom_padding"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Live content layer captured continuously for real-time frosted backdrop blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(smartScrollConnection)
                .onGloballyPositioned { coords ->
                    rootOffsetInRoot = coords.positionInRoot()
                }
                .drawWithContent {
                    if (size.width > 0f && size.height > 0f) {
                        backdropLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        hasRecordedBackdrop = true
                        drawLayer(backdropLayer)
                    } else {
                        drawContent()
                    }
                }
        ) {
            content()
        }

        // Snackbar smoothly tracks the floating capsule visibility
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = snackbarBottomPadding)
                .widthIn(max = 520.dp)
        ) {
            snackbarHost()
        }

        // Smart floating frosted-glass capsule with synchronized vertical spring, scale & fade
        AnimatedVisibility(
            visible = effectiveBarVisible,
            enter = slideInVertically(
                animationSpec = LumeMotionTokens.navPillSpring(),
                initialOffsetY = { fullHeight -> fullHeight + extraSlidePx }
            ) + scaleIn(
                initialScale = 0.92f,
                animationSpec = LumeMotionTokens.navPillSpring()
            ) + fadeIn(animationSpec = LumeMotionTokens.gentleEffects()),
            exit = slideOutVertically(
                animationSpec = LumeMotionTokens.defaultSpatial(),
                targetOffsetY = { fullHeight -> fullHeight + extraSlidePx }
            ) + scaleOut(
                targetScale = 0.92f,
                animationSpec = LumeMotionTokens.defaultSpatial()
            ) + fadeOut(animationSpec = LumeMotionTokens.gentleEffects()),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingBlurBottomBar(
                items = items,
                selectedId = selectedId,
                onSelect = onSelect,
                backdropLayer = backdropLayer,
                hasRecordedBackdrop = hasRecordedBackdrop,
                relativeBarOffset = barOffsetInRoot - rootOffsetInRoot,
                onBarPositioned = { barOffsetInRoot = it },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FloatingBlurBottomBar(
    items: List<FloatingNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    backdropLayer: GraphicsLayer,
    hasRecordedBackdrop: Boolean,
    relativeBarOffset: Offset,
    onBarPositioned: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val pillShape = RoundedCornerShape(30.dp)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsRealtimeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurRadiusPx = remember(density) { with(density) { 24.dp.toPx() } }

    val selectedIndex = remember(items, selectedId) {
        items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    }

    val glassSurfaceBase = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val tintAlpha = when {
        supportsRealtimeBlur && isDark -> 0.48f
        supportsRealtimeBlur && !isDark -> 0.54f
        !supportsRealtimeBlur && isDark -> 0.86f
        else -> 0.90f
    }

    val topHighlight = Color(0xFFFFFAF5).copy(alpha = if (isDark) 0.17f else 0.54f)
    val glassGradient = Brush.verticalGradient(
        colors = listOf(
            topHighlight,
            glassSurfaceBase.copy(alpha = tintAlpha),
            glassSurfaceBase.copy(alpha = (tintAlpha + 0.09f).coerceAtMost(0.95f))
        )
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFBF7).copy(alpha = if (isDark) 0.32f else 0.84f),
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.38f else 0.48f)
        )
    )

    val activeCapsuleBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.32f else 0.20f),
            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
        )
    )
    val activeCapsuleBorder = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.58f else 0.42f),
            Color.White.copy(alpha = if (isDark) 0.12f else 0.55f)
        )
    )

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                onBarPositioned(coords.positionInRoot())
            }
            .shadow(
                elevation = 18.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.52f else 0.16f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.60f else 0.24f)
            )
            .clip(pillShape)
            .testTag("floating_blur_bottom_bar")
    ) {
        // Layer 1: Live blurred projection of scrolling screen content behind the capsule
        if (hasRecordedBackdrop && supportsRealtimeBlur) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        shape = pillShape
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = RenderEffect.createBlurEffect(
                                blurRadiusPx,
                                blurRadiusPx,
                                Shader.TileMode.CLAMP
                            ).asComposeRenderEffect()
                        }
                    }
                    .drawBehind {
                        translate(
                            left = -relativeBarOffset.x,
                            top = -relativeBarOffset.y
                        ) {
                            drawLayer(backdropLayer)
                        }
                    }
            )
        }

        // Layer 2: Translucent frosted glass veil + luminous hairline border
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(glassGradient)
                .border(width = 1.dp, brush = borderBrush, shape = pillShape)
        )

        // Layer 3: Continuous spring-sliding active indicator capsule + interactive destinations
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

            val animatedIndicatorX by animateDpAsState(
                targetValue = targetOffsetX,
                animationSpec = LumeMotionTokens.navPillSpring(),
                label = "sliding_nav_pill_x"
            )

            // Sliding frosted indicator pill gliding seamlessly between destinations
            Box(
                modifier = Modifier
                    .offset(x = animatedIndicatorX)
                    .width(slotWidth)
                    .height(50.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(activeCapsuleBrush)
                    .border(
                        width = 1.dp,
                        brush = activeCapsuleBorder,
                        shape = RoundedCornerShape(22.dp)
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(slotSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    FloatingNavDestinationButton(
                        item = item,
                        selected = selected,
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
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "floating_nav_color_${item.id}"
    )
    val iconScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.88f
            selected -> 1.12f
            else -> 0.98f
        },
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "floating_nav_scale_${item.id}"
    )
    val iconLiftDp by animateDpAsState(
        targetValue = if (selected) (-1.5).dp else 0.dp,
        animationSpec = LumeMotionTokens.navPillSpring(),
        label = "floating_nav_lift_${item.id}"
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.78f,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "floating_nav_label_alpha_${item.id}"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = LumeMotionTokens.iconPopSpring(),
        label = "floating_nav_dot_scale_${item.id}"
    )

    val itemShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .clip(itemShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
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
                scaleX = iconScale
                scaleY = iconScale
                translationY = iconLiftDp.toPx()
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

        if (item.badgeCount > 0) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = item.badgeCount.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall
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
                alpha = labelAlpha
            }
        )

        Box(
            modifier = Modifier
                .size(width = 12.dp, height = 2.dp)
                .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                    alpha = dotScale
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
