package com.example.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated radial efficiency gauge powered by Compose Graphics + Canvas (`SweepGradient` arc).
 */
@Composable
fun EfficiencyRadialGauge(
    score: Float,
    conversionRateLabel: String,
    engineLabel: String,
    scoreTextStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    val clamped = score.coerceIn(0f, 100f)
    val animatedProgressState = animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = LumeMotionTokens.expressiveSpatial(),
        label = "efficiencyGaugeProgress"
    )
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.outline

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ÍNDICE DE EFICIÊNCIA C++",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Box(
                modifier = Modifier.size(184.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val strokeWidth = 14.dp.toPx()
                            val inset = strokeWidth / 2f + 10.dp.toPx()
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            val topLeft = Offset(inset, inset)
                            val startAngle = 150f
                            val maxSweep = 240f
                            val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            val sweepBrush = Brush.sweepGradient(
                                colors = listOf(tertiary, primary, secondary, primary)
                            )
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val outerRadius = size.minDimension / 2f - 2.dp.toPx()
                            val innerTickRadius = outerRadius - 5.dp.toPx()
                            val tickStroke = 1.5.dp.toPx()
                            val ticks = (0..12).map { i ->
                                val rad = (startAngle + (maxSweep / 12f) * i) * PI / 180.0
                                val start = Offset(
                                    center.x + (cos(rad) * innerTickRadius).toFloat(),
                                    center.y + (sin(rad) * innerTickRadius).toFloat()
                                )
                                val end = Offset(
                                    center.x + (cos(rad) * outerRadius).toFloat(),
                                    center.y + (sin(rad) * outerRadius).toFloat()
                                )
                                start to end
                            }
                            val arcRadius = arcSize.width / 2f
                            val haloR = 11.dp.toPx()
                            val outerTipR = 7.dp.toPx()
                            val innerTipR = 3.dp.toPx()

                            onDrawBehind {
                                drawArc(
                                    color = track,
                                    startAngle = startAngle,
                                    sweepAngle = maxSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = strokeStyle
                                )
                                ticks.forEach { (start, end) ->
                                    drawLine(
                                        color = tickColor.copy(alpha = 0.7f),
                                        start = start,
                                        end = end,
                                        strokeWidth = tickStroke,
                                        cap = StrokeCap.Round
                                    )
                                }
                                val sweep = (maxSweep * animatedProgressState.value).coerceIn(4f, maxSweep)
                                drawArc(
                                    brush = sweepBrush,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = strokeStyle
                                )
                                val tipRad = (startAngle + sweep) * PI / 180.0
                                val tipOffset = Offset(
                                    center.x + (cos(tipRad) * arcRadius).toFloat(),
                                    center.y + (sin(tipRad) * arcRadius).toFloat()
                                )
                                drawCircle(
                                    color = primary.copy(alpha = 0.24f),
                                    radius = haloR,
                                    center = tipOffset
                                )
                                drawCircle(
                                    color = primary,
                                    radius = outerTipR,
                                    center = tipOffset
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = innerTipR,
                                    center = tipOffset
                                )
                            }
                        }
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RollingNumericText(
                        text = "${clamped.toInt()}",
                        style = scoreTextStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "de 100 pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Conv. $conversionRateLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                text = engineLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Custom Canvas deal-heat & urgency gauge rendered inside the Offer Detail Pane.
 */
@Composable
fun OfferDealHeatCanvas(
    discountPercent: Int,
    stockCount: Long,
    isFlashDeal: Boolean,
    hotThreshold: Int = 25,
    modifier: Modifier = Modifier
) {
    val urgencyBoost = when {
        stockCount <= 0L -> 0f
        stockCount <= 5L -> 0.25f
        stockCount <= 15L -> 0.14f
        else -> 0.05f
    }
    val flashBoost = if (isFlashDeal) 0.18f else 0f
    val rawHeat = ((discountPercent / 75f) * 0.65f + urgencyBoost + flashBoost).coerceIn(0.08f, 1f)
    val animatedHeatState = animateFloatAsState(
        targetValue = rawHeat,
        animationSpec = LumeMotionTokens.expressiveSpatial(),
        label = "dealHeatMeter"
    )
    val heatLabel = when {
        stockCount <= 0L -> "Estoque esgotado"
        discountPercent >= hotThreshold && isFlashDeal -> "Oportunidade Relâmpago Máxima"
        discountPercent >= hotThreshold -> "Super Desconto Verificado"
        stockCount <= 5L -> "Últimas unidades em estoque"
        else -> "Preço competitivo monitorado"
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TERMÔMETRO DA OFERTA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = heatLabel,
                style = MaterialTheme.typography.labelSmall,
                color = primary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .drawWithCache {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    val heatBrush = Brush.horizontalGradient(listOf(secondary, tertiary, primary))
                    val pipHalo = size.height * 0.56f
                    val pipRadius = size.height * 0.34f
                    onDrawBehind {
                        drawRoundRect(
                            color = track,
                            size = size,
                            cornerRadius = radius
                        )
                        val fillWidth = (size.width * animatedHeatState.value).coerceIn(size.height, size.width.coerceAtLeast(size.height))
                        drawRoundRect(
                            brush = heatBrush,
                            size = Size(fillWidth, size.height),
                            cornerRadius = radius
                        )
                        val pipCenter = Offset(fillWidth - size.height / 2f, size.height / 2f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.28f),
                            radius = pipHalo,
                            center = pipCenter
                        )
                        drawCircle(
                            color = Color.White,
                            radius = pipRadius,
                            center = pipCenter
                        )
                    }
                }
        )
    }
}

/**
 * Compact radial progress ring for live flash-deal countdowns inside the hero banner.
 */
@Composable
fun HeroCountdownArcCanvas(
    progress: Float,
    ringColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = Color.White.copy(alpha = 0.22f),
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0.05f, 1f),
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "heroCountdownArc"
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = 3.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = ringColor,
            startAngle = -90f,
            sweepAngle = 360f * animated,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}
