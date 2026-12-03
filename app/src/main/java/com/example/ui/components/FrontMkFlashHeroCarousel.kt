package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.RollingNumericText
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.data.model.AffiliateOffer
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.MidnightEmerald
import com.example.ui.theme.MidnightEmeraldOnContainer
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Four theme-harmonized visual treatments dynamically paired to each flash promotion and rotated
 * across the carousel so consecutive slides always feel vivid while 100% matching the active app theme.
 */
enum class FrontMkFlashVisualStyle {
    PREMIUM_DARK,
    VIBRANT_LIGHT,
    ENERGETIC_CORAL,
    MINIMAL_GLASS
}

private const val FLASH_SLIDE_AUTO_INTERVAL_MS = 5000

@Immutable
data class FlashSlidePalette(
    val bgStart: Color,
    val bgMid: Color,
    val bgEnd: Color,
    val primaryAuraColor: Color,
    val secondaryAuraColor: Color,
    val sheenColor: Color,
    val borderColor: Color,
    val titleColor: Color,
    val priceColor: Color,
    val strikePriceColor: Color,
    val metaColor: Color,
    val tagContainer: Color,
    val tagContent: Color,
    val timerBoxBg: Color,
    val timerBoxBorder: Color,
    val timerText: Color,
    val timerColon: Color,
    val progressTrack: Color,
    val progressFillStart: Color,
    val progressFillEnd: Color,
    val urgencyText: Color,
    val ctaContainer: Color,
    val ctaContent: Color,
    val discountPillBg: Color,
    val discountPillText: Color,
    val photoStageBg: Color,
    val photoStageBorder: Color,
    val emphasizeBigPrice: Boolean = false
)

/**
 * Pure helper (unit-testable on JVM) that derives harmonious hero palettes strictly from the
 * active [ColorScheme] and dark/light posture so no slide ever clashes with Light, Dark, or Midnight OLED.
 */
object FrontMkFlashThemeHarmonics {

