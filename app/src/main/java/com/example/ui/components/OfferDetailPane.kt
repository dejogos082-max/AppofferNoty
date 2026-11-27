package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeLottieEmptyBadge
import com.example.core.designsystem.LumeLottieSuccessStamp
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.OfferDealHeatCanvas
import com.example.core.designsystem.PriceHistoryInteractiveChart
import com.example.core.designsystem.RiveInteractiveDealBadge
import com.example.core.designsystem.RollingNumericText
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import com.example.core.model.RiveDealMood
import com.example.data.model.AffiliateOffer
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfferDetailPane(
    offer: AffiliateOffer,
    isFavorite: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    hotDealMinDiscount: Int,
    riveBadgeUrl: String,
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
    var couponCopied by remember(offer.id) { mutableStateOf(false) }

    LaunchedEffect(couponCopied) {
        if (couponCopied) {
            delay(2200L)
            couponCopied = false
        }
    }

    val mood = when {
        isInCart -> RiveDealMood.CART_ADDED
        hasAlert -> RiveDealMood.ALERT_ACTIVE
        isFavorite -> RiveDealMood.SAVED
        offer.flashDeal || offer.discountPercent >= hotDealMinDiscount -> RiveDealMood.FLASH_HOT
        else -> RiveDealMood.IDLE
    }

    val savings = (offer.originalPrice - offer.promoPrice).coerceAtLeast(0.0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("offer_detail_pane"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header row with optional Back button + interactive Rive badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar para a lista"
                        )
                    }
                }
                Text(
                    text = offer.category.ifBlank { "Oferta" },
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onShareOffer != null) {
                    IconButton(
                        onClick = onShareOffer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Compartilhar oferta via link",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                RiveInteractiveDealBadge(
                    mood = mood,
                    remoteRiveUrl = riveBadgeUrl,
                    badgeSize = 36.dp,
                    showPillLabel = true
                )
            }
        }

        // Visual Spotlight Card (Frosted Glass)
        FrostedGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            accentColor = platformAccentColor(offer.platformEnum()),
            ambientBackdrop = if (offer.imageUrl.isNotBlank()) {
                {
                    AsyncImage(
                        model = offer.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                null
            }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Crop,
                        fallbackIconSize = 48.dp,
                        modifier = Modifier.fillMaxSize()
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlatformBadge(platform = offer.platformEnum())
                        if (offer.discountPercent > 0) {
                            DiscountStamp(
                                discountPercent = offer.discountPercent,
                                isFlash = offer.flashDeal || offer.discountPercent >= hotDealMinDiscount
                            )
                        }
                    }
                }

                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Price + Rolling numeric savings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (offer.originalPrice > offer.promoPrice) {
                            Text(
                                text = Formatters.formatBrl(offer.originalPrice),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RollingNumericText(
                            text = Formatters.formatBrl(offer.promoPrice),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (savings > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Economize ${Formatters.formatBrl(savings)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Deal Heat & Urgency Canvas Meter
                OfferDealHeatCanvas(
                    discountPercent = offer.discountPercent.toInt(),
                    stockCount = offer.stockCount,
                    isFlashDeal = offer.flashDeal,
                    hotThreshold = hotDealMinDiscount
                )

                if (offer.description.isNotBlank()) {
                    Text(
                        text = offer.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Coupon interactive pill with Lottie success stamp
                if (offer.couponCode.isNotBlank()) {
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(offer.couponCode))
                            couponCopied = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_coupon_button"),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CUPOM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = offer.couponCode,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AnimatedVisibility(
                                    visible = couponCopied,
                                    enter = scaleIn(LumeMotionTokens.fastSpatial()) + fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    LumeLottieSuccessStamp(size = 32.dp)
                                }
                                if (!couponCopied) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copiar cupom",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = if (couponCopied) "Copiado!" else "Copiar",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Stock & Telemetry metadata row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Inventory2,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (offer.stockCount > 0) "${offer.stockCount} em estoque" else "Esgotado",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${offer.clickCount} cliques • ${offer.conversionCount} pedidos",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // Price Comparator & Historical Price Evolution Card (Frosted Glass)
        FrostedGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("price_comparator_card"),
            shape = MaterialTheme.shapes.large,
            accentColor = MaterialTheme.colorScheme.primary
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
                            imageVector = Icons.Filled.ShowChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Histórico de preços",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!marketContext?.checkedDateLabel.isNullOrBlank()) {
                        Text(
                            text = "Conferido ${marketContext?.checkedDateLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Min / Average / Max KPI strip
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
                        modifier = Modifier.weight(1f)
                    )
                    PriceStatPill(
                        label = "Média",
                        value = Formatters.formatBrl(effectiveAvg),
                        highlighted = false,
                        modifier = Modifier.weight(1f)
                    )
                    PriceStatPill(
                        label = "Maior",
                        value = Formatters.formatBrl(effectiveMax),
                        highlighted = false,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Subtle, unbranded complementary context strip (stores, 30d category trend, hardware index)
                AnimatedVisibility(
                    visible = marketContext?.hasAnyVisibleContext == true,
                    enter = expandVertically(LumeMotionTokens.defaultSpatial()) + fadeIn(LumeMotionTokens.gentleEffects()),
                    exit = fadeOut(LumeMotionTokens.gentleEffects())
                ) {
                    val ctx = marketContext ?: return@AnimatedVisibility
                    val ptBr = remember { Locale.forLanguageTag("pt-BR") }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("market_context_pills"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                    }
                }

                PriceHistoryInteractiveChart(
                    points = priceHistory,
                    stats = priceStats
                )
            }
        }

        // Primary Expressive Pill CTA
        Button(
            onClick = onOpenAffiliate,
            enabled = offer.stockCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("detail_open_offer_button"),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = "Ir para ${offer.platformEnum().displayName}",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }

        // Secondary Actions Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onAddToCart,
                enabled = offer.stockCount > 0,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_add_cart_button"),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = if (isInCart) Icons.Filled.ShoppingCart else Icons.Filled.AddShoppingCart,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isInCart) "No Carrinho" else "Carrinho")
            }

            OutlinedButton(
                onClick = onRegisterOrder,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_register_order_button"),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ShoppingBag,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Registrar Pedido")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_favorite_button"),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isFavorite) "Salvo" else "Favoritar")
            }

            OutlinedButton(
                onClick = onToggleAlert,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_alert_button"),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(
                    1.dp,
                    if (hasAlert) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Icon(
                    imageVector = if (hasAlert) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = if (hasAlert) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (hasAlert && activeTargetPrice != null && activeTargetPrice > 0.0) {
                        "Alvo ${Formatters.formatBrl(activeTargetPrice)}"
                    } else if (hasAlert) {
                        "Editar Alerta"
                    } else {
                        "Alertar Preço"
                    },
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(108.dp))
    }
}

@Composable
private fun PriceStatPill(
    label: String,
    value: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = if (highlighted) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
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
                    text = "Toque em uma oferta para ver preço, cupom e histórico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
