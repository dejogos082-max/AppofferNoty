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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Compact Mercado Livre–style vertical offer widget card tailored for a 2-column Vitrine grid.
 *
 * Visual rhythm:
 * 1. Clean pure-white product photo stage (1.08:1) with top-left promo pill & floating circular favorite button.
 * 2. Fixed 2-line title for balanced row heights without expensive IntrinsicSize passes.
 * 3. Strikethrough original price slot + high-contrast Outfit promo price paired inline with emerald `% OFF`.
 * 4. Smart 1-line economy cue (active coupon chip, estimated 10x installment, or BRL savings).
 * 5. Compact store micro-badge + subtle stock urgency or active alert indicator.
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
    val platform = offer.platformEnum()
    val platformAccent = platformAccentColor(platform)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ml_widget_press_scale"
    )

    val cardShape = RoundedCornerShape(16.dp)
    val borderStroke = if (isSelected) {
        BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f))
    }

    Surface(
        onClick = onSelectDetail,
        interactionSource = interactionSource,
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        shadowElevation = if (isSelected) 4.dp else 1.5.dp,
        border = borderStroke,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )

                // Conditional top-left promo pill ("RELÂMPAGO" or "OFERTA DO DIA")
                if (offer.flashDeal) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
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
                    }
                } else if (offer.discountPercent >= 30L) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SapphireContainerLight,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp, top = 8.dp)
                    ) {
                        Text(
                            text = "OFERTA DO DIA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.25.sp
                            ),
                            color = SapphireLight,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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
                    Surface(
                        shape = CircleShape,
                        color = PureWhiteSurface.copy(alpha = 0.94f),
                        shadowElevation = 2.dp,
                        border = BorderStroke(0.7.dp, Color(0xFFE4E8F0)),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            SpringAnimatedActionIcon(
                                isActive = isFavorite,
                                activeIcon = Icons.Filled.Favorite,
                                inactiveIcon = Icons.Outlined.FavoriteBorder,
                                contentDescription = favLabel,
                                inactiveTint = Color(0xFF5B6472),
                                iconSize = 18.dp
                            )
                        }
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
                    if (offer.originalPrice > offer.promoPrice) {
                        Text(
                            text = Formatters.formatBrl(offer.originalPrice),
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

                // Promo price + Mercado Livre green "% OFF" inline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Formatters.formatBrl(offer.promoPrice),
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
                    if (offer.discountPercent > 0L) {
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

                // Smart 1-line economy / coupon / installment cue (fixed 18dp height)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    when {
                        offer.couponCode.isNotBlank() -> {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = EmeraldContainerLight
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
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
                            }
                        }

                        offer.promoPrice >= 100.0 -> {
                            Text(
                                text = "em 10x ${Formatters.formatBrl(offer.promoPrice / 10.0)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ).tabularNumbers(),
                                color = EmeraldConversion,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        offer.originalPrice > offer.promoPrice -> {
                            Text(
                                text = "Economize ${Formatters.formatBrl(offer.originalPrice - offer.promoPrice)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ).tabularNumbers(),
                                color = EmeraldConversion,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        else -> {
                            Text(
                                text = offer.category,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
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
}

/**
 * Matching 2-column vertical widget shimmer skeleton rendered in the Draw phase (0 recompositions/sec).
 */
@Composable
fun ShimmerOfferWidgetPlaceholder(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "ml_widget_shimmer")
    val shimmerXState = infinite.animateFloat(
        initialValue = -260f,
        targetValue = 760f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ml_widget_shimmer_x"
    )

    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerLowest
    val shimmerDrawModifier = Modifier.drawBehind {
        val x = shimmerXState.value
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(x, 0f),
                end = Offset(x + 220f, 150f)
            )
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(13.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.70f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerDrawModifier)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.48f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerDrawModifier)
                )
            }
        }
    }
}
