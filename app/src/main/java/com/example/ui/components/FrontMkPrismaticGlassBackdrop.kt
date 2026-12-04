package com.example.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure JVM-testable 3D depth parallax & slow prismatic refraction math used by promo hero cards.
 * Separates optical layers into 3 depth planes (far caustics, mid crystal facets, near refractive
 * sparks) so horizontal swipes and slow ambient cycles feel physical and layered rather than a
 * flat sliding stripe.
 */
object FrontMkPrismaticGlassMath {

    @Immutable
    data class PrismaticFrameState(
        val farOrbOffsetXFraction: Float,
        val farOrbOffsetYFraction: Float,
        val secondaryOrbOffsetXFraction: Float,
        val secondaryOrbOffsetYFraction: Float,
        val prismCoreOffsetXFraction: Float,
        val prismCoreOffsetYFraction: Float,
        val primaryFacetRotationDeg: Float,
        val primaryFacetShiftXFraction: Float,
        val secondaryFacetRotationDeg: Float,
        val secondaryFacetShiftXFraction: Float,
        val rimHighlightAlpha: Float,
        val sparkParallaxXFraction: Float
    )

    fun computeFrame(
        primaryPhaseRad: Float,
        secondaryPhaseRad: Float,
        pageOffset: Float,
        reducedMotion: Boolean
    ): PrismaticFrameState {
        val clampedOffset = pageOffset.coerceIn(-1f, 1f)
        if (reducedMotion) {
            return PrismaticFrameState(
                farOrbOffsetXFraction = 0.78f,
                farOrbOffsetYFraction = 0.24f,
                secondaryOrbOffsetXFraction = 0.20f,
                secondaryOrbOffsetYFraction = 0.84f,
                prismCoreOffsetXFraction = 0.52f,
                prismCoreOffsetYFraction = 0.46f,
                primaryFacetRotationDeg = -14f,
                primaryFacetShiftXFraction = 0f,
                secondaryFacetRotationDeg = 18f,
                secondaryFacetShiftXFraction = 0f,
                rimHighlightAlpha = 0.24f,
                sparkParallaxXFraction = 0f
            )
        }

        val tiltEnergy = clampedOffset.absoluteValue
        // Lissajous-inspired non-repeating slow orbits coupled with opposing 3D depth parallax
        val farX = 0.76f + cos(primaryPhaseRad) * 0.14f - clampedOffset * 0.11f
        val farY = 0.24f + sin(primaryPhaseRad * 0.85f) * 0.16f

        val secX = 0.22f + sin(secondaryPhaseRad) * 0.13f - clampedOffset * 0.08f
        val secY = 0.82f + cos(secondaryPhaseRad * 0.9f) * 0.14f

        val coreX = 0.50f + cos(primaryPhaseRad * 0.6f + 1.1f) * 0.18f + clampedOffset * 0.06f
        val coreY = 0.48f + sin(secondaryPhaseRad * 0.75f + 0.7f) * 0.16f

        val facet1Rot = -15f + sin(primaryPhaseRad * 0.5f) * 7.5f + clampedOffset * -6f
        val facet1Shift = cos(secondaryPhaseRad * 0.65f) * 0.09f + clampedOffset * 0.08f

        val facet2Rot = 17f + cos(secondaryPhaseRad * 0.55f) * 6.5f + clampedOffset * 5f
        val facet2Shift = sin(primaryPhaseRad * 0.7f) * 0.08f - clampedOffset * 0.06f

        val rimAlpha = (0.18f + (sin(primaryPhaseRad + 0.6f) * 0.05f) + (tiltEnergy * 0.14f))
            .coerceIn(0.12f, 0.42f)

        return PrismaticFrameState(
            farOrbOffsetXFraction = farX,
            farOrbOffsetYFraction = farY,
            secondaryOrbOffsetXFraction = secX,
            secondaryOrbOffsetYFraction = secY,
            prismCoreOffsetXFraction = coreX,
            prismCoreOffsetYFraction = coreY,
            primaryFacetRotationDeg = facet1Rot,
            primaryFacetShiftXFraction = facet1Shift,
            secondaryFacetRotationDeg = facet2Rot,
            secondaryFacetShiftXFraction = facet2Shift,
            rimHighlightAlpha = rimAlpha,
            sparkParallaxXFraction = clampedOffset * 0.12f
        )
    }

    /**
     * Computes staggered breathing alpha [0f..1f] for each microscopic refractive spark.
     */
    fun sparkAlpha(
        index: Int,
        primaryPhaseRad: Float,
        reducedMotion: Boolean
    ): Float {
        if (reducedMotion) return 0.24f
        val wave = 0.5f + 0.5f * sin(primaryPhaseRad * 1.15f + (index * 1.37f))
        return (0.14f + wave * 0.34f).coerceIn(0.10f, 0.52f)
    }
}

private data class PrismaticSparkSeed(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val depthMultiplier: Float
)