    fun buildPalette(
        style: FrontMkFlashVisualStyle,
        scheme: ColorScheme,
        isDarkTheme: Boolean
    ): FlashSlidePalette {
        val primary = scheme.primary
        val onPrimary = scheme.onPrimary
        val primaryContainer = scheme.primaryContainer
        val onPrimaryContainer = scheme.onPrimaryContainer
        val secondary = scheme.secondary
        val secondaryContainer = scheme.secondaryContainer
        val tertiary = scheme.tertiary
        val tertiaryContainer = scheme.tertiaryContainer
        val surface = scheme.surface
        val surfaceLow = scheme.surfaceContainerLow
        val surfaceHigh = scheme.surfaceContainerHigh
        val onSurface = scheme.onSurface
        val onSurfaceVariant = scheme.onSurfaceVariant
        val outlineVariant = scheme.outlineVariant

        val emeraldBadgeBg = if (isDarkTheme) Color(0xFF134E2E) else EmeraldConversion
        val emeraldBadgeText = if (isDarkTheme) MidnightEmeraldOnContainer else Color.White
        val stageBg = if (isDarkTheme) {
            lerp(surfaceHigh, Color.White, 0.08f)
        } else {
            PureWhiteSurface
        }
        val stageBorder = if (isDarkTheme) {
            primary.copy(alpha = 0.28f)
        } else {
            outlineVariant.copy(alpha = 0.72f)
        }

        return when (style) {
            // 1. Assinatura Primária: rich gradient anchored on the app's active primary & tertiary colors
            FrontMkFlashVisualStyle.PREMIUM_DARK -> if (isDarkTheme) {
                FlashSlidePalette(
                    bgStart = lerp(surfaceLow, primary, 0.22f),
                    bgMid = lerp(surface, primaryContainer, 0.42f),
                    bgEnd = lerp(surfaceHigh, tertiary, 0.24f),
                    primaryAuraColor = primary.copy(alpha = 0.34f),
                    secondaryAuraColor = tertiary.copy(alpha = 0.24f),
                    sheenColor = Color.White.copy(alpha = 0.09f),
                    borderColor = primary.copy(alpha = 0.46f),
                    titleColor = onSurface,
                    priceColor = onSurface,
                    strikePriceColor = onSurfaceVariant,
                    metaColor = onSurfaceVariant,
                    tagContainer = primary,
                    tagContent = onPrimary,
                    timerBoxBg = surface.copy(alpha = 0.72f),
                    timerBoxBorder = primary.copy(alpha = 0.36f),
                    timerText = onSurface,
                    timerColon = primary,
                    progressTrack = onSurface.copy(alpha = 0.14f),
                    progressFillStart = primary,
                    progressFillEnd = tertiary,
                    urgencyText = primary,
                    ctaContainer = primary,
                    ctaContent = onPrimary,
                    discountPillBg = emeraldBadgeBg,
                    discountPillText = emeraldBadgeText,
                    photoStageBg = stageBg,
                    photoStageBorder = stageBorder
                )
            } else {
                val deepStart = lerp(primary, Color(0xFF0F172A), 0.28f)
                val deepMid = primary
                val deepEnd = lerp(primary, tertiary, 0.42f)
                FlashSlidePalette(
                    bgStart = deepStart,
                    bgMid = deepMid,
                    bgEnd = deepEnd,
                    primaryAuraColor = Color.White.copy(alpha = 0.22f),
                    secondaryAuraColor = tertiaryContainer.copy(alpha = 0.28f),
                    sheenColor = Color.White.copy(alpha = 0.16f),
                    borderColor = Color.White.copy(alpha = 0.28f),
                    titleColor = onPrimary,
                    priceColor = onPrimary,
                    strikePriceColor = onPrimary.copy(alpha = 0.72f),
                    metaColor = onPrimary.copy(alpha = 0.88f),
                    tagContainer = Color.Black.copy(alpha = 0.24f),
                    tagContent = onPrimary,
                    timerBoxBg = Color.Black.copy(alpha = 0.22f),
                    timerBoxBorder = Color.White.copy(alpha = 0.28f),
                    timerText = onPrimary,
                    timerColon = onPrimary.copy(alpha = 0.78f),
                    progressTrack = Color.White.copy(alpha = 0.24f),
                    progressFillStart = Color.White,
                    progressFillEnd = primaryContainer,
                    urgencyText = onPrimary,
                    ctaContainer = PureWhiteSurface,
                    ctaContent = deepStart,
                    discountPillBg = EmeraldConversion,
                    discountPillText = Color.White,
                    photoStageBg = PureWhiteSurface,
                    photoStageBorder = Color.White.copy(alpha = 0.45f)
                )
            }

            // 2. Editorial Elevado: refined tonal surface derived from primaryContainer + surface
            FrontMkFlashVisualStyle.VIBRANT_LIGHT -> FlashSlidePalette(
                bgStart = surface,
                bgMid = lerp(surface, primaryContainer, if (isDarkTheme) 0.36f else 0.48f),
                bgEnd = lerp(surfaceLow, primaryContainer, if (isDarkTheme) 0.56f else 0.78f),
                primaryAuraColor = primary.copy(alpha = if (isDarkTheme) 0.26f else 0.16f),
                secondaryAuraColor = secondary.copy(alpha = if (isDarkTheme) 0.18f else 0.12f),
                sheenColor = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.28f),
                borderColor = primary.copy(alpha = if (isDarkTheme) 0.38f else 0.28f),
                titleColor = onSurface,
                priceColor = onSurface,
                strikePriceColor = onSurfaceVariant,
                metaColor = onSurfaceVariant,
                tagContainer = primary,
                tagContent = onPrimary,
                timerBoxBg = if (isDarkTheme) surfaceLow.copy(alpha = 0.86f) else PureWhiteSurface,
                timerBoxBorder = primary.copy(alpha = 0.28f),
                timerText = onSurface,
                timerColon = primary,
                progressTrack = primary.copy(alpha = 0.16f),
                progressFillStart = primary,
                progressFillEnd = secondary,
                urgencyText = if (isDarkTheme) onPrimaryContainer else primary,
                ctaContainer = primary,
                ctaContent = onPrimary,
                discountPillBg = emeraldBadgeBg,
                discountPillText = emeraldBadgeText,
                photoStageBg = stageBg,
                photoStageBorder = stageBorder
            )

            // 3. Duplo Acento: cohesive blend of primary + secondary/tertiary from the active theme
            FrontMkFlashVisualStyle.ENERGETIC_CORAL -> if (isDarkTheme) {
                FlashSlidePalette(
                    bgStart = lerp(surfaceLow, secondary, 0.22f),
                    bgMid = lerp(surface, primary, 0.20f),
                    bgEnd = lerp(surfaceHigh, primaryContainer, 0.48f),
                    primaryAuraColor = secondary.copy(alpha = 0.30f),
                    secondaryAuraColor = primary.copy(alpha = 0.26f),
                    sheenColor = Color.White.copy(alpha = 0.09f),
                    borderColor = secondary.copy(alpha = 0.42f),
                    titleColor = onSurface,
                    priceColor = onSurface,
                    strikePriceColor = onSurfaceVariant,
                    metaColor = onSurfaceVariant,
                    tagContainer = secondary,
                    tagContent = scheme.onSecondary,
                    timerBoxBg = surface.copy(alpha = 0.78f),
                    timerBoxBorder = secondary.copy(alpha = 0.36f),
                    timerText = onSurface,
                    timerColon = secondary,
                    progressTrack = onSurface.copy(alpha = 0.14f),
                    progressFillStart = secondary,
                    progressFillEnd = primary,
                    urgencyText = secondary,
                    ctaContainer = onSurface,
                    ctaContent = surface,
                    discountPillBg = emeraldBadgeBg,
                    discountPillText = emeraldBadgeText,
                    photoStageBg = stageBg,
                    photoStageBorder = secondary.copy(alpha = 0.32f),
                    emphasizeBigPrice = true
                )
            } else {
                val blendStart = lerp(primary, secondary, 0.25f)
                val blendMid = lerp(primary, tertiary, 0.32f)
                val blendEnd = lerp(secondary, tertiary, 0.45f)
                FlashSlidePalette(
                    bgStart = blendStart,
                    bgMid = blendMid,
                    bgEnd = blendEnd,
                    primaryAuraColor = Color.White.copy(alpha = 0.24f),
                    secondaryAuraColor = primaryContainer.copy(alpha = 0.30f),
                    sheenColor = Color.White.copy(alpha = 0.18f),
                    borderColor = Color.White.copy(alpha = 0.34f),
                    titleColor = onPrimary,
                    priceColor = onPrimary,
                    strikePriceColor = onPrimary.copy(alpha = 0.76f),
                    metaColor = onPrimary.copy(alpha = 0.90f),
                    tagContainer = Color.Black.copy(alpha = 0.24f),
                    tagContent = onPrimary,
                    timerBoxBg = Color.Black.copy(alpha = 0.22f),
                    timerBoxBorder = Color.White.copy(alpha = 0.32f),
                    timerText = onPrimary,
                    timerColon = onPrimary.copy(alpha = 0.80f),
                    progressTrack = Color.White.copy(alpha = 0.26f),
                    progressFillStart = Color.White,
                    progressFillEnd = secondaryContainer,
                    urgencyText = onPrimary,
                    ctaContainer = PureWhiteSurface,
                    ctaContent = blendStart,
                    discountPillBg = Color.Black.copy(alpha = 0.36f),
                    discountPillText = onPrimary,
                    photoStageBg = PureWhiteSurface,
                    photoStageBorder = Color.White.copy(alpha = 0.46f)
                )
            }

            // 4. Vidro Atmosférico: luminous translucent theme surface with soft radial halo
            FrontMkFlashVisualStyle.MINIMAL_GLASS -> FlashSlidePalette(
                bgStart = surface.copy(alpha = if (isDarkTheme) 0.96f else 0.98f),
                bgMid = lerp(surfaceLow, secondaryContainer, if (isDarkTheme) 0.30f else 0.42f),
                bgEnd = lerp(surface, tertiaryContainer, if (isDarkTheme) 0.32f else 0.45f),
                primaryAuraColor = tertiary.copy(alpha = if (isDarkTheme) 0.24f else 0.15f),
                secondaryAuraColor = primary.copy(alpha = if (isDarkTheme) 0.22f else 0.14f),
                sheenColor = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.26f),
                borderColor = outlineVariant.copy(alpha = if (isDarkTheme) 0.72f else 0.90f),
                titleColor = onSurface,
                priceColor = onSurface,
                strikePriceColor = onSurfaceVariant,
                metaColor = onSurfaceVariant,
                tagContainer = primaryContainer,
                tagContent = onPrimaryContainer,
                timerBoxBg = if (isDarkTheme) surfaceHigh.copy(alpha = 0.86f) else PureWhiteSurface.copy(alpha = 0.92f),
                timerBoxBorder = outlineVariant.copy(alpha = 0.75f),
                timerText = onSurface,
                timerColon = primary,
                progressTrack = primary.copy(alpha = 0.14f),
                progressFillStart = primary,
                progressFillEnd = if (isDarkTheme) MidnightEmerald else EmeraldConversion,
                urgencyText = if (isDarkTheme) MidnightEmeraldOnContainer else EmeraldConversion,
                ctaContainer = onSurface,
                ctaContent = surface,
                discountPillBg = emeraldBadgeBg,
                discountPillText = emeraldBadgeText,
                photoStageBg = stageBg,
                photoStageBorder = stageBorder,
                emphasizeBigPrice = true
            )
        }
    }
}

