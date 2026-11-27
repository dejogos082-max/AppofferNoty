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

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mk_ranked_card_${ranked.rankPosition}_${offer.id}"),
        shape = MaterialTheme.shapes.medium,
        accentColor = accent,
        isSelected = ranked.rankPosition == 1,
        onClick = onOpenOffer,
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
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Rank + Score Header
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
                        shape = RoundedCornerShape(8.dp),
                        color = if (ranked.rankPosition == 1) primaryBg else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (ranked.rankPosition == 1) "#1 Melhor Escolha" else "#${ranked.rankPosition} Recomendado",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (ranked.rankPosition == 1) primaryFg else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    PlatformBadge(platform = offer.platformEnum())
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "${ranked.finalScore.roundToInt()}% ideal",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold
                        ).tabularNumbers(),
                        color = resolveAuthContrastForeground(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Product Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.55f),
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                                )
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Crop,
                        fallbackIconSize = 26.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (offer.discountPercent > 0L) {
                        DiscountStamp(
                            discountPercent = offer.discountPercent,
                            isFlash = offer.flashDeal,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (offer.originalPrice > offer.promoPrice) {
                            Text(
                                text = Formatters.formatBrl(offer.originalPrice),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("mk_fav_${offer.id}")
                        ) {
                            SpringAnimatedActionIcon(
                                isActive = isFavorite,
                                activeIcon = Icons.Filled.Favorite,
                                inactiveIcon = Icons.Outlined.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remover dos favoritos" else "Favoritar",
                                iconSize = 19.dp
                            )
                        }
                        IconButton(
                            onClick = onToggleAlert,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("mk_alert_${offer.id}")
                        ) {
                            SpringAnimatedActionIcon(
                                isActive = hasAlert,
                                activeIcon = Icons.Filled.NotificationsActive,
                                inactiveIcon = Icons.Outlined.NotificationsNone,
                                contentDescription = "Configurar alerta de preço",
                                iconSize = 19.dp
                            )
                        }
                    }
                }
            }

            // Explained Ranking Box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Por que recomendamos",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = ranked.explanationHeadline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MkScoreMiniBar(
                            label = "Aderência",
                            percent = ranked.semanticScore.roundToInt(),
                            modifier = Modifier.weight(1f)
                        )
                        MkScoreMiniBar(
                            label = "Oferta",
                            percent = ranked.dealScore.roundToInt(),
                            modifier = Modifier.weight(1f)
                        )
                        MkScoreMiniBar(
                            label = "Preço",
                            percent = ranked.priceFitScore.roundToInt(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ranked.explanationChips.forEach { chipText ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = chipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Action Row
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryBg,
                        contentColor = primaryFg
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        text = if (ranked.isFromMercadoLivreLive) "Ver no Mercado Livre" else "Ver oferta",
                        style = MaterialTheme.typography.labelLarge,
                        color = primaryFg
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = primaryFg,
                        modifier = Modifier.size(15.dp)
                    )
                }

                OutlinedButton(
                    onClick = onAddToCart,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("mk_cart_${offer.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = if (isInCart) Icons.Filled.ShoppingCart else Icons.Filled.AddShoppingCart,
                        contentDescription = if (isInCart) "No carrinho" else "Adicionar ao carrinho",
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MkScoreMiniBar(
    label: String,
    percent: Int,
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { clamped / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        )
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
