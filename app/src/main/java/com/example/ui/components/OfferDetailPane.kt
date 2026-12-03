package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.FrontMkEmptyStateEntrance
import com.example.core.designsystem.LumeLottieEmptyBadge
import com.example.core.designsystem.LumeLottieSuccessStamp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.PriceHistoryInteractiveChart
import com.example.core.designsystem.RollingNumericText
import com.example.core.designsystem.SpringAnimatedActionIcon
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import com.example.data.model.AffiliateOffer
import com.example.ui.theme.EmeraldContainerLight
import com.example.ui.theme.EmeraldConversion
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.MidnightEmerald
import com.example.ui.theme.MidnightEmeraldContainer
import com.example.ui.theme.MidnightEmeraldOnContainer
import com.example.ui.theme.MidnightHeroSpotlightBottom
import com.example.ui.theme.MidnightHeroSpotlightMid
import com.example.ui.theme.MidnightHeroSpotlightTop
import com.example.ui.theme.MonochromeLight
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PureWhiteSurface
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import com.example.util.FrontMkProductVideoParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfferDetailPane(
    offer: AffiliateOffer,
    isFavorite: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    hotDealMinDiscount: Int,
    @Suppress("UNUSED_PARAMETER") riveBadgeUrl: String,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenAffiliate: () -> Unit,
    onAddToCart: () -> Unit,
    onRegisterOrder: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAlert: () -> Unit,
    modifier: Modifier = Modifier,
    activeTargetPrice: Double? = null,
    priceHistory: List<PriceHistoryPoint> = emptyList(),
    priceStats: PriceHistoryStats = PriceHistoryStats(
        minPrice = offer.promoPrice,
        maxPrice = offer.promoPrice,
        avgPrice = offer.promoPrice,
        currentPrice = offer.promoPrice,
        isAllTimeLow = true
    ),
    marketContext: OfferMarketContext? = null,
    onShareOffer: (() -> Unit)? = null
) {
    val clipboard = LocalClipboardManager.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.25f
    var couponCopied by remember(offer.id) { mutableStateOf(false) }
    var showThermometerInfo by remember(offer.id) { mutableStateOf(false) }
    var expandPriceContext by remember(offer.id) { mutableStateOf(false) }

    LaunchedEffect(couponCopied) {
        if (couponCopied) {
            delay(2200L)
            couponCopied = false
        }
    }

    val hasProductVideo = remember(offer.videoUrl) {
        FrontMkProductVideoParser.isValidVideoLink(offer.videoUrl)
    }
    val savings = (offer.originalPrice - offer.promoPrice).coerceAtLeast(0.0)
    val emeraldPriceColor = if (isDarkTheme) MidnightEmerald else EmeraldConversion
    val emeraldPillBg = if (isDarkTheme) MidnightEmeraldContainer else EmeraldContainerLight
    val emeraldPillText = if (isDarkTheme) MidnightEmeraldOnContainer else Color(0xFF065F46)
    val primaryCtaColor = if (!isDarkTheme && MaterialTheme.colorScheme.primary == MonochromeLight) {
        Color(0xFF0A58EB)
    } else {
        MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("offer_detail_pane")
    ) {
        // Scrollable Product Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Top Full-Bleed Hero Gallery (Photo ⇄ Advanced Video Player)
            FrontMkDetailMediaGallery(
                offer = offer,
                hasProductVideo = hasProductVideo,
                isDarkTheme = isDarkTheme,
                hotDealMinDiscount = hotDealMinDiscount,
                showBackButton = showBackButton,
                isFavorite = isFavorite,
                onBack = onBack,
                onShareOffer = onShareOffer,
                onToggleFavorite = onToggleFavorite
            )

            // Main Padded Content Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 2. Title, Description, Emerald Price & Savings
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (offer.description.isNotBlank()) {
                        Text(
                            text = offer.description,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    if (offer.originalPrice > offer.promoPrice) {
                        Text(
                            text = Formatters.formatBrl(offer.originalPrice),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = TextDecoration.LineThrough
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RollingNumericText(
                            text = Formatters.formatBrl(offer.promoPrice),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = OutfitFontFamily,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = emeraldPriceColor
                        )
                        if (offer.discountPercent > 0L) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isDarkTheme) Color(0xFF134E2E) else EmeraldConversion,
                                border = if (isDarkTheme) BorderStroke(1.dp, MidnightEmerald.copy(alpha = 0.55f)) else null
                            ) {
                                Text(
                                    text = "-${offer.discountPercent}%",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = if (isDarkTheme) MidnightEmeraldOnContainer else Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (savings > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = emeraldPillBg,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocalOffer,
                                    contentDescription = null,
                                    tint = emeraldPriceColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Você economiza ${Formatters.formatBrl(savings)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ).tabularNumbers(),
                                    color = emeraldPillText
                                )
                            }
                        }
                    }
                }

                // Adaptive Inline Action Block (positioned directly below price & savings)
                FrontMkInlineActionSection(
                    storeDisplayName = offer.platformEnum().displayName,
                    inStock = offer.stockCount > 0,
                    isInCart = isInCart,
                    hasAlert = hasAlert,
                    activeTargetPrice = activeTargetPrice,
                    primaryCtaColor = primaryCtaColor,
                    isDarkTheme = isDarkTheme,
                    onOpenAffiliate = onOpenAffiliate,
                    onAddToCart = onAddToCart,
                    onToggleAlert = onToggleAlert,
                    onRegisterOrder = onRegisterOrder
                )

                // Interactive Coupon Card (preserved when couponCode exists)
                if (offer.couponCode.isNotBlank()) {
                    val couponInteraction = remember { MutableInteractionSource() }
                    val couponHaptics = LocalHapticFeedback.current
                    val couponBorderColor by animateColorAsState(
                        targetValue = if (couponCopied) emeraldPriceColor else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        animationSpec = LumeMotionTokens.gentleEffects(),
                        label = "couponBorderColor"
                    )
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(offer.couponCode))
                            couponHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            couponCopied = true
                        },
                        interactionSource = couponInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .frontMkElasticPress(interactionSource = couponInteraction, pressedScale = 0.975f)
                            .testTag("copy_coupon_button"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDarkTheme) 0.72f else 0.9f),
                        border = BorderStroke(1.dp, couponBorderColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CUPOM ATIVO",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = offer.couponCode,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            AnimatedContent(
                                targetState = couponCopied,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.86f, animationSpec = LumeMotionTokens.fastSpatial()) + fadeIn())
                                        .togetherWith(scaleOut(targetScale = 0.86f, animationSpec = LumeMotionTokens.fastSpatial()) + fadeOut())
                                },
                                label = "couponCopyMorph"
                            ) { copied ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (copied) {
                                        LumeLottieSuccessStamp(size = 26.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copiar cupom",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = if (copied) "Copiado!" else "Copiar",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (copied) emeraldPriceColor else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Termômetro da Oferta Card (Gradient Gauge + 3-Column Metrics Strip)
                FrontMkOfferThermometerCard(
                    offer = offer,
                    hotDealMinDiscount = hotDealMinDiscount,
                    isAllTimeLow = priceStats.isAllTimeLow,
                    isDarkTheme = isDarkTheme,
                    showInfoTip = showThermometerInfo,
                    onToggleInfo = { showThermometerInfo = !showThermometerInfo }
                )

                // 4. Histórico de Preços Card (Menor / Média / Maior + Chart)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("price_comparator_card"),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = if (isDarkTheme) 2.dp else 0.dp,
                    shadowElevation = if (isDarkTheme) 0.dp else 1.5.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Histórico de Preços",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { expandPriceContext = !expandPriceContext }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("price_history_see_more")
                            ) {
                                Text(
                                    text = if (expandPriceContext) "Ver menos" else "Ver mais",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDarkTheme) Color(0xFF9BA6BF) else primaryCtaColor
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = if (isDarkTheme) Color(0xFF9BA6BF) else primaryCtaColor,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        // Min (Highlighted Emerald) / Average / Max KPI Strip
                        val effectiveMin = if (priceStats.minPrice > 0.0) priceStats.minPrice else offer.promoPrice
                        val effectiveAvg = if (priceStats.avgPrice > 0.0) priceStats.avgPrice else offer.promoPrice
                        val effectiveMax = if (priceStats.maxPrice > 0.0) priceStats.maxPrice else maxOf(offer.originalPrice, offer.promoPrice)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceStatPill(
                                label = "Menor",
                                value = Formatters.formatBrl(effectiveMin),
                                highlighted = true,
                                isDarkTheme = isDarkTheme,
                                modifier = Modifier.weight(1f)
                            )
                            PriceStatPill(
                                label = "Média",
                                value = Formatters.formatBrl(effectiveAvg),
                                highlighted = false,
                                isDarkTheme = isDarkTheme,
                                modifier = Modifier.weight(1f)
                            )
                            PriceStatPill(
                                label = "Maior",
                                value = Formatters.formatBrl(effectiveMax),
                                highlighted = false,
                                isDarkTheme = isDarkTheme,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AnimatedVisibility(
                            visible = expandPriceContext || marketContext?.hasAnyVisibleContext == true,
                            enter = expandVertically(LumeMotionTokens.defaultSpatial()) + fadeIn(LumeMotionTokens.gentleEffects()),
                            exit = shrinkVertically() + fadeOut(LumeMotionTokens.gentleEffects())
                        ) {
                            val ctx = marketContext
                            val ptBr = remember { Locale.forLanguageTag("pt-BR") }
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("market_context_pills"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (ctx != null) {
                                    val lowestAcross = ctx.lowestAcrossStores
                                    if (lowestAcross != null && lowestAcross > 0.0) {
                                        val label = if (ctx.storeCount > 1) {
                                            "Menor em ${ctx.storeCount} lojas: ${Formatters.formatBrl(lowestAcross)}"
                                        } else {
                                            "Menor preço conferido: ${Formatters.formatBrl(lowestAcross)}"
                                        }
                                        CompactContextChip(text = label, isPositive = true)
                                    } else if (ctx.storeCount > 1) {
                                        CompactContextChip(text = "${ctx.storeCount} lojas acompanhadas", isPositive = false)
                                    }

                                    ctx.categoryVariation30dPercent?.let { variation ->
                                        val formatted = String.format(ptBr, "%+.1f%%", variation)
                                        CompactContextChip(
                                            text = "Categoria 30d: $formatted",
                                            isPositive = variation < 0.0
                                        )
                                    }

                                    val compLabel = ctx.componentLabel
                                    val compIndex = ctx.componentIndexBase100
                                    if (compLabel != null && compIndex != null) {
                                        val indexFmt = String.format(ptBr, "%.1f", compIndex)
                                        CompactContextChip(
                                            text = "Índice $compLabel: $indexFmt",
                                            isPositive = compIndex < 100.0
                                        )
                                    }
                                    if (!ctx.checkedDateLabel.isNullOrBlank()) {
                                        CompactContextChip(
                                            text = "Conferido ${ctx.checkedDateLabel}",
                                            isPositive = false
                                        )
                                    }
                                } else if (expandPriceContext) {
                                    CompactContextChip(
                                        text = if (priceStats.isAllTimeLow) "Menor preço já registrado" else "Acompanhamento contínuo ativo",
                                        isPositive = priceStats.isAllTimeLow
                                    )
                                }
                            }
                        }

                        PriceHistoryInteractiveChart(
                            points = priceHistory,
                            stats = priceStats
                        )
                    }
                }

                Spacer(Modifier.height(116.dp))
            }
        }
    }
}

