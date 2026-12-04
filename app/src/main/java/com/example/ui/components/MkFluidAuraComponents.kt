package com.example.ui.components

import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.graphics.SweepGradient as AndroidSweepGradient
import android.os.Build
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription as semanticsContentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.rememberReducedMotionEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared chromatic palette matching the signature High-Definition MK Intelligence Aura.
 */
object MkAuraPalette {
    val Sapphire: Color = Color(0xFF2563EB)
    val Cyan: Color = Color(0xFF06B6D4)
    val Violet: Color = Color(0xFF7C3AED)
    val Emerald: Color = Color(0xFF10B981)
    val CrystalWhite: Color = Color(0xFFE0F7FF)
}

@Immutable
data class MkAuraLobePoint(
    val x: Float,
    val y: Float,
    val radiusScale: Float,
    val alpha: Float
)

@Immutable
data class MkAuraWavePoint(
    val x: Float,
    val y: Float
)

/**
 * Pure orbital math for the 5 chromatic lobes used in ambient card backdrops and tests.
 * Deterministic under [reducedMotion] so unit tests and accessibility settings behave predictably.
 */
fun computeMkAuraLobePoints(
    orbitAngleRad: Float,
    counterOrbitRad: Float,
    width: Float,
    height: Float,
    orbitRadiusFraction: Float = 0.16f,
    reducedMotion: Boolean = false
): List<MkAuraLobePoint> {
    val cx = width / 2f
    val cy = height / 2f
    val minDim = minOf(width, height).coerceAtLeast(1f)
    val orbitR = minDim * orbitRadiusFraction
    val primaryAngle = if (reducedMotion) 0.55f else orbitAngleRad
    val secondaryAngle = if (reducedMotion) 2.25f else counterOrbitRad

    return listOf(
        MkAuraLobePoint(
            x = cx + cos(primaryAngle) * orbitR,
            y = cy + sin(primaryAngle) * orbitR,
            radiusScale = 1.45f,
            alpha = 0.90f
        ),
        MkAuraLobePoint(
            x = cx + cos(primaryAngle + 2.09f) * orbitR,
            y = cy + sin(primaryAngle + 2.09f) * orbitR,
            radiusScale = 1.38f,
            alpha = 0.88f
        ),
        MkAuraLobePoint(
            x = cx + cos(primaryAngle + 4.18f) * orbitR,
            y = cy + sin(primaryAngle + 4.18f) * orbitR,
            radiusScale = 1.40f,
            alpha = 0.82f
        ),
        MkAuraLobePoint(
            x = cx + cos(secondaryAngle) * (orbitR * 0.85f),
            y = cy + sin(secondaryAngle) * (orbitR * 0.85f),
            radiusScale = 1.25f,
            alpha = 0.75f
        ),
        MkAuraLobePoint(
            x = cx + cos(secondaryAngle + 3.14f) * (orbitR * 0.75f),
            y = cy + sin(secondaryAngle + 3.14f) * (orbitR * 0.75f),
            radiusScale = 1.15f,
            alpha = 0.65f
        )
    )
}

/**
 * Pure polar harmonic wave generator producing razor-sharp closed organic fluid contours
 * for the High-Definition MK Intelligence Aura (zero blur muddiness, zero rigid circle).
 */
fun computeMkAuraWavePoints(
    centerX: Float,
    centerY: Float,
    baseRadius: Float,
    primaryPhaseRad: Float,
    secondaryPhaseRad: Float,
    primaryHarmonic: Int = 3,
    secondaryHarmonic: Int = 5,
    primaryAmplitude: Float = 0.14f,
    secondaryAmplitude: Float = 0.065f,
    sampleCount: Int = 36,
    reducedMotion: Boolean = false
): List<MkAuraWavePoint> {
    val count = sampleCount.coerceAtLeast(12)
    val p1 = if (reducedMotion) 0.45f else primaryPhaseRad
    val p2 = if (reducedMotion) 1.65f else secondaryPhaseRad
    val safeRadius = baseRadius.coerceAtLeast(1f)
    val twoPi = (2.0 * PI).toFloat()

    return List(count) { idx ->
        val theta = (idx.toFloat() / count.toFloat()) * twoPi
        val waveMod = 1f +
            primaryAmplitude * sin(primaryHarmonic * theta + p1) +
            secondaryAmplitude * cos(secondaryHarmonic * theta - p2)
        val r = safeRadius * waveMod
        MkAuraWavePoint(
            x = centerX + cos(theta) * r,
            y = centerY + sin(theta) * r
        )
    }
}

