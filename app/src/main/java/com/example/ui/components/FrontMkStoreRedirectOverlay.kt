package com.example.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.RollingNumericText
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Payload describing an outbound store redirect intercepted by [FrontMkStoreRedirectOverlay].
 */
@Immutable
data class FrontMkStoreRedirectRequest(
    val targetUrl: String,
    val storeName: String,
    val productTitle: String = "",
    val promoPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val imageUrl: String = "",
    val platform: AffiliatePlatform? = null
)

/**
 * Decoupled ad-slot data contract prepared for future native ad SDKs or direct FrontMK sponsors.
 */
@Immutable
data class FrontMkAdSlotContent(
    val slotId: String,
    val badgeLabel: String,
    val headline: String,
    val supportingCopy: String,
    val accentColor: Color,
    val highlightTag: String,
    val imageUrl: String = "",
    val affiliateUrl: String = ""
)

/**
 * Pure helper for 5-second redirect countdown math (unit-testable on JVM).
 */
object FrontMkRedirectTimerMath {
    const val DEFAULT_DURATION_MS: Long = 5_000L

    fun remainingSeconds(elapsedMs: Long, totalDurationMs: Long = DEFAULT_DURATION_MS): Int {
        val remainingMs = (totalDurationMs - elapsedMs).coerceAtLeast(0L)
        return ceil(remainingMs / 1000.0).toInt().coerceIn(0, (totalDurationMs / 1000L).toInt())
    }

