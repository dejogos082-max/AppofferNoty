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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.example.core.designsystem.FrontMkEmptyStateEntrance
import com.example.core.designsystem.LumeLottieLoadingIndicator
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import com.example.core.model.RemoteFeatureFlags
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.data.model.ProductAlert
import com.example.data.model.PromoCampaign
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.FrontMkCompactCategoryCard
import com.example.ui.components.FrontMkCompactHighlightCard
import com.example.ui.components.FrontMkFlashHeroCarousel
import com.example.ui.components.MercadoLivreOfferWidgetCard
import com.example.ui.components.OfferDetailEmptyPlaceholder
import com.example.ui.components.OfferDetailPane
import com.example.ui.components.ShimmerOfferWidgetPlaceholder
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VitrineScreen(
    isSignedIn: Boolean,
    offersState: UiState<List<AffiliateOffer>>,
    pagedOffers: LazyPagingItems<AffiliateOffer>,
    isOfflineCacheMode: Boolean,
    remoteFlags: RemoteFeatureFlags,
    userProfile: UserProfile?,
    favoriteIds: Set<String>,
    cartItemIds: Set<String>,
    alertOfferIds: Set<String>,
    selectedPlatform: AffiliatePlatform?,
    campaigns: List<PromoCampaign>,
    onSelectPlatform: (AffiliatePlatform?) -> Unit,
    onOpenAffiliateOffer: (AffiliateOffer) -> Unit,
    onAddToCart: (AffiliateOffer) -> Unit,
    onRegisterOrder: (AffiliateOffer) -> Unit,
    onToggleFavorite: (AffiliateOffer) -> Unit,
    onToggleAlert: (AffiliateOffer) -> Unit,
    onTriggerAlertSync: () -> Unit,
    onRequestSignIn: () -> Unit,
    onNavigateToSearch: () -> Unit,
    modifier: Modifier = Modifier,
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    personalizedOffers: List<AffiliateOffer> = emptyList(),
    interestOrderedOffers: List<AffiliateOffer> = emptyList(),
    hasActiveInterestSignals: Boolean = false,
    selectedInterestCategories: Set<String> = emptySet(),
    onToggleInterestCategory: (String) -> Unit = {},
    onClearInterestCategories: () -> Unit = {},
    productAlertsByOfferId: Map<String, ProductAlert> = emptyMap(),
    inspectedPriceHistory: List<PriceHistoryPoint> = emptyList(),
    inspectedPriceStats: PriceHistoryStats = PriceHistoryStats(),
    inspectedMarketContext: OfferMarketContext? = null,
    onInspectOffer: (AffiliateOffer?) -> Unit = {},
    onShareOffer: (AffiliateOffer) -> Unit = {},
    externalSelectedOffer: AffiliateOffer? = null,
    onConsumeExternalOffer: () -> Unit = {},
    mkCapturedEventsCount: Long = 0L,
    onOpenMkIntelligence: (String?) -> Unit = {},
    lastUpdatedMillis: Long = 0L,
    isRefreshing: Boolean = false,
    onManualRefresh: () -> Unit = {}
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    var pinnedDeepLinkOffer by remember { mutableStateOf<AffiliateOffer?>(null) }

    BackHandler(enabled = navigator.canNavigateBack()) {
        navigator.navigateBack()
    }

    LaunchedEffect(externalSelectedOffer?.id) {
        val incoming = externalSelectedOffer ?: return@LaunchedEffect
        pinnedDeepLinkOffer = incoming
        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, incoming.id)
        onConsumeExternalOffer()
    }

    val userSegment = userProfile?.segmentEnum() ?: CustomerSegment.NEW
    val relevantCampaigns = remember(campaigns, isSignedIn, userSegment) {
        campaigns.filter {
            if (!isSignedIn) it.targetSegment == CustomerSegment.ALL.name
            else it.targetSegment == CustomerSegment.ALL.name || it.targetSegment == userSegment.name
        }
    }

    val liveOffers = (offersState as? UiState.Success)?.data.orEmpty()
    val filteredLiveOffers = remember(liveOffers, selectedPlatform) {
        if (selectedPlatform == null) liveOffers
        else liveOffers.filter { it.platform == selectedPlatform.name }
    }
    // Only materialize paged snapshot when liveOffers is empty (offline cold start) to avoid extra work per page append
    val fallbackPagedSnapshot = if (liveOffers.isEmpty()) pagedOffers.itemSnapshotList.items else emptyList()
    val effectiveGridOffers = remember(interestOrderedOffers, filteredLiveOffers) {
        if (interestOrderedOffers.isNotEmpty()) interestOrderedOffers else filteredLiveOffers
    }
    val orderedCategories = remember(availableCategories, selectedInterestCategories) {
        if (selectedInterestCategories.isEmpty()) availableCategories
        else availableCategories.sortedByDescending { selectedInterestCategories.contains(it.name) }
    }
    val lookupPool = remember(fallbackPagedSnapshot, liveOffers, personalizedOffers, interestOrderedOffers, pinnedDeepLinkOffer) {
        (fallbackPagedSnapshot + liveOffers + personalizedOffers + interestOrderedOffers + listOfNotNull(pinnedDeepLinkOffer))
            .associateBy { it.id }
    }

    val flashOffers = remember(filteredLiveOffers, fallbackPagedSnapshot, remoteFlags.hotDealMinDiscount) {
        val base = if (filteredLiveOffers.isNotEmpty()) filteredLiveOffers else fallbackPagedSnapshot
        base.filter { it.flashDeal || it.discountPercent >= remoteFlags.hotDealMinDiscount }
    }
    val heroFlashOffers = remember(flashOffers, filteredLiveOffers, fallbackPagedSnapshot) {
        val primaryPool = when {
            flashOffers.isNotEmpty() -> flashOffers
            filteredLiveOffers.isNotEmpty() -> filteredLiveOffers
            else -> fallbackPagedSnapshot
        }
        primaryPool
            .sortedWith(
                compareByDescending<AffiliateOffer> { it.flashDeal }
                    .thenByDescending { it.discountPercent }
                    .thenBy { if (it.stockCount in 1L..15L) it.stockCount else Long.MAX_VALUE }
            )
            .distinctBy { it.id }
            .take(6)
    }
    val heroOffer = heroFlashOffers.firstOrNull()

    val selectedOfferId = navigator.currentDestination?.content
    val selectedOffer = selectedOfferId?.let { lookupPool[it] } ?: heroOffer
    val isDualPane = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded &&
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    LaunchedEffect(selectedOffer?.id, selectedOffer?.promoPrice, selectedOffer?.updatedAt) {
        onInspectOffer(selectedOffer)
    }

    val updatedTimeFormatter = remember {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
    }
    val formattedUpdatedTime = remember(lastUpdatedMillis) {
        if (lastUpdatedMillis > 0L) updatedTimeFormatter.format(Date(lastUpdatedMillis)) else ""
    }

    ListDetailPaneScaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("vitrine_screen"),
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = {
            AnimatedPane {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onManualRefresh,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("vitrine_pull_to_refresh")
                ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val gridColumns = if (maxWidth >= 600.dp && !isDualPane) 3 else 2
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 112.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Clean Editorial Masthead (no app icon) + Subtle Sync Timestamp + Quick Search Pill
                        item(
                            key = "vitrine_masthead",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "masthead"
                        ) {
                            val totalLiveCount = maxOf(pagedOffers.itemCount, filteredLiveOffers.size)

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "FrontMK Offers",
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontFamily = OutfitFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isOfflineCacheMode) MaterialTheme.colorScheme.tertiary
                                                        else MaterialTheme.colorScheme.secondary
                                                    )
                                            )
                                            Text(
                                                text = when {
                                                    isOfflineCacheMode -> "Modo offline • catálogo salvo"
                                                    totalLiveCount > 0 && formattedUpdatedTime.isNotBlank() ->
                                                        "$totalLiveCount ofertas • Atualizado às $formattedUpdatedTime"
                                                    totalLiveCount > 0 -> "$totalLiveCount ofertas verificadas"
                                                    formattedUpdatedTime.isNotBlank() -> "Atualizado às $formattedUpdatedTime"
                                                    else -> "Puxe para atualizar ofertas"
                                                },
                                                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("vitrine_last_updated_label")
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!isSignedIn) {
                                            val signInInteraction = remember { MutableInteractionSource() }
                                            Surface(
                                                onClick = onRequestSignIn,
                                                interactionSource = signInInteraction,
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .frontMkElasticPress(interactionSource = signInInteraction, pressedScale = 0.94f)
                                                    .testTag("vitrine_sign_in_button")
                                            ) {
                                                Text(
                                                    text = "Entrar",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                        val syncAlertsInteraction = remember { MutableInteractionSource() }
                                        Surface(
                                            onClick = onTriggerAlertSync,
                                            interactionSource = syncAlertsInteraction,
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
                                            modifier = Modifier
                                                .size(44.dp)
                                                .frontMkElasticPress(interactionSource = syncAlertsInteraction, pressedScale = 0.90f)
                                                .testTag("sync_alerts_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.NotificationsActive,
                                                    contentDescription = "Verificar alertas de ofertas relâmpago",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Interactive Editorial Search Pill
                                val searchPillInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = onNavigateToSearch,
                                    interactionSource = searchPillInteraction,
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .frontMkElasticPress(interactionSource = searchPillInteraction, pressedScale = 0.98f)
                                        .testTag("vitrine_header_search_bar")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = "Buscar produtos",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Buscar ofertas, cupons ou lojas…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Tune,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "Filtros",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    // Offline SQLite Cache Banner
                    if (isOfflineCacheMode) {
                        item(
                            key = "vitrine_offline_banner",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "banner"
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("offline_cache_banner"),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Offline • Exibindo ofertas salvas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Flash Hero Auto-Carousel (controlled by Firebase Remote Config flag)
                    if (remoteFlags.flashBannerEnabled) {
                        item(
                            key = "vitrine_flash_hero",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "hero_banner"
                        ) {
                            FrontMkFlashHeroCarousel(
                                offers = heroFlashOffers,
                                remoteHeadline = remoteFlags.flashBannerHeadline,
                                onOpenOffer = { offer ->
                                    navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                },
                                onExploreSearch = onNavigateToSearch
                            )
                        }
                    }

                    // MK Inteligence Quick-Access Shortcut Banner
                    item(
                        key = "vitrine_mk_shortcut",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "mk_shortcut"
                    ) {
                        MkVitrineShortcutBanner(
                            capturedEventsCount = mkCapturedEventsCount,
                            onOpenMkAi = onOpenMkIntelligence
                        )
                    }

                    // Platform Filter Chips
                    item(
                        key = "vitrine_platform_filters",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "platform_filters"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("platform_filter_row")
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedPlatform == null,
                                    onClick = { onSelectPlatform(null) },
                                    label = { Text("Todas", style = MaterialTheme.typography.labelLarge) }
                                )
                            }
                            items(AffiliatePlatform.entries) { platform ->
                                FilterChip(
                                    selected = selectedPlatform == platform,
                                    onClick = {
                                        onSelectPlatform(if (selectedPlatform == platform) null else platform)
                                    },
                                    label = { Text(platform.displayName, style = MaterialTheme.typography.labelLarge) }
                                )
                            }
                        }
                    }

                    // Personalized Feed ("Para Você") ranked via C++17 NDK + user interests
                    if (personalizedOffers.isNotEmpty()) {
                        item(
                            key = "vitrine_personalized_section",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "personalized_carousel"
                        ) {
                            Column(
                                modifier = Modifier.testTag("personalized_feed_section"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Para Você",
                                            style = MaterialTheme.typography.headlineMedium
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                                        ) {
                                            Text(
                                                text = when {
                                                    selectedInterestCategories.size == 1 -> "1 interesse"
                                                    selectedInterestCategories.size > 1 -> "${selectedInterestCategories.size} interesses"
                                                    hasActiveInterestSignals -> "Pelo seu perfil"
                                                    else -> "Personalizado"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (selectedInterestCategories.isNotEmpty()) {
                                            Surface(
                                                onClick = onClearInterestCategories,
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.testTag("clear_interest_categories_button")
                                            ) {
                                                Text(
                                                    text = "Limpar",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.testTag("interest_category_chips")
                                ) {
                                    items(
                                        items = orderedCategories,
                                        key = { it.name },
                                        contentType = { "compact_category_card" }
                                    ) { category ->
                                        val selected = selectedInterestCategories.contains(category.name)
                                        FrontMkCompactCategoryCard(
                                            category = category,
                                            selected = selected,
                                            onClick = { onToggleInterestCategory(category.name) }
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(
                                        items = personalizedOffers,
                                        key = { "rec_${it.id}" },
                                        contentType = { "compact_highlight_card" }
                                    ) { offer ->
                                        FrontMkCompactHighlightCard(
                                            offer = offer,
                                            isFlashStyle = offer.flashDeal,
                                            isSelected = selectedOfferId == offer.id,
                                            onClick = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Personalized Targeted Campaigns Banner
                    if (relevantCampaigns.isNotEmpty()) {
                        item(
                            key = "vitrine_campaigns_section",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "campaigns_carousel"
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Campaign,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Campanhas",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(relevantCampaigns, key = { it.id }) { campaign ->
                                        Surface(
                                            modifier = Modifier.width(264.dp),
                                            shape = MaterialTheme.shapes.medium,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = campaign.platformEnum().displayName.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = campaign.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = campaign.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Flash Deals Horizontal Carousel
                    if (flashOffers.size > 1) {
                        item(
                            key = "vitrine_flash_carousel",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = "flash_carousel"
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Relâmpago",
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(
                                        items = flashOffers,
                                        key = { "flash_${it.id}" },
                                        contentType = { "flash_card" }
                                    ) { offer ->
                                        FrontMkCompactHighlightCard(
                                            offer = offer,
                                            isFlashStyle = true,
                                            isSelected = selectedOfferId == offer.id,
                                            onClick = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Main Ofertas Grid Header (ordered by user interests when live catalog is active)
                    val totalVisible = if (effectiveGridOffers.isNotEmpty()) {
                        effectiveGridOffers.size
                    } else {
                        pagedOffers.itemCount
                    }
                    item(
                        key = "vitrine_feed_header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "section_header"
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
                                Text(
                                    text = "Ofertas",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                if (hasActiveInterestSignals && effectiveGridOffers.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                        modifier = Modifier.testTag("vitrine_interest_order_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Por interesse",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "$totalVisible itens",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val refreshState = pagedOffers.loadState.refresh
                    val isInitialLoading = (refreshState is LoadState.Loading && pagedOffers.itemCount == 0 && effectiveGridOffers.isEmpty()) ||
                        (offersState is UiState.Loading && pagedOffers.itemCount == 0 && effectiveGridOffers.isEmpty())

                    when {
                        isInitialLoading -> {
                            items(
                                count = gridColumns * 2,
                                contentType = { "shimmer_widget_placeholder" }
                            ) {
                                ShimmerOfferWidgetPlaceholder()
                            }
                        }

                        effectiveGridOffers.isNotEmpty() -> {
                            items(
                                count = effectiveGridOffers.size,
                                key = { effectiveGridOffers[it].id },
                                contentType = { "ml_offer_widget_card" }
                            ) { index ->
                                val offer = effectiveGridOffers[index]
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

                        pagedOffers.itemCount > 0 -> {
                            items(
                                count = pagedOffers.itemCount,
                                key = pagedOffers.itemKey { it.id },
                                contentType = { "ml_offer_widget_card" }
                            ) { index ->
                                val offer = pagedOffers[index] ?: return@items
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

                            // Paging 3 Append Loading / Error Footer
                            when (pagedOffers.loadState.append) {
                                is LoadState.Loading -> {
                                    item(
                                        key = "vitrine_append_loading",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "append_loading"
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            LumeLottieLoadingIndicator(
                                                size = 44.dp,
                                                label = "Carregando mais ofertas…"
                                            )
                                        }
                                    }
                                }
                                is LoadState.Error -> {
                                    item(
                                        key = "vitrine_append_error",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "append_error"
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            OutlinedButton(onClick = { pagedOffers.retry() }) {
                                                Text("Tentar carregar próxima página")
                                            }
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }

                        offersState is UiState.Error && refreshState is LoadState.Error -> {
                            item(
                                key = "vitrine_error_state",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "empty_state"
                            ) {
                                FrontMkEmptyStateEntrance {
                                    EditorialEmptyState(
                                        icon = Icons.Filled.LocalOffer,
                                        title = "Não foi possível carregar",
                                        subtitle = offersState.message,
                                        actionLabel = "Tentar novamente",
                                        onAction = { pagedOffers.retry() }
                                    )
                                }
                            }
                        }

                        else -> {
                            item(
                                key = "vitrine_empty_state",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "empty_state"
                            ) {
                                FrontMkEmptyStateEntrance {
                                    EditorialEmptyState(
                                        icon = Icons.Filled.LocalOffer,
                                        title = "Sem ofertas no momento",
                                        subtitle = "Explore a busca para encontrar promoções ao vivo.",
                                        actionLabel = "Ir para Busca",
                                        onAction = onNavigateToSearch
                                    )
                                }
                            }
                        }
                    }

                    item(
                        key = "vitrine_bottom_spacer",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "spacer"
                    ) {
                        Spacer(Modifier.height(16.dp))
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
                    label = "vitrineDetailTransition"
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
}
