package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.data.model.OrderStatus
import com.example.data.model.TrackedOrder
import com.example.data.model.UserProfile
import com.example.nativeengine.MetricsNativeBridge
import com.example.ui.components.MkAuraCardBackdrop
import com.example.ui.components.MkAuraPalette
import com.example.ui.components.MkFluidAuraOrb
import com.example.ui.components.mkAuraLuminanceBorder
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import com.example.viewmodel.AnalyticsDashboardModel
import kotlinx.coroutines.delay

@Composable
internal fun AdminOverviewTab(
    offers: List<AffiliateOffer>,
    users: List<UserProfile>,
    orders: List<TrackedOrder>,
    categories: List<OfferCategory>,
    globalAnalytics: AnalyticsDashboardModel,
    onCreateOffer: () -> Unit,
    onCreateCategory: () -> Unit,
    onOpenTab: (Int) -> Unit,
    onOpenLowStockOffers: () -> Unit,
    onTriggerWorkerSync: () -> Unit,
    onQuickRestock: (String, Long) -> Unit,
    onQuickPauseOffer: (String) -> Unit,
    onQuickAdvanceOrder: (TrackedOrder) -> Unit
) {
    val activeOffers = remember(offers) { offers.filter { it.active } }
    val flashOffersCount = remember(activeOffers) { activeOffers.count { it.flashDeal } }
    val lowStockOffers = remember(activeOffers) {
        activeOffers.filter { it.stockCount <= 5L }.sortedBy { it.stockCount }
    }
    val pendingOrders = remember(orders) {
        orders.filter { it.statusEnum() == OrderStatus.PENDING }
    }
    val deliveredOrdersCount = remember(orders) {
        orders.count { it.statusEnum() == OrderStatus.DELIVERED }
    }
    val cloudCategoriesCount = remember(categories) {
        categories.count { !it.id.startsWith("default_") }
    }
    val summary = globalAnalytics.nativeSummary
    val totalPendingAlerts = lowStockOffers.size + pendingOrders.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_overview_tab"),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Executive Live Hero Command Card
        item(key = "overview_hero") {
            AdminStaggeredReveal(index = 0) {
                AdminExecutiveHeroCard(
                    efficiencyScore = summary.efficiencyScore.toFloat().coerceIn(0f, 100f),
                    estimatedCommission = summary.totalEstimatedCommission,
                    conversionRatePercent = summary.conversionRatePercent,
                    totalClicks = globalAnalytics.totalClicks,
                    flashOffersCount = flashOffersCount,
                    pendingAlertsCount = totalPendingAlerts,
                    onSyncNow = onTriggerWorkerSync,
                    onOpenAnalytics = { onOpenTab(6) }
                )
            }
        }

        // 1. 2x2 Animated Frosted Glass KPI Grid
        item(key = "overview_kpis") {
            AdminStaggeredReveal(index = 1) {
                val animatedOffersCount by animateIntAsState(
                    targetValue = activeOffers.size,
                    animationSpec = tween(durationMillis = 520),
                    label = "kpi_offers_count"
                )
                val animatedOrdersCount by animateIntAsState(
                    targetValue = orders.size,
                    animationSpec = tween(durationMillis = 520),
                    label = "kpi_orders_count"
                )
                val animatedUsersCount by animateIntAsState(
                    targetValue = users.size,
                    animationSpec = tween(durationMillis = 520),
                    label = "kpi_users_count"
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminSectionHeader(
                        title = "Indicadores em Tempo Real",
                        subtitle = "Toque em qualquer indicador para abrir o módulo"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiGlassWidget(
                            title = "Ofertas Ativas",
                            value = animatedOffersCount.toString(),
                            subtitle = "$flashOffersCount relâmpago • ${offers.size} total",
                            badgeText = if (lowStockOffers.isNotEmpty()) "${lowStockOffers.size} estoque baixo" else "Catálogo ok",
                            badgeAlert = lowStockOffers.isNotEmpty(),
                            icon = Icons.Filled.LocalOffer,
                            accent = MkAuraPalette.Sapphire,
                            onClick = { if (lowStockOffers.isNotEmpty()) onOpenLowStockOffers() else onOpenTab(1) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_kpi_offers")
                        )

                        AdminKpiGlassWidget(
                            title = "Pedidos",
                            value = animatedOrdersCount.toString(),
                            subtitle = "$deliveredOrdersCount entregues",
                            badgeText = if (pendingOrders.isNotEmpty()) "${pendingOrders.size} pendentes" else "Tudo em dia",
                            badgeAlert = pendingOrders.isNotEmpty(),
                            icon = Icons.Filled.ShoppingBag,
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenTab(5) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_kpi_orders")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiGlassWidget(
                            title = "Comissão Est.",
                            value = Formatters.formatBrl(summary.totalEstimatedCommission),
                            subtitle = "Conv. ${Formatters.formatPercent(summary.conversionRatePercent)}",
                            badgeText = "${globalAnalytics.totalClicks} cliques",
                            badgeAlert = false,
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accent = MkAuraPalette.Emerald,
                            onClick = { onOpenTab(6) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_kpi_commission")
                        )

                        AdminKpiGlassWidget(
                            title = "Base & Categorias",
                            value = "$animatedUsersCount / ${categories.size}",
                            subtitle = "Clientes • Categorias",
                            badgeText = "$cloudCategoriesCount na nuvem",
                            badgeAlert = false,
                            icon = Icons.Filled.Group,
                            accent = MkAuraPalette.Violet,
                            onClick = { onOpenTab(2) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_kpi_users_cats")
                        )
                    }
                }
            }
        }

        // 2. Quick Actions Deck (2x2 elastic glass tiles)
        item(key = "overview_quick_actions") {
            AdminStaggeredReveal(index = 2) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminSectionHeader(
                        title = "Central de Ações Rápidas",
                        subtitle = "Atalhos diretos de operação"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionGlassTile(
                            icon = Icons.Filled.AddCircle,
                            title = "Nova Oferta",
                            subtitle = "Link + foto auto",
                            accent = MkAuraPalette.Sapphire,
                            onClick = onCreateOffer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_new_offer")
                        )
                        QuickActionGlassTile(
                            icon = Icons.Filled.Category,
                            title = "Nova Categoria",
                            subtitle = "39 ícones + nuvem",
                            accent = MkAuraPalette.Violet,
                            onClick = onCreateCategory,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_new_category")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionGlassTile(
                            icon = Icons.Filled.Campaign,
                            title = "Nova Campanha",
                            subtitle = "Push por segmento",
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = { onOpenTab(3) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_campaign")
                        )
                        QuickActionGlassTile(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Sincronizar Alertas",
                            subtitle = "WorkManager agora",
                            accent = MkAuraPalette.Emerald,
                            onClick = onTriggerWorkerSync,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_sync")
                        )
                    }
                }
            }
        }

        // 3. MK Intelligence Live Telemetry Widget
        item(key = "overview_mk_pulse") {
            AdminStaggeredReveal(index = 3) {
                val mkSnap = MetricsNativeBridge.getTelemetrySnapshot()
                val topCat = MetricsNativeBridge.resolveCategoryName(mkSnap.topCategoryHash) ?: "Aprendendo"
                val cardInteraction = remember { MutableInteractionSource() }

                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .frontMkElasticPress(interactionSource = cardInteraction, pressedScale = 0.98f)
                        .testTag("admin_mk_native_telemetry_widget"),
                    shape = RoundedCornerShape(22.dp),
                    accentColor = MkAuraPalette.Sapphire,
                    onClick = { onOpenTab(6) }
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MkFluidAuraOrb(
                                    size = 34.dp,
                                    active = true,
                                    showPulseWaves = false,
                                    contentDescription = null
                                )
                                Column {
                                    Text(
                                        text = "MK Intelligence • Pulso IA",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Telemetria de recomendações em tempo real",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MkAuraPalette.Emerald.copy(alpha = 0.16f),
                                border = BorderStroke(0.8.dp, MkAuraPalette.Emerald.copy(alpha = 0.42f))
                            ) {
                                Text(
                                    text = "Ativa",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MkAuraPalette.Emerald,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminMiniMetricPill(
                                label = "Interações",
                                value = "${mkSnap.totalCapturedEvents}",
                                accent = MkAuraPalette.Sapphire,
                                modifier = Modifier.weight(1f)
                            )
                            AdminMiniMetricPill(
                                label = "Consultas / Cliques",
                                value = "${mkSnap.aiQueriesCount} / ${mkSnap.aiRecommendationClicks}",
                                accent = MkAuraPalette.Violet,
                                modifier = Modifier.weight(1f)
                            )
                            AdminMiniMetricPill(
                                label = "Afinidade Top",
                                value = topCat,
                                accent = MkAuraPalette.Cyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 4. Interactive Immediate Attention Radar
        item(key = "overview_attention") {
            AdminStaggeredReveal(index = 4) {
                val hasAlerts = lowStockOffers.isNotEmpty() || pendingOrders.isNotEmpty()
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_attention_widget"),
                    shape = RoundedCornerShape(22.dp),
                    accentColor = if (hasAlerts) MaterialTheme.colorScheme.tertiary else MkAuraPalette.Emerald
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (hasAlerts) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                                            else MkAuraPalette.Emerald.copy(alpha = 0.16f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (hasAlerts) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (hasAlerts) MaterialTheme.colorScheme.tertiary else MkAuraPalette.Emerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Radar de Atenção Imediata",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = if (hasAlerts) "Ações rápidas em 1 toque" else "Tudo sob controle agora",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (hasAlerts) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                                } else {
                                    MkAuraPalette.Emerald.copy(alpha = 0.14f)
                                }
                            ) {
                                Text(
                                    text = "$totalPendingAlerts pendências",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (hasAlerts) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MkAuraPalette.Emerald
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = hasAlerts,
                            transitionSpec = {
                                fadeIn(LumeMotionTokens.gentleEffects()) togetherWith fadeOut(LumeMotionTokens.gentleEffects())
                            },
                            label = "attention_radar_content"
                        ) { alertsPresent ->
                            if (!alertsPresent) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MkAuraPalette.Emerald.copy(alpha = 0.10f),
                                    border = BorderStroke(0.8.dp, MkAuraPalette.Emerald.copy(alpha = 0.30f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MkAuraPalette.Emerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Operação saudável — sem ofertas com estoque crítico ou pedidos pendentes.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (lowStockOffers.isNotEmpty()) {
                                        Text(
                                            text = "Estoque Crítico (<= 5 un.)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        lowStockOffers.take(3).forEach { offer ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f))
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = offer.title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Restam ${offer.stockCount} un. • ${offer.category}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(
                                                        onClick = { onQuickRestock(offer.id, offer.stockCount + 5L) },
                                                        modifier = Modifier.height(36.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                                    ) {
                                                        Text("+5", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    TextButton(
                                                        onClick = { onQuickPauseOffer(offer.id) },
                                                        modifier = Modifier.height(36.dp),
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                    ) {
                                                        Text("Pausar", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (pendingOrders.isNotEmpty()) {
                                        Text(
                                            text = "Pedidos Aguardando Confirmação",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                        pendingOrders.take(3).forEach { order ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f))
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = order.offerTitle,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${order.platformEnum().displayName} • ${Formatters.formatBrl(order.amount)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Button(
                                                    onClick = { onQuickAdvanceOrder(order) },
                                                    modifier = Modifier.height(36.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                    shape = RoundedCornerShape(999.dp)
                                                ) {
                                                    Text("Confirmar", style = MaterialTheme.typography.labelMedium)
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

        // 5. Animated Platform Performance Pulse Widget
        item(key = "overview_performance_pulse") {
            AdminStaggeredReveal(index = 5) {
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_performance_pulse_widget"),
                    shape = RoundedCornerShape(22.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MkAuraPalette.Sapphire.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = MkAuraPalette.Sapphire,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Pulso de Performance",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Participação por plataforma • Índice ${summary.efficiencyScore.toInt()}/100",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { onOpenTab(6) }) {
                                Text("Analytics")
                            }
                        }

                        val totalPlatformClicks = globalAnalytics.platformBreakdown.sumOf { it.clicks }.coerceAtLeast(1)
                        if (globalAnalytics.platformBreakdown.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                            ) {
                                Text(
                                    text = "Os gráficos por loja aparecerão assim que houver cliques rastreados.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        } else {
                            globalAnalytics.platformBreakdown.take(4).forEach { row ->
                                val targetFraction = (row.clicks.toFloat() / totalPlatformClicks.toFloat()).coerceIn(0f, 1f)
                                val animatedFraction by animateFloatAsState(
                                    targetValue = targetFraction,
                                    animationSpec = LumeMotionTokens.expressiveSpatial(),
                                    label = "platform_bar_${row.platform.name}"
                                )
                                val sharePercent = (targetFraction * 100f).toInt()
                                val accent = platformAccentColor(row.platform)

                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(accent)
                                            )
                                            Text(
                                                text = row.platform.displayName,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = accent.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "$sharePercent%",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold).tabularNumbers(),
                                                    color = accent,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${row.clicks} cliques • ${Formatters.formatBrl(row.commission)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = InterFontFamily).tabularNumbers(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(animatedFraction.coerceAtLeast(0.03f))
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(accent.copy(alpha = 0.75f), accent)
                                                    )
                                                )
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

@Composable
private fun AdminExecutiveHeroCard(
    efficiencyScore: Float,
    estimatedCommission: Double,
    conversionRatePercent: Double,
    totalClicks: Int,
    flashOffersCount: Int,
    pendingAlertsCount: Int,
    onSyncNow: () -> Unit,
    onOpenAnalytics: () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val animatedScore by animateFloatAsState(
        targetValue = efficiencyScore,
        animationSpec = if (reducedMotion) tween(0) else tween(durationMillis = 820),
        label = "admin_hero_efficiency"
    )
    val shape = RoundedCornerShape(24.dp)
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .mkAuraLuminanceBorder(
                active = pendingAlertsCount == 0,
                cornerRadius = 24.dp,
                accentColor = MkAuraPalette.Sapphire,
                activeStrokeWidth = 1.2.dp,
                calmStrokeWidth = 1.dp
            )
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
            .testTag("admin_overview_hero_card")
    ) {
        MkAuraCardBackdrop(
            active = true,
            accentColor = MkAuraPalette.Sapphire,
            intensity = 0.16f,
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (pendingAlertsCount == 0) {
                        MkAuraPalette.Emerald.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (pendingAlertsCount == 0) MkAuraPalette.Emerald
                                    else MaterialTheme.colorScheme.tertiary
                                )
                        )
                        Text(
                            text = if (pendingAlertsCount == 0) "Operação Saudável" else "$pendingAlertsCount pendências ativas",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (pendingAlertsCount == 0) MkAuraPalette.Emerald else MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                val syncInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = onSyncNow,
                    interactionSource = syncInteraction,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .frontMkElasticPress(interactionSource = syncInteraction, pressedScale = 0.93f)
                        .testTag("admin_hero_sync_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = "Sincronizar painel",
                            tint = MkAuraPalette.Sapphire,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Sincronizar",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Animated radial efficiency score gauge
                Box(
                    modifier = Modifier.size(86.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 7.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    MkAuraPalette.Cyan,
                                    MkAuraPalette.Sapphire,
                                    MkAuraPalette.Violet,
                                    MkAuraPalette.Emerald,
                                    MkAuraPalette.Cyan
                                )
                            ),
                            startAngle = -90f,
                            sweepAngle = (360f * (animatedScore / 100f)).coerceIn(8f, 360f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${animatedScore.toInt()}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Eficiência",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Comissão Estimada",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatBrl(estimatedCommission),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold
                        ).tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = onOpenAnalytics,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            text = "Abrir relatório completo",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MkAuraPalette.Sapphire
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MkAuraPalette.Sapphire,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminMiniMetricPill(
                    label = "Cliques",
                    value = totalClicks.toString(),
                    accent = MkAuraPalette.Sapphire,
                    modifier = Modifier.weight(1f)
                )
                AdminMiniMetricPill(
                    label = "Conversão",
                    value = Formatters.formatPercent(conversionRatePercent),
                    accent = MkAuraPalette.Emerald,
                    modifier = Modifier.weight(1f)
                )
                AdminMiniMetricPill(
                    label = "Relâmpago",
                    value = flashOffersCount.toString(),
                    accent = MkAuraPalette.Violet,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AdminSectionHeader(
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AdminMiniMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun AdminStaggeredReveal(
    index: Int,
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reducedMotion && progress.value < 1f) {
            delay((index.coerceAtMost(6) * 48L))
            progress.animateTo(1f, animationSpec = LumeMotionTokens.expressiveSpatial())
        }
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 16.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun AdminKpiGlassWidget(
    title: String,
    value: String,
    subtitle: String,
    badgeText: String,
    badgeAlert: Boolean,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    FrostedGlassCard(
        modifier = modifier.frontMkElasticPress(interactionSource = interaction, pressedScale = 0.96f),
        shape = RoundedCornerShape(20.dp),
        accentColor = accent,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (badgeAlert) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                    } else {
                        accent.copy(alpha = 0.14f)
                    }
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (badgeAlert) MaterialTheme.colorScheme.onErrorContainer else accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickActionGlassTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    FrostedGlassCard(
        modifier = modifier.frontMkElasticPress(interactionSource = interaction, pressedScale = 0.95f),
        shape = RoundedCornerShape(18.dp),
        accentColor = accent,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.09f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
