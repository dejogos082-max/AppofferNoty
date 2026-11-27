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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.EfficiencyRadialGauge
import com.example.core.designsystem.PerformanceTracker
import com.example.core.model.AppCheckStatusInfo
import com.example.core.model.RemoteConfigDiagnostics
import com.example.data.model.AccountStatus
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.DefaultOfferCategories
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
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.AffiliateUrlValidator
import com.example.util.Formatters
import com.example.viewmodel.AnalyticsDashboardModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminPinGateScreen(
    isVerifying: Boolean,
    pinError: String?,
    onSubmitPin: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var pin by remember { mutableStateOf("") }

    val bgColor = MaterialTheme.colorScheme.background
    val pinPosture = when {
        bgColor == androidx.compose.ui.graphics.Color.Black ->
            com.example.core.designsystem.AtmosphericPosture.DARK_AMOLED
        bgColor.red * 0.299f + bgColor.green * 0.587f + bgColor.blue * 0.114f < 0.5f ->
            com.example.core.designsystem.AtmosphericPosture.DARK_GRAPHITE
        else -> com.example.core.designsystem.AtmosphericPosture.LIGHT
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_pin_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            com.example.core.designsystem.LumeAtmosphericBackdrop(
                posture = pinPosture,
                activeTabIndex = 3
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
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingOffer by remember { mutableStateOf<AffiliateOffer?>(null) }
    var showOfferDialog by remember { mutableStateOf(false) }

    val offersList = (offersState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        modifier = Modifier.testTag("admin_dashboard_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Painel Administrativo", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${offersList.size} ofertas • ${users.size} usuários • ${orders.size} pedidos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingOffer = AffiliateOffer(
                            platform = AffiliatePlatform.MERCADO_LIVRE.name,
                            category = "Tecnologia",
                            stockCount = 25,
                            commissionRate = 0.08,
                            active = true
                        )
                        showOfferDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("admin_add_offer_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Nova oferta afiliada")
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
                edgePadding = 12.dp
            ) {
                listOf("Ofertas", "Campanhas", "Usuários", "Pedidos", "Analytics", "Sistema")
                    .forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label) },
                            modifier = Modifier.testTag("admin_tab_$idx")
                        )
                    }
            }

            when (selectedTab) {
                0 -> AdminOffersTab(
                    offers = offersList,
                    onEdit = { offer ->
                        editingOffer = offer
                        showOfferDialog = true
                    },
                    onAdjustStock = onAdjustStock,
                    onToggleActive = onToggleOfferActive,
                    onDelete = onDeleteOffer
                )

                1 -> AdminCampaignsTab(
                    campaigns = campaigns,
                    offers = offersList,
                    segmentCounts = segmentUserCounts,
                    onSendCampaign = onSendCampaign,
                    onDeleteCampaign = onDeleteCampaign
                )

                2 -> AdminUsersTab(
                    users = users,
                    onUpdateUser = onUpdateUser
                )

                3 -> AdminOrdersTab(
                    orders = orders,
                    onUpdateOrderStatus = onUpdateOrderStatus
                )

                4 -> AdminGlobalAnalyticsTab(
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
            }
        )
    }
}

@Composable
private fun AdminOffersTab(
    offers: List<AffiliateOffer>,
    onEdit: (AffiliateOffer) -> Unit,
    onAdjustStock: (String, Long) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (offers.isEmpty()) {
            item {
                Text(
                    text = "Toque em + para cadastrar sua primeira oferta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(offers, key = { it.id }) { offer ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = offer.active,
                                    onCheckedChange = { onToggleActive(offer.id, it) }
                                )
                                IconButton(onClick = { onEdit(offer) }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Editar oferta")
                                }
                                IconButton(onClick = { onDelete(offer.id) }) {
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
                                    text = "${Formatters.formatBrl(offer.promoPrice)} (-${offer.discountPercent}%) • Segmento: ${offer.targetSegmentEnum().displayName}",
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
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(users, key = { it.userId.ifBlank { it.id } }) { user ->
            val currentSegment = user.segmentEnum()
            val currentStatus = user.statusEnum()
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
    onUpdateOrderStatus: (String, OrderStatus, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (orders.isEmpty()) {
            item {
                Text(
                    text = "Nenhum pedido registrado ainda. Quando usuários registrarem pedidos, você poderá atualizar o status em tempo real aqui.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(orders, key = { it.id }) { order ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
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
                            text = "Atual: ${order.statusEnum().displayName} • ${order.trackingNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
    val engineDesc = if (summary.usingNativeCxx) {
        "Motor C++ nativo"
    } else {
        "Motor LumeMetrics"
    }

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
        // Firebase App Check, Remote Config & Offline Cache Diagnostics (Admin-only)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("architecture_diagnostics_card"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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

                    // App Check status
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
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

                    // Remote Config flags snapshot
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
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

                    // Room SQLite Offline Cache status
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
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

        // Mercado Livre OAuth Bearer Token
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