private fun buildSmoothClosedWavePath(points: List<MkAuraWavePoint>): Path {
    val path = Path()
    if (points.size < 3) return path
    val n = points.size
    val firstMidX = (points[n - 1].x + points[0].x) * 0.5f
    val firstMidY = (points[n - 1].y + points[0].y) * 0.5f
    path.moveTo(firstMidX, firstMidY)
    for (i in 0 until n) {
        val current = points[i]
        val next = points[(i + 1) % n]
        val midX = (current.x + next.x) * 0.5f
        val midY = (current.y + next.y) * 0.5f
        path.quadraticTo(current.x, current.y, midX, midY)
    }
    path.close()
    return path
}

private fun DrawScope.drawCrystallineWaveLayer(
    points: List<MkAuraWavePoint>,
    fillBrush: Brush,
    rimBrush: Brush,
    rimStrokeWidthPx: Float,
    sheenBrush: Brush? = null
) {
    val wavePath = buildSmoothClosedWavePath(points)
    drawPath(path = wavePath, brush = fillBrush)
    if (sheenBrush != null) {
        drawPath(path = wavePath, brush = sheenBrush)
    }
    drawPath(
        path = wavePath,
        brush = rimBrush,
        style = Stroke(
            width = rimStrokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

/**
 * High-Definition "Aura do MK Inteligente":
 * Crisp crystalline fluid light waves rendered via smooth polar-harmonic Bezier ribbons
 * with luminous translucent fills and razor-sharp specular highlight edges — zero blur muddiness,
 * zero stars, and zero rigid circular border.
 */
@Composable
fun MkFluidAuraOrb(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    active: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    showPulseWaves: Boolean = true,
    contentDescription: String? = "MK Intelligence pensando"
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val animate = active && !reducedMotion

    val primaryPhaseState: State<Float>
    val secondaryPhaseState: State<Float>
    val breatheScaleState: State<Float>
    val shimmerPhaseState: State<Float>

    if (animate) {
        val transition = rememberInfiniteTransition(label = "mk_hd_crystalline_aura")
        primaryPhaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (showPulseWaves) 3_800 else 5_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_aura_wave_primary"
        )
        secondaryPhaseState = transition.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (showPulseWaves) 5_200 else 7_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_aura_wave_secondary"
        )
        breatheScaleState = transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_300, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mk_aura_breathe"
        )
        shimmerPhaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_aura_shimmer"
        )
    } else {
        primaryPhaseState = remember { mutableFloatStateOf(0.45f) }
        secondaryPhaseState = remember { mutableFloatStateOf(1.65f) }
        breatheScaleState = remember { mutableFloatStateOf(1.0f) }
        shimmerPhaseState = remember { mutableFloatStateOf(0.95f) }
    }

    val intensity = if (active) 1.0f else 0.72f
    val dynamicAmpScale = if (showPulseWaves && active) 1.12f else 0.88f

    val accessibilityModifier = if (!contentDescription.isNullOrBlank()) {
        Modifier.semantics { semanticsContentDescription = contentDescription }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(accessibilityModifier)
            .testTag("mk_fluid_aura_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val minDim = minOf(w, h).coerceAtLeast(1f)
            val breathe = breatheScaleState.value
            val p1 = primaryPhaseState.value
            val p2 = secondaryPhaseState.value
            val shimmer = shimmerPhaseState.value

            // Crisp delicate ambient sheen (tight falloff, zero muddy fog)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MkAuraPalette.Cyan.copy(alpha = 0.22f * intensity),
                        MkAuraPalette.Sapphire.copy(alpha = 0.10f * intensity),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minDim * 0.50f * breathe
                ),
                radius = minDim * 0.50f * breathe,
                center = Offset(cx, cy)
            )

            val outerStrokePx = (minDim * 0.032f).coerceIn(1.1.dp.toPx(), 2.2.dp.toPx())
            val innerStrokePx = (minDim * 0.026f).coerceIn(0.95.dp.toPx(), 1.8.dp.toPx())

            // Layer 1: Outer Sapphire-Violet fluid wave ribbon
            val wave1 = computeMkAuraWavePoints(
                centerX = cx,
                centerY = cy,
                baseRadius = minDim * 0.37f * breathe,
                primaryPhaseRad = p1,
                secondaryPhaseRad = p2,
                primaryHarmonic = 3,
                secondaryHarmonic = 5,
                primaryAmplitude = 0.135f * dynamicAmpScale,
                secondaryAmplitude = 0.055f * dynamicAmpScale,
                sampleCount = 40,
                reducedMotion = !animate
            )
            drawCrystallineWaveLayer(
                points = wave1,
                fillBrush = Brush.linearGradient(
                    colors = listOf(
                        MkAuraPalette.Sapphire.copy(alpha = 0.30f * intensity),
                        MkAuraPalette.Violet.copy(alpha = 0.26f * intensity),
                        MkAuraPalette.Cyan.copy(alpha = 0.20f * intensity)
                    ),
                    start = Offset(cx + cos(p1) * minDim * 0.42f, cy + sin(p1) * minDim * 0.42f),
                    end = Offset(cx - cos(p1) * minDim * 0.42f, cy - sin(p1) * minDim * 0.42f)
                ),
                rimBrush = Brush.sweepGradient(
                    colors = listOf(
                        MkAuraPalette.Cyan.copy(alpha = 0.92f * intensity),
                        MkAuraPalette.Sapphire.copy(alpha = 0.72f * intensity),
                        MkAuraPalette.Violet.copy(alpha = 0.88f * intensity),
                        MkAuraPalette.CrystalWhite.copy(alpha = 0.95f * intensity),
                        MkAuraPalette.Cyan.copy(alpha = 0.92f * intensity)
                    ),
                    center = Offset(cx, cy)
                ),
                rimStrokeWidthPx = outerStrokePx
            )

            // Layer 2: Counter-rotating Cyan-Emerald crystalline wave ribbon
            val wave2 = computeMkAuraWavePoints(
                centerX = cx,
                centerY = cy,
                baseRadius = minDim * 0.32f * (2.0f - breathe),
                primaryPhaseRad = p2 + 1.15f,
                secondaryPhaseRad = p1 + 0.75f,
                primaryHarmonic = 4,
                secondaryHarmonic = 3,
                primaryAmplitude = 0.125f * dynamicAmpScale,
                secondaryAmplitude = 0.06f * dynamicAmpScale,
                sampleCount = 40,
                reducedMotion = !animate
            )
            drawCrystallineWaveLayer(
                points = wave2,
                fillBrush = Brush.linearGradient(
                    colors = listOf(
                        MkAuraPalette.Cyan.copy(alpha = 0.36f * intensity),
                        MkAuraPalette.Emerald.copy(alpha = 0.24f * intensity),
                        accentColor.copy(alpha = 0.30f * intensity)
                    ),
                    start = Offset(cx + cos(p2) * minDim * 0.36f, cy - sin(p2) * minDim * 0.36f),
                    end = Offset(cx - cos(p2) * minDim * 0.36f, cy + sin(p2) * minDim * 0.36f)
                ),
                rimBrush = Brush.linearGradient(
                    colors = listOf(
                        MkAuraPalette.CrystalWhite.copy(alpha = 0.92f * intensity),
                        MkAuraPalette.Cyan.copy(alpha = 0.85f * intensity),
                        MkAuraPalette.Emerald.copy(alpha = 0.75f * intensity),
                        MkAuraPalette.Sapphire.copy(alpha = 0.80f * intensity)
                    ),
                    start = Offset(cx + cos(shimmer) * minDim * 0.35f, cy + sin(shimmer) * minDim * 0.35f),
                    end = Offset(cx - cos(shimmer) * minDim * 0.35f, cy - sin(shimmer) * minDim * 0.35f)
                ),
                rimStrokeWidthPx = innerStrokePx
            )

            // Layer 3: Inner prismatic crystal core wave with crisp specular crest
            val wave3 = computeMkAuraWavePoints(
                centerX = cx + cos(shimmer) * minDim * 0.03f,
                centerY = cy + sin(shimmer) * minDim * 0.03f,
                baseRadius = minDim * 0.22f * breathe,
                primaryPhaseRad = p1 * 1.35f + 2.1f,
                secondaryPhaseRad = p2 + 2.4f,
                primaryHarmonic = 3,
                secondaryHarmonic = 4,
                primaryAmplitude = 0.15f * dynamicAmpScale,
                secondaryAmplitude = 0.06f * dynamicAmpScale,
                sampleCount = 32,
                reducedMotion = !animate
            )
            val specularOrigin = Offset(
                x = cx + cos(shimmer) * minDim * 0.11f,
                y = cy + sin(shimmer) * minDim * 0.11f
            )
            drawCrystallineWaveLayer(
                points = wave3,
                fillBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.88f * intensity),
                        MkAuraPalette.CrystalWhite.copy(alpha = 0.68f * intensity),
                        MkAuraPalette.Cyan.copy(alpha = 0.42f * intensity),
                        MkAuraPalette.Violet.copy(alpha = 0.22f * intensity)
                    ),
                    center = specularOrigin,
                    radius = minDim * 0.26f
                ),
                rimBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.96f * intensity),
                        MkAuraPalette.Cyan.copy(alpha = 0.78f * intensity),
                        MkAuraPalette.Violet.copy(alpha = 0.65f * intensity)
                    ),
                    start = Offset(cx - minDim * 0.22f, cy - minDim * 0.22f),
                    end = Offset(cx + minDim * 0.22f, cy + minDim * 0.22f)
                ),
                rimStrokeWidthPx = (innerStrokePx * 0.85f).coerceAtLeast(0.85.dp.toPx())
            )
        }
    }
}

