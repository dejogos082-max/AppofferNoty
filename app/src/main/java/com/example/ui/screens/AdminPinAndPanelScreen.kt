package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.EfficiencyRadialGauge
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeAtmosphericBackdrop
import com.example.core.designsystem.PerformanceTracker
import com.example.core.model.AppCheckStatusInfo
import com.example.core.model.RemoteConfigDiagnostics
import com.example.data.model.AccountStatus
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.data.model.OrderStatus
import com.example.data.model.PromoCampaign
import com.example.data.model.TrackedOrder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.LinkPreviewUiState
import com.example.data.repository.OfflineCacheStats
import com.example.ui.components.CategoryPerformanceChart
import com.example.ui.components.DailyPerformanceChart
import com.example.ui.components.PlatformBadge
import com.example.ui.components.PlatformBreakdownChart
import com.example.ui.components.SmartOfferImage
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.resolveAtmosphericPalette
import com.example.ui.theme.resolveAtmosphericPosture
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import com.example.viewmodel.AnalyticsDashboardModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AdminOfferFilter(val label: String) {
    ALL("Todas"),
    ACTIVE("Ativas"),
    PAUSED("Pausadas"),
    FLASH("Relâmpago"),
    LOW_STOCK("Estoque ≤ 5")
}

private data class AdminTabSpec(
    val label: String,
    val icon: ImageVector
)

private val AdminTabs: List<AdminTabSpec> = listOf(
    AdminTabSpec("Visão Geral", Icons.Filled.Dashboard),
    AdminTabSpec("Ofertas", Icons.Filled.LocalOffer),
    AdminTabSpec("Categorias", Icons.Filled.Category),
    AdminTabSpec("Campanhas", Icons.Filled.Campaign),
    AdminTabSpec("Usuários", Icons.Filled.Group),
    AdminTabSpec("Pedidos", Icons.Filled.ShoppingBag),
    AdminTabSpec("Analytics", Icons.Filled.Analytics),
    AdminTabSpec("Sistema", Icons.Filled.Settings)
)

