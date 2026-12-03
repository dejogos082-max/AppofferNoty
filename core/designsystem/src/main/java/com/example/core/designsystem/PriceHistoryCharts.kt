package com.example.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.model.ConversionFunnelData
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Interactive touch-to-scrub price evolution Canvas chart for the Price Comparator.
 * Draws real historical price snapshots with smooth Bezier curve, gradient fill,
 * dashed lowest-price baseline, and an interactive inspection pill.
 */
@Composable
fun PriceHistoryInteractiveChart(
    points: List<PriceHistoryPoint>,
    stats: PriceHistoryStats,
    modifier: Modifier = Modifier
) {
    val sorted = remember(points) { points.sortedBy { it.recordedAtMillis } }
    val latestPoint = sorted.lastOrNull()
    val haptic = LocalHapticFeedback.current
    var selectedIndex by remember(sorted.size, latestPoint?.id, latestPoint?.promoPrice) {
        mutableIntStateOf((sorted.size - 1).coerceAtLeast(0))
    }
    var lastHapticIndex by remember(sorted.size, latestPoint?.id) {
        mutableIntStateOf((sorted.size - 1).coerceAtLeast(0))
    }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex != lastHapticIndex) {
            lastHapticIndex = selectedIndex
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val animatedCursorIndexState = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = LumeMotionTokens.fastSpatial(),
        label = "priceScrubCursorIndex"
    )

    val drawProgress = remember(sorted.size, stats.currentPrice) { Animatable(0f) }
    LaunchedEffect(sorted.size, stats.currentPrice) {
        drawProgress.snapTo(0f)
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val lowLineColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val brlLocale = remember { Locale.forLanguageTag("pt-BR") }
    val dateFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")) }

    val activePoint = sorted.getOrNull(selectedIndex.coerceIn(0, (sorted.size - 1).coerceAtLeast(0)))

    Column(modifier = modifier.fillMaxWidth()) {
        // Selected point inspection pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                RollingNumericText(
                    text = if (activePoint != null) {
                        String.format(brlLocale, "R$ %,.2f", activePoint.promoPrice)
                    } else {
                        String.format(brlLocale, "R$ %,.2f", stats.currentPrice)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (activePoint != null && activePoint.recordedAtMillis > 0L) {
                        "Registro em ${dateFormatter.format(Date(activePoint.recordedAtMillis))}"
                    } else {
                        "Preço verificado em tempo real"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (stats.isAllTimeLow) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "Menor Preço Histórico",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        if (sorted.size < 2) {
            // Single real snapshot state (no fabricated points)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "1º ponto histórico registrado",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Novas variações de preço desta oferta aparecerão automaticamente na curva evolutiva assim que o preço for atualizado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(surfaceBg)
                .pointerInput(sorted) {
                    detectTapGestures { offset ->
                        val stepX = size.width.toFloat() / (sorted.size - 1).coerceAtLeast(1)
                        val idx = (offset.x / stepX).roundToInt().coerceIn(0, sorted.lastIndex)
                        selectedIndex = idx
                    }
                }
                .pointerInput(sorted) {
                    detectHorizontalDragGestures { change, _ ->
                        val stepX = size.width.toFloat() / (sorted.size - 1).coerceAtLeast(1)
                        val idx = (change.position.x / stepX).roundToInt().coerceIn(0, sorted.lastIndex)
                        selectedIndex = idx
                    }
                }
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val minVal = sorted.minOf { it.promoPrice }
                    val maxVal = sorted.maxOf { it.promoPrice }
                    val span = (maxVal - minVal).coerceAtLeast(maxVal * 0.08).coerceAtLeast(1.0)
                    val paddedMin = (minVal - span * 0.15).coerceAtLeast(0.0)
                    val paddedMax = maxVal + span * 0.15
                    val range = (paddedMax - paddedMin).coerceAtLeast(1.0)

                    val coords = sorted.mapIndexed { idx, pt ->
                        val x = if (sorted.size == 1) w / 2f else (idx.toFloat() / sorted.lastIndex) * w
                        val normY = ((pt.promoPrice - paddedMin) / range).toFloat().coerceIn(0f, 1f)
                        val y = h - (normY * h)
                        Offset(x, y)
                    }
                    val minNormY = ((minVal - paddedMin) / range).toFloat().coerceIn(0f, 1f)
                    val minLineY = h - (minNormY * h)

                    val gridStrokePx = 1.dp.toPx()
                    val lowStrokePx = 1.5.dp.toPx()
                    val lowDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    val scrubDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val curveStroke = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val areaBrush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.26f),
                            lineColor.copy(alpha = 0.02f)
                        ),
                        startY = 0f,
                        endY = h
                    )
                    val haloRadius = 11.dp.toPx()
                    val activeDotRadius = 5.dp.toPx()
                    val normalDotRadius = 3.dp.toPx()
                    val strokePath = Path()
                    val fillPath = Path()

                    onDrawBehind {
                        if (w <= 0f || h <= 0f || coords.isEmpty()) return@onDrawBehind

                        for (i in 0..3) {
                            val y = h * (i / 3f)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = gridStrokePx
                            )
                        }

                        drawLine(
                            color = lowLineColor.copy(alpha = 0.7f),
                            start = Offset(0f, minLineY),
                            end = Offset(w, minLineY),
                            strokeWidth = lowStrokePx,
                            pathEffect = lowDash
                        )

                        val visibleCount = ((coords.size - 1) * drawProgress.value).coerceAtLeast(0f)
                        val maxIdx = visibleCount.toInt().coerceIn(0, coords.lastIndex)

                        strokePath.reset()
                        fillPath.reset()
                        strokePath.moveTo(coords[0].x, coords[0].y)
                        fillPath.moveTo(coords[0].x, h)
                        fillPath.lineTo(coords[0].x, coords[0].y)

                        for (i in 0 until maxIdx) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val controlX = (p0.x + p1.x) / 2f
                            strokePath.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                            fillPath.cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                        }

                        val lastCoord = coords[maxIdx]
                        fillPath.lineTo(lastCoord.x, h)
                        fillPath.close()

                        drawPath(path = fillPath, brush = areaBrush)
                        drawPath(path = strokePath, color = lineColor, style = curveStroke)

                        coords.forEachIndexed { idx, offset ->
                            if (idx <= maxIdx) {
                                drawCircle(
                                    color = lineColor.copy(alpha = 0.68f),
                                    radius = normalDotRadius,
                                    center = offset
                                )
                            }
                        }

                        // Smoothly interpolated scrubber cursor + luminous halo
                        if (maxIdx > 0) {
                            val clampedCursor = animatedCursorIndexState.value.coerceIn(0f, maxIdx.toFloat())
                            val lowerIdx = floor(clampedCursor).toInt().coerceIn(0, coords.lastIndex)
                            val upperIdx = (lowerIdx + 1).coerceAtMost(coords.lastIndex)
                            val frac = (clampedCursor - lowerIdx).coerceIn(0f, 1f)
                            val pLower = coords[lowerIdx]
                            val pUpper = coords[upperIdx]
                            val cursorOffset = Offset(
                                x = pLower.x + (pUpper.x - pLower.x) * frac,
                                y = pLower.y + (pUpper.y - pLower.y) * frac
                            )
                            drawLine(
                                color = lineColor.copy(alpha = 0.45f),
                                start = Offset(cursorOffset.x, 0f),
                                end = Offset(cursorOffset.x, h),
                                strokeWidth = lowStrokePx,
                                pathEffect = scrubDash
                            )
                            drawCircle(
                                color = lineColor.copy(alpha = 0.24f),
                                radius = haloRadius,
                                center = cursorOffset
                            )
                            drawCircle(
                                color = lineColor,
                                radius = activeDotRadius,
                                center = cursorOffset
                            )
                            drawCircle(
                                color = Color.White,
                                radius = activeDotRadius * 0.44f,
                                center = cursorOffset
                            )
                        }
                    }
                }
        )

        // Caption hint
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Toque ou arraste no gráfico para inspecionar datas",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${sorted.size} registros",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Animated Conversion Funnel graphic for the Advanced Analytics Dashboard.
 * Visualizes Clicks -> Orders/Cart -> Confirmed Conversions with animated Canvas progress bars.
 */