private val DefaultPrismaticSparks = listOf(
    PrismaticSparkSeed(xFraction = 0.14f, yFraction = 0.28f, radiusDp = 2.4f, depthMultiplier = 0.75f),
    PrismaticSparkSeed(xFraction = 0.44f, yFraction = 0.18f, radiusDp = 1.9f, depthMultiplier = 1.15f),
    PrismaticSparkSeed(xFraction = 0.64f, yFraction = 0.74f, radiusDp = 2.8f, depthMultiplier = 0.90f),
    PrismaticSparkSeed(xFraction = 0.86f, yFraction = 0.42f, radiusDp = 2.1f, depthMultiplier = 1.25f),
    PrismaticSparkSeed(xFraction = 0.30f, yFraction = 0.68f, radiusDp = 1.7f, depthMultiplier = 0.65f)
)

/**
 * GPU-cached multi-layer Prismatic Glass 3D backdrop modifier (zero per-frame Brush/Path allocations).
 * Replaces flat linear shimmer bands with:
 * 1) Tonal glass base gradient
 * 2) Three slow-orbiting chromatic caustics at deep parallax depth
 * 3) Two counter-pivoting translucent crystalline facet planes with spectral refraction tints
 * 4) Curved glass horizon arc + tilt-reactive specular bevel rim
 * 5) Subtle depth-staggered refractive micro-sparks
 */
