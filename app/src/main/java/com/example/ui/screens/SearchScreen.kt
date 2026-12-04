package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.MercadoLivreCategory
import com.example.data.model.OfferCategory
import com.example.data.model.ProductAlert
import com.example.data.model.UiState
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.EditorialOfferCard
import com.example.ui.components.FrontMkActiveFilterKind
import com.example.ui.components.FrontMkActiveFilterStrip
import com.example.ui.components.FrontMkReactiveSearchBar
import com.example.ui.components.FrontMkSearchDiscoveryPanel
import com.example.ui.components.FrontMkSearchFilterSheet
import com.example.ui.components.FrontMkSearchFilterSummary
import com.example.ui.components.FrontMkSearchHeader
import com.example.ui.components.FrontMkSearchQuickShortcutsRow
import com.example.ui.components.FrontMkSearchSuggestionsCard
import com.example.ui.components.FrontMkSlidingSourceSwitcher
import com.example.ui.components.LiveMercadoLivreCard
import com.example.ui.components.MercadoLivreOfferWidgetCard
import com.example.ui.components.OfferDetailEmptyPlaceholder
import com.example.ui.components.OfferDetailPane
import com.example.ui.components.ShimmerOfferWidgetPlaceholder
import com.example.viewmodel.OfferSortOption
import com.example.viewmodel.SearchFilterState

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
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

    val reducedMotion = rememberReducedMotionEnabled()
    var selectedSourceTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Catálogo, 1 = Busca ao Vivo
    var isGridLayout by rememberSaveable { mutableStateOf(true) } // Default: 2-column grid with toggle to list
    var selectedMlCategoryId by remember { mutableStateOf<String?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val pagedSnapshot = pagedCatalogOffers.itemSnapshotList.items
    val lookupPool = remember(pagedSnapshot, filteredCatalogOffers) {
        (pagedSnapshot + filteredCatalogOffers).associateBy { it.id }
    }
    val selectedOfferId = navigator.currentDestination?.content
    val selectedOffer = selectedOfferId?.let { lookupPool[it] }
        ?: pagedSnapshot.firstOrNull()
        ?: filteredCatalogOffers.firstOrNull()
    val isDualPane = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded &&
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    val activeFilterChips = remember(filters) {
        FrontMkSearchFilterSummary.buildActiveChips(filters)
    }
    val catalogCount = maxOf(pagedCatalogOffers.itemCount, filteredCatalogOffers.size)
    val liveFilteredItems = remember(mlLiveState, filters.minPrice, filters.maxPrice, filters.minDiscount) {
        val raw = (mlLiveState as? UiState.Success)?.data.orEmpty()
        raw.filter { item ->
            item.price >= filters.minPrice &&
                item.price <= filters.maxPrice &&
                item.discountPercent >= filters.minDiscount
        }
    }
    val displayedResultCount = if (selectedSourceTab == 0) catalogCount else liveFilteredItems.size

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
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FrontMkSearchHeader(
                        resultCount = displayedResultCount,
                        isGridLayout = isGridLayout,
                        showLayoutToggle = selectedSourceTab == 0,
                        onToggleLayout = { isGridLayout = !isGridLayout }
                    )

                    FrontMkReactiveSearchBar(
                        query = filters.query,
                        activeFilterCount = activeFilterChips.size,
                        onQueryChange = { text -> onUpdateFilters { it.copy(query = text) } },
                        onSubmitSearch = {
                            onRecordSearchQuery(filters.query)
                            if (selectedSourceTab == 1 && remoteFlags.mlLiveSearchEnabled) {
                                onSearchMercadoLivre(filters.query, selectedMlCategoryId)
                            }
                        },
                        onOpenFilters = { showFilterSheet = true }
                    )

                    FrontMkSlidingSourceSwitcher(
                        selectedTab = selectedSourceTab,
                        catalogCount = catalogCount,
                        liveSearchEnabled = remoteFlags.mlLiveSearchEnabled,
                        liveSearchLabel = if (remoteFlags.mlLiveSearchEnabled) "Busca ao Vivo" else "Indisponível",
                        onSelectCatalog = { selectedSourceTab = 0 },
                        onSelectLive = {
                            selectedSourceTab = 1
                            onSearchMercadoLivre(filters.query, selectedMlCategoryId)
                        }
                    )

                    // Animated live suggestions when typing
                    FrontMkSearchSuggestionsCard(
                        visible = filters.query.isNotBlank(),
                        suggestions = searchSuggestions,
                        onSelectSuggestion = { suggestion ->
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
                                    if (selectedSourceTab == 1 && remoteFlags.mlLiveSearchEnabled) {
                                        onSearchMercadoLivre(suggestion.label, selectedMlCategoryId)
                                    }
                                }
                            }
                        }
                    )

                    // Removable active filter pills strip
                    FrontMkActiveFilterStrip(
                        activeChips = activeFilterChips,
                        onRemoveChip = { kind ->
                            onUpdateFilters { current ->
                                when (kind) {
                                    FrontMkActiveFilterKind.CATEGORY -> current.copy(selectedCategory = null)
                                    FrontMkActiveFilterKind.PLATFORM -> current.copy(selectedPlatform = null)
                                    FrontMkActiveFilterKind.PRICE_RANGE -> current.copy(minPrice = 0f, maxPrice = 10000f)
                                    FrontMkActiveFilterKind.MIN_DISCOUNT -> current.copy(minDiscount = 0)
                                    FrontMkActiveFilterKind.FLASH_ONLY -> current.copy(flashOnly = false)
                                    FrontMkActiveFilterKind.SORT -> current.copy(sortOption = OfferSortOption.HOTTEST)
                                }
                            }
                        },
                        onClearAll = onResetFilters
                    )

                    // Directional AnimatedContent between Catalog and Live API results
                    AnimatedContent(
                        targetState = selectedSourceTab,
                        modifier = Modifier.weight(1f),
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(tween(120)).togetherWith(fadeOut(tween(80)))
                            } else {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(animationSpec = LumeMotionTokens.tabSlideSpatial()) { dir * (it / 10) } +
                                    fadeIn(LumeMotionTokens.gentleEffects()))
                                    .togetherWith(
                                        slideOutHorizontally(animationSpec = LumeMotionTokens.tabSlideSpatial()) { -dir * (it / 14) } +
                                            fadeOut(tween(120))
                                    )
                            }
                        },
                        label = "search_source_content"
                    ) { sourceTab ->
                        if (sourceTab == 0) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Discovery quick shortcuts + recent history + featured categories (when query is blank)
                                FrontMkSearchQuickShortcutsRow(
                                    filters = filters,
                                    onUpdateFilters = onUpdateFilters
                                )

                                FrontMkSearchDiscoveryPanel(
                                    visible = filters.query.isBlank(),
                                    searchHistory = searchHistory,
                                    availableCategories = availableCategories,
                                    selectedCategory = filters.selectedCategory,
                                    onSelectHistoryQuery = { query ->
                                        onUpdateFilters { it.copy(query = query) }
                                        onRecordSearchQuery(query)
                                    },
                                    onDeleteHistoryQuery = onDeleteSearchHistory,
                                    onClearHistory = onClearSearchHistory,
                                    onSelectCategory = { cat ->
                                        onUpdateFilters { it.copy(selectedCategory = cat) }
                                    }
                                )

                                // Smooth switch between 2-column Grid (default) and Editorial List (zero item scroll animation -> 120 FPS)
                                AnimatedContent(
                                    targetState = isGridLayout,
                                    modifier = Modifier.weight(1f),
                                    transitionSpec = {
                                        if (reducedMotion) {
                                            fadeIn(tween(110)).togetherWith(fadeOut(tween(80)))
                                        } else {
                                            (fadeIn(LumeMotionTokens.gentleEffects()) +
                                                scaleIn(initialScale = 0.97f, animationSpec = LumeMotionTokens.expressiveSpatial()))
                                                .togetherWith(
                                                    fadeOut(tween(110)) +
                                                        scaleOut(targetScale = 0.985f, animationSpec = LumeMotionTokens.fastSpatial())
                                                )
                                        }
                                    },
                                    label = "search_catalog_layout_mode"
                                ) { gridMode ->
                                    val isLoading = pagedCatalogOffers.loadState.refresh is LoadState.Loading &&
                                        pagedCatalogOffers.itemCount == 0 && filteredCatalogOffers.isEmpty()

                                    if (gridMode) {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(2),
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            when {
                                                isLoading -> {
                                                    items(6, contentType = { "search_grid_shimmer" }) {
                                                        ShimmerOfferWidgetPlaceholder()
                                                    }
                                                }
                                                pagedCatalogOffers.itemCount > 0 -> {
                                                    items(
                                                        count = pagedCatalogOffers.itemCount,
                                                        key = pagedCatalogOffers.itemKey { it.id },
                                                        contentType = { "search_grid_card" }
                                                    ) { idx ->
                                                        val offer = pagedCatalogOffers[idx] ?: return@items
                                                        MercadoLivreOfferWidgetCard(
                                                            offer = offer,
                                                            isFavorite = favoriteIds.contains(offer.id),
                                                            hasAlert = alertOfferIds.contains(offer.id),
                                                            isSelected = isDualPane && selectedOffer?.id == offer.id,
                                                            onSelectDetail = {
                                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                                            },
                                                            onToggleFavorite = { onToggleFavorite(offer) }
                                                        )
                                                    }
                                                }
                                                filteredCatalogOffers.isNotEmpty() -> {
                                                    items(
                                                        count = filteredCatalogOffers.size,
                                                        key = { filteredCatalogOffers[it].id },
                                                        contentType = { "search_grid_card" }
                                                    ) { idx ->
                                                        val offer = filteredCatalogOffers[idx]
                                                        MercadoLivreOfferWidgetCard(
                                                            offer = offer,
                                                            isFavorite = favoriteIds.contains(offer.id),
                                                            hasAlert = alertOfferIds.contains(offer.id),
                                                            isSelected = isDualPane && selectedOffer?.id == offer.id,
                                                            onSelectDetail = {
                                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                                            },
                                                            onToggleFavorite = { onToggleFavorite(offer) }
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    item(span = { GridItemSpan(maxLineSpan) }, key = "search_grid_empty") {
                                                        FrontMkEmptyStateEntrance {
                                                            EditorialEmptyState(
                                                                icon = Icons.Filled.Search,
                                                                title = "Sem resultados",
                                                                subtitle = "Ajuste os filtros ou teste a Busca ao Vivo.",
                                                                actionLabel = "Limpar filtros",
                                                                onAction = onResetFilters
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(top = 2.dp, bottom = 112.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            when {
                                                isLoading -> {
                                                    items(3, contentType = { "search_list_shimmer" }) {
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
                                                    item(key = "search_list_empty") {
                                                        FrontMkEmptyStateEntrance {
                                                            EditorialEmptyState(
                                                                icon = Icons.Filled.Search,
                                                                title = "Sem resultados",
                                                                subtitle = "Ajuste os filtros ou teste a Busca ao Vivo.",
                                                                actionLabel = "Limpar filtros",
                                                                onAction = onResetFilters
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Live external marketplace search tab
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (mlCategories.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            FilterChip(
                                                selected = selectedMlCategoryId == null,
                                                onClick = {
                                                    selectedMlCategoryId = null
                                                    onSearchMercadoLivre(filters.query, null)
                                                },
                                                label = { Text("Destaques") }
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

                                val liveSearchInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = {
                                        onRecordSearchQuery(filters.query)
                                        onSearchMercadoLivre(filters.query, selectedMlCategoryId)
                                    },
                                    interactionSource = liveSearchInteraction,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .frontMkElasticPress(interactionSource = liveSearchInteraction, pressedScale = 0.97f)
                                        .testTag("search_ml_live_button"),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("Atualizar busca ao vivo")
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
                                                label = "Consultando anúncios ao vivo…"
                                            )
                                        }
                                    }
                                    is UiState.Error -> {
                                        FrontMkEmptyStateEntrance {
                                            EditorialEmptyState(
                                                icon = Icons.Filled.Search,
                                                title = "Busca ao vivo indisponível",
                                                subtitle = mlLiveState.message,
                                                actionLabel = "Tentar novamente",
                                                onAction = { onSearchMercadoLivre(filters.query, selectedMlCategoryId) }
                                            )
                                        }
                                    }
                                    is UiState.Success -> {
                                        LazyColumn(
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(bottom = 112.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (liveFilteredItems.isEmpty()) {
                                                item(key = "ml_empty", contentType = "empty_state") {
                                                    FrontMkEmptyStateEntrance {
                                                        EditorialEmptyState(
                                                            icon = Icons.Filled.Search,
                                                            title = "Nenhum anúncio encontrado",
                                                            subtitle = "Digite um produto e toque em Atualizar busca ao vivo."
                                                        )
                                                    }
                                                }
                                            } else {
                                                itemsIndexed(
                                                    items = liveFilteredItems,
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
                }
            }
        },
        detailPane = {
            AnimatedPane {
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
        FrontMkSearchFilterSheet(
            filters = filters,
            activeFilterCount = activeFilterChips.size,
            onUpdateFilters = onUpdateFilters,
            onResetFilters = onResetFilters,
            onDismiss = { showFilterSheet = false }
        )
    }
}