@Composable
fun ConversionFunnelCanvas(
    funnel: ConversionFunnelData,
    modifier: Modifier = Modifier
) {
    val progress = remember(funnel) { Animatable(0f) }
    LaunchedEffect(funnel) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = LumeMotionTokens.expressiveSpatial()
        )
    }

    val maxCount = maxOf(funnel.totalClicks, funnel.totalOrders, funnel.totalConversions, 1).toFloat()
    val stages = listOf(
        Triple("Cliques em Ofertas", funnel.totalClicks, MaterialTheme.colorScheme.primary),
        Triple("Pedidos & Intenções", funnel.totalOrders, MaterialTheme.colorScheme.secondary),
        Triple("Conversões Confirmadas", funnel.totalConversions, MaterialTheme.colorScheme.tertiary)
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        stages.forEachIndexed { index, (label, count, color) ->
            val targetRatio = (count / maxCount).coerceIn(0.06f, 1f)
            val pctText = if (index == 0) {
                "100%"
            } else {
                val base = funnel.totalClicks.coerceAtLeast(1)
                String.format(Locale.US, "%.1f%%", (count * 100.0 / base))
            }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "$count ($pctText)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .drawWithCache {
                            val corner = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                            val minWidth = 10.dp.toPx()
                            val fillBrush = Brush.horizontalGradient(
                                colors = listOf(color.copy(alpha = 0.78f), color)
                            )
                            onDrawBehind {
                                drawRoundRect(
                                    color = trackColor,
                                    size = Size(size.width, size.height),
                                    cornerRadius = corner
                                )
                                val ratio = (targetRatio * progress.value).coerceIn(0f, 1f)
                                drawRoundRect(
                                    brush = fillBrush,
                                    size = Size((size.width * ratio).coerceAtLeast(minWidth), size.height),
                                    cornerRadius = corner
                                )
                            }
                        }
                )
            }
        }
    }
}

