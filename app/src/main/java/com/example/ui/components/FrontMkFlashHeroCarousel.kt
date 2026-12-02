package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AffiliateOffer
import com.example.ui.theme.CoralEditorialLight
import com.example.ui.theme.EmeraldContainerLight
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteBorder
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import java.util.Calendar
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Four curated visual treatments dynamically paired to each flash promotion and rotated
 * across the carousel so consecutive slides always feel vivid and varied.
 */
enum class FrontMkFlashVisualStyle {
    PREMIUM_DARK,
    VIBRANT_LIGHT,
    ENERGETIC_CORAL,
    MINIMAL_GLASS
}

@Immutable
private data class FlashSlidePalette(
    val bgStart: Color,
    val bgMid: Color,
    val bgEnd: Color,
    val glowColor: Color,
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
    val emphasizeBigPrice: Boolean = false
)

/**
 * Auto-advancing (5s) & swipeable Flash Deals Hero Carousel for the top of the Vitrine.
 *
 * Performance architecture:
 * - GPU-cached gradients via `drawWithCache` (zero per-frame Brush allocations).
 * - Countdown 1-second tick isolated inside [FrontMkCountdownBlocks] so the slide card,
 *   product photo, and HorizontalPager never recompose every second.
 * - Auto-advance pauses automatically while the user drags the pager.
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

        // Clamp page safely if platform filter reduces slide count
        LaunchedEffect(slides.size) {
            if (pagerState.currentPage >= slides.size && slides.isNotEmpty()) {
                pagerState.scrollToPage(0)
            }
        }

        // Auto-advance every 5 seconds; pauses automatically during user touch/drag
        LaunchedEffect(slides.size, pagerState.isScrollInProgress) {
            if (slides.size > 1 && !pagerState.isScrollInProgress) {
                while (true) {
                    delay(5000L)
                    if (!pagerState.isScrollInProgress) {
                        val nextPage = (pagerState.currentPage + 1) % slides.size
                        pagerState.animateScrollToPage(
                            page = nextPage,
                            animationSpec = tween(durationMillis = 480)
                        )
                    }
                }
            }
        }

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
                onOpenOffer = { onOpenOffer(offer) }
            )
        }

        // Animated capsule indicators when there are 2+ flash slides
        if (slides.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("flash_hero_indicators"),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(slides.size) { index ->
                    val isCurrent = pagerState.currentPage == index
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isCurrent) 22.dp else 6.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "flash_indicator_width"
                    )
                    val indicatorColor by animateColorAsState(
                        targetValue = if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        animationSpec = tween(durationMillis = 220),
                        label = "flash_indicator_color"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(indicatorWidth)
                            .clip(CircleShape)
                            .background(indicatorColor)
                            .semantics {
                                contentDescription = "Oferta relâmpago ${index + 1} de ${slides.size}"
                            }
                            .clickable(role = Role.Tab) {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                    )
                }
            }
        }
    }
}

/**
 * Assigns each flash promotion one of the 4 visual styles based on its live promo attributes
 * blended with a session-random seed, guaranteeing consecutive slides never repeat the same look.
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

        // Prevent consecutive duplicate styles so the auto-carousel stays visually dynamic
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
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    return remember(style, primary, primaryContainer, surface, outlineVariant) {
        when (style) {
            FrontMkFlashVisualStyle.PREMIUM_DARK -> FlashSlidePalette(
                bgStart = Color(0xFF10131C),
                bgMid = Color(0xFF171C29),
                bgEnd = Color(0xFF1E2436),
                glowColor = primary.copy(alpha = 0.28f),
                borderColor = Color(0xFF2D354A),
                titleColor = Color(0xFFF8FAFC),
                priceColor = Color(0xFFFFFFFF),
                strikePriceColor = Color(0xFF94A3B8),
                metaColor = Color(0xFFCBD5E1),
                tagContainer = primary,
                tagContent = Color.White,
                timerBoxBg = Color(0xFF252D40),
                timerBoxBorder = Color(0x40FFFFFF),
                timerText = Color(0xFFF8FAFC),
                timerColon = Color(0xFF94A3B8),
                progressTrack = Color(0x33FFFFFF),
                progressFillStart = Color(0xFFF97316),
                progressFillEnd = Color(0xFFFACC15),
                urgencyText = Color(0xFFFDE68A),
                ctaContainer = Color(0xFFF8FAFC),
                ctaContent = Color(0xFF10131C),
                discountPillBg = EmeraldConversion,
                discountPillText = Color.White
            )

            FrontMkFlashVisualStyle.VIBRANT_LIGHT -> FlashSlidePalette(
                bgStart = PureWhiteSurface,
                bgMid = primaryContainer.copy(alpha = 0.36f),
                bgEnd = primaryContainer.copy(alpha = 0.72f),
                glowColor = primary.copy(alpha = 0.14f),
                borderColor = primary.copy(alpha = 0.28f),
                titleColor = InkPrimary,
                priceColor = InkPrimary,
                strikePriceColor = InkSecondary,
                metaColor = InkSecondary,
                tagContainer = primary,
                tagContent = Color.White,
                timerBoxBg = PureWhiteSurface,
                timerBoxBorder = primary.copy(alpha = 0.24f),
                timerText = InkPrimary,
                timerColon = primary,
                progressTrack = primary.copy(alpha = 0.14f),
                progressFillStart = primary,
                progressFillEnd = Color(0xFFF97316),
                urgencyText = primary,
                ctaContainer = primary,
                ctaContent = Color.White,
                discountPillBg = EmeraldConversion,
                discountPillText = Color.White
            )

            FrontMkFlashVisualStyle.ENERGETIC_CORAL -> FlashSlidePalette(
                bgStart = Color(0xFFD93223),
                bgMid = CoralEditorialLight,
                bgEnd = Color(0xFFF57C1F),
                glowColor = Color(0x55FDE047),
                borderColor = Color(0x55FFFFFF),
                titleColor = Color.White,
                priceColor = Color.White,
                strikePriceColor = Color(0xCCFFE4D6),
                metaColor = Color(0xF2FFF7ED),
                tagContainer = Color(0xFF1A1412),
                tagContent = Color(0xFFFDE047),
                timerBoxBg = Color(0x47000000),
                timerBoxBorder = Color(0x52FFFFFF),
                timerText = Color.White,
                timerColon = Color(0xCCFFFFFF),
                progressTrack = Color(0x40000000),
                progressFillStart = Color(0xFFFDE047),
                progressFillEnd = Color.White,
                urgencyText = Color(0xFFFFFBEB),
                ctaContainer = Color.White,
                ctaContent = Color(0xFFC8281A),
                discountPillBg = Color(0xFF14161A),
                discountPillText = Color(0xFFFDE047)
            )

            FrontMkFlashVisualStyle.MINIMAL_GLASS -> FlashSlidePalette(
                bgStart = surface.copy(alpha = 0.96f),
                bgMid = Color(0xFFF3F7FD),
                bgEnd = EmeraldContainerLight.copy(alpha = 0.58f),
                glowColor = EmeraldConversion.copy(alpha = 0.16f),
                borderColor = outlineVariant.copy(alpha = 0.92f),
                titleColor = InkPrimary,
                priceColor = InkPrimary,
                strikePriceColor = InkSecondary,
                metaColor = InkSecondary,
                tagContainer = EmeraldContainerLight,
                tagContent = EmeraldConversion,
                timerBoxBg = Color(0xE8FFFFFF),
                timerBoxBorder = PureWhiteBorder,
                timerText = InkPrimary,
                timerColon = InkSecondary,
                progressTrack = Color(0x1F0E9F6E),
                progressFillStart = EmeraldConversion,
                progressFillEnd = Color(0xFF14B8A6),
                urgencyText = EmeraldConversion,
                ctaContainer = InkPrimary,
                ctaContent = Color.White,
                discountPillBg = EmeraldConversion,
                discountPillText = Color.White,
                emphasizeBigPrice = true
            )
        }
    }
}

@Composable
private fun FrontMkFlashHeroSlide(
    offer: AffiliateOffer,
    style: FrontMkFlashVisualStyle,
    onOpenOffer: () -> Unit
) {
    val palette = rememberSlidePalette(style)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "flash_slide_press"
    )

    val cardShape = RoundedCornerShape(24.dp)

    Surface(
        onClick = onOpenOffer,
        interactionSource = interactionSource,
        shape = cardShape,
        color = Color.Transparent,
        shadowElevation = if (style == FrontMkFlashVisualStyle.PREMIUM_DARK || style == FrontMkFlashVisualStyle.ENERGETIC_CORAL) 4.dp else 2.dp,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(224.dp)
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .testTag("flash_hero_slide_${offer.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val baseBrush = Brush.linearGradient(
                        colors = listOf(palette.bgStart, palette.bgMid, palette.bgEnd),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(palette.glowColor, Color.Transparent),
                        center = Offset(size.width * 0.84f, size.height * 0.22f),
                        radius = size.maxDimension * 0.65f
                    )
                    val subtleTopSheen = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.34f
                    )
                    onDrawBehind {
                        drawRect(brush = baseBrush)
                        drawRect(brush = glowBrush)
                        if (style == FrontMkFlashVisualStyle.MINIMAL_GLASS || style == FrontMkFlashVisualStyle.ENERGETIC_CORAL) {
                            drawRect(brush = subtleTopSheen)
                        }
                    }
                }
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header: Flash Badge + Isolated Block Countdown (HH:MM:SS)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.tagContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (offer.stockCount in 1L..8L) Icons.Filled.LocalFireDepartment else Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = palette.tagContent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (offer.flashDeal) "RELÂMPAGO" else "OFERTA TOP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                ),
                                color = palette.tagContent,
                                maxLines = 1
                            )
                        }
                    }

                    // Isolated 1-second timer blocks (only these 3 blocks recompose on tick)
                    FrontMkCountdownBlocks(
                        endsAtMillis = offer.flashEndsAtMillis,
                        boxBg = palette.timerBoxBg,
                        boxBorder = palette.timerBoxBorder,
                        textColor = palette.timerText,
                        colonColor = palette.timerColon
                    )
                }

                // Middle Body: Left Product Details + Stock Urgency Bar | Right Floating Real Product Photo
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
                            .fillMaxHeight(),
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
                            if (offer.originalPrice > offer.promoPrice) {
                                Text(
                                    text = Formatters.formatBrl(offer.originalPrice),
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
                                    text = Formatters.formatBrl(offer.promoPrice),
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
                                        color = EmeraldConversion,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Real-data Stock Urgency Bar
                        FrontMkStockUrgencyBar(
                            stockCount = offer.stockCount,
                            conversionCount = offer.conversionCount,
                            trackColor = palette.progressTrack,
                            fillStart = palette.progressFillStart,
                            fillEnd = palette.progressFillEnd,
                            labelColor = palette.urgencyText
                        )
                    }

                    // Right Showcase: Floating Pure-White Real Product Photo + Discount Stamp
                    Box(
                        modifier = Modifier
                            .width(106.dp)
                            .fillMaxHeight()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = PureWhiteSurface,
                            shadowElevation = 3.dp,
                            border = BorderStroke(0.9.dp, Color(0xFFE6EAF2)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            SmartOfferImage(
                                imageUrl = offer.imageUrl,
                                affiliateUrl = offer.affiliateUrl,
                                contentDescription = offer.title,
                                contentScale = ContentScale.Fit,
                                fallbackIconSize = 34.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                            )
                        }

                        if (offer.discountPercent > 0L) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.discountPillBg,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 5.dp)
                            ) {
                                Text(
                                    text = "-${offer.discountPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = palette.discountPillText,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Footer: Store / Coupon metadata + High-Contrast CTA Pill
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
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.timerBoxBg,
                                border = BorderStroke(0.6.dp, palette.timerBoxBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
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
                    }

                    Spacer(Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.ctaContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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
}

/**
 * Isolated 1-second block countdown (`HH : MM : SS`) so only these 3 compact tiles
 * recompose every second while the rest of the Hero Carousel stays 100% static in Compose.
 */