/**
 * Soft multi-lobe GPU-blurred ambient aura backdrop designed to sit behind the live Thinking card
 * or executive glass hero cards without causing recompositions.
 */
@Composable
fun MkAuraCardBackdrop(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    intensity: Float = 0.28f
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val animate = active && !reducedMotion

    val orbitState: State<Float>
    val counterState: State<Float>
    val breathState: State<Float>

    if (animate) {
        val transition = rememberInfiniteTransition(label = "mk_aura_card_backdrop")
        orbitState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "backdrop_orbit"
        )
        counterState = transition.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "backdrop_counter"
        )
        breathState = transition.animateFloat(
            initialValue = 0.90f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_600, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "backdrop_breath"
        )
    } else {
        orbitState = remember { mutableFloatStateOf(0.55f) }
        counterState = remember { mutableFloatStateOf(2.25f) }
        breathState = remember { mutableFloatStateOf(1.0f) }
    }

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(blurModifier)
            .drawWithCache {
                val baseRadius = size.maxDimension * 0.44f
                val sapphireBrush = Brush.radialGradient(
                    colors = listOf(MkAuraPalette.Sapphire.copy(alpha = intensity), Color.Transparent),
                    center = Offset.Zero,
                    radius = baseRadius
                )
                val cyanBrush = Brush.radialGradient(
                    colors = listOf(MkAuraPalette.Cyan.copy(alpha = intensity * 0.92f), Color.Transparent),
                    center = Offset.Zero,
                    radius = baseRadius * 0.94f
                )
                val violetBrush = Brush.radialGradient(
                    colors = listOf(MkAuraPalette.Violet.copy(alpha = intensity * 0.88f), Color.Transparent),
                    center = Offset.Zero,
                    radius = baseRadius * 0.96f
                )
                val emeraldBrush = Brush.radialGradient(
                    colors = listOf(MkAuraPalette.Emerald.copy(alpha = intensity * 0.72f), Color.Transparent),
                    center = Offset.Zero,
                    radius = baseRadius * 0.84f
                )
                val accentBrush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = intensity * 0.78f), Color.Transparent),
                    center = Offset.Zero,
                    radius = baseRadius * 0.88f
                )

                onDrawBehind {
                    val pts = computeMkAuraLobePoints(
                        orbitAngleRad = orbitState.value,
                        counterOrbitRad = counterState.value,
                        width = size.width,
                        height = size.height,
                        orbitRadiusFraction = 0.34f,
                        reducedMotion = !animate
                    )
                    val breath = breathState.value
                    val brushes = listOf(sapphireBrush, cyanBrush, violetBrush, accentBrush, emeraldBrush)
                    val radii = listOf(
                        baseRadius,
                        baseRadius * 0.94f,
                        baseRadius * 0.96f,
                        baseRadius * 0.88f,
                        baseRadius * 0.84f
                    )
                    pts.forEachIndexed { index, pt ->
                        withTransform({
                            translate(left = pt.x, top = pt.y)
                            scale(scaleX = breath, scaleY = breath, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = brushes[index], radius = radii[index], center = Offset.Zero)
                        }
                    }
                }
            }
    )
}