/**
 * Next-generation Theme-Adaptive Auto-Advancing (5s) & Swipeable Flash Deals Hero Carousel
 * positioned directly below the Vitrine masthead.
 *
 * Rendering & Motion Architecture:
 * - 100% reactive to active Light / Dark / Midnight OLED theme + Accent Preset via `MaterialTheme.colorScheme`.
 * - GPU-only ambient orbiting aurora orbs + cached specular diagonal sheen in `drawWithCache` (zero per-frame GC).
 * - Multi-layer 3D depth parallax (`rotationY`, `scale`, text counter-glide, floating product showcase).
 * - Isolated rolling spring countdown tiles (`HH : MM : SS`) + pulsing colon so the card never recomposes per second.
 * - Animated stock urgency bar with glowing tip indicator + elastic press feedback on card and CTA.
 */
@Composable
fun FrontMkFlashHeroCarousel(
    offers: List<AffiliateOffer>,
    onOpenOffer: (AffiliateOffer) -> Unit,
    onExploreSearch: () -> Unit,
    modifier: Modifier = Modifier,
    remoteHeadline: String = ""
) {
    val slides = remember(offers) { offers.take(6) }
    val sessionSeed = remember { Random.nextInt(FrontMkFlashVisualStyle.entries.size) }
    val slideStyles = remember(slides, sessionSeed) {
        assignFlashHeroStyles(slides, sessionSeed)
    }
    val reducedMotion = rememberReducedMotionEnabled()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("flash_hero_banner"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (slides.isEmpty()) {
            val emptyStyle = remember(sessionSeed) {
                FrontMkFlashVisualStyle.entries[sessionSeed % FrontMkFlashVisualStyle.entries.size]
            }
            FrontMkFlashEmptySlide(
                style = emptyStyle,
                headline = remoteHeadline.ifBlank { "Melhores ofertas relâmpago de hoje" },
                onExploreSearch = onExploreSearch
            )
            return@Column
        }

        val pagerState = rememberPagerState(pageCount = { slides.size })
        val coroutineScope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        val slideProgress = remember { Animatable(0f) }

        LaunchedEffect(slides.size) {
            if (pagerState.currentPage >= slides.size && slides.isNotEmpty()) {
                pagerState.scrollToPage(0)
            }
        }

        // Synchronized 5-second progress + auto-advance; pauses smoothly during manual swipe
        LaunchedEffect(slides.size, pagerState.currentPage, pagerState.isScrollInProgress) {
            if (slides.size <= 1) {
                slideProgress.snapTo(1f)
                return@LaunchedEffect
            }
            if (pagerState.isScrollInProgress) {
                slideProgress.stop()
                return@LaunchedEffect
            }
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = FLASH_SLIDE_AUTO_INTERVAL_MS,
                    easing = LinearEasing
                )
            )
            if (!pagerState.isScrollInProgress && slides.size > 1) {
                val nextPage = (pagerState.currentPage + 1) % slides.size
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = LumeMotionTokens.slowSpatial()
                )
            }
        }

        // Shared GPU draw-phase animations (aurora drift + diagonal sheen + pulse breath)
        val ambientTransition = rememberInfiniteTransition(label = "flash_hero_ambient")
        val sheenPhaseState = ambientTransition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "flash_hero_sheen_phase"
        )
        val auraAngleState = ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "flash_hero_aura_angle"
        )
        val pulseBreathState = ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "flash_hero_pulse_breath"
        )

        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            contentPadding = PaddingValues(0.dp),
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val offer = slides[page]
            val style = slideStyles.getOrElse(page) { FrontMkFlashVisualStyle.PREMIUM_DARK }
            FrontMkFlashHeroSlide(
                offer = offer,
                style = style,
                page = page,
                pagerState = pagerState,
                reducedMotion = reducedMotion,
                sheenPhaseProvider = { if (reducedMotion) -1f else sheenPhaseState.value },
                auraAngleProvider = { if (reducedMotion) 0f else auraAngleState.value },
                pulseBreathProvider = { if (reducedMotion) 0.5f else pulseBreathState.value },
                onOpenOffer = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenOffer(offer)
                }
            )
        }

        // Synchronized expressive progress capsule indicators when there are 2+ flash slides
        if (slides.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("flash_hero_indicators"),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                val activeFillColor = MaterialTheme.colorScheme.primary
                repeat(slides.size) { index ->
                    val isCurrent = pagerState.currentPage == index
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isCurrent) 36.dp else 7.dp,
                        animationSpec = LumeMotionTokens.expressiveSpatial(),
                        label = "flash_indicator_width"
                    )
                    val dotTrackColor by animateColorAsState(
                        targetValue = if (isCurrent) activeFillColor.copy(alpha = 0.22f) else trackColor,
                        animationSpec = LumeMotionTokens.gentleEffects(),
                        label = "flash_indicator_track"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(indicatorWidth)
                            .clip(CircleShape)
                            .background(dotTrackColor)
                            .drawBehind {
                                if (isCurrent) {
                                    val w = (size.width * slideProgress.value).coerceIn(size.height, size.width)
                                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                                    drawRoundRect(
                                        color = activeFillColor,
                                        size = Size(w, size.height),
                                        cornerRadius = corner
                                    )
                                }
                            }
                            .semantics {
                                contentDescription = "Oferta relâmpago ${index + 1} de ${slides.size}"
                            }
                            .clickable(role = Role.Tab) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(
                                        page = index,
                                        animationSpec = LumeMotionTokens.defaultSpatial()
                                    )
                                }
                            }
                    )
                }
            }
        }
    }
}

