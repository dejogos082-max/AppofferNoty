package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.SpringAnimatedActionIcon
import com.example.data.model.OfferCategory
import com.example.domain.intelligence.MkBudgetTier
import com.example.domain.intelligence.MkGuidedFilterState
import com.example.domain.intelligence.MkIntentPriority
import com.example.domain.intelligence.MkRankedProduct
import com.example.ui.components.DiscountStamp
import com.example.ui.components.PlatformBadge
import com.example.ui.components.SmartOfferImage
import com.example.ui.components.categoryIconFor
import com.example.ui.components.platformAccentColor
import com.example.ui.components.resolveAuthContrastForeground
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import kotlin.math.roundToInt

/**
 * Editorial promotion card displayed inside MK Intelligence chat responses.
 * Highlights featured product photo, real savings in BRL, coupon pill, concise editorial reason,
 * and 48dp accessible quick actions (Ver oferta, Favoritar, Carrinho, Alerta).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MkRankedProductGlassCard(
    ranked: MkRankedProduct,
    isFavorite: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    onOpenOffer: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToCart: () -> Unit,
    onToggleAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offer = ranked.offer
    val accent = platformAccentColor(offer.platformEnum())
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)
    val savingsAmount = (offer.originalPrice - offer.promoPrice).coerceAtLeast(0.0)
    val savingsGreen = Color(0xFF059669)

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_ranked_card_${ranked.rankPosition}_${offer.id}"),
        shape = RoundedCornerShape(20.dp),
        accentColor = accent,
        isSelected = ranked.rankPosition == 1,
        onClick = onOpenOffer
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Clean Editorial Top Bar: Rank pill + Store badge + Flash/Discount indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (ranked.rankPosition == 1) {
                            primaryBg
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                        }
                    ) {
                        Text(
                            text = if (ranked.rankPosition == 1) "#1 Destaque" else "#${ranked.rankPosition} Opção",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (ranked.rankPosition == 1) primaryFg else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    PlatformBadge(platform = offer.platformEnum())
                }

                if (offer.discountPercent > 0L) {
                    DiscountStamp(
                        discountPercent = offer.discountPercent,
                        isFlash = offer.flashDeal
                    )
                }
            }

            // 2. Editorial Hero Row: Prominent featured photo + crisp price & savings hierarchy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(
                            width = 1.dp,
                            color = accent.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(16.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Fit,
                        fallbackIconSize = 30.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Formatters.formatBrl(offer.promoPrice),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (offer.originalPrice > offer.promoPrice) {
                            Text(
                                text = Formatters.formatBrl(offer.originalPrice),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (savingsAmount >= 1.0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = savingsGreen.copy(alpha = 0.14f),
                                border = BorderStroke(0.75.dp, savingsGreen.copy(alpha = 0.36f)),
                                modifier = Modifier.testTag("mk_savings_pill_${offer.id}")
                            ) {
                                Text(
                                    text = "Economize ${Formatters.formatBrl(savingsAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ).tabularNumbers(),
                                    color = savingsGreen,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (offer.couponCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.12f),
                                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.32f))
                            ) {
                                Text(
                                    text = "Cupom: ${offer.couponCode}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Concise Editorial Reason Strip (zero star icons, zero cluttered metric bars)
            if (ranked.explanationHeadline.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(primaryBg, accent)
                                    )
                                )
                        )
                        Text(
                            text = ranked.explanationHeadline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Accessible Quick Actions Row (all touch targets >= 48dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenOffer,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("mk_open_offer_${offer.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryBg,
                        contentColor = primaryFg
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text(
                        text = if (ranked.isFromMercadoLivreLive) "Ver no Mercado Livre" else "Ver oferta",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = primaryFg,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFavorite) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.85.dp,
                        color = if (isFavorite) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("mk_fav_${offer.id}")
                    ) {
                        SpringAnimatedActionIcon(
                            isActive = isFavorite,
                            activeIcon = Icons.Filled.Favorite,
                            inactiveIcon = Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remover dos favoritos" else "Favoritar oferta",
                            iconSize = 20.dp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isInCart) {
                        primaryBg.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.85.dp,
                        color = if (isInCart) {
                            primaryBg.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onAddToCart,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("mk_cart_${offer.id}")
                    ) {
                        Icon(
                            imageVector = if (isInCart) Icons.Filled.ShoppingCart else Icons.Filled.AddShoppingCart,
                            contentDescription = if (isInCart) "No carrinho" else "Adicionar ao carrinho",
                            tint = if (isInCart) primaryBg else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (hasAlert) {
                        primaryBg.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.85.dp,
                        color = if (hasAlert) {
                            primaryBg.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onToggleAlert,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("mk_alert_${offer.id}")
                    ) {
                        SpringAnimatedActionIcon(
                            isActive = hasAlert,
                            activeIcon = Icons.Filled.NotificationsActive,
                            inactiveIcon = Icons.Outlined.NotificationsNone,
                            contentDescription = if (hasAlert) "Remover alerta de preço" else "Criar alerta de preço",
                            iconSize = 20.dp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MkGuidedAssistantCard(
    guidedState: MkGuidedFilterState,
    availableCategories: List<OfferCategory>,
    onUpdateGuided: ((MkGuidedFilterState) -> MkGuidedFilterState) -> Unit,
    onRunGuidedSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_guided_assistant_card"),
        shape = MaterialTheme.shapes.large,
        accentColor = MaterialTheme.colorScheme.primary
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Assistente Guiado em 3 Passos",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Escolha seus filtros rápidos e deixe a MK Intelligence encontrar o melhor",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Step 1: Category
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "1. Qual categoria você procura?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = guidedState.selectedCategory == null,
                            onClick = { onUpdateGuided { it.copy(selectedCategory = null) } },
                            label = { Text("Todas", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                    items(availableCategories, key = { it.name }) { cat ->
                        val selected = guidedState.selectedCategory.equals(cat.name, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateGuided {
                                    it.copy(selectedCategory = if (selected) null else cat.name)
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIconFor(cat.iconKey, cat.name),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(cat.name, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            // Step 2: Budget
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "2. Qual sua faixa de orçamento?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MkBudgetTier.entries.forEach { tier ->
                        FilterChip(
                            selected = guidedState.selectedBudget == tier,
                            onClick = { onUpdateGuided { it.copy(selectedBudget = tier) } },
                            label = { Text(tier.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            // Step 3: Priority
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "3. O que mais importa para você?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MkIntentPriority.entries.forEach { priority ->
                        FilterChip(
                            selected = guidedState.selectedPriority == priority,
                            onClick = { onUpdateGuided { it.copy(selectedPriority = priority) } },
                            label = { Text(priority.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            Button(
                onClick = onRunGuidedSearch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("mk_guided_run_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryBg,
                    contentColor = primaryFg
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = primaryFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Encontrar Melhores Ofertas",
                    style = MaterialTheme.typography.labelLarge,
                    color = primaryFg
                )
            }
        }
    }
}

@Composable
fun MkVitrineShortcutBanner(
    capturedEventsCount: Long,
    onOpenMkAi: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val quickPrompts = listOf(
        "Melhor notebook em promoção",
        "Celular até R$ 2.000",
        "Maior desconto hoje"
    )
    val primaryBg = MaterialTheme.colorScheme.primary
    val primaryFg = resolveAuthContrastForeground(primaryBg, MaterialTheme.colorScheme.onPrimary)

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vitrine_mk_ai_shortcut"),
        shape = MaterialTheme.shapes.large,
        accentColor = MaterialTheme.colorScheme.primary,
        onClick = { onOpenMkAi(null) }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(primaryBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "MK Inteligence",
                            tint = primaryFg,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "MK Intelligence",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = "Assistente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = resolveAuthContrastForeground(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Peça o que procura e encontre as melhores ofertas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Abrir MK Inteligence",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts) { prompt ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.56f),
                        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onOpenMkAi(prompt) }
                            .testTag("vitrine_mk_prompt_${prompt.hashCode()}")
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