/**
 * Custom shimmer skeleton card shown while the offer feed is loading from Room/Firestore.
 * Uses GPU-cached linearGradient + Canvas translation (zero per-frame Brush allocations).
 */
@Composable
fun ShimmerOfferPlaceholder(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "lume_shimmer")
    val shimmerProgressState = infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_progress"
    )

    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerLowest
    val shimmerDrawModifier = Modifier.drawWithCache {
        val bandWidth = (size.width * 0.68f).coerceAtLeast(180f)
        val cachedBrush = Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(0f, 0f),
            end = Offset(bandWidth, size.height.coerceAtLeast(120f) * 0.65f)
        )
        onDrawBehind {
            drawRect(color = base)
            val translateX = shimmerProgressState.value * (size.width + bandWidth) - bandWidth
            translate(left = translateX) {
                drawRect(brush = cachedBrush)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .then(shimmerDrawModifier)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(shimmerDrawModifier)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(shimmerDrawModifier)
            )
        }
    }
}

/**
 * GPU-only staggered entrance animation wrapper for smooth 60–120 FPS feed scrolling.
 * Reads animation progress strictly inside `graphicsLayer` (ZERO recompositions of card content).
 */
@Composable
fun StaggeredSpringReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reveal = remember { Animatable(if (index >= 5) 0.65f else 0f) }
    LaunchedEffect(Unit) {
        if (index < 5) {
            val delayMs = index * 24L
            if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = 460f
                )
            )
        } else {
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 120)
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            val p = reveal.value
            alpha = p
            val s = 0.97f + (0.03f * p)
            scaleX = s
            scaleY = s
            translationY = (1f - p) * 16f
        }
    ) {
        content()
    }
}