/**
 * Assigns each flash promotion one of the 4 theme-harmonized visual styles based on its live promo
 * attributes blended with a session-random seed, guaranteeing consecutive slides never repeat.
 */
private fun assignFlashHeroStyles(
    offers: List<AffiliateOffer>,
    sessionSeed: Int
): List<FrontMkFlashVisualStyle> {
    if (offers.isEmpty()) return emptyList()
    val allStyles = FrontMkFlashVisualStyle.entries
    val now = System.currentTimeMillis()
    val assigned = ArrayList<FrontMkFlashVisualStyle>(offers.size)

    offers.forEachIndexed { index, offer ->
        val hasShortCountdown = offer.flashEndsAtMillis > now &&
            (offer.flashEndsAtMillis - now) <= 6L * 3_600_000L
        val lowerCat = offer.category.lowercase()
        val isTech = lowerCat.contains("tec") || lowerCat.contains("eletr") ||
            lowerCat.contains("game") || lowerCat.contains("celul") || lowerCat.contains("inform")

        val preferred = when {
            offer.stockCount in 1L..8L || hasShortCountdown -> FrontMkFlashVisualStyle.ENERGETIC_CORAL
            offer.couponCode.isNotBlank() -> FrontMkFlashVisualStyle.MINIMAL_GLASS
            offer.discountPercent >= 40L || isTech -> FrontMkFlashVisualStyle.PREMIUM_DARK
            else -> allStyles[(index + sessionSeed) % allStyles.size]
        }

        val previous = assigned.lastOrNull()
        val chosen = if (preferred == previous) {
            val offset = (preferred.ordinal + 1 + ((index + sessionSeed) % (allStyles.size - 1))) % allStyles.size
            val candidate = allStyles[offset]
            if (candidate == previous) allStyles[(preferred.ordinal + 1) % allStyles.size] else candidate
        } else {
            preferred
        }
        assigned.add(chosen)
    }
    return assigned
}