/**
 * Pure helper computing the normalized [0f, 360f) shader rotation angle for the luminous card
 * border while keeping the rounded-rectangle geometry 100% stationary.
 */
fun computeMkAuraSweepDegrees(rawAngleDeg: Float, reducedMotion: Boolean): Float {
    if (reducedMotion || !rawAngleDeg.isFinite()) return 32f
    val normalized = rawAngleDeg % 360f
    return if (normalized < 0f) normalized + 360f else normalized
}

/**
 * Draws a luminous chromatic sweep border while [active] is true (e.g. during Thinking Mode
 * or live streaming response), smoothly settling into a calm editorial glass rim when inactive.
 *
 * Rotates ONLY the [AndroidSweepGradient] shader matrix around the card center so the rounded
 * rectangle outline remains 100% stationary at every aspect ratio (zero rotating-square artifact).
 */
fun Modifier.mkAuraLuminanceBorder(
    active: Boolean,
    cornerRadius: Dp = 20.dp,
    accentColor: Color = MkAuraPalette.Sapphire,
    activeStrokeWidth: Dp = 1.6.dp,
    calmStrokeWidth: Dp = 1.dp
): Modifier = composed {
    val reducedMotion = rememberReducedMotionEnabled()
    val glowAlphaState = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "mk_aura_border_alpha"
    )
    val shouldRotate = active && !reducedMotion
    val angleState: State<Float> = if (shouldRotate) {
        val transition = rememberInfiniteTransition(label = "mk_aura_border_sweep")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_aura_border_angle"
        )
    } else {
        remember { mutableFloatStateOf(32f) }
    }

    val calmRimTop = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val calmRimBottom = accentColor.copy(alpha = 0.22f)

    this.drawWithCache {
        val radiusPx = cornerRadius.toPx()
        val corner = CornerRadius(radiusPx, radiusPx)
        val calmStrokePx = calmStrokeWidth.toPx()
        val activeStrokePx = activeStrokeWidth.toPx()
        val calmStroke = Stroke(width = calmStrokePx)
        val calmBrush = Brush.linearGradient(
            colors = listOf(
                calmRimTop,
                accentColor.copy(alpha = 0.26f),
                calmRimBottom
            )
        )

        val cx = size.width / 2f
        val cy = size.height / 2f
        val insetActive = activeStrokePx / 2f
        val activeRect = AndroidRectF(
            insetActive,
            insetActive,
            (size.width - insetActive).coerceAtLeast(insetActive),
            (size.height - insetActive).coerceAtLeast(insetActive)
        )
        val sweepColors = intArrayOf(
            MkAuraPalette.Sapphire.toArgb(),
            MkAuraPalette.Cyan.toArgb(),
            MkAuraPalette.Violet.toArgb(),
            MkAuraPalette.Emerald.toArgb(),
            accentColor.toArgb(),
            MkAuraPalette.Sapphire.toArgb()
        )
        val sweepShader = AndroidSweepGradient(cx, cy, sweepColors, null)
        val shaderMatrix = AndroidMatrix()
        val activePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            style = AndroidPaint.Style.STROKE
            strokeWidth = activeStrokePx
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
            shader = sweepShader
        }

        onDrawWithContent {
            drawContent()
            if (size.width > calmStrokePx && size.height > calmStrokePx) {
                val insetCalm = calmStrokePx / 2f
                drawRoundRect(
                    brush = calmBrush,
                    topLeft = Offset(insetCalm, insetCalm),
                    size = Size(size.width - calmStrokePx, size.height - calmStrokePx),
                    cornerRadius = corner,
                    style = calmStroke
                )
            }
            val glowAlpha = glowAlphaState.value
            if (glowAlpha > 0.01f && size.width > activeStrokePx && size.height > activeStrokePx) {
                val sweepDeg = computeMkAuraSweepDegrees(angleState.value, reducedMotion)
                shaderMatrix.setRotate(sweepDeg, cx, cy)
                sweepShader.setLocalMatrix(shaderMatrix)
                // Reassigning the cached shader reference guarantees HWUI refreshes the matrix on all APIs.
                activePaint.shader = sweepShader
                activePaint.alpha = (glowAlpha.coerceIn(0f, 1f) * 255f).toInt()
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    activeRect,
                    radiusPx,
                    radiusPx,
                    activePaint
                )
            }
        }
    }
}
