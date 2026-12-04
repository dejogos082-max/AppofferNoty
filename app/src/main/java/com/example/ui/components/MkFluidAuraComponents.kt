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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.rememberReducedMotionEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared chromatic palette matching the signature 5-second redirect countdown aura.
 */
object MkAuraPalette {
    val Sapphire: Color = Color(0xFF2563EB)
    val Cyan: Color = Color(0xFF06B6D4)
    val Violet: Color = Color(0xFF7C3AED)
    val Emerald: Color = Color(0xFF10B981)
}

@Immutable
data class MkAuraLobePoint(
    val x: Float,
    val y: Float,
    val radiusScale: Float,
    val alpha: Float
)

/**
 * Pure orbital math for the 5 chromatic lobes used in the fluid GPU-blurred aura.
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
 * Reusable 5-lobe GPU-blurred fluid Aura Orb matching the 5-second store redirect countdown aura:
 * - Layer 1: 5 counter-orbiting radial chromatic lobes (Sapphire, Cyan, Violet, Theme Accent, Emerald)
 *   with real GPU `Modifier.blur(..., BlurredEdgeTreatment.Unbounded)` on Android 12+.
 * - Layer 2: Frosted inner glass sphere, rotating liquid specular sheen, expanding pulse wave,
 *   and rotating chromatic sweep gradient ring.
 * - Layer 3: Gently breathing sparkle emblem centered inside the glass core.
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

    val orbitAngleState: State<Float>
    val counterOrbitState: State<Float>
    val breatheScaleState: State<Float>
    val sweepRotationState: State<Float>
    val pulseWaveState: State<Float>

    if (animate) {
        val transition = rememberInfiniteTransition(label = "mk_fluid_aura_orb")
        orbitAngleState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_orb_orbit"
        )
        counterOrbitState = transition.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_orb_counter_orbit"
        )
        breatheScaleState = transition.animateFloat(
            initialValue = 0.90f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mk_orb_breathe"
        )
        sweepRotationState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_orb_sweep"
        )
        pulseWaveState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_900, easing = EaseInOutSine),
                repeatMode = RepeatMode.Restart
            ),
            label = "mk_orb_pulse_wave"
        )
    } else {
        orbitAngleState = remember { mutableFloatStateOf(0.55f) }
        counterOrbitState = remember { mutableFloatStateOf(2.25f) }
        breatheScaleState = remember { mutableFloatStateOf(1.0f) }
        sweepRotationState = remember { mutableFloatStateOf(24f) }
        pulseWaveState = remember { mutableFloatStateOf(0f) }
    }

    val coreSurfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
    val trackRingColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val iconTint = if (active) MkAuraPalette.Sapphire else accentColor.copy(alpha = 0.85f)
    val intensity = if (active) 1.0f else 0.58f

    val blurRadius = (size * 0.22f).coerceIn(4.dp, 20.dp)
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = blurRadius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .testTag("mk_fluid_aura_orb"),
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Fluid multi-lobe aura with real GPU Blur (reads state only in draw phase)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val breathe = breatheScaleState.value
            val baseRadius = this.size.minDimension * 0.31f * breathe
            val points = computeMkAuraLobePoints(
                orbitAngleRad = orbitAngleState.value,
                counterOrbitRad = counterOrbitState.value,
                width = this.size.width,
                height = this.size.height,
                orbitRadiusFraction = 0.17f,
                reducedMotion = !animate
            )
            val lobeColors = listOf(
                MkAuraPalette.Sapphire,
                MkAuraPalette.Cyan,
                MkAuraPalette.Violet,
                accentColor,
                MkAuraPalette.Emerald
            )

            points.forEachIndexed { idx, pt ->
                val center = Offset(pt.x, pt.y)
                val radius = baseRadius * pt.radiusScale
                val color = lobeColors[idx]
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            color.copy(alpha = (pt.alpha * intensity).coerceIn(0f, 1f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
        }

        // Layer 2: Frosted glass sphere + rotating liquid sheen + expanding pulse wave + sweep ring
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val orbitAngle = orbitAngleState.value
            val strokePx = (this.size.minDimension * 0.085f).coerceIn(1.8.dp.toPx(), 4.dp.toPx())
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)

            // Expanding translucent pulse wave when active
            if (showPulseWaves && animate) {
                val wave = pulseWaveState.value
                if (wave in 0.02f..0.98f) {
                    val maxExpand = this.size.minDimension * 0.34f
                    val waveRadius = (this.size.minDimension * 0.46f) + wave * maxExpand
                    drawCircle(
                        color = MkAuraPalette.Cyan.copy(alpha = (1f - wave) * 0.34f),
                        radius = waveRadius,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // Frosted inner glass core
            val coreRadius = (this.size.minDimension / 2f) - strokePx
            drawCircle(
                color = coreSurfaceColor,
                radius = coreRadius.coerceAtLeast(1f)
            )

            // Specular liquid sheen rotating inside the core
            val shimmerCenter = Offset(
                x = this.size.width * (0.5f + 0.18f * cos(orbitAngle)),
                y = this.size.height * (0.5f + 0.18f * sin(orbitAngle))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MkAuraPalette.Cyan.copy(alpha = 0.32f * intensity),
                        MkAuraPalette.Violet.copy(alpha = 0.18f * intensity),
                        Color.Transparent
                    ),
                    center = shimmerCenter,
                    radius = this.size.minDimension * 0.48f
                ),
                radius = coreRadius.coerceAtLeast(1f)
            )

            // Subtle ring track
            drawArc(
                color = trackRingColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Rotating chromatic sweep ring
            rotate(degrees = sweepRotationState.value) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            MkAuraPalette.Cyan,
                            MkAuraPalette.Sapphire,
                            MkAuraPalette.Violet,
                            MkAuraPalette.Emerald,
                            accentColor,
                            MkAuraPalette.Cyan
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = if (active) 315f else 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        // Layer 3: Sparkle emblem breathing subtly with the aura
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier
                .size((size * 0.36f).coerceAtLeast(11.dp))
                .graphicsLayer {
                    val s = if (animate) {
                        0.92f + (breatheScaleState.value - 0.90f) * 0.55f
                    } else {
                        1f
                    }
                    scaleX = s
                    scaleY = s
                }
        )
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
