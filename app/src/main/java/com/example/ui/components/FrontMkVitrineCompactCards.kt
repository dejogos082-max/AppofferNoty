package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.MidnightEmerald
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import com.example.util.FrontMkProductVideoParser
import kotlin.math.abs

private val CategoryTintPaletteLight = listOf(
    Color(0xFF4F46E5), // Indigo
    Color(0xFF0D9488), // Teal
    Color(0xFFEA580C), // Terracotta Orange
    Color(0xFF059669), // Emerald
    Color(0xFF7C3AED), // Violet
    Color(0xFF0284C7), // Ocean Blue
    Color(0xFFD97706), // Amber
    Color(0xFFDB2777)  // Rose
)

private val CategoryTintPaletteDark = listOf(
    Color(0xFF818CF8),
    Color(0xFF2DD4BF),
    Color(0xFFFB923C),
    Color(0xFF34D399),
    Color(0xFFA78BFA),
    Color(0xFF38BDF8),
    Color(0xFFFBBF24),
    Color(0xFFF472B6)
)

@Composable
private fun rememberCategoryAccent(categoryKey: String, isDark: Boolean): Color {
    return remember(categoryKey, isDark) {
        val palette = if (isDark) CategoryTintPaletteDark else CategoryTintPaletteLight
        val idx = abs(categoryKey.lowercase().hashCode()) % palette.size
        palette[idx]
    }
}

/**
 * Compact styled category card for the Vitrine home screen.
 * Replaces plain text chips with a scannable icon tile, category tint, and crisp selection state.
 */
@Composable
fun FrontMkCompactCategoryCard(
    category: OfferCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val accent = rememberCategoryAccent(category.name, isDark)
    val interactionSource = remember { MutableInteractionSource() }

    val containerColor by animateColorAsState(
        targetValue = when {
            selected && isDark -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            isDark -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "compact_category_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "compact_category_border"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .width(96.dp)
            .minimumInteractiveComponentSize()
            .frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.94f)
            .testTag("compact_category_card_${category.name}"),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isDark) 0.dp else if (selected) 2.dp else 1.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(initialScale = 0.55f, animationSpec = LumeMotionTokens.iconPopSpring()) + fadeIn(),
                exit = scaleOut(targetScale = 0.55f, animationSpec = LumeMotionTokens.fastSpatial()) + fadeOut(),
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.28f else 0.16f)
                            } else {
                                accent.copy(alpha = if (isDark) 0.18f else 0.12f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIconFor(category.iconKey, category.name),
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = category.name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    ),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Compact horizontal highlight card with real product photo, % OFF badge, optional video badge,
 * and tabular BRL pricing for the "Para Você" and "Relâmpago" Vitrine carousels.
 */
@Composable
fun FrontMkCompactHighlightCard(
    offer: AffiliateOffer,
    isFlashStyle: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val hasVideo = remember(offer.videoUrl) { FrontMkProductVideoParser.isValidVideoLink(offer.videoUrl) }
    val storeAccent = remember(offer.platform) { platformAccentColor(offer.platformEnum()) }
    val interactionSource = remember { MutableInteractionSource() }

    val cardBg = if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary
            isFlashStyle && isDark -> Color(0xFFF59E0B).copy(alpha = 0.42f)
            isFlashStyle -> Color(0xFFF59E0B).copy(alpha = 0.45f)
            isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "compact_highlight_border"
    )
    val priceColor = if (isDark) MidnightEmerald else EmeraldConversion
    val discountBg = if (isFlashStyle) Color(0xFFF59E0B) else EmeraldConversion
    val discountFg = if (isFlashStyle) Color(0xFF1A1200) else Color.White

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .width(168.dp)
            .frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.96f)
            .semantics(mergeDescendants = true) {
                contentDescription = "${offer.title}, ${Formatters.formatBrl(offer.promoPrice)}"
            }
            .testTag("compact_highlight_card_${offer.id}"),
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isDark) 0.dp else 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top real product photo stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (isDark) Color(0xFF1F2536) else PureWhiteSurface)
            ) {
                SmartOfferImage(
                    imageUrl = offer.imageUrl,
                    affiliateUrl = offer.affiliateUrl,
                    contentDescription = offer.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )

                // Top-left % OFF pill
                if (offer.discountPercent > 0) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = discountBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (isFlashStyle) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = discountFg,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                            Text(
                                text = "-${offer.discountPercent}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.5.sp
                                ).tabularNumbers(),
                                color = discountFg
                            )
                        }
                    }
                }

                // Top-right mini video play badge when product video is attached
                if (hasVideo) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        shape = CircleShape,
                        color = Color(0xCC0B101D),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Possui vídeo",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Bottom product details
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Store dot + short label
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(storeAccent)
                    )
                    Text(
                        text = offer.platformEnum().displayName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Fixed 2-line title for uniform carousel height
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(1.dp))

                // Original price (strikethrough)
                val hasDiscount = offer.originalPrice > offer.promoPrice
                Text(
                    text = if (hasDiscount) Formatters.formatBrl(offer.originalPrice) else " ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        textDecoration = if (hasDiscount) TextDecoration.LineThrough else TextDecoration.None
                    ).tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1
                )

                // Promotional price
                Text(
                    text = Formatters.formatBrl(offer.promoPrice),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    ).tabularNumbers(),
                    color = priceColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
