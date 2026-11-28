package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.AffiliateOffer
import com.example.ui.components.DiscountStamp
import com.example.ui.components.PlatformBadge
import com.example.ui.components.SmartOfferImage
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters

internal enum class AdminOfferFilter(val label: String) {
    ALL("Todas"),
    ACTIVE("Ativas"),
    PAUSED("Pausadas"),
    FLASH("Relâmpago"),
    LOW_STOCK("Estoque ≤ 5")
}

private enum class AdminOfferSort(val label: String) {
    RECENT("Recentes"),
    BIGGEST_DISCOUNT("Maior desconto"),
    LOWEST_PRICE("Menor preço"),
    LOWEST_STOCK("Menor estoque")
}

@Composable
internal fun AdminOffersTab(
    offers: List<AffiliateOffer>,
    selectedFilter: AdminOfferFilter,
    onSelectFilter: (AdminOfferFilter) -> Unit,
    onEdit: (AffiliateOffer) -> Unit,
    onAdjustStock: (String, Long) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onToggleFlash: (AffiliateOffer) -> Unit,
    onDuplicate: (AffiliateOffer) -> Unit,
    onPauseOutOfStock: () -> Unit,
    onDelete: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedSort by remember { mutableStateOf(AdminOfferSort.RECENT) }
    var offerPendingDelete by remember { mutableStateOf<AffiliateOffer?>(null) }

    val activeCount = remember(offers) { offers.count { it.active } }
    val pausedCount = remember(offers) { offers.count { !it.active } }
    val flashCount = remember(offers) { offers.count { it.flashDeal } }
    val lowStockCount = remember(offers) { offers.count { it.stockCount <= 5L } }
    val outOfStockActiveCount = remember(offers) { offers.count { it.active && it.stockCount <= 0L } }

    val filteredOffers = remember(offers, searchQuery, selectedFilter, selectedSort) {
        val q = searchQuery.trim().lowercase()
        val matched = offers.filter { offer ->
            val matchesQuery = q.isBlank() ||
                offer.title.lowercase().contains(q) ||
                offer.category.lowercase().contains(q) ||
                offer.couponCode.lowercase().contains(q) ||
                offer.platformEnum().displayName.lowercase().contains(q)
            val matchesFilter = when (selectedFilter) {
                AdminOfferFilter.ALL -> true
                AdminOfferFilter.ACTIVE -> offer.active
                AdminOfferFilter.PAUSED -> !offer.active
                AdminOfferFilter.FLASH -> offer.flashDeal
                AdminOfferFilter.LOW_STOCK -> offer.stockCount <= 5L
            }
            matchesQuery && matchesFilter
        }
        when (selectedSort) {
            AdminOfferSort.RECENT -> matched
            AdminOfferSort.BIGGEST_DISCOUNT -> matched.sortedByDescending { it.discountPercent }
            AdminOfferSort.LOWEST_PRICE -> matched.sortedBy { it.promoPrice }
            AdminOfferSort.LOWEST_STOCK -> matched.sortedBy { it.stockCount }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_offers_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick summary KPI strip (tappable to filter)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OfferSummaryChip(
                    label = "Ativos",
                    count = activeCount,
                    tint = MaterialTheme.colorScheme.secondary,
                    selected = selectedFilter == AdminOfferFilter.ACTIVE,
                    onClick = {
                        onSelectFilter(
                            if (selectedFilter == AdminOfferFilter.ACTIVE) AdminOfferFilter.ALL
                            else AdminOfferFilter.ACTIVE
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                OfferSummaryChip(
                    label = "Pausados",
                    count = pausedCount,
                    tint = MaterialTheme.colorScheme.error,
                    selected = selectedFilter == AdminOfferFilter.PAUSED,
                    onClick = {
                        onSelectFilter(
                            if (selectedFilter == AdminOfferFilter.PAUSED) AdminOfferFilter.ALL
                            else AdminOfferFilter.PAUSED
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                OfferSummaryChip(
                    label = "Relâmpago",
                    count = flashCount,
                    tint = MaterialTheme.colorScheme.tertiary,
                    selected = selectedFilter == AdminOfferFilter.FLASH,
                    onClick = {
                        onSelectFilter(
                            if (selectedFilter == AdminOfferFilter.FLASH) AdminOfferFilter.ALL
                            else AdminOfferFilter.FLASH
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                OfferSummaryChip(
                    label = "Baixo",
                    count = lowStockCount,
                    tint = MaterialTheme.colorScheme.primary,
                    selected = selectedFilter == AdminOfferFilter.LOW_STOCK,
                    onClick = {
                        onSelectFilter(
                            if (selectedFilter == AdminOfferFilter.LOW_STOCK) AdminOfferFilter.ALL
                            else AdminOfferFilter.LOW_STOCK
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Search, filter & sort controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar por produto, loja, categoria ou cupom…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_offers_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AdminOfferFilter.entries) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("admin_offer_filter_${filter.name}")
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(end = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sort,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Ordenar:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(AdminOfferSort.entries) { sort ->
                        FilterChip(
                            selected = selectedSort == sort,
                            onClick = { selectedSort = sort },
                            label = { Text(sort.label) }
                        )
                    }
                }

                if (outOfStockActiveCount > 0) {
                    OutlinedButton(
                        onClick = onPauseOutOfStock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("admin_pause_out_of_stock_button"),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Filled.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pausar esgotadas automaticamente ($outOfStockActiveCount)")
                    }
                }
            }
        }

        if (filteredOffers.isEmpty()) {
            item {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = if (offers.isEmpty()) {
                            "Toque em + para cadastrar seu primeiro produto."
                        } else {
                            "Nenhum produto encontrado para o filtro selecionado."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(filteredOffers, key = { it.id }) { offer ->
                AdminOfferProductCard(
                    offer = offer,
                    onEdit = { onEdit(offer) },
                    onDuplicate = { onDuplicate(offer) },
                    onToggleActive = { onToggleActive(offer.id, !offer.active) },
                    onToggleFlash = { onToggleFlash(offer) },
                    onAdjustStock = { newStock -> onAdjustStock(offer.id, newStock) },
                    onRequestDelete = { offerPendingDelete = offer }
                )
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }

    offerPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { offerPendingDelete = null },
            title = { Text("Excluir produto?") },
            text = {
                Text("Deseja remover \"${target.title}\" permanentemente do catálogo?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(target.id)
                        offerPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { offerPendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun OfferSummaryChip(
    label: String,
    count: Int,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) tint.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminOfferProductCard(
    offer: AffiliateOffer,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleActive: () -> Unit,
    onToggleFlash: () -> Unit,
    onAdjustStock: (Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    val statusColor = if (offer.active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error

    FrostedGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_offer_card_${offer.id}"),
        shape = MaterialTheme.shapes.large,
        accentColor = platformAccentColor(offer.platformEnum()),
        onClick = onEdit
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top badges row: Store + Category + Status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    PlatformBadge(platform = offer.platformEnum())
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = offer.category,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (offer.flashDeal) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = "Relâmpago",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "6h",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (offer.active) "Ativo" else "Pausado",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Product body: Image + Title + Price + Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        fallbackIconSize = 24.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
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
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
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
                    Text(
                        text = buildString {
                            append(offer.targetSegmentEnum().displayName)
                            if (offer.couponCode.isNotBlank()) append(" • Cupom ${offer.couponCode}")
                            append(" • ${offer.clickCount} cliques")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Stock quick row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val stockLow = offer.stockCount <= 5L
                Text(
                    text = if (offer.stockCount > 0L) "Estoque: ${offer.stockCount} un." else "Estoque esgotado",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ).tabularNumbers(),
                    color = if (stockLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onAdjustStock((offer.stockCount - 1L).coerceAtLeast(0L)) },
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Reduzir estoque", modifier = Modifier.size(15.dp))
                    }
                    OutlinedButton(
                        onClick = { onAdjustStock(offer.stockCount + 1L) },
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Adicionar 1 ao estoque", modifier = Modifier.size(15.dp))
                    }
                    OutlinedButton(
                        onClick = { onAdjustStock(offer.stockCount + 5L) },
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text("+5", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Dedicated clear Action Bar (Edit, Duplicate, Activate/Pause, Flash, Delete)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("admin_edit_offer_${offer.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Editar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onDuplicate,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("admin_duplicate_offer_${offer.id}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Duplicar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                IconButton(
                    onClick = onToggleActive,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_toggle_active_${offer.id}")
                ) {
                    Icon(
                        imageVector = if (offer.active) Icons.Filled.PauseCircleOutline else Icons.Filled.PlayArrow,
                        contentDescription = if (offer.active) "Desativar produto" else "Ativar produto",
                        tint = statusColor
                    )
                }

                IconButton(
                    onClick = onToggleFlash,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_toggle_flash_${offer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = if (offer.flashDeal) "Desativar Relâmpago" else "Ativar Relâmpago",
                        tint = if (offer.flashDeal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_delete_offer_${offer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Excluir produto",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
