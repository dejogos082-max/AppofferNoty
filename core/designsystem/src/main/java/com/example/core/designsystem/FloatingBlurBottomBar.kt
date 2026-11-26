package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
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
 * GPU backdrop blur (API 31+) and translucent glass fallback (API 24-30).
 *
 * The capsule slides completely out of view when scrolling down or when the soft keyboard (IME)
 * opens, and smoothly springs back when scrolling up, reaching top overscroll, or switching tabs.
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
    val extraSlidePx = remember(density) { with(density) { 40.dp.roundToPx() } }

    val smartScrollConnection = remember(hideThresholdPx, showThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                // Upward pull at top of list (positive unconsumed delta) always reveals the menu
                if (available.y > 4f && abs(available.y) >= abs(available.x)) {
                    if (!isBarVisible) {
                        isBarVisible = true
                    }
                    accumulatedScrollY = 0f
                    return Offset.Zero
                }

                // Only react to predominantly vertical actual scroll movement
                val dy = consumed.y
                if (abs(dy) < 0.5f || abs(dy) < abs(consumed.x)) {
                    return Offset.Zero
                }

                // Reset accumulator whenever scroll direction reverses
                if ((accumulatedScrollY < 0f && dy > 0f) || (accumulatedScrollY > 0f && dy < 0f)) {
                    accumulatedScrollY = 0f
                }
                accumulatedScrollY += dy

                // Scrolling down (negative consumed.y) beyond threshold -> hide completely
                if (accumulatedScrollY <= -hideThresholdPx && isBarVisible) {
                    isBarVisible = false
                    accumulatedScrollY = 0f
                } else if (accumulatedScrollY >= showThresholdPx && !isBarVisible) {
                    // Scrolling up (positive consumed.y) beyond threshold -> reveal smoothly
                    isBarVisible = true
                    accumulatedScrollY = 0f
                }

                return Offset.Zero
            }
        }
    }

    val snackbarBottomPadding by animateDpAsState(
        targetValue = if (effectiveBarVisible) 92.dp else 16.dp,
        animationSpec = LumeMotionTokens.defaultSpatial(),
        label = "floating_snackbar_bottom_padding"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Live content layer captured continuously for real-time frosted backdrop blur
        // and hooked into the smart nested scroll observer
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

        // Smart floating rounded frosted-glass navigation capsule: slides fully off-screen when hidden
        AnimatedVisibility(
            visible = effectiveBarVisible,
            enter = slideInVertically(
                animationSpec = LumeMotionTokens.fastSpatial(),
                initialOffsetY = { fullHeight -> fullHeight + extraSlidePx }
            ) + fadeIn(animationSpec = LumeMotionTokens.gentleEffects()),
            exit = slideOutVertically(
                animationSpec = LumeMotionTokens.defaultSpatial(),
                targetOffsetY = { fullHeight -> fullHeight + extraSlidePx }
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
    val pillShape = RoundedCornerShape(28.dp)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsRealtimeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurRadiusPx = remember(density) { with(density) { 22.dp.toPx() } }

    val glassSurfaceBase = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val tintAlpha = when {
        supportsRealtimeBlur && isDark -> 0.56f
        supportsRealtimeBlur && !isDark -> 0.62f
        !supportsRealtimeBlur && isDark -> 0.88f
        else -> 0.92f
    }

    val topHighlight = Color.White.copy(alpha = if (isDark) 0.14f else 0.44f)
    val glassGradient = Brush.verticalGradient(
        colors = listOf(
            topHighlight,
            glassSurfaceBase.copy(alpha = tintAlpha),
            glassSurfaceBase.copy(alpha = (tintAlpha + 0.08f).coerceAtMost(0.96f))
        )
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.26f else 0.72f),
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.45f)
        )
    )

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                onBarPositioned(coords.positionInRoot())
            }
            .shadow(
                elevation = 16.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.16f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.58f else 0.22f)
            )
            .clip(pillShape)
            .testTag("floating_blur_bottom_bar")
    ) {
        // Layer 1: Live blurred projection of content scrolling behind the capsule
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

        // Layer 3: Navigation destinations with spring-animated active pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                FloatingNavDestinationButton(
                    item = item,
                    selected = selected,
                    isDark = isDark,
                    onClick = { onSelect(item.id) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FloatingNavDestinationButton(
    item: FloatingNavItem,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePillColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
        } else {
            Color.Transparent
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "floating_nav_pill_${item.id}"
    )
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
        targetValue = if (selected) 1.08f else 1.0f,
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "floating_nav_scale_${item.id}"
    )

    val itemShape = RoundedCornerShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(itemShape)
            .background(activePillColor, itemShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = MaterialTheme.colorScheme.primary),
                onClick = onClick
            )
            .padding(vertical = 7.dp, horizontal = 4.dp)
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        val iconModifier = Modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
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
                Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = iconModifier
                )
            }
        } else {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = contentColor,
                modifier = iconModifier
            )
        }

        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