@Composable
private fun FrontMkInlineActionSection(
    storeDisplayName: String,
    inStock: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    activeTargetPrice: Double?,
    primaryCtaColor: Color,
    isDarkTheme: Boolean,
    onOpenAffiliate: () -> Unit,
    onAddToCart: () -> Unit,
    onToggleAlert: () -> Unit,
    onRegisterOrder: () -> Unit
) {
    val alertLabel = when {
        hasAlert && activeTargetPrice != null && activeTargetPrice > 0.0 -> "Alvo Ativo"
        hasAlert -> "Alerta ON"
        else -> "Alertar Preço"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_inline_actions_container"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(20.dp),
            color = if (isDarkTheme) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            },
            tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkTheme) 0.55f else 0.72f)
            )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                val isCompactWidth = maxWidth < 336.dp

                val primaryCtaInteraction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAffiliate,
                        enabled = inStock,
                        interactionSource = primaryCtaInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .frontMkElasticPress(interactionSource = primaryCtaInteraction, pressedScale = 0.965f)
                            .testTag("detail_open_offer_button"),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryCtaColor,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (inStock) "Ir para $storeDisplayName" else "Oferta esgotada",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isCompactWidth) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DetailCompactPillButton(
                                    activeIcon = Icons.Filled.ShoppingCart,
                                    inactiveIcon = Icons.Filled.AddShoppingCart,
                                    label = if (isInCart) "No Carrinho" else "Carrinho",
                                    active = isInCart,
                                    enabled = inStock,
                                    onClick = onAddToCart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_add_cart_button")
                                )
                                DetailCompactPillButton(
                                    activeIcon = Icons.Filled.NotificationsActive,
                                    inactiveIcon = Icons.Outlined.NotificationsNone,
                                    label = alertLabel,
                                    active = hasAlert,
                                    enabled = true,
                                    bellWiggle = true,
                                    onClick = onToggleAlert,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_alert_button")
                                )
                            }
                            DetailCompactPillButton(
                                activeIcon = Icons.Filled.ShoppingBag,
                                inactiveIcon = Icons.Filled.ShoppingBag,
                                label = "Registrar Pedido",
                                active = false,
                                enabled = true,
                                onClick = onRegisterOrder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_register_order_button")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailCompactPillButton(
                                activeIcon = Icons.Filled.ShoppingCart,
                                inactiveIcon = Icons.Filled.AddShoppingCart,
                                label = if (isInCart) "No Carrinho" else "Carrinho",
                                active = isInCart,
                                enabled = inStock,
                                onClick = onAddToCart,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_add_cart_button")
                            )
                            DetailCompactPillButton(
                                activeIcon = Icons.Filled.NotificationsActive,
                                inactiveIcon = Icons.Outlined.NotificationsNone,
                                label = alertLabel,
                                active = hasAlert,
                                enabled = true,
                                bellWiggle = true,
                                onClick = onToggleAlert,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .testTag("detail_alert_button")
                            )
                            DetailCompactPillButton(
                                activeIcon = Icons.Filled.ShoppingBag,
                                inactiveIcon = Icons.Filled.ShoppingBag,
                                label = "Registrar Pedido",
                                active = false,
                                enabled = true,
                                onClick = onRegisterOrder,
                                modifier = Modifier
                                    .weight(1.22f)
                                    .testTag("detail_register_order_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrontMkDetailMediaGallery(
    offer: AffiliateOffer,
    hasProductVideo: Boolean,
    isDarkTheme: Boolean,
    hotDealMinDiscount: Int,
    showBackButton: Boolean,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onShareOffer: (() -> Unit)?,
    onToggleFavorite: () -> Unit
) {
    val pageCount = if (hasProductVideo) 2 else 1
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })
    val coroutineScope = rememberCoroutineScope()

    val isFlashBadge = offer.flashDeal || offer.discountPercent >= hotDealMinDiscount

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(312.dp)
            .drawWithCache {
                val darkHeroBg = Brush.radialGradient(
                    colors = listOf(
                        MidnightHeroSpotlightMid,
                        MidnightHeroSpotlightTop,
                        MidnightHeroSpotlightBottom
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.maxDimension * 0.78f
                )
                onDrawBehind {
                    if (isDarkTheme) {
                        drawRect(brush = darkHeroBg)
                    } else {
                        drawRect(color = PureWhiteSurface)
                    }
                }
            }
            .testTag("detail_media_gallery")
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            if (page == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp, vertical = 34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Fit,
                        fallbackIconSize = 54.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                FrontMkAdvancedVideoPlayer(
                    videoUrl = offer.videoUrl,
                    productTitle = offer.title,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Floating Circular Top Navigation & Action Buttons (Back | Share + Favorite)
        val floatingBtnBg = if (isDarkTheme) Color(0x99121622) else PureWhiteSurface.copy(alpha = 0.94f)
        val floatingBtnBorder = if (isDarkTheme) Color(0x38FFFFFF) else Color(0xFFE4E8F0)
        val floatingIconTint = if (isDarkTheme) Color.White else Color(0xFF14161A)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                FloatingCircularActionIcon(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar para a lista",
                    bg = floatingBtnBg,
                    border = floatingBtnBorder,
                    tint = floatingIconTint,
                    onClick = onBack,
                    testTag = "detail_back_button"
                )
            } else {
                Spacer(Modifier.size(48.dp))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onShareOffer != null) {
                    FloatingCircularActionIcon(
                        icon = Icons.Filled.Share,
                        contentDescription = "Compartilhar oferta",
                        bg = floatingBtnBg,
                        border = floatingBtnBorder,
                        tint = floatingIconTint,
                        onClick = onShareOffer,
                        testTag = "detail_share_button"
                    )
                }
                FloatingCircularFavoriteIcon(
                    isFavorite = isFavorite,
                    bg = floatingBtnBg,
                    border = floatingBtnBorder,
                    inactiveTint = floatingIconTint,
                    onClick = onToggleFavorite,
                    testTag = "detail_favorite_button"
                )
            }
        }

        // Subtle Gallery Left/Right Navigation Chevrons when Video Slide Exists
        if (hasProductVideo && pagerState.currentPage == 0) {
            Surface(
                onClick = { coroutineScope.launch { pagerState.animateScrollToPage(1) } },
                shape = CircleShape,
                color = floatingBtnBg,
                border = BorderStroke(0.8.dp, floatingBtnBorder),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(36.dp)
                    .testTag("gallery_next_video_arrow")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Ver vídeo do produto",
                        tint = floatingIconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else if (hasProductVideo && pagerState.currentPage == 1) {
            Surface(
                onClick = { coroutineScope.launch { pagerState.animateScrollToPage(0) } },
                shape = CircleShape,
                color = Color(0x99121622),
                border = BorderStroke(0.8.dp, Color(0x38FFFFFF)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(36.dp)
                    .testTag("gallery_prev_photo_arrow")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Voltar para foto do produto",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Bottom Gallery Overlay Strip: Left Flash Pill | Center Dots/Photo-Video Switch | Right Store Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFlashBadge) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFFACC15),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = Color(0xFF14161A),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Oferta Relâmpago",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF14161A)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = floatingBtnBg,
                    border = BorderStroke(0.8.dp, floatingBtnBorder)
                ) {
                    Text(
                        text = offer.category.ifBlank { "Oferta" },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = floatingIconTint,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Center Photo / Video Quick Switcher & Dots
            if (hasProductVideo) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDarkTheme || pagerState.currentPage == 1) Color(0xCC121622) else PureWhiteSurface.copy(alpha = 0.94f),
                    border = BorderStroke(0.8.dp, floatingBtnBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier.testTag("gallery_media_switcher")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GalleryModeChip(
                            label = "Foto",
                            selected = pagerState.currentPage == 0,
                            showPlayIcon = false,
                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(0) } }
                        )
                        GalleryModeChip(
                            label = "Vídeo",
                            selected = pagerState.currentPage == 1,
                            showPlayIcon = true,
                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(1) } }
                        )
                    }
                }
            }

            // Right Store Badge Pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isDarkTheme) Color(0xCC171C28) else PureWhiteSurface.copy(alpha = 0.95f),
                border = BorderStroke(0.8.dp, floatingBtnBorder),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(platformAccentColor(offer.platformEnum()))
                    )
                    Text(
                        text = offer.platformEnum().displayName,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isDarkTheme) Color.White else Color(0xFF14161A)
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryModeChip(
    label: String,
    selected: Boolean,
    showPlayIcon: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "galleryChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "galleryChipContent"
    )
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = Modifier.frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.94f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (showPlayIcon) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = contentColor
            )
        }
    }
}

