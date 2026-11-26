package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.LumeMotionTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters
import com.example.viewmodel.CategoryMetricBreakdown
import com.example.viewmodel.DailySeriesPoint
import com.example.viewmodel.PlatformMetricBreakdown
import kotlin.math.max
import kotlin.math.roundToInt

private fun buildSmoothSplinePath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    for (i in 0 until points.lastIndex) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val midX = (p0.x + p1.x) / 2f
        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }
    return path
}

@Composable
fun DailyPerformanceChart(
    series: List<DailySeriesPoint>,
    modifier: Modifier = Modifier
) {
    val clickColor = MaterialTheme.colorScheme.primary
    val conversionColor = MaterialTheme.colorScheme.secondary
    val movingAvgColor = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    var selectedIndex by remember(series) {
        mutableIntStateOf(if (series.isNotEmpty()) series.lastIndex else -1)
    }
    val revealProgress = remember(series) { Animatable(0f) }
    LaunchedEffect(series) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(1f, animationSpec = LumeMotionTokens.slowSpatial())
    }

    val inspectedPoint = series.getOrNull(selectedIndex)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evolução de Cliques & Conversões",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Toque ou arraste no gráfico para inspecionar cada dia",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendChip(color = clickColor, label = "Cliques")
                LegendChip(color = conversionColor, label = "Conversões")
                LegendChip(color = movingAvgColor, label = "Média C++")
            }

            AnimatedVisibility(
                visible = inspectedPoint != null && series.any { it.clicks > 0 || it.conversions > 0 },
                enter = fadeIn(LumeMotionTokens.gentleEffects()),
                exit = fadeOut(LumeMotionTokens.gentleEffects())
            ) {
                inspectedPoint?.let { pt ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, clickColor.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "DIA ${pt.dayLabel.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = clickColor
                            )
                            Text(
                                text = "${pt.clicks} cl • ${pt.conversions} conv • MA ${String.format("%.1f", pt.movingAverage)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (series.isEmpty() || series.all { it.clicks == 0 && it.conversions == 0 }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Clique em ofertas ou registre pedidos para visualizar a curva interativa diária.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .pointerInput(series) {
                            detectTapGestures { offset ->
                                if (series.size > 1 && size.width > 0) {
                                    val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    selectedIndex = (ratio * series.lastIndex).roundToInt().coerceIn(0, series.lastIndex)
                                }
                            }
                        }
                        .pointerInput(series) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                if (series.size > 1 && size.width > 0) {
                                    val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    selectedIndex = (ratio * series.lastIndex).roundToInt().coerceIn(0, series.lastIndex)
                                }
                            }
                        }
                ) {
                    val anim = revealProgress.value.coerceIn(0.05f, 1f)
                    val maxVal = max(
                        1f,
                        series.maxOf { max(it.clicks.toFloat(), max(it.conversions.toFloat(), it.movingAverage.toFloat())) }
                    )
                    val topPad = 16f
                    val bottomPad = 14f
                    val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val stepX = if (series.size > 1) size.width / (series.size - 1).toFloat() else size.width

                    // Horizontal guide lines
                    for (i in 0..3) {
                        val y = topPad + (chartHeight / 3f) * i
                        drawLine(
                            color = gridColor.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val clickPoints = series.mapIndexed { idx, pt ->
                        Offset(
                            x = idx * stepX,
                            y = topPad + chartHeight - (pt.clicks / maxVal) * chartHeight * anim
                        )
                    }
                    val convPoints = series.mapIndexed { idx, pt ->
                        Offset(
                            x = idx * stepX,
                            y = topPad + chartHeight - (pt.conversions / maxVal) * chartHeight * anim
                        )
                    }
                    val maPoints = series.mapIndexed { idx, pt ->
                        Offset(
                            x = idx * stepX,
                            y = topPad + chartHeight - (pt.movingAverage.toFloat() / maxVal) * chartHeight * anim
                        )
                    }

                    // Smooth spline area under clicks
                    val clickSpline = buildSmoothSplinePath(clickPoints)
                    val areaPath = Path().apply {
                        addPath(clickSpline)
                        lineTo(clickPoints.last().x, topPad + chartHeight)
                        lineTo(clickPoints.first().x, topPad + chartHeight)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(clickColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = topPad,
                            endY = topPad + chartHeight
                        )
                    )

                    // Clicks Bezier curve
                    drawPath(
                        path = clickSpline,
                        color = clickColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Conversions Bezier curve
                    drawPath(
                        path = buildSmoothSplinePath(convPoints),
                        color = conversionColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Moving average dashed Bezier curve
                    drawPath(
                        path = buildSmoothSplinePath(maPoints),
                        color = movingAvgColor.copy(alpha = 0.65f),
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    )

                    // Vertical scrubber line & glowing marker at selected day
                    if (selectedIndex in clickPoints.indices) {
                        val selClick = clickPoints[selectedIndex]
                        val selConv = convPoints[selectedIndex]
                        drawLine(
                            color = clickColor.copy(alpha = 0.55f),
                            start = Offset(selClick.x, topPad),
                            end = Offset(selClick.x, topPad + chartHeight),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawCircle(color = clickColor.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = selClick)
                        drawCircle(color = surfaceColor, radius = 6.dp.toPx(), center = selClick)
                        drawCircle(color = clickColor, radius = 4.dp.toPx(), center = selClick)

                        drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = selConv)
                        drawCircle(color = conversionColor, radius = 3.2.dp.toPx(), center = selConv)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = series.first().dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (series.size >= 3) {
                        Text(
                            text = series[series.size / 2].dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = series.last().dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PlatformBreakdownChart(
    items: List<PlatformMetricBreakdown>,
    modifier: Modifier = Modifier
) {
    val maxScore = max(1, items.maxOfOrNull { it.clicks + it.conversions } ?: 1)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Desempenho por Plataforma",
                style = MaterialTheme.typography.titleMedium
            )
            items.forEach { entry ->
                val targetRatio = if (entry.clicks + entry.conversions == 0) 0f
                else ((entry.clicks + entry.conversions).toFloat() / maxScore.toFloat()).coerceIn(0.06f, 1f)
                val animatedRatio by animateFloatAsState(
                    targetValue = targetRatio,
                    animationSpec = LumeMotionTokens.defaultSpatial(),
                    label = "platformBar_${entry.platform.name}"
                )
                val barColor = platformAccentColor(entry.platform)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.platform.displayName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${entry.clicks} cliques • ${entry.conversions} conv. • ${Formatters.formatBrl(entry.commission)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedRatio)
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryPerformanceChart(
    items: List<CategoryMetricBreakdown>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Conversão por Categoria",
                style = MaterialTheme.typography.titleMedium
            )
            if (items.isEmpty()) {
                Text(
                    text = "Sem interações registradas nas categorias no período selecionado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val total = max(1, items.sumOf { it.clicks + it.conversions })
                items.forEach { cat ->
                    val targetShare = ((cat.clicks + cat.conversions).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val animatedShare by animateFloatAsState(
                        targetValue = targetShare,
                        animationSpec = LumeMotionTokens.defaultSpatial(),
                        label = "catBar_${cat.category}"
                    )
                    val convRate = if (cat.clicks > 0) (cat.conversions.toDouble() / cat.clicks.toDouble()) * 100.0 else 0.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.category,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedShare)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Text(
                            text = "${cat.clicks} cl • ${Formatters.formatPercent(convRate)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
