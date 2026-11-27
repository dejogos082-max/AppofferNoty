package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import coil.compose.AsyncImage
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeLottieLoadingIndicator
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.ShimmerOfferPlaceholder
import com.example.core.designsystem.StaggeredSpringReveal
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
import com.example.ui.components.DiscountStamp
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.EditorialOfferCard
import com.example.ui.components.FlashHeroBanner
import com.example.ui.components.OfferDetailEmptyPlaceholder
import com.example.ui.components.OfferDetailPane
import com.example.ui.components.PlatformBadge
import com.example.ui.components.categoryIconFor
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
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
    selectedInterestCategories: Set<String> = emptySet(),
    onToggleInterestCategory: (String) -> Unit = {},
    productAlertsByOfferId: Map<String, ProductAlert> = emptyMap(),
    inspectedPriceHistory: List<PriceHistoryPoint> = emptyList(),
    inspectedPriceStats: PriceHistoryStats = PriceHistoryStats(),
    inspectedMarketContext: OfferMarketContext? = null,
    onInspectOffer: (AffiliateOffer?) -> Unit = {},
    onShareOffer: (AffiliateOffer) -> Unit = {},
    externalSelectedOffer: AffiliateOffer? = null,
    onConsumeExternalOffer: () -> Unit = {},
    mkCapturedEventsCount: Long = 0L,
    onOpenMkIntelligence: (String?) -> Unit = {}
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
    val relevantCampaigns = campaigns.filter {
        if (!isSignedIn) it.targetSegment == CustomerSegment.ALL.name
        else it.targetSegment == CustomerSegment.ALL.name || it.targetSegment == userSegment.name
    }

    val liveOffers = (offersState as? UiState.Success)?.data.orEmpty()
    val filteredLiveOffers = remember(liveOffers, selectedPlatform) {
        if (selectedPlatform == null) liveOffers
        else liveOffers.filter { it.platform == selectedPlatform.name }
    }
    val pagedSnapshot = pagedOffers.itemSnapshotList.items
    val lookupPool = remember(pagedSnapshot, liveOffers, personalizedOffers, pinnedDeepLinkOffer) {
        (pagedSnapshot + liveOffers + personalizedOffers + listOfNotNull(pinnedDeepLinkOffer))
            .associateBy { it.id }
    }

    val flashOffers = remember(filteredLiveOffers, pagedSnapshot) {
        val base = if (filteredLiveOffers.isNotEmpty()) filteredLiveOffers else pagedSnapshot
        base.filter { it.flashDeal || it.discountPercent >= remoteFlags.hotDealMinDiscount }
    }
    val heroOffer = remember(flashOffers, filteredLiveOffers, pagedSnapshot) {
        flashOffers.maxByOrNull { it.discountPercent }
            ?: filteredLiveOffers.maxByOrNull { it.discountPercent }
            ?: pagedSnapshot.maxByOrNull { it.discountPercent }
    }

    val selectedOfferId = navigator.currentDestination?.content
    val selectedOffer = selectedOfferId?.let { lookupPool[it] } ?: heroOffer
    val isDualPane = navigator.scaffoldValue[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded &&
        navigator.scaffoldValue[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded

    LaunchedEffect(selectedOffer?.id) {
        onInspectOffer(selectedOffer)
    }

    ListDetailPaneScaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("vitrine_screen"),
        directive = navigator.scaffoldDirective,
        value = navigator.scaffoldValue,
        listPane = {
            AnimatedPane {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Editorial Masthead
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "FrontMK Offers",
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!isSignedIn) {
                                    Surface(
                                        onClick = onRequestSignIn,
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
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
                                IconButton(
                                    onClick = onTriggerAlertSync,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("sync_alerts_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = "Verificar alertas de ofertas relâmpago",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Offline SQLite Cache Banner
                    if (isOfflineCacheMode) {
                        item {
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

                    // Hero Banner (controlled by Firebase Remote Config flag)
                    if (remoteFlags.flashBannerEnabled) {
                        item {
                            FlashHeroBanner(
                                offer = heroOffer,
                                remoteHeadline = remoteFlags.flashBannerHeadline,
                                riveBadgeUrl = remoteFlags.riveBadgeUrl,
                                onOpenOffer = { offer ->
                                    navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                },
                                onExploreSearch = onNavigateToSearch
                            )
                        }
                    }

                    // MK Inteligence Quick-Access Shortcut Banner
                    item {
                        MkVitrineShortcutBanner(
                            capturedEventsCount = mkCapturedEventsCount,
                            onOpenMkAi = onOpenMkIntelligence
                        )
                    }

                    // Platform Filter Chips
                    item {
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
                        item {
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
                                    Text(
                                        text = if (selectedInterestCategories.isEmpty()) "Personalizado" else "${selectedInterestCategories.size} interesses",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.testTag("interest_category_chips")
                                ) {
                                    items(availableCategories, key = { it.name }) { category ->
                                        val selected = selectedInterestCategories.contains(category.name)
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onToggleInterestCategory(category.name) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = categoryIconFor(category.iconKey, category.name),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text(category.name, style = MaterialTheme.typography.labelMedium) }
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(personalizedOffers, key = { "rec_${it.id}" }) { offer ->
                                        FrostedGlassCard(
                                            modifier = Modifier.width(232.dp),
                                            shape = MaterialTheme.shapes.medium,
                                            accentColor = platformAccentColor(offer.platformEnum()),
                                            isSelected = selectedOfferId == offer.id,
                                            onClick = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            },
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
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    PlatformBadge(platform = offer.platformEnum())
                                                    if (offer.discountPercent > 0) {
                                                        DiscountStamp(discountPercent = offer.discountPercent, isFlash = offer.flashDeal)
                                                    }
                                                }
                                                Text(
                                                    text = offer.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = Formatters.formatBrl(offer.promoPrice),
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontFamily = OutfitFontFamily
                                                    ).tabularNumbers(),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Personalized Targeted Campaigns Banner
                    if (relevantCampaigns.isNotEmpty()) {
                        item {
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
                        item {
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
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(flashOffers, key = { "flash_${it.id}" }) { offer ->
                                        FrostedGlassCard(
                                            modifier = Modifier.width(220.dp),
                                            shape = MaterialTheme.shapes.medium,
                                            accentColor = platformAccentColor(offer.platformEnum()),
                                            isSelected = selectedOfferId == offer.id,
                                            onClick = {
                                                navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, offer.id)
                                            },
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
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    PlatformBadge(platform = offer.platformEnum())
                                                    DiscountStamp(discountPercent = offer.discountPercent, isFlash = true)
                                                }
                                                Text(
                                                    text = offer.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = Formatters.formatBrl(offer.promoPrice),
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontFamily = OutfitFontFamily
                                                    ).tabularNumbers(),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Main Editorial Feed Header
                    val totalVisible = maxOf(pagedOffers.itemCount, filteredLiveOffers.size)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ofertas",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "$totalVisible itens",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val refreshState = pagedOffers.loadState.refresh
                    val isInitialLoading = (refreshState is LoadState.Loading && pagedOffers.itemCount == 0) ||
                        (offersState is UiState.Loading && pagedOffers.itemCount == 0 && filteredLiveOffers.isEmpty())

                    when {
                        isInitialLoading -> {
                            items(3) {
                                ShimmerOfferPlaceholder()
                            }
                        }

                        pagedOffers.itemCount > 0 -> {
                            items(
                                count = pagedOffers.itemCount,
                                key = pagedOffers.itemKey { it.id }
                            ) { index ->
                                val offer = pagedOffers[index] ?: return@items
                                StaggeredSpringReveal(index = index) {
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

                            // Paging 3 Append Loading / Error Footer
                            when (val appendState = pagedOffers.loadState.append) {
                                is LoadState.Loading -> {
                                    item {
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
                                    item {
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

                        filteredLiveOffers.isNotEmpty() -> {
                            items(filteredLiveOffers.size, key = { filteredLiveOffers[it].id }) { index ->
                                val offer = filteredLiveOffers[index]
                                StaggeredSpringReveal(index = index) {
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
                        }

                        offersState is UiState.Error && refreshState is LoadState.Error -> {
                            item {
                                EditorialEmptyState(
                                    icon = Icons.Filled.LocalOffer,
                                    title = "Não foi possível carregar",
                                    subtitle = offersState.message,
                                    actionLabel = "Tentar novamente",
                                    onAction = { pagedOffers.retry() }
                                )
                            }
                        }

                        else -> {
                            item {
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

                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                AnimatedContent(
                    targetState = selectedOffer,
                    transitionSpec = {
                        (fadeIn(LumeMotionTokens.gentleEffects()) +
                            scaleIn(initialScale = 0.97f, animationSpec = LumeMotionTokens.defaultSpatial()))
                            .togetherWith(
                                fadeOut(LumeMotionTokens.gentleEffects()) +
                                    scaleOut(targetScale = 0.985f, animationSpec = LumeMotionTokens.fastSpatial())
                            )
                    },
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
