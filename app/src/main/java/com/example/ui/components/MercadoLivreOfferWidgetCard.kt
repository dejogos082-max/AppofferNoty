package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.SpringAnimatedActionIcon
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainerLight
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.SapphireContainerLight
import com.example.ui.theme.SapphireLight
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters

private val OfferCardShape = RoundedCornerShape(16.dp)
private val OfferPillShape = RoundedCornerShape(6.dp)
private val OfferCouponShape = RoundedCornerShape(5.dp)
private val FavoriteButtonBorderColor = Color(0xFFE4E8F0)
private val FavoriteInactiveTint = Color(0xFF5B6472)

/**
 * Compact 2-column vertical offer widget card engineered for smooth 120Hz LazyVerticalGrid scrolling.
 *
 * Optimizations:
 * - Zero nested decorative Surfaces or idle RenderNode shadows (crisp borders + lightweight Box/Row chips).
 * - Memorized BRL currency & economy strings keyed on offer values.
 * - Bounded Coil decode size (420px) with crossfade disabled in fast-scrolling grid cells.
 * - GPU press scale only activates while pressed; idle cards skip offscreen layer work.
 */
@Composable
fun MercadoLivreOfferWidgetCard(
    offer: AffiliateOffer,
    isFavorite: Boolean,
    hasAlert: Boolean,
    onSelectDetail: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    val platform = remember(offer.platform) { offer.platformEnum() }
    val platformAccent = platformAccentColor(platform)

    val originalPriceText = remember(offer.originalPrice, offer.promoPrice) {
        if (offer.originalPrice > offer.promoPrice) Formatters.formatBrl(offer.originalPrice) else null
    }
    val promoPriceText = remember(offer.promoPrice) {
        Formatters.formatBrl(offer.promoPrice)
    }
    val discountLabel = remember(offer.discountPercent) {
        if (offer.discountPercent > 0L) "${offer.discountPercent}% OFF" else null
    }
    val economyText = remember(offer.couponCode, offer.promoPrice, offer.originalPrice, offer.category) {
        when {
            offer.couponCode.isNotBlank() -> null
            offer.promoPrice >= 100.0 -> "em 10x ${Formatters.formatBrl(offer.promoPrice / 10.0)}"
            offer.originalPrice > offer.promoPrice -> "Economize ${Formatters.formatBrl(offer.originalPrice - offer.promoPrice)}"
            else -> offer.category
        }
    }
    val isEconomyHighlight = offer.couponCode.isBlank() &&
        (offer.promoPrice >= 100.0 || offer.originalPrice > offer.promoPrice)

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "offer_widget_press_scale"
    )

    val borderStroke = if (isSelected) {
        BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f))
    }

    val scaleModifier = if (pressScale != 1f) {
        Modifier.graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
    } else {
        Modifier
    }

    Surface(
        onClick = onSelectDetail,
        interactionSource = interactionSource,
        shape = OfferCardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isSelected) 2.dp else 0.dp,
        shadowElevation = if (isSelected) 3.dp else 0.dp,
        border = borderStroke,
        modifier = modifier
            .fillMaxWidth()
            .then(scaleModifier)
            .testTag("offer_card_${offer.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Clean Pure-White Studio Image Stage + Floating Badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.08f)
                    .background(PureWhiteSurface)
            ) {
                SmartOfferImage(
                    imageUrl = offer.imageUrl,
                    affiliateUrl = offer.affiliateUrl,
                    contentDescription = offer.title,
                    contentScale = ContentScale.Fit,
                    fallbackIconSize = 36.dp,
                    enableCrossfade = false,
                    decodeSizePx = 420,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )

                // Conditional top-left promo pill ("RELÂMPAGO" or "OFERTA DO DIA")
                if (offer.flashDeal) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 8.dp)
                            .clip(OfferPillShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "RELÂMPAGO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                    }
                } else if (offer.discountPercent >= 30L) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 8.dp)
                            .clip(OfferPillShape)
                            .background(SapphireContainerLight)
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "OFERTA DO DIA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.25.sp
                            ),
                            color = SapphireLight,
                            maxLines = 1
                        )
                    }
                }

                // Floating circular Favorite button (48dp accessible touch target)
                val favLabel = if (isFavorite) "Remover dos favoritos" else "Salvar nos favoritos"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = onToggleFavorite
                        )
                        .testTag("favorite_button_${offer.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(PureWhiteSurface.copy(alpha = 0.94f))
                            .border(0.7.dp, FavoriteButtonBorderColor, CircleShape)
                    ) {
                        SpringAnimatedActionIcon(
                            isActive = isFavorite,
                            activeIcon = Icons.Filled.Favorite,
                            inactiveIcon = Icons.Outlined.FavoriteBorder,
                            contentDescription = favLabel,
                            activeTint = Color(0xFFEF4444),
                            inactiveTint = FavoriteInactiveTint,
                            iconSize = 18.dp
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
            )

            // 2. Structured Product Info Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Fixed 2-line product title for crisp grid symmetry
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Original strikethrough price (reserved 15dp slot so promo prices align across rows)
                Box(
                    modifier = Modifier.height(15.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (originalPriceText != null) {
                        Text(
                            text = originalPriceText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                textDecoration = TextDecoration.LineThrough
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Promo price + emerald "% OFF" inline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = promoPriceText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = OutfitFontFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ).tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (discountLabel != null) {
                        Text(
                            text = discountLabel,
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

                // Smart 1-line economy / coupon / installment cue (fixed 18dp height)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (offer.couponCode.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(OfferCouponShape)
                                .background(EmeraldContainerLight)
                                .padding(horizontal = 5.dp, vertical = 1.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalOffer,
                                contentDescription = null,
                                tint = EmeraldConversion,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Cupom ${offer.couponCode}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = EmeraldConversion,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (economyText != null) {
                        Text(
                            text = economyText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isEconomyHighlight) FontWeight.Medium else FontWeight.Normal
                            ).tabularNumbers(),
                            color = if (isEconomyHighlight) EmeraldConversion else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Compact Footer: Store micro-badge + subtle urgency or alert indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactPlatformMicroBadge(
                        platform = platform,
                        dotColor = platformAccent,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (offer.stockCount in 1L..5L) {
                            Text(
                                text = "Restam ${offer.stockCount}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = AmberWarning,
                                maxLines = 1
                            )
                        }
                        if (hasAlert) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "Alerta de preço ativo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPlatformMicroBadge(
    platform: AffiliatePlatform,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(OfferPillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), OfferPillShape)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = platform.displayName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Matching 2-column vertical widget shimmer skeleton rendered in the Draw phase (0 recompositions/sec).
 */
@Composable
fun ShimmerOfferWidgetPlaceholder(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "offer_widget_shimmer")
    val shimmerProgressState = infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "offer_widget_shimmer_progress"
    )

    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerLowest
    val shimmerDrawModifier = Modifier.drawWithCache {
        val bandWidth = (size.width * 0.72f).coerceAtLeast(160f)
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
        shape = OfferCardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.08f)
                    .then(shimmerDrawModifier)
            )
            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(13.dp)
                        .clip(OfferPillShape)
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(13.dp)
                        .clip(OfferPillShape)
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.70f)
                        .height(18.dp)
                        .clip(OfferPillShape)
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.48f)
                        .height(14.dp)
                        .clip(OfferPillShape)
                        .then(shimmerDrawModifier)
                )
            }
        }
    }
}