fun Modifier.frontMkPrismaticGlassBackdrop(
    palette: FlashSlidePalette,
    isDarkTheme: Boolean,
    reducedMotion: Boolean,
    primaryPhaseProvider: () -> Float,
    secondaryPhaseProvider: () -> Float,
    pageOffsetProvider: () -> Float
): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val maxDim = size.maxDimension.coerceAtLeast(1f)

    // Layer 0: Deep tonal glass base
    val baseBrush = Brush.linearGradient(
        colors = listOf(palette.bgStart, palette.bgMid, palette.bgEnd),
        start = Offset.Zero,
        end = Offset(w, h)
    )

    // Layer 1: Deep chromatic caustic light pools (cached radial brushes centered at origin)
    val farRadius = maxDim * 0.64f
    val secRadius = maxDim * 0.56f
    val coreRadius = maxDim * 0.48f

    val farCausticBrush = Brush.radialGradient(
        colors = listOf(
            palette.primaryAuraColor,
            palette.primaryAuraColor.copy(alpha = palette.primaryAuraColor.alpha * 0.32f),
            Color.Transparent
        ),
        center = Offset.Zero,
        radius = farRadius
    )
    val secCausticBrush = Brush.radialGradient(
        colors = listOf(
            palette.secondaryAuraColor,
            palette.secondaryAuraColor.copy(alpha = palette.secondaryAuraColor.alpha * 0.30f),
            Color.Transparent
        ),
        center = Offset.Zero,
        radius = secRadius
    )
    val prismCoreColor = palette.prismTintColor
    val prismCoreBrush = Brush.radialGradient(
        colors = listOf(
            prismCoreColor,
            lerp(prismCoreColor, palette.primaryAuraColor, 0.5f).copy(alpha = prismCoreColor.alpha * 0.35f),
            Color.Transparent
        ),
        center = Offset.Zero,
        radius = coreRadius
    )

    // Layer 2: Cached translucent crystalline facet planes (drawn with GPU rotate + translate)
    val facet1Path = Path().apply {
        moveTo(w * -0.10f, h * 0.08f)
        lineTo(w * 0.64f, h * -0.18f)
        lineTo(w * 0.78f, h * 0.58f)
        lineTo(w * 0.08f, h * 0.92f)
        close()
    }
    val facet1Brush = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            palette.prismTintColor.copy(alpha = if (isDarkTheme) 0.14f else 0.18f),
            palette.primaryAuraColor.copy(alpha = if (isDarkTheme) 0.10f else 0.14f),
            Color.Transparent
        ),
        start = Offset(0f, 0f),
        end = Offset(w * 0.75f, h * 0.85f)
    )
    val facet1EdgeColor = lerp(palette.prismTintColor, Color.White, if (isDarkTheme) 0.38f else 0.55f)
        .copy(alpha = if (isDarkTheme) 0.16f else 0.24f)

    val facet2Path = Path().apply {
        moveTo(w * 0.34f, h * 0.12f)
        lineTo(w * 1.08f, h * -0.06f)
        lineTo(w * 0.96f, h * 1.08f)
        lineTo(w * 0.22f, h * 0.84f)
        close()
    }
    val facet2Brush = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            palette.secondaryAuraColor.copy(alpha = if (isDarkTheme) 0.14f else 0.17f),
            palette.prismTintColor.copy(alpha = if (isDarkTheme) 0.08f else 0.12f),
            Color.Transparent
        ),
        start = Offset(w * 0.25f, h),
        end = Offset(w, 0f)
    )
    val facet2EdgeColor = lerp(palette.secondaryAuraColor, Color.White, if (isDarkTheme) 0.32f else 0.50f)
        .copy(alpha = if (isDarkTheme) 0.12f else 0.20f)

    val facetStroke = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)

    // Layer 3: Glass bevel highlight & curved horizon refraction arc
    val topGlassRimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDarkTheme) 0.13f else 0.26f),
            palette.prismTintColor.copy(alpha = if (isDarkTheme) 0.05f else 0.09f),
            Color.Transparent
        ),
        startY = 0f,
        endY = h * 0.36f
    )
    val horizonArcBrush = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            lerp(palette.prismTintColor, Color.White, 0.55f).copy(alpha = if (isDarkTheme) 0.22f else 0.32f),
            lerp(palette.secondaryAuraColor, Color.White, 0.45f).copy(alpha = if (isDarkTheme) 0.18f else 0.26f),
            Color.Transparent
        ),
        start = Offset(0f, h * 0.5f),
        end = Offset(w, h * 0.5f)
    )
    val horizonStroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)

    val sparkBaseColor = lerp(palette.prismTintColor, Color.White, if (isDarkTheme) 0.62f else 0.72f)
    val sparkRadiiPx = DefaultPrismaticSparks.map { it.radiusDp.dp.toPx() }
    val pivotCenter = Offset(w * 0.5f, h * 0.5f)

    onDrawBehind {
        val primaryPhase = primaryPhaseProvider()
        val secondaryPhase = secondaryPhaseProvider()
        val pageOffset = pageOffsetProvider()
        val frame = FrontMkPrismaticGlassMath.computeFrame(
            primaryPhaseRad = primaryPhase,
            secondaryPhaseRad = secondaryPhase,
            pageOffset = pageOffset,
            reducedMotion = reducedMotion
        )

        // 0. Base glass tone
        drawRect(brush = baseBrush)

        // 1. Far chromatic caustics (slow organic orbit + deep 3D parallax)
        translate(
            left = w * frame.farOrbOffsetXFraction,
            top = h * frame.farOrbOffsetYFraction
        ) {
            drawCircle(brush = farCausticBrush, radius = farRadius, center = Offset.Zero)
        }
        translate(
            left = w * frame.secondaryOrbOffsetXFraction,
            top = h * frame.secondaryOrbOffsetYFraction
        ) {
            drawCircle(brush = secCausticBrush, radius = secRadius, center = Offset.Zero)
        }
        translate(
            left = w * frame.prismCoreOffsetXFraction,
            top = h * frame.prismCoreOffsetYFraction
        ) {
            drawCircle(brush = prismCoreBrush, radius = coreRadius, center = Offset.Zero)
        }

        // 2. Mid-depth crystalline glass facets pivoting gently in opposing directions
        translate(left = w * frame.primaryFacetShiftXFraction, top = 0f) {
            rotate(degrees = frame.primaryFacetRotationDeg, pivot = pivotCenter) {
                drawPath(path = facet1Path, brush = facet1Brush)
                drawPath(path = facet1Path, color = facet1EdgeColor, style = facetStroke)
            }
        }
        translate(left = w * frame.secondaryFacetShiftXFraction, top = 0f) {
            rotate(degrees = frame.secondaryFacetRotationDeg, pivot = pivotCenter) {
                drawPath(path = facet2Path, brush = facet2Brush)
                drawPath(path = facet2Path, color = facet2EdgeColor, style = facetStroke)
            }
        }

        // 3. Curved refractive glass arc & top glass bevel highlight
        val arcOffsetY = sin(secondaryPhase * 0.5f) * (h * 0.04f)
        translate(left = w * (pageOffset.coerceIn(-1f, 1f) * 0.05f), top = arcOffsetY) {
            drawArc(
                brush = horizonArcBrush,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * -0.14f, h * 0.14f),
                size = Size(w * 1.28f, h * 1.38f),
                alpha = frame.rimHighlightAlpha * 2.2f,
                style = horizonStroke
            )
        }
        drawRect(brush = topGlassRimBrush, alpha = (frame.rimHighlightAlpha * 3.1f).coerceIn(0.45f, 1f))

        // 4. Near-plane refractive micro-sparks with staggered breathing and 3D depth parallax
        DefaultPrismaticSparks.forEachIndexed { index, spark ->
            val alpha = FrontMkPrismaticGlassMath.sparkAlpha(
                index = index,
                primaryPhaseRad = primaryPhase,
                reducedMotion = reducedMotion
            )
            val driftX = if (reducedMotion) 0f else cos(primaryPhase * 0.7f + index) * (w * 0.015f)
            val driftY = if (reducedMotion) 0f else sin(secondaryPhase * 0.8f + index * 1.2f) * (h * 0.025f)
            val cx = (w * spark.xFraction) + driftX + (w * frame.sparkParallaxXFraction * spark.depthMultiplier)
            val cy = (h * spark.yFraction) + driftY
            val r = sparkRadiiPx[index]
            // Soft outer halo + crisp crystal core
            drawCircle(
                color = sparkBaseColor.copy(alpha = alpha * 0.32f),
                radius = r * 2.6f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = sparkBaseColor.copy(alpha = alpha),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
}