@Composable
fun AdminPinGateScreen(
    isVerifying: Boolean,
    pinError: String?,
    onSubmitPin: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit,
    themeMode: LumeThemeMode = LumeThemeMode.SYSTEM,
    accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL
) {
    BackHandler(onBack = onBack)

    var pin by remember { mutableStateOf("") }
    val pinPosture = resolveAtmosphericPosture(themeMode)
    val pinPalette = resolveAtmosphericPalette(accentPreset, pinPosture)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_pin_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LumeAtmosphericBackdrop(
                posture = pinPosture,
                activeTabIndex = 3,
                palette = pinPalette
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .widthIn(max = 460.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                    Text("Acesso Administrativo", style = MaterialTheme.typography.titleLarge)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Text("Digite o PIN", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Informe o código de 6 dígitos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        repeat(6) { idx ->
                            val filled = idx < pin.length
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .border(
                                        1.5.dp,
                                        if (pinError != null) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                            )
                        }
                    }

                    if (pinError != null) {
                        Text(
                            text = pinError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (isVerifying) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }

                // Editorial numeric keypad
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "DEL")
                    )
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { key ->
                                Surface(
                                    onClick = {
                                        if (isVerifying) return@Surface
                                        onClearError()
                                        when (key) {
                                            "C" -> pin = ""
                                            "DEL" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                            else -> if (pin.length < 6) {
                                                val updated = pin + key
                                                pin = updated
                                                if (updated.length == 6) {
                                                    onSubmitPin(updated)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(60.dp)
                                        .testTag("pin_key_$key"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (key == "DEL") {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Apagar dígito"
                                            )
                                        } else {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontFamily = OutfitFontFamily
                                                ).tabularNumbers()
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
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardScreen(
    offersState: UiState<List<AffiliateOffer>>,
    users: List<UserProfile>,
    orders: List<TrackedOrder>,
    campaigns: List<PromoCampaign>,
    globalAnalytics: AnalyticsDashboardModel,
    analyticsRangeDays: Int,
    segmentUserCounts: Map<CustomerSegment, Int>,
    mercadoLivreToken: String,
    appCheckStatus: AppCheckStatusInfo,
    remoteConfigDiagnostics: RemoteConfigDiagnostics,
    offlineCacheStats: OfflineCacheStats,
    lastCacheSyncMillis: Long?,
    linkPreviewState: LinkPreviewUiState,
    onPreviewOfferLink: (String, Boolean) -> Unit,
    onClearLinkPreview: () -> Unit,
    onSelectAnalyticsRangeDays: (Int) -> Unit,
    onRefreshRemoteConfig: () -> Unit,
    onClearOfflineCache: () -> Unit,
    onTriggerWorkerSync: () -> Unit,
    onSaveOffer: (AffiliateOffer) -> Unit,
    onAdjustStock: (String, Long) -> Unit,
    onToggleOfferActive: (String, Boolean) -> Unit,
    onDeleteOffer: (String) -> Unit,
    onSendCampaign: (String, String, CustomerSegment, String, AffiliatePlatform) -> Unit,
    onDeleteCampaign: (String) -> Unit,
    onUpdateUser: (String, CustomerSegment, AccountStatus) -> Unit,
    onUpdateOrderStatus: (String, OrderStatus, String) -> Unit,
    onSaveMercadoLivreToken: (String) -> Unit,
    onLockAdmin: () -> Unit,
    onBack: () -> Unit,
    themeMode: LumeThemeMode = LumeThemeMode.SYSTEM,
    accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL,
    categories: List<OfferCategory> = emptyList(),
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    onSaveCategory: (OfferCategory) -> Unit = {},
    onToggleCategoryActive: (String, Boolean) -> Unit = { _, _ -> },
    onReorderCategory: (OfferCategory, Long) -> Unit = { _, _ -> },
    onDeleteCategory: (String) -> Unit = {},
    onDuplicateOffer: (AffiliateOffer) -> Unit = {},
    onToggleOfferFlash: (AffiliateOffer) -> Unit = {},
    onPauseOutOfStockOffers: (List<AffiliateOffer>) -> Unit = {},
    onAdvanceOrderStatus: (TrackedOrder) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var offersFilterPreset by remember { mutableStateOf(AdminOfferFilter.ALL) }
    var editingOffer by remember { mutableStateOf<AffiliateOffer?>(null) }
    var showOfferDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<OfferCategory?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }

    val offersList = (offersState as? UiState.Success)?.data.orEmpty()
    val posture = resolveAtmosphericPosture(themeMode)
    val palette = resolveAtmosphericPalette(accentPreset, posture)

    fun openNewOfferDialog() {
        editingOffer = AffiliateOffer(
            platform = AffiliatePlatform.MERCADO_LIVRE.name,
            category = availableCategories.firstOrNull()?.name ?: "Tecnologia",
            stockCount = 25,
            commissionRate = 0.08,
            active = true
        )
        showOfferDialog = true
    }

    fun openNewCategoryDialog() {
        val nextOrder = ((categories.maxOfOrNull { it.displayOrder } ?: 80L) + 10L).coerceAtMost(1000L)
        editingCategory = OfferCategory(
            name = "",
            iconKey = "LOCAL_OFFER",
            active = true,
            displayOrder = nextOrder
        )
        showCategoryDialog = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LumeAtmosphericBackdrop(
            posture = posture,
            activeTabIndex = selectedTab % 4,
            palette = palette
        )

        Scaffold(
            modifier = Modifier.testTag("admin_dashboard_screen"),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
                        scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ),
                    title = {
                        Column {
                            Text("Painel Administrativo", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "${offersList.size} ofertas • ${availableCategories.size} cat. • ${users.size} usuários • ${orders.size} pedidos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar ao app")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                onLockAdmin()
                                onBack()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lock_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Bloquear sessão admin",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                when (selectedTab) {
                    0, 1 -> FloatingActionButton(
                        onClick = { openNewOfferDialog() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("admin_add_offer_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Nova oferta afiliada")
                    }

                    2 -> FloatingActionButton(
                        onClick = { openNewCategoryDialog() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("admin_add_category_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Nova categoria")
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.56f)
                ) {
                    AdminTabs.forEachIndexed { idx, spec ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = spec.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(spec.label)
                                }
                            },
                            modifier = Modifier.testTag("admin_tab_$idx")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> AdminOverviewTab(
                        offers = offersList,
                        users = users,
                        orders = orders,
                        categories = availableCategories,
                        globalAnalytics = globalAnalytics,
                        onCreateOffer = { openNewOfferDialog() },
                        onCreateCategory = { openNewCategoryDialog() },
                        onOpenTab = { target -> selectedTab = target },
                        onOpenLowStockOffers = {
                            offersFilterPreset = AdminOfferFilter.LOW_STOCK
                            selectedTab = 1
                        },
                        onTriggerWorkerSync = onTriggerWorkerSync,
                        onQuickRestock = onAdjustStock,
                        onQuickPauseOffer = { offerId -> onToggleOfferActive(offerId, false) },
                        onQuickAdvanceOrder = onAdvanceOrderStatus
                    )

                    1 -> AdminOffersTab(
                        offers = offersList,
                        selectedFilter = offersFilterPreset,
                        onSelectFilter = { offersFilterPreset = it },
                        onEdit = { offer ->
                            editingOffer = offer
                            showOfferDialog = true
                        },
                        onAdjustStock = onAdjustStock,
                        onToggleActive = onToggleOfferActive,
                        onToggleFlash = onToggleOfferFlash,
                        onDuplicate = onDuplicateOffer,
                        onPauseOutOfStock = { onPauseOutOfStockOffers(offersList) },
                        onDelete = onDeleteOffer
                    )

                    2 -> AdminCategoriesTab(
                        cloudCategories = categories,
                        offers = offersList,
                        onCreateCategory = { openNewCategoryDialog() },
                        onEditCategory = { cat ->
                            editingCategory = cat
                            showCategoryDialog = true
                        },
                        onToggleActive = onToggleCategoryActive,
                        onReorderCategory = onReorderCategory,
                        onDeleteCategory = onDeleteCategory
                    )

                    3 -> AdminCampaignsTab(
                        campaigns = campaigns,
                        offers = offersList,
                        segmentCounts = segmentUserCounts,
                        onSendCampaign = onSendCampaign,
                        onDeleteCampaign = onDeleteCampaign
                    )

                    4 -> AdminUsersTab(
                        users = users,
                        onUpdateUser = onUpdateUser
                    )

                    5 -> AdminOrdersTab(
                        orders = orders,
                        onUpdateOrderStatus = onUpdateOrderStatus,
                        onAdvanceOrderStatus = onAdvanceOrderStatus
                    )

                    6 -> AdminGlobalAnalyticsTab(
                        globalAnalytics = globalAnalytics,
                        selectedRangeDays = analyticsRangeDays,
                        onSelectRangeDays = onSelectAnalyticsRangeDays
                    )

                    else -> AdminSystemDiagnosticsTab(
                        appCheckStatus = appCheckStatus,
                        remoteConfigDiagnostics = remoteConfigDiagnostics,
                        offlineCacheStats = offlineCacheStats,
                        lastCacheSyncMillis = lastCacheSyncMillis,
                        mercadoLivreToken = mercadoLivreToken,
                        onRefreshRemoteConfig = onRefreshRemoteConfig,
                        onClearOfflineCache = onClearOfflineCache,
                        onTriggerWorkerSync = onTriggerWorkerSync,
                        onSaveMercadoLivreToken = onSaveMercadoLivreToken
                    )
                }
            }
        }
    }

    if (showOfferDialog && editingOffer != null) {
        OfferEditorDialog(
            initial = editingOffer!!,
            linkPreviewState = linkPreviewState,
            onPreviewLink = onPreviewOfferLink,
            onClearPreview = onClearLinkPreview,
            onDismiss = { showOfferDialog = false },
            onConfirm = { updated ->
                onSaveOffer(updated)
                showOfferDialog = false
            },
            availableCategories = availableCategories,
            onQuickCreateCategory = { openNewCategoryDialog() }
        )
    }

    if (showCategoryDialog && editingCategory != null) {
        CategoryEditorDialog(
            initial = editingCategory!!,
            onDismiss = { showCategoryDialog = false },
            onConfirm = { saved ->
                onSaveCategory(saved)
                showCategoryDialog = false
            }
        )
    }
}

@Composable
private fun AdminOffersTab(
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
    val outOfStockActiveCount = remember(offers) { offers.count { it.active && it.stockCount <= 0L } }

    val filteredOffers = remember(offers, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        offers.filter { offer ->
            val matchesQuery = q.isBlank() ||
                offer.title.lowercase().contains(q) ||
                offer.category.lowercase().contains(q) ||
                offer.couponCode.lowercase().contains(q)
            val matchesFilter = when (selectedFilter) {
                AdminOfferFilter.ALL -> true
                AdminOfferFilter.ACTIVE -> offer.active
                AdminOfferFilter.PAUSED -> !offer.active
                AdminOfferFilter.FLASH -> offer.flashDeal
                AdminOfferFilter.LOW_STOCK -> offer.stockCount <= 5L
            }
            matchesQuery && matchesFilter
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_offers_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filtrar por título, categoria ou cupom…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpar filtro")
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

                if (outOfStockActiveCount > 0) {
                    OutlinedButton(
                        onClick = onPauseOutOfStock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .testTag("admin_pause_out_of_stock_button"),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Filled.PauseCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Pausar esgotadas ($outOfStockActiveCount)")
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
                        text = if (offers.isEmpty()) "Toque em + para cadastrar sua primeira oferta."
                        else "Nenhuma oferta encontrada para o filtro selecionado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredOffers, key = { it.id }) { offer ->
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    accentColor = platformAccentColor(offer.platformEnum())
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
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlatformBadge(platform = offer.platformEnum())
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = offer.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = offer.active,
                                    onCheckedChange = { onToggleActive(offer.id, it) }
                                )
                                IconButton(
                                    onClick = { onToggleFlash(offer) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = "Alternar Relâmpago",
                                        tint = if (offer.flashDeal) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDuplicate(offer) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Duplicar oferta",
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onEdit(offer) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Editar oferta")
                                }
                                IconButton(
                                    onClick = { onDelete(offer.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Excluir oferta",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            ) {
                                SmartOfferImage(
                                    imageUrl = offer.imageUrl,
                                    affiliateUrl = offer.affiliateUrl,
                                    contentDescription = offer.title,
                                    fallbackIconSize = 22.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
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
                                Text(
                                    text = "${Formatters.formatBrl(offer.promoPrice)} (-${offer.discountPercent}%) • ${offer.targetSegmentEnum().displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Estoque: ${offer.stockCount} un.",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = InterFontFamily
                                ).tabularNumbers(),
                                color = if (offer.stockCount <= 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onAdjustStock(offer.id, (offer.stockCount - 1L).coerceAtLeast(0L)) },
                                    modifier = Modifier.height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Reduzir estoque", modifier = Modifier.size(16.dp))
                                }
                                OutlinedButton(
                                    onClick = { onAdjustStock(offer.id, offer.stockCount + 5L) },
                                    modifier = Modifier.height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text("+5")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminCampaignsTab(
    campaigns: List<PromoCampaign>,
    offers: List<AffiliateOffer>,
    segmentCounts: Map<CustomerSegment, Int>,
    onSendCampaign: (String, String, CustomerSegment, String, AffiliatePlatform) -> Unit,
    onDeleteCampaign: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var targetSegment by remember { mutableStateOf(CustomerSegment.ALL) }
    var platform by remember { mutableStateOf(AffiliatePlatform.MERCADO_LIVRE) }
    var linkedOfferId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Campaign, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Disparar Promoção Segmentada", style = MaterialTheme.typography.titleMedium)
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Título da Notificação") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("campaign_title_input")
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Mensagem promocional") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("campaign_message_input")
                    )

                    Text("Grupo de Clientes (Segmentação Automática)", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomerSegment.entries.forEach { seg ->
                            val count = if (seg == CustomerSegment.ALL) segmentCounts.values.sum() else (segmentCounts[seg] ?: 0)
                            FilterChip(
                                selected = targetSegment == seg,
                                onClick = { targetSegment = seg },
                                label = { Text("${seg.displayName} ($count)") }
                            )
                        }
                    }

                    Text("Plataforma", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AffiliatePlatform.entries.forEach { p ->
                            FilterChip(
                                selected = platform == p,
                                onClick = { platform = p },
                                label = { Text(p.displayName) }
                            )
                        }
                    }

                    if (offers.isNotEmpty()) {
                        Text("Vincular oferta (opcional)", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            offers.take(4).forEach { o ->
                                FilterChip(
                                    selected = linkedOfferId == o.id,
                                    onClick = { linkedOfferId = if (linkedOfferId == o.id) "" else o.id },
                                    label = { Text(o.title.take(22)) }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (title.trim().length >= 2 && message.trim().length >= 2) {
                                onSendCampaign(title, message, targetSegment, linkedOfferId, platform)
                                title = ""
                                message = ""
                                linkedOfferId = ""
                            }
                        },
                        enabled = title.trim().length >= 2 && message.trim().length >= 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_campaign_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Publicar e Disparar Push")
                    }
                }
            }
        }

        items(campaigns, key = { it.id }) { camp ->
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                accentColor = platformAccentColor(camp.platformEnum())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${camp.targetSegmentEnum().displayName.uppercase()} • ${camp.platformEnum().displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(camp.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = camp.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDeleteCampaign(camp.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remover campanha", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUsersTab(
    users: List<UserProfile>,
    onUpdateUser: (String, CustomerSegment, AccountStatus) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedSegment by remember { mutableStateOf<CustomerSegment?>(null) }

    val filteredUsers = remember(users, query, selectedSegment) {
        val q = query.trim().lowercase()
        users.filter { user ->
            val matchesQuery = q.isBlank() ||
                user.displayName.lowercase().contains(q) ||
                user.email.lowercase().contains(q)
            val matchesSeg = selectedSegment == null || user.segmentEnum() == selectedSegment
            matchesQuery && matchesSeg
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar cliente por nome ou e-mail…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Limpar busca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedSegment == null,
                            onClick = { selectedSegment = null },
                            label = { Text("Todos (${users.size})") }
                        )
                    }
                    items(CustomerSegment.userAssignable) { seg ->
                        FilterChip(
                            selected = selectedSegment == seg,
                            onClick = { selectedSegment = if (selectedSegment == seg) null else seg },
                            label = { Text(seg.displayName) }
                        )
                    }
                }
            }
        }

        items(filteredUsers, key = { it.userId.ifBlank { it.id } }) { user ->
            val currentSegment = user.segmentEnum()
            val currentStatus = user.statusEnum()
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                accentColor = MaterialTheme.colorScheme.primary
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${user.email} • ${user.totalClicks} cliques • ${user.totalConversions} conv.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilterChip(
                            selected = currentStatus == AccountStatus.ACTIVE,
                            onClick = {
                                val nextStatus = if (currentStatus == AccountStatus.ACTIVE) AccountStatus.SUSPENDED else AccountStatus.ACTIVE
                                onUpdateUser(user.userId, currentSegment, nextStatus)
                            },
                            label = { Text(currentStatus.displayName) }
                        )
                    }

                    Text("Grupo do Cliente", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CustomerSegment.userAssignable.forEach { seg ->
                            FilterChip(
                                selected = currentSegment == seg,
                                onClick = { onUpdateUser(user.userId, seg, currentStatus) },
                                label = { Text(seg.displayName) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOrdersTab(
    orders: List<TrackedOrder>,
    onUpdateOrderStatus: (String, OrderStatus, String) -> Unit,
    onAdvanceOrderStatus: (TrackedOrder) -> Unit
) {
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    val filteredOrders = remember(orders, statusFilter) {
        if (statusFilter == null) orders else orders.filter { it.statusEnum() == statusFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Todos (${orders.size})") }
                    )
                }
                items(OrderStatus.entries) { st ->
                    val count = orders.count { it.statusEnum() == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text("${st.displayName} ($count)") }
                    )
                }
            }
        }

        if (filteredOrders.isEmpty()) {
            item {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = if (orders.isEmpty()) {
                            "Nenhum pedido registrado ainda. Quando usuários registrarem pedidos, você poderá atualizar o status em tempo real aqui."
                        } else {
                            "Nenhum pedido com o status selecionado."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredOrders, key = { it.id }) { order ->
                val curStatus = order.statusEnum()
                val nextLabel = when (curStatus) {
                    OrderStatus.PENDING -> "Confirmar Pedido"
                    OrderStatus.CONFIRMED -> "Marcar Enviado"
                    OrderStatus.SHIPPED -> "Marcar Entregue"
                    OrderStatus.DELIVERED, OrderStatus.CANCELLED -> null
                }

                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    accentColor = platformAccentColor(order.platformEnum())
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
                            PlatformBadge(platform = order.platformEnum())
                            Text(
                                text = Formatters.formatBrl(order.amount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = InterFontFamily
                                ).tabularNumbers()
                            )
                        }
                        Text(order.offerTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Atual: ${curStatus.displayName} • ${order.trackingNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (nextLabel != null) {
                            Button(
                                onClick = { onAdvanceOrderStatus(order) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(nextLabel)
                                Spacer(Modifier.size(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OrderStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = order.status == st.name,
                                    onClick = {
                                        val note = when (st) {
                                            OrderStatus.CONFIRMED -> "Conversão confirmada pelo parceiro afiliado"
                                            OrderStatus.SHIPPED -> "Pedido enviado para entrega"
                                            OrderStatus.DELIVERED -> "Pedido entregue com sucesso"
                                            OrderStatus.CANCELLED -> "Pedido cancelado pela moderação"
                                            OrderStatus.PENDING -> "Aguardando confirmação"
                                        }
                                        onUpdateOrderStatus(order.id, st, note)
                                    },
                                    label = { Text(st.displayName) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminGlobalAnalyticsTab(
    globalAnalytics: AnalyticsDashboardModel,
    selectedRangeDays: Int,
    onSelectRangeDays: (Int) -> Unit
) {
    val perf by PerformanceTracker.snapshot.collectAsStateWithLifecycle()
    val summary = globalAnalytics.nativeSummary
    val engineDesc = "Análise em tempo real"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_analytics_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7 to "7 dias", 14 to "14 dias", 30 to "30 dias").forEach { (days, label) ->
                    FilterChip(
                        selected = selectedRangeDays == days,
                        onClick = { onSelectRangeDays(days) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_analytics_range_$days")
                    )
                }
            }
        }

        item {
            EfficiencyRadialGauge(
                score = summary.efficiencyScore.toFloat(),
                conversionRateLabel = Formatters.formatPercent(summary.conversionRatePercent),
                engineLabel = "$engineDesc • ${perf.nativeCallsCount} cálc.",
                scoreTextStyle = MaterialTheme.typography.displayMedium.copy(
                    fontFamily = OutfitFontFamily
                ).tabularNumbers()
            )
        }

        item { AnalyticsKpiGrid(data = globalAnalytics) }
        item { ConversionFunnelCard(data = globalAnalytics) }
        item { DailyPerformanceChart(series = globalAnalytics.dailySeries) }
        item { PlatformBreakdownChart(items = globalAnalytics.platformBreakdown) }
        item { CategoryPerformanceChart(items = globalAnalytics.categoryBreakdown) }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AdminSystemDiagnosticsTab(
    appCheckStatus: AppCheckStatusInfo,
    remoteConfigDiagnostics: RemoteConfigDiagnostics,
    offlineCacheStats: OfflineCacheStats,
    lastCacheSyncMillis: Long?,
    mercadoLivreToken: String,
    onRefreshRemoteConfig: () -> Unit,
    onClearOfflineCache: () -> Unit,
    onTriggerWorkerSync: () -> Unit,
    onSaveMercadoLivreToken: (String) -> Unit
) {
    var tokenInput by remember(mercadoLivreToken) { mutableStateOf(mercadoLivreToken) }
    val syncFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")) }
    val flags = remoteConfigDiagnostics.flags
    val lastSyncText = lastCacheSyncMillis?.let { syncFormatter.format(Date(it)) } ?: "Aguardando sincronização"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_system_diagnostics_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("architecture_diagnostics_card"),
                shape = MaterialTheme.shapes.large,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Firebase App Check, Remote Config & Cache", style = MaterialTheme.typography.titleMedium)
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                tint = if (appCheckStatus.initialized) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Firebase App Check", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = appCheckStatus.providerName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Firebase Remote Config", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Origem: ${remoteConfigDiagnostics.sourceLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Banner: ${if (flags.flashBannerEnabled) "Ativo" else "Oculto"} • ML API: ${if (flags.mlLiveSearchEnabled) "Ativa" else "Pausada"} • Paging: ${flags.pagingPageSize}/pág • Super Oferta >= ${flags.hotDealMinDiscount}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Cache Offline Room + SQLite", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${offlineCacheStats.cachedOffersCount} ofertas • ${offlineCacheStats.cachedFavoritesCount} favoritos • ${offlineCacheStats.cachedPricePointsCount} pontos de preço • ${offlineCacheStats.searchHistoryCount} buscas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Última sincronia: $lastSyncText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefreshRemoteConfig,
                            enabled = !remoteConfigDiagnostics.isRefreshing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("refresh_remote_config_button"),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (remoteConfigDiagnostics.isRefreshing) "Sincronizando…" else "Remote Config")
                        }
                        OutlinedButton(
                            onClick = onClearOfflineCache,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("clear_offline_cache_button"),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Limpar Cache")
                        }
                    }

                    OutlinedButton(
                        onClick = onTriggerWorkerSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_workmanager_sync_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsActive, null, Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Executar Sincronização WorkManager Agora")
                    }
                }
            }
        }

        item {
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Integração API Mercado Livre (Opcional)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Caso o Mercado Livre exija Bearer Token OAuth para ampliar a cota de busca pública (/sites/MLB/search), salve-o localmente no dispositivo abaixo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Access Token OAuth Mercado Livre (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveMercadoLivreToken(tokenInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Salvar Token Localmente")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