@Composable
private fun rememberSlidePalette(style: FrontMkFlashVisualStyle): FlashSlidePalette {
    val scheme = MaterialTheme.colorScheme
    val isDarkTheme = scheme.background.luminance() < 0.5f
    return remember(style, scheme, isDarkTheme) {
        FrontMkFlashThemeHarmonics.buildPalette(
            style = style,
            scheme = scheme,
            isDarkTheme = isDarkTheme
        )
    }
}

@Composable
private fun FrontMkFlashHeroSlide(
    offer: AffiliateOffer,
    style: FrontMkFlashVisualStyle,
    page: Int,
    pagerState: PagerState,
    reducedMotion: Boolean,
    sheenPhaseProvider: () -> Float,
    auraAngleProvider: () -> Float,
    pulseBreathProvider: () -> Float,
    onOpenOffer: () -> Unit
) {
    val palette = rememberSlidePalette(style)
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.972f else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "flash_slide_press"
    )

    val originalPriceText = remember(offer.originalPrice, offer.promoPrice) {
        if (offer.originalPrice > offer.promoPrice) Formatters.formatBrl(offer.originalPrice) else null
    }
    val promoPriceText = remember(offer.promoPrice) {
        Formatters.formatBrl(offer.promoPrice)
    }

    val cardShape = RoundedCornerShape(24.dp)

    Surface(
        onClick = onOpenOffer,
        interactionSource = interactionSource,
        shape = cardShape,
        color = Color.Transparent,
        shadowElevation = if (isDarkTheme) 0.dp else 4.dp,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .graphicsLayer {
                val pageOffset = pagerState.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
                val absOffset = pageOffset.absoluteValue
                val depthScale = if (reducedMotion) 1f else (1f - (absOffset * 0.055f))
                val combinedScale = depthScale * pressScaleState.value
                scaleX = combinedScale
                scaleY = combinedScale
                alpha = (1f - absOffset * 0.24f).coerceIn(0.72f, 1f)
                if (!reducedMotion) {
                    rotationY = pageOffset * -5.8f
                    cameraDistance = 14f * density
                }
            }
            .testTag("flash_hero_slide_${offer.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val baseBrush = Brush.linearGradient(
                        colors = listOf(palette.bgStart, palette.bgMid, palette.bgEnd),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                    val auraRadius1 = size.maxDimension * 0.62f
                    val auraRadius2 = size.maxDimension * 0.54f
                    val primaryAuraBrush = Brush.radialGradient(
                        colors = listOf(palette.primaryAuraColor, Color.Transparent),
                        center = Offset.Zero,
                        radius = auraRadius1
                    )
                    val secondaryAuraBrush = Brush.radialGradient(
                        colors = listOf(palette.secondaryAuraColor, Color.Transparent),
                        center = Offset.Zero,
                        radius = auraRadius2
                    )
                    val subtleTopRim = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = if (isDarkTheme) 0.11f else 0.20f), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.34f
                    )
                    // Cached specular sheen band translated on GPU (zero per-frame Brush creation)
                    val sheenBandWidth = w * 0.42f
                    val cachedSheenBrush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, palette.sheenColor, Color.Transparent),
                        start = Offset(0f, 0f),
                        end = Offset(sheenBandWidth, h)
                    )

                    onDrawBehind {
                        drawRect(brush = baseBrush)

                        // Two smoothly orbiting theme-colored ambient aurora blobs (zero GC allocations)
                        val angle = auraAngleProvider()
                        val orb1X = w * 0.80f + cos(angle) * (w * 0.12f)
                        val orb1Y = h * 0.22f + sin(angle) * (h * 0.16f)
                        translate(left = orb1X, top = orb1Y) {
                            drawCircle(brush = primaryAuraBrush, radius = auraRadius1, center = Offset.Zero)
                        }

                        val orb2X = w * 0.20f + sin(angle * 0.85f) * (w * 0.10f)
                        val orb2Y = h * 0.86f + cos(angle * 0.85f) * (h * 0.14f)
                        translate(left = orb2X, top = orb2Y) {
                            drawCircle(brush = secondaryAuraBrush, radius = auraRadius2, center = Offset.Zero)
                        }

                        drawRect(brush = subtleTopRim)

                        // Cached diagonal specular sheen sweep
                        val phase = sheenPhaseProvider()
                        if (phase > -0.5f && phase < 1.5f) {
                            val sweepLeft = (w * phase) - (sheenBandWidth * 0.5f)
                            translate(left = sweepLeft, top = 0f) {
                                drawRect(
                                    brush = cachedSheenBrush,
                                    topLeft = Offset.Zero,
                                    size = Size(sheenBandWidth, h)
                                )
                            }
                        }
                    }
                }
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header: Pulsing Flash Badge + Isolated Rolling Block Countdown (HH:MM:SS)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.tagContainer)
                            .padding(horizontal = 10.dp, vertical = 4.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (offer.stockCount in 1L..8L) Icons.Filled.LocalFireDepartment else Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = palette.tagContent,
                            modifier = Modifier
                                .size(13.dp)
                                .graphicsLayer {
                                    val pulse = pulseBreathProvider()
                                    val s = 0.94f + (pulse * 0.16f)
                                    scaleX = s
                                    scaleY = s
                                    rotationZ = (pulse - 0.5f) * 8f
                                }
                        )
                        Text(
                            text = if (offer.flashDeal) "RELÂMPAGO" else "DESTAQUE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            ),
                            color = palette.tagContent,
                            maxLines = 1
                        )
                    }

                    FrontMkCountdownBlocks(
                        endsAtMillis = offer.flashEndsAtMillis,
                        boxBg = palette.timerBoxBg,
                        boxBorder = palette.timerBoxBorder,
                        textColor = palette.timerText,
                        colonColor = palette.timerColon,
                        pulseBreathProvider = pulseBreathProvider
                    )
                }

                // Middle Body: Counter-Parallax Details + Stock Urgency | Floating Depth-Parallax Product Stage
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer {
                                if (!reducedMotion) {
                                    val pageOffset = pagerState.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
                                    translationX = pageOffset * -10.dp.toPx()
                                }
                            },
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = offer.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.titleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (originalPriceText != null) {
                                Text(
                                    text = originalPriceText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        textDecoration = TextDecoration.LineThrough
                                    ).tabularNumbers(),
                                    color = palette.strikePriceColor,
                                    maxLines = 1
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = promoPriceText,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontSize = if (palette.emphasizeBigPrice) 23.sp else 21.sp,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = palette.priceColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (palette.emphasizeBigPrice && offer.discountPercent > 0L) {
                                    Text(
                                        text = "${offer.discountPercent}% OFF",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ).tabularNumbers(),
                                        color = if (isDarkTheme) MidnightEmeraldOnContainer else EmeraldConversion,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        FrontMkStockUrgencyBar(
                            stockCount = offer.stockCount,
                            conversionCount = offer.conversionCount,
                            trackColor = palette.progressTrack,
                            fillStart = palette.progressFillStart,
                            fillEnd = palette.progressFillEnd,
                            labelColor = palette.urgencyText,
                            pulseBreathProvider = pulseBreathProvider
                        )
                    }

                    // Right Product Showcase with GPU Depth Parallax + Subtle Floating Breath
                    Box(
                        modifier = Modifier
                            .width(108.dp)
                            .fillMaxHeight()
                            .graphicsLayer {
                                val pageOffset = pagerState.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
                                if (!reducedMotion) {
                                    val floatY = sin(auraAngleProvider()) * 2.2.dp.toPx()
                                    translationX = pageOffset * 26.dp.toPx()
                                    translationY = floatY
                                    scaleX = 1f - (pageOffset.absoluteValue * 0.06f)
                                    scaleY = 1f - (pageOffset.absoluteValue * 0.06f)
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(palette.photoStageBg)
                                .border(1.dp, palette.photoStageBorder, RoundedCornerShape(18.dp))
                        ) {
                            SmartOfferImage(
                                imageUrl = offer.imageUrl,
                                affiliateUrl = offer.affiliateUrl,
                                contentDescription = offer.title,
                                contentScale = ContentScale.Fit,
                                fallbackIconSize = 34.dp,
                                decodeSizePx = 420,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                            )
                        }

                        if (offer.discountPercent > 0L) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.discountPillBg)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "-${offer.discountPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = palette.discountPillText
                                )
                            }
                        }
                    }
                }

                // Bottom Footer: Store / Coupon metadata + High-Contrast Theme-Matched CTA Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(platformAccentColor(offer.platformEnum()))
                        )
                        Text(
                            text = offer.platformEnum().displayName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.metaColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (offer.couponCode.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.timerBoxBg)
                                    .border(0.6.dp, palette.timerBoxBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocalOffer,
                                    contentDescription = null,
                                    tint = palette.timerText,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = offer.couponCode,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.timerText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.ctaContainer)
                            .padding(horizontal = 12.dp, vertical = 6.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Ver oferta",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.ctaContent,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = palette.ctaContent,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Isolated 1-second rolling block countdown (`HH : MM : SS`) so only these 3 compact tiles
 * recompose every second while the rest of the Hero Carousel stays static in Compose.
 */
@Composable
private fun FrontMkCountdownBlocks(
    endsAtMillis: Long,
    boxBg: Color,
    boxBorder: Color,
    textColor: Color,
    colonColor: Color,
    pulseBreathProvider: () -> Float
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAtMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val effectiveEnd = remember(endsAtMillis, nowMillis / 60_000L) {
        if (endsAtMillis > nowMillis) {
            endsAtMillis
        } else {
            Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
        }
    }

    val totalSeconds = ((effectiveEnd - nowMillis) / 1000L).coerceAtLeast(0L)
    val hours = ((totalSeconds / 3600L).coerceAtMost(99L)).toString().padStart(2, '0')
    val minutes = ((totalSeconds % 3600L) / 60L).toString().padStart(2, '0')
    val seconds = (totalSeconds % 60L).toString().padStart(2, '0')

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.semantics {
            contentDescription = "Termina em $hours horas, $minutes minutos e $seconds segundos"
        }
    ) {
        CountdownUnitTile(value = hours, bg = boxBg, border = boxBorder, textColor = textColor)
        Text(
            text = ":",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = colonColor,
            modifier = Modifier.graphicsLayer {
                alpha = 0.45f + (pulseBreathProvider() * 0.55f)
            }
        )
        CountdownUnitTile(value = minutes, bg = boxBg, border = boxBorder, textColor = textColor)
        Text(
            text = ":",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = colonColor,
            modifier = Modifier.graphicsLayer {
                alpha = 0.45f + (pulseBreathProvider() * 0.55f)
            }
        )
        CountdownUnitTile(value = seconds, bg = boxBg, border = boxBorder, textColor = textColor)
    }
}

@Composable
private fun CountdownUnitTile(
    value: String,
    bg: Color,
    border: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.7.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 5.5.dp, vertical = 2.5.dp)
    ) {
        RollingNumericText(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ).tabularNumbers(),
            color = textColor
        )
    }
}