    fun remainingFraction(elapsedMs: Long, totalDurationMs: Long = DEFAULT_DURATION_MS): Float {
        if (totalDurationMs <= 0L) return 0f
        return ((totalDurationMs - elapsedMs).toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    }
}

/**
 * Full-screen 5-second secure store redirect transition with:
 * - Fluid animated multi-lobe blur aura orb surrounding the 5->1 countdown ring.
 * - 2 modular ad-ready sponsored slots (`FrontMkSponsoredSlotCard`) clearly marked as "Patrocinado".
 * - Immediate "Ir agora" skip button and "Cancelar" / hardware back cancellation.
 */
@Composable
fun FrontMkStoreRedirectOverlay(
    request: FrontMkStoreRedirectRequest,
    spotlightOffers: List<AffiliateOffer> = emptyList(),
    onConfirmRedirect: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    var secondsLeft by remember(request.targetUrl) { mutableIntStateOf(5) }
    var hasDispatched by remember(request.targetUrl) { mutableStateOf(false) }
    val ringProgress = remember(request.targetUrl) { Animatable(1f) }

    fun dispatchOnce() {
        if (!hasDispatched) {
            hasDispatched = true
            onConfirmRedirect()
        }
    }

    // Smooth continuous ring progress animation over 5 seconds
    LaunchedEffect(request.targetUrl) {
        ringProgress.snapTo(1f)
        ringProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = FrontMkRedirectTimerMath.DEFAULT_DURATION_MS.toInt(),
                easing = LinearEasing
            )
        )
    }

    // Exact 1-second countdown steps with guaranteed single auto-redirect at 0s
    LaunchedEffect(request.targetUrl) {
        val startedAt = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - startedAt
            val rem = FrontMkRedirectTimerMath.remainingSeconds(elapsed)
            secondsLeft = rem
            if (elapsed >= FrontMkRedirectTimerMath.DEFAULT_DURATION_MS) {
                dispatchOnce()
                break
            }
            delay(100L)
        }
    }

    val storeAccent = request.platform?.let { platformAccentColor(it) } ?: MaterialTheme.colorScheme.primary
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    val sponsoredSlots = remember(spotlightOffers, request.productTitle, primaryColor, secondaryColor) {
        val candidateOffer = spotlightOffers.firstOrNull {
            it.active && it.title != request.productTitle && it.discountPercent >= 15L
        }
        listOf(
            if (candidateOffer != null) {
                FrontMkAdSlotContent(
                    slotId = "frontmk_redirect_slot_1",
                    badgeLabel = "Patrocinado • Destaque",
                    headline = candidateOffer.title,
                    supportingCopy = "Oferta verificada por ${Formatters.formatBrl(candidateOffer.promoPrice)} (-${candidateOffer.discountPercent}% OFF) em ${candidateOffer.platformEnum().displayName}.",
                    accentColor = primaryColor,
                    highlightTag = "Slot Nativo #1",
                    imageUrl = candidateOffer.imageUrl,
                    affiliateUrl = candidateOffer.affiliateUrl
                )
            } else {
                FrontMkAdSlotContent(
                    slotId = "frontmk_redirect_slot_1",
                    badgeLabel = "Patrocinado • Parceiro",
                    headline = "Espaço reservado para anúncio em destaque",
                    supportingCopy = "Card nativo preparado para campanhas patrocinadas e ofertas parceiras FrontMK.",
                    accentColor = primaryColor,
                    highlightTag = "Slot Nativo #1"
                )
            },
            FrontMkAdSlotContent(
                slotId = "frontmk_redirect_slot_2",
                badgeLabel = "Anúncio • FrontMK",
                headline = "Alertas de queda de preço e cupons verificados",
                supportingCopy = "Área modular preparada para banner patrocinado ou anúncio contextual durante o redirecionamento.",
                accentColor = secondaryColor,
                highlightTag = "Slot Nativo #2"
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("frontmk_store_redirect_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle ambient top wash matched to destination store accent
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                storeAccent.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Top Secure Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = EmeraldConversion,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Redirecionamento Seguro",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("redirect_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cancelar redirecionamento",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. Scrollable Middle Content: Animated Blur Aura Orb + Product Context + 2 Ad-Ready Cards
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    // Fluid Moving Blur Aura Orb + 5s Countdown Ring
                    FrontMkAuraOrbAnimation(
                        secondsLeft = secondsLeft,
                        ringProgress = ringProgress.value,
                        accentColor = storeAccent,
                        orbSize = 184.dp
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "Levando você para ${request.storeName}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (secondsLeft > 0) {
                                "Abrindo a loja oficial automaticamente em ${secondsLeft}s…"
                            } else {
                                "Abrindo a loja oficial agora…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Destination Product Context Strip (smooth GPU entrance)
                    val reducedMotion = rememberReducedMotionEnabled()
                    val cardsReveal = remember(request.targetUrl) {
                        Animatable(if (reducedMotion) 1f else 0f)
                    }
                    LaunchedEffect(request.targetUrl, reducedMotion) {
                        if (reducedMotion) {
                            cardsReveal.snapTo(1f)
                        } else {
                            cardsReveal.snapTo(0f)
                            cardsReveal.animateTo(
                                targetValue = 1f,
                                animationSpec = LumeMotionTokens.expressiveSpatial()
                            )
                        }
                    }

                    if (request.productTitle.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val p = cardsReveal.value
                                    alpha = p.coerceIn(0f, 1f)
                                    translationY = (1f - p) * 18.dp.toPx()
                                    val s = 0.96f + 0.04f * p
                                    scaleX = s
                                    scaleY = s
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PureWhiteSurface)
                                        .border(0.8.dp, Color(0xFFE4E8F0), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SmartOfferImage(
                                        imageUrl = request.imageUrl,
                                        affiliateUrl = request.targetUrl,
                                        contentDescription = request.productTitle,
                                        contentScale = ContentScale.Fit,
                                        fallbackIconSize = 22.dp,
                                        decodeSizePx = 180,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = request.productTitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (request.promoPrice > 0.0) {
                                            Text(
                                                text = Formatters.formatBrl(request.promoPrice),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = OutfitFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ).tabularNumbers(),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (request.discountPercent > 0L) {
                                            Text(
                                                text = "-${request.discountPercent}% OFF",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = EmeraldConversion
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2 Modular Ad-Ready Sponsored Cards with subtle staggered entrance
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("redirect_sponsored_slots_container"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        sponsoredSlots.forEachIndexed { idx, slot ->
                            FrontMkSponsoredSlotCard(
                                slot = slot,
                                modifier = Modifier.graphicsLayer {
                                    val stagger = (cardsReveal.value * 1.18f - idx * 0.14f).coerceIn(0f, 1f)
                                    alpha = stagger
                                    translationY = (1f - stagger) * (22 + idx * 8).dp.toPx()
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                // 3. Bottom Action Row: Cancel + Immediate Skip CTA with elastic tactile press
                val cancelInteraction = remember { MutableInteractionSource() }
                val skipNowInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        interactionSource = cancelInteraction,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .frontMkElasticPress(interactionSource = cancelInteraction, pressedScale = 0.95f)
                            .testTag("redirect_cancel_button")
                    ) {
                        Text("Cancelar")
                    }

                    Button(
                        onClick = { dispatchOnce() },
                        interactionSource = skipNowInteraction,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .frontMkElasticPress(interactionSource = skipNowInteraction, pressedScale = 0.965f)
                            .testTag("redirect_skip_now_button")
                    ) {
                        Text(
                            text = "Ir para ${request.storeName} agora",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fluid animated multi-lobe blur aura orb rendered strictly on the GPU (Canvas + Modifier.blur).
 *
 * Orbiting luminous color lobes rotate and breathe smoothly behind a frosted circular glass core,
 * framed by an animated 5-second circular countdown ring.
 */
@Composable
fun FrontMkAuraOrbAnimation(
    secondsLeft: Int,
    ringProgress: Float,
    accentColor: Color,
    orbSize: Dp = 184.dp,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotionEnabled()

    // Keep State<Float> references so reads happen ONLY in the GPU Draw phase (0 recompositions/sec)
    val infiniteTransition = rememberInfiniteTransition(label = "frontmk_aura_orb")
    val orbitAngleState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aura_orbit_angle"
    )
    val counterOrbitState = infiniteTransition.animateFloat(
        initialValue = (2.0 * PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aura_counter_orbit"
    )
    val breatheScaleState = infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.11f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_breathe_scale"
    )

    // Spring pop + subtle pulse ring + haptic tick on every countdown second
    val digitPulse = remember { Animatable(1f) }
    val pulseRingProgress = remember { Animatable(1f) }
    var lastSecond by remember { mutableIntStateOf(secondsLeft) }
    LaunchedEffect(secondsLeft) {
        if (secondsLeft != lastSecond && secondsLeft > 0) {
            lastSecond = secondsLeft
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (!reducedMotion) {
            digitPulse.snapTo(1.16f)
            pulseRingProgress.snapTo(0f)
            digitPulse.animateTo(1f, LumeMotionTokens.badgePopSpring())
        }
    }
    LaunchedEffect(secondsLeft, reducedMotion) {
        if (!reducedMotion && secondsLeft > 0) {
            pulseRingProgress.snapTo(0f)
            pulseRingProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = EaseInOutSine)
            )
        }
    }

    val lobeSapphire = Color(0xFF2563EB)
    val lobeCyan = Color(0xFF06B6D4)
    val lobeViolet = Color(0xFF7C3AED)
    val lobeEmerald = Color(0xFF10B981)
    val trackRingColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val coreSurfaceColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
    val coreTextColor = MaterialTheme.colorScheme.onSurface

    // Preserve existing real GPU Blur untouched
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 24.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .semantics {
                contentDescription = "Redirecionando em $secondsLeft segundos"
            }
            .testTag("frontmk_aura_orb"),
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Fluid moving multi-lobe aura with real GPU Blur (zero recompositions/sec)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val orbitAngle = orbitAngleState.value
            val counterOrbit = counterOrbitState.value
            val breatheScale = breatheScaleState.value
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseRadius = size.minDimension * 0.30f * breatheScale
            val orbitR = size.minDimension * 0.16f

            val p1 = Offset(cx + cos(orbitAngle) * orbitR, cy + sin(orbitAngle) * orbitR)
            val p2 = Offset(cx + cos(orbitAngle + 2.09f) * orbitR, cy + sin(orbitAngle + 2.09f) * orbitR)
            val p3 = Offset(cx + cos(orbitAngle + 4.18f) * orbitR, cy + sin(orbitAngle + 4.18f) * orbitR)
            val p4 = Offset(cx + cos(counterOrbit) * (orbitR * 0.85f), cy + sin(counterOrbit) * (orbitR * 0.85f))
            val p5 = Offset(cx + cos(counterOrbit + 3.14f) * (orbitR * 0.75f), cy + sin(counterOrbit + 3.14f) * (orbitR * 0.75f))

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lobeSapphire.copy(alpha = 0.90f), Color.Transparent),
                    center = p1,
                    radius = baseRadius * 1.45f
                ),
                radius = baseRadius * 1.45f,
                center = p1
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lobeCyan.copy(alpha = 0.88f), Color.Transparent),
                    center = p2,
                    radius = baseRadius * 1.38f
                ),
                radius = baseRadius * 1.38f,
                center = p2
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lobeViolet.copy(alpha = 0.82f), Color.Transparent),
                    center = p3,
                    radius = baseRadius * 1.40f
                ),
                radius = baseRadius * 1.40f,
                center = p3
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.75f), Color.Transparent),
                    center = p4,
                    radius = baseRadius * 1.25f
                ),
                radius = baseRadius * 1.25f,
                center = p4
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(lobeEmerald.copy(alpha = 0.65f), Color.Transparent),
                    center = p5,
                    radius = baseRadius * 1.15f
                ),
                radius = baseRadius * 1.15f,
                center = p5
            )
        }

        // Layer 2: Luminous Inner Fluid Sphere + Per-Second Pulse Halo + 5s Progress Ring
        Canvas(modifier = Modifier.size(orbSize * 0.66f)) {
            val orbitAngle = orbitAngleState.value
            val strokePx = 4.5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)

            // Expanding subtle pulse wave synced to each second
            val pWave = pulseRingProgress.value
            if (pWave in 0.01f..0.98f) {
                val waveRadius = (size.minDimension * 0.48f) + pWave * 16.dp.toPx()
                drawCircle(
                    color = accentColor.copy(alpha = (1f - pWave) * 0.28f),
                    radius = waveRadius,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Frosted inner glass sphere
            drawCircle(
                color = coreSurfaceColor,
                radius = (size.minDimension / 2f) - strokePx
            )

            // Inner specular liquid sheen that rotates with the aura
            val shimmerCenter = Offset(
                x = size.width * (0.5f + 0.18f * cos(orbitAngle)),
                y = size.height * (0.5f + 0.18f * sin(orbitAngle))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lobeCyan.copy(alpha = 0.28f),
                        lobeViolet.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = shimmerCenter,
                    radius = size.minDimension * 0.48f
                ),
                radius = (size.minDimension / 2f) - strokePx
            )

            // Ring track
            drawArc(
                color = trackRingColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Animated countdown progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(lobeCyan, lobeSapphire, lobeViolet, accentColor, lobeCyan)
                ),
                startAngle = -90f,
                sweepAngle = (360f * ringProgress).coerceIn(0f, 360f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        // Layer 3: High-contrast rolling spring countdown readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val s = digitPulse.value
                scaleX = s
                scaleY = s
            }
        ) {
            RollingNumericText(
                text = secondsLeft.coerceAtLeast(0).toString(),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = OutfitFontFamily,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold
                ).tabularNumbers(),
                color = coreTextColor
            )
            Text(
                text = if (secondsLeft == 1) "segundo" else "segundos",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Modular ad-ready card clearly tagged for sponsored / native ad placements during store redirects.
 */
@Composable
fun FrontMkSponsoredSlotCard(
    slot: FrontMkAdSlotContent,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, slot.accentColor.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(slot.slotId)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (slot.imageUrl.isNotBlank()) PureWhiteSurface
                        else slot.accentColor.copy(alpha = 0.13f)
                    )
                    .border(
                        width = 0.8.dp,
                        color = slot.accentColor.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (slot.imageUrl.isNotBlank()) {
                    SmartOfferImage(
                        imageUrl = slot.imageUrl,
                        affiliateUrl = slot.affiliateUrl,
                        contentDescription = slot.headline,
                        contentScale = ContentScale.Fit,
                        fallbackIconSize = 24.dp,
                        decodeSizePx = 180,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (slot.slotId.endsWith("1")) Icons.Filled.Campaign else Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = slot.accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(slot.accentColor.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalOffer,
                            contentDescription = null,
                            tint = slot.accentColor,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = slot.badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = slot.accentColor,
                            maxLines = 1
                        )
                    }

                    Text(
                        text = slot.highlightTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Text(
                    text = slot.headline,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = slot.supportingCopy,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