@Composable
private fun FloatingCircularActionIcon(
    icon: ImageVector,
    contentDescription: String,
    bg: Color,
    border: Color,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            border = BorderStroke(0.8.dp, border),
            shadowElevation = 2.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingCircularFavoriteIcon(
    isFavorite: Boolean,
    bg: Color,
    border: Color,
    inactiveTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            border = BorderStroke(0.8.dp, border),
            shadowElevation = 2.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                SpringAnimatedActionIcon(
                    isActive = isFavorite,
                    activeIcon = Icons.Filled.Favorite,
                    inactiveIcon = Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Salvar nos favoritos",
                    activeTint = Color(0xFFEF4444),
                    inactiveTint = inactiveTint,
                    iconSize = 20.dp
                )
            }
        }
    }
}

@Composable
private fun FrontMkOfferThermometerCard(
    offer: AffiliateOffer,
    hotDealMinDiscount: Int,
    isAllTimeLow: Boolean,
    isDarkTheme: Boolean,
    showInfoTip: Boolean,
    onToggleInfo: () -> Unit
) {
    val heatScore = remember(offer.discountPercent, offer.flashDeal, offer.stockCount, isAllTimeLow) {
        var score = (offer.discountPercent.toFloat() / 65f).coerceIn(0.18f, 0.85f)
        if (offer.flashDeal) score += 0.12f
        if (isAllTimeLow) score += 0.08f
        if (offer.stockCount in 1L..10L) score += 0.05f
        score.coerceIn(0.20f, 0.92f)
    }

    val badgeText = when {
        heatScore >= 0.72f || offer.discountPercent >= hotDealMinDiscount -> "Oportunidade Máxima"
        heatScore >= 0.48f -> "Bom Negócio"
        else -> "Preço Estável"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offer_thermometer_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isDarkTheme) 2.dp else 0.dp,
        shadowElevation = if (isDarkTheme) 0.dp else 1.5.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Termômetro da Oferta",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Explicação do termômetro da oferta",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleInfo)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDarkTheme) Color(0xFFE59824) else Color(0xFFFEF3C7)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (isDarkTheme) Color(0xFF14161A) else Color(0xFFD97706),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isDarkTheme) Color(0xFF14161A) else Color(0xFF92400E),
                            maxLines = 1
                        )
                    }
                }
            }

            // Continuous Green -> Yellow -> Orange Gradient Gauge Bar + Glowing Thumb (GPU cached)
            val reducedMotion = rememberReducedMotionEnabled()
            var gaugeRevealed by remember(offer.id) { mutableStateOf(reducedMotion) }
            LaunchedEffect(offer.id, reducedMotion) {
                gaugeRevealed = true
            }
            val animatedHeatScore by animateFloatAsState(
                targetValue = if (gaugeRevealed) heatScore else 0.08f,
                animationSpec = LumeMotionTokens.expressiveSpatial(),
                label = "thermometerHeatFill"
            )
            val trackBg = if (isDarkTheme) Color(0xFF283044) else Color(0xFFE8ECF2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .drawWithCache {
                        val barHeight = 10.dp.toPx()
                        val topY = (size.height - barHeight) / 2f
                        val corner = CornerRadius(barHeight / 2f, barHeight / 2f)
                        val gaugeBrush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF10B981),
                                Color(0xFF84CC16),
                                Color(0xFFFACC15),
                                Color(0xFFF97316)
                            ),
                            startX = 0f,
                            endX = size.width.coerceAtLeast(1f)
                        )
                        val thumbHaloR = 11.dp.toPx()
                        val thumbOuterR = 9.dp.toPx()
                        val thumbInnerR = 5.8.dp.toPx()
                        val minThumbX = 10.dp.toPx()
                        val maxThumbX = (size.width - 10.dp.toPx()).coerceAtLeast(minThumbX)

                        onDrawBehind {
                            drawRoundRect(
                                color = trackBg,
                                topLeft = Offset(0f, topY),
                                size = Size(size.width, barHeight),
                                cornerRadius = corner
                            )
                            val fillW = (size.width * animatedHeatScore).coerceIn(barHeight, size.width.coerceAtLeast(barHeight))
                            drawRoundRect(
                                brush = gaugeBrush,
                                topLeft = Offset(0f, topY),
                                size = Size(fillW, barHeight),
                                cornerRadius = corner
                            )
                            val thumbX = fillW.coerceIn(minThumbX, maxThumbX)
                            val thumbCenter = Offset(thumbX, size.height / 2f)
                            drawCircle(
                                color = Color(0xFFF97316).copy(alpha = 0.24f),
                                radius = thumbHaloR,
                                center = thumbCenter
                            )
                            drawCircle(
                                color = Color(0xFFF97316),
                                radius = thumbOuterR,
                                center = thumbCenter
                            )
                            drawCircle(
                                color = Color.White,
                                radius = thumbInnerR,
                                center = thumbCenter
                            )
                        }
                    }
            )

            AnimatedVisibility(
                visible = showInfoTip,
                enter = expandVertically(LumeMotionTokens.expressiveSpatial()) + fadeIn(LumeMotionTokens.gentleEffects()),
                exit = shrinkVertically(LumeMotionTokens.fastSpatial()) + fadeOut(LumeMotionTokens.gentleEffects())
            ) {
                Text(
                    text = "Pontuação calculada a partir do desconto atual, estoque disponível e menor preço registrado no histórico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            // 3-Column Metrics Strip: Stock | Clicks | Orders
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThermometerMetricCell(
                    icon = Icons.Outlined.Inventory2,
                    primary = if (offer.stockCount > 0L) "${offer.stockCount}" else "0",
                    label = if (offer.stockCount > 0L) "em estoque" else "esgotado",
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
                ThermometerMetricCell(
                    icon = Icons.Outlined.TouchApp,
                    primary = "${offer.clickCount}",
                    label = if (offer.clickCount == 1L) "clique" else "cliques",
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
                ThermometerMetricCell(
                    icon = Icons.Filled.ShoppingCart,
                    primary = "${offer.conversionCount}",
                    label = if (offer.conversionCount == 1L) "pedido" else "pedidos",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ThermometerMetricCell(
    icon: ImageVector,
    primary: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Column {
            RollingNumericText(
                text = primary,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DetailCompactPillButton(
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bellWiggle: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "detailPillBorder"
    )
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "detailPillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "detailPillContent"
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(width = 1.dp, color = borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = modifier
            .height(48.dp)
            .frontMkElasticPress(interactionSource = interactionSource, pressedScale = 0.95f)
    ) {
        SpringAnimatedActionIcon(
            isActive = active,
            activeIcon = activeIcon,
            inactiveIcon = inactiveIcon,
            contentDescription = label,
            activeTint = MaterialTheme.colorScheme.primary,
            inactiveTint = contentColor,
            iconSize = 15.dp,
            bellWiggle = bellWiggle
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PriceStatPill(
    label: String,
    value: String,
    highlighted: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        highlighted && isDarkTheme -> MidnightEmeraldContainer
        highlighted -> EmeraldContainerLight
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderStroke = if (highlighted) {
        BorderStroke(1.dp, if (isDarkTheme) MidnightEmerald.copy(alpha = 0.5f) else EmeraldConversion.copy(alpha = 0.45f))
    } else {
        BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val labelColor = when {
        highlighted && isDarkTheme -> MidnightEmeraldOnContainer
        highlighted -> EmeraldConversion
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val valueColor = when {
        highlighted && isDarkTheme -> Color.White
        highlighted -> Color(0xFF064E3B)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = labelColor
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactContextChip(
    text: String,
    isPositive: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPositive) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.80f)
        },
        border = BorderStroke(
            1.dp,
            if (isPositive) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium
            ).tabularNumbers(),
            color = if (isPositive) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@Composable
fun OfferDetailEmptyPlaceholder(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        FrontMkEmptyStateEntrance {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LumeLottieEmptyBadge(size = 76.dp)
                    Text(
                        text = "Selecione uma oferta",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Toque em uma oferta para ver preço, vídeo, cupom e histórico.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
