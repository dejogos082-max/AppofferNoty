package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.example.core.database.SearchHistoryEntity
import com.example.core.designsystem.FrontMkEmptyStateEntrance
import com.example.core.designsystem.LumeLottieLoadingIndicator
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.ShimmerOfferPlaceholder
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import com.example.core.model.RemoteFeatureFlags
import com.example.core.model.SearchSuggestion
import com.example.core.model.SearchSuggestionType
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.MercadoLivreCategory
import com.example.data.model.OfferCategory
import com.example.data.model.ProductAlert
import com.example.data.model.UiState
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.EditorialOfferCard
import com.example.ui.components.LiveMercadoLivreCard
import com.example.ui.components.OfferDetailEmptyPlaceholder
import com.example.ui.components.OfferDetailPane
import com.example.ui.components.categoryIconFor
import com.example.util.Formatters
import com.example.viewmodel.OfferSortOption
import com.example.viewmodel.SearchFilterState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun SearchScreen(
    filters: SearchFilterState,
    filteredCatalogOffers: List<AffiliateOffer>,
    pagedCatalogOffers: LazyPagingItems<AffiliateOffer>,
    remoteFlags: RemoteFeatureFlags,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    mlCategories: List<MercadoLivreCategory>,
    mlLiveState: UiState<List<LiveMercadoLivreItem>>,
    isAdminUnlocked: Boolean,
    onUpdateFilters: ((SearchFilterState) -> SearchFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onSearchMercadoLivre: (String, String?) -> Unit,
    onOpenAffiliateOffer: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onRegisterOrder: (AffiliateOffer) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit,
    onOpenMercadoLivreItem: (LiveMercadoLivreItem) -> Unit,
    onToggleFavoriteMlItem: (LiveMercadoLivreItem) -> Unit,
    onAddToCartMlItem: (LiveMercadoLivreItem) -> Unit,
    onToggleAlertMlItem: (LiveMercadoLivreItem) -> Unit,
    onImportMercadoLivreItem: (LiveMercadoLivreItem) -> Unit,
    modifier: Modifier = Modifier,
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    searchHistory: List<SearchHistoryEntity> = emptyList(),
    searchSuggestions: List<SearchSuggestion> = emptyList(),
    onRecordSearchQuery: (String) -> Unit = {},
    onDeleteSearchHistory: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    productAlertsByOfferId: Map<String, ProductAlert> = emptyMap(),
    inspectedPriceHistory: List<PriceHistoryPoint> = emptyList(),
    inspectedPriceStats: PriceHistoryStats = PriceHistoryStats(),
    inspectedMarketContext: OfferMarketContext? = null,
    onInspectOffer: (AffiliateOffer?) -> Unit = {},
    onShareOffer: (AffiliateOffer) -> Unit = {}
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    BackHandler(enabled = navigator.canNavigateBack()) {
        navigator.navigateBack()
    }

    var selectedSourceTab by remember { mutableIntStateOf(0) } // 0 = Catálogo Paginado, 1 = Mercado Livre API
    var selectedMlCategoryId by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val pagedSnapshot = pagedCatalogOffers.itemSnapshotList.items
    val lookupPool = remember(pagedSnapshot, filteredCatalogOffers) {
        (pagedSnapshot + filteredCatalogOffers).associateBy { it.id }
    }
    val selectedOfferId = navigator.currentDestination?.content
    val selectedOffer = selectedOfferId?.let { lookupPool[it] } ?: pagedSnapshot.firstOrNull() ?: filteredCatalogOffers.firstOrNull()
    val isDualPane = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded &&
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    LaunchedEffect(selectedOffer?.id, selectedOffer?.promoPrice, selectedOffer?.updatedAt) {
        onInspectOffer(selectedOffer)
    }

    ListDetailPaneScaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen"),
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = {
            AnimatedPane {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Buscar",
                        style = MaterialTheme.typography.headlineLarge
                    )

                    // Search input + filter button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = filters.query,
                            onValueChange = { text ->
                                onUpdateFilters { it.copy(query = text) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_query_input"),
                            placeholder = { Text("Buscar produto, loja ou cupom…") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (filters.query.isNotBlank()) {
                                    IconButton(onClick = { onUpdateFilters { it.copy(query = "") } }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onRecordSearchQuery(filters.query)
                                if (selectedSourceTab == 1 && remoteFlags.mlLiveSearchEnabled) {
                                    onSearchMercadoLivre(filters.query, selectedMlCategoryId)
                                }
                            })
                        )
                        val filterBtnInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = { showFilterSheet = true },
                            interactionSource = filterBtnInteraction,
                            modifier = Modifier
                                .size(54.dp)
                                .frontMkElasticPress(interactionSource = filterBtnInteraction, pressedScale = 0.91f)
                                .testTag("open_filters_button"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Abrir filtros avançados",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Smart Search History (Room) when query is blank
                    if (filters.query.isBlank() && searchHistory.isNotEmpty()) {
                        Column(
                            modifier = Modifier.testTag("search_history_section"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Buscas recentes",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = onClearSearchHistory,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Limpar", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(searchHistory, key = { it.normalizedQuery }) { entry ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onUpdateFilters { it.copy(query = entry.displayQuery) }
                                            onRecordSearchQuery(entry.displayQuery)
                                            if (selectedSourceTab == 1 && remoteFlags.mlLiveSearchEnabled) {
                                                onSearchMercadoLivre(entry.displayQuery, selectedMlCategoryId)
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.History,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = entry.displayQuery,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { onDeleteSearchHistory(entry.displayQuery) },
                                                modifier = Modifier.size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Remover busca recente",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Real-time Smart Suggestions Card when typing
                    if (filters.query.isNotBlank() && searchSuggestions.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_suggestions_card"),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                searchSuggestions.take(5).forEachIndexed { idx, suggestion ->
                                    val icon = when (suggestion.type) {
                                        SearchSuggestionType.HISTORY -> Icons.Filled.History
                                        SearchSuggestionType.CATEGORY -> Icons.Filled.Category
                                        SearchSuggestionType.OFFER -> Icons.Filled.LocalOffer
                                    }
                                    Surface(
                                        onClick = {
                                            when (suggestion.type) {
                                                SearchSuggestionType.OFFER -> {
                                                    onRecordSearchQuery(suggestion.label)
                                                    val targetId = suggestion.offerId
                                                    if (!targetId.isNullOrBlank()) {
                                                        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, targetId)
                                                    } else {
                                                        onUpdateFilters { it.copy(query = suggestion.label) }
                                                    }
                                                }
                                                SearchSuggestionType.CATEGORY -> {
                                                    onRecordSearchQuery(suggestion.label)
                                                    onUpdateFilters {
                                                        it.copy(
                                                            selectedCategory = suggestion.label,
                                                            query = ""
                                                        )
                                                    }
                                                }
                                                SearchSuggestionType.HISTORY -> {
                                                    onUpdateFilters { it.copy(query = suggestion.label) }
                                                    onRecordSearchQuery(suggestion.label)
                                                }
                                            }
                                        },
                                        color = MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = suggestion.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (suggestion.subtitle.isNotBlank()) {
                                                    Text(
                                                        text = suggestion.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (idx < searchSuggestions.take(5).lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }

                    // Source switcher
                    val catalogCount = maxOf(pagedCatalogOffers.itemCount, filteredCatalogOffers.size)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedSourceTab == 0,
                            onClick = { selectedSourceTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("source_tab_catalog")
                        ) {
                            Text("Catálogo ($catalogCount)")
                        }
                        SegmentedButton(
                            selected = selectedSourceTab == 1,
                            enabled = remoteFlags.mlLiveSearchEnabled,
                            onClick = {
                                selectedSourceTab = 1
                                onSearchMercadoLivre(filters.query, selectedMlCategoryId)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("source_tab_ml_api")
                        ) {
                            Text(if (remoteFlags.mlLiveSearchEnabled) "Mercado Livre" else "ML Indisponível")
                        }
                    }

                    if (selectedSourceTab == 0) {
                        // Quick Category Strip
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = filters.selectedCategory == null,
                                    onClick = { onUpdateFilters { it.copy(selectedCategory = null) } },
                                    label = { Text("Todas") }
                                )
                            }
                            items(availableCategories, key = { it.name }) { cat ->
                                FilterChip(
                                    selected = filters.selectedCategory.equals(cat.name, ignoreCase = true),
                                    onClick = {
                                        onUpdateFilters {
                                            it.copy(
                                                selectedCategory = if (it.selectedCategory.equals(cat.name, ignoreCase = true)) null else cat.name
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = categoryIconFor(cat.iconKey, cat.name),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(cat.name) }
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val isLoading = pagedCatalogOffers.loadState.refresh is LoadState.Loading &&
                                pagedCatalogOffers.itemCount == 0 && filteredCatalogOffers.isEmpty()
                            when {
                                isLoading -> {
                                    items(3, contentType = { "search_shimmer" }) {
                                        ShimmerOfferPlaceholder()
                                    }
                                }
                                pagedCatalogOffers.itemCount > 0 -> {
                                    items(
                                        count = pagedCatalogOffers.itemCount,
                                        key = pagedCatalogOffers.itemKey { it.id },
                                        contentType = { "search_offer_card" }
                                    ) { idx ->
                                        val offer = pagedCatalogOffers[idx] ?: return@items
                                        EditorialOfferCard(
                                            offer = offer,
                                            isFavorite = favoriteIds.contains(offer.id),
                                            isInCart = cartItemIds.contains(offer.id),
                                            hasAlert = alertOfferIds.contains(offer.id),
                                            isSelected = isDualPane && selectedOffer?.id == offer.id,
                                            onSelectDetail = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            },
                                            onOpenAffiliate = { onOpenAffiliateOffer(offer) },
                                            onAddToCart = { onAddToCart(offer) },
                                            onRegisterOrder = { onRegisterOrder(offer) },
                                            onToggleFavorite = { onToggleFavorite(offer) },
                                            onToggleAlert = { onToggleAlert(offer) },
                                            onShare = { onShareOffer(offer) }
                                        )
                                    }
                                }
                                filteredCatalogOffers.isNotEmpty() -> {
                                    items(
                                        count = filteredCatalogOffers.size,
                                        key = { filteredCatalogOffers[it].id },
                                        contentType = { "search_offer_card" }
                                    ) { idx ->
                                        val offer = filteredCatalogOffers[idx]
                                        EditorialOfferCard(
                                            offer = offer,
                                            isFavorite = favoriteIds.contains(offer.id),
                                            isInCart = cartItemIds.contains(offer.id),
                                            hasAlert = alertOfferIds.contains(offer.id),
                                            isSelected = isDualPane && selectedOffer?.id == offer.id,
                                            onSelectDetail = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            },
                                            onOpenAffiliate = { onOpenAffiliateOffer(offer) },
                                            onAddToCart = { onAddToCart(offer) },
                                            onRegisterOrder = { onRegisterOrder(offer) },
                                            onToggleFavorite = { onToggleFavorite(offer) },
                                            onToggleAlert = { onToggleAlert(offer) },
                                            onShare = { onShareOffer(offer) }
                                        )
                                    }
                                }
                                else -> {
                                    item {
                                        FrontMkEmptyStateEntrance {
                                            EditorialEmptyState(
                                                icon = Icons.Filled.Search,
                                                title = "Sem resultados",
                                                subtitle = "Ajuste os filtros ou busque no Mercado Livre.",
                                                actionLabel = "Limpar filtros",
                                                onAction = onResetFilters
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Live Mercado Livre Public API Categories + Results
                        if (mlCategories.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedMlCategoryId == null,
                                        onClick = {
                                            selectedMlCategoryId = null
                                            onSearchMercadoLivre(filters.query, null)
                                        },
                                        label = { Text("Destaques MLB") }
                                    )
                                }
                                items(mlCategories, key = { it.id }) { cat ->
                                    FilterChip(
                                        selected = selectedMlCategoryId == cat.id,
                                        onClick = {
                                            selectedMlCategoryId = cat.id
                                            onSearchMercadoLivre(filters.query, cat.id)
                                        },
                                        label = { Text(cat.name) }
                                    )
                                }
                            }
                        }

                        val mlSearchInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onSearchMercadoLivre(filters.query, selectedMlCategoryId) },
                            interactionSource = mlSearchInteraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .frontMkElasticPress(interactionSource = mlSearchInteraction, pressedScale = 0.97f)
                                .testTag("search_ml_live_button"),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Buscar no Mercado Livre")
                        }

                        when (mlLiveState) {
                            is UiState.Loading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LumeLottieLoadingIndicator(
                                        size = 64.dp,
                                        label = "Buscando no Mercado Livre…"
                                    )
                                }
                            }
                            is UiState.Error -> {
                                FrontMkEmptyStateEntrance {
                                    EditorialEmptyState(
                                        icon = Icons.Filled.Search,
                                        title = "Resposta do Mercado Livre",
                                        subtitle = mlLiveState.message,
                                        actionLabel = "Tentar novamente",
                                        onAction = { onSearchMercadoLivre(filters.query, selectedMlCategoryId) }
                                    )
                                }
                            }
                            is UiState.Success -> {
                                val liveItems = remember(mlLiveState.data, filters.minPrice, filters.maxPrice, filters.minDiscount) {
                                    mlLiveState.data.filter { item ->
                                        item.price >= filters.minPrice &&
                                            item.price <= filters.maxPrice &&
                                            item.discountPercent >= filters.minDiscount
                                    }
                                }
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(bottom = 112.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (liveItems.isEmpty()) {
                                        item(key = "ml_empty", contentType = "empty_state") {
                                            FrontMkEmptyStateEntrance {
                                                EditorialEmptyState(
                                                    icon = Icons.Filled.Search,
                                                    title = "Nenhum anúncio encontrado",
                                                    subtitle = "Digite um produto e toque em Buscar."
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = liveItems,
                                            key = { _, item -> item.id },
                                            contentType = { _, _ -> "live_ml_card" }
                                        ) { _, item ->
                                            val safeKey = remember(item.id) {
                                                item.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                                            }
                                            LiveMercadoLivreCard(
                                                item = item,
                                                isFavorite = favoriteIds.contains(safeKey),
                                                isInCart = cartItemIds.contains(safeKey),
                                                hasAlert = alertOfferIds.contains(safeKey),
                                                isAdminUnlocked = isAdminUnlocked,
                                                onOpenLink = { onOpenMercadoLivreItem(item) },
                                                onToggleFavorite = { onToggleFavoriteMlItem(item) },
                                                onAddToCart = { onAddToCartMlItem(item) },
                                                onToggleAlert = { onToggleAlertMlItem(item) },
                                                onImportToCatalog = { onImportMercadoLivreItem(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                val reducedMotion = rememberReducedMotionEnabled()
                AnimatedContent(
                    targetState = selectedOffer,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(120)).togetherWith(fadeOut(tween(80)))
                        } else {
                            (fadeIn(LumeMotionTokens.gentleEffects()) +
                                slideInVertically(animationSpec = LumeMotionTokens.expressiveSpatial()) { it / 28 } +
                                scaleIn(initialScale = 0.96f, animationSpec = LumeMotionTokens.expressiveSpatial()))
                                .togetherWith(
                                    fadeOut(tween(120)) +
                                        scaleOut(targetScale = 0.98f, animationSpec = LumeMotionTokens.fastSpatial())
                                )
                        }
                    },
                    contentKey = { it?.id },
                    label = "searchDetailTransition"
                ) { detailOffer ->
                    if (detailOffer != null) {
                        OfferDetailPane(
                            offer = detailOffer,
                            isFavorite = favoriteIds.contains(detailOffer.id),
                            isInCart = cartItemIds.contains(detailOffer.id),
                            hasAlert = alertOfferIds.contains(detailOffer.id),
                            hotDealMinDiscount = remoteFlags.hotDealMinDiscount,
                            riveBadgeUrl = remoteFlags.riveBadgeUrl,
                            showBackButton = !isDualPane && navigator.canNavigateBack(),
                            onBack = { navigator.navigateBack() },
                            onOpenAffiliate = { onOpenAffiliateOffer(detailOffer) },
                            onAddToCart = { onAddToCart(detailOffer) },
                            onRegisterOrder = { onRegisterOrder(detailOffer) },
                            onToggleFavorite = { onToggleFavorite(detailOffer) },
                            onToggleAlert = { onToggleAlert(detailOffer) },
                            activeTargetPrice = productAlertsByOfferId[detailOffer.id]?.effectiveTargetPrice(),
                            priceHistory = inspectedPriceHistory,
                            priceStats = inspectedPriceStats,
                            marketContext = inspectedMarketContext,
                            onShareOffer = { onShareOffer(detailOffer) }
                        )
                    } else {
                        OfferDetailEmptyPlaceholder()
                    }
                }
            }
        }
    )

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Filtros", style = MaterialTheme.typography.headlineMedium)
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Limpar")
                    }
                }

                // Price range
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Preço: ${Formatters.formatBrl(filters.minPrice.toDouble())} – ${Formatters.formatBrl(filters.maxPrice.toDouble())}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    RangeSlider(
                        value = filters.minPrice..filters.maxPrice,
                        onValueChange = { range ->
                            onUpdateFilters { it.copy(minPrice = range.start, maxPrice = range.endInclusive) }
                        },
                        valueRange = 0f..10000f
                    )
                }

                // Platform selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Plataforma", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AffiliatePlatform.entries.forEach { platform ->
                            FilterChip(
                                selected = filters.selectedPlatform == platform,
                                onClick = {
                                    onUpdateFilters {
                                        it.copy(selectedPlatform = if (it.selectedPlatform == platform) null else platform)
                                    }
                                },
                                label = { Text(platform.displayName) }
                            )
                        }
                    }
                }

                // Minimum discount
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Desconto Mínimo", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 15, 30, 50).forEach { pct ->
                            FilterChip(
                                selected = filters.minDiscount == pct,
                                onClick = { onUpdateFilters { it.copy(minDiscount = pct) } },
                                label = { Text(if (pct == 0) "Qualquer" else "${pct}%+") }
                            )
                        }
                    }
                }

                // Sort option
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ordenação", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OfferSortOption.entries.forEach { opt ->
                            FilterChip(
                                selected = filters.sortOption == opt,
                                onClick = { onUpdateFilters { it.copy(sortOption = opt) } },
                                label = { Text(opt.label) }
                            )
                        }
                    }
                }

                // Flash only switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Só relâmpago", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = filters.flashOnly,
                        onCheckedChange = { checked -> onUpdateFilters { it.copy(flashOnly = checked) } }
                    )
                }

                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("Aplicar")
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