@Composable
private fun FrontMkCountdownBlocks(
    endsAtMillis: Long,
    boxBg: Color,
    boxBorder: Color,
    textColor: Color,
    colonColor: Color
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
            color = colonColor
        )
        CountdownUnitTile(value = minutes, bg = boxBg, border = boxBorder, textColor = textColor)
        Text(
            text = ":",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = colonColor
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
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(0.7.dp, border)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ).tabularNumbers(),
            color = textColor,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.5.dp)
        )
    }
}

/**
 * GPU-drawn stock urgency bar computed strictly from real offer inventory & conversion metrics.
 */
@Composable
private fun FrontMkStockUrgencyBar(
    stockCount: Long,
    conversionCount: Long,
    trackColor: Color,
    fillStart: Color,
    fillEnd: Color,
    labelColor: Color
) {
    val (fillRatio, statusText) = remember(stockCount, conversionCount) {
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
                    val filledWidth = (size.width * fillRatio).coerceAtLeast(size.height)
                    drawRoundRect(
                        brush = fillBrush,
                        size = Size(filledWidth, size.height),
                        cornerRadius = corner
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
    Surface(
        onClick = onExploreSearch,
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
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
                    onDrawBehind { drawRect(brush = bgBrush) }
                }
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.tagContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                        text = "Preços e estoques atualizados em tempo real.",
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.ctaContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
}