/**
 * GPU-drawn animated stock urgency bar with smooth spring fill + luminous tip pulse dot.
 */
@Composable
private fun FrontMkStockUrgencyBar(
    stockCount: Long,
    conversionCount: Long,
    trackColor: Color,
    fillStart: Color,
    fillEnd: Color,
    labelColor: Color,
    pulseBreathProvider: () -> Float
) {
    val (targetFillRatio, statusText) = remember(stockCount, conversionCount) {
        when {
            stockCount in 1L..5L -> {
                val ratio = (1f - (stockCount / 10f)).coerceIn(0.75f, 0.94f)
                ratio to "Últimas $stockCount un. disponíveis"
            }
            stockCount in 6L..15L -> {
                val ratio = (0.76f - ((stockCount - 6L) * 0.02f)).coerceIn(0.56f, 0.78f)
                ratio to "Restam $stockCount un. em estoque"
            }
            stockCount > 15L && conversionCount > 0L -> {
                val total = (conversionCount + stockCount).toFloat().coerceAtLeast(1f)
                val soldFraction = (conversionCount / total).coerceIn(0.24f, 0.88f)
                val pct = (soldFraction * 100f).toInt()
                soldFraction to "$pct% vendido • $stockCount un."
            }
            stockCount > 15L -> {
                0.42f to "Estoque limitado • $stockCount un."
            }
            conversionCount > 0L -> {
                0.76f to "Alta procura • $conversionCount pedidos"
            }
            else -> {
                0.60f to "Promoção relâmpago ativa"
            }
        }
    }

    val animatedFillState = animateFloatAsState(
        targetValue = targetFillRatio,
        animationSpec = LumeMotionTokens.expressiveSpatial(),
        label = "flash_urgency_bar_fill"
    )

    val fillBrush = remember(fillStart, fillEnd) {
        Brush.horizontalGradient(colors = listOf(fillStart, fillEnd))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .drawBehind {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        color = trackColor,
                        size = size,
                        cornerRadius = corner
                    )
                    val filledWidth = (size.width * animatedFillState.value).coerceIn(size.height, size.width)
                    drawRoundRect(
                        brush = fillBrush,
                        size = Size(filledWidth, size.height),
                        cornerRadius = corner
                    )
                    // Subtle luminous pulse tip at the leading edge
                    val pulse = pulseBreathProvider()
                    val tipCenter = Offset(filledWidth - (size.height * 0.5f), size.height * 0.5f)
                    drawCircle(
                        color = fillEnd.copy(alpha = 0.25f + (pulse * 0.30f)),
                        radius = size.height * (0.70f + pulse * 0.35f),
                        center = tipCenter
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = size.height * 0.32f,
                        center = tipCenter
                    )
                }
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FrontMkFlashEmptySlide(
    style: FrontMkFlashVisualStyle,
    headline: String,
    onExploreSearch: () -> Unit
) {
    val palette = rememberSlidePalette(style)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = LumeMotionTokens.tactilePress(),
        label = "flash_empty_press"
    )
    Surface(
        onClick = onExploreSearch,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val bgBrush = Brush.linearGradient(
                        colors = listOf(palette.bgStart, palette.bgMid, palette.bgEnd),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                    val auraBrush = Brush.radialGradient(
                        colors = listOf(palette.primaryAuraColor, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.22f),
                        radius = size.maxDimension * 0.65f
                    )
                    onDrawBehind {
                        drawRect(brush = bgBrush)
                        drawRect(brush = auraBrush)
                    }
                }
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.tagContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = palette.tagContent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "OFERTAS RELÂMPAGO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.tagContent
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.titleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Preços e estoques atualizados automaticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.ctaContainer)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Explorar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.ctaContent
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = palette.ctaContent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
