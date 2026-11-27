package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.data.model.OrderStatus
import com.example.data.model.TrackedOrder
import com.example.data.model.UserProfile
import com.example.nativeengine.MetricsNativeBridge
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import com.example.viewmodel.AnalyticsDashboardModel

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
    val activeOffers = offers.filter { it.active }
    val flashOffersCount = activeOffers.count { it.flashDeal }
    val lowStockOffers = activeOffers.filter { it.stockCount <= 5L }.sortedBy { it.stockCount }
    val pendingOrders = orders.filter { it.statusEnum() == OrderStatus.PENDING }
    val summary = globalAnalytics.nativeSummary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_overview_tab"),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 2x2 Frosted Glass KPI Widget Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Indicadores em Tempo Real",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiGlassWidget(
                        title = "Ofertas Ativas",
                        value = activeOffers.size.toString(),
                        subtitle = "$flashOffersCount relâmpago • ${offers.size} total",
                        badgeText = if (lowStockOffers.isNotEmpty()) "${lowStockOffers.size} estoque baixo" else "Catálogo ok",
                        badgeAlert = lowStockOffers.isNotEmpty(),
                        icon = Icons.Filled.LocalOffer,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { if (lowStockOffers.isNotEmpty()) onOpenLowStockOffers() else onOpenTab(1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_kpi_offers")
                    )

                    AdminKpiGlassWidget(
                        title = "Pedidos",
                        value = orders.size.toString(),
                        subtitle = "${orders.count { it.statusEnum() == OrderStatus.DELIVERED }} entregues",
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
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = { onOpenTab(6) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_kpi_commission")
                    )

                    AdminKpiGlassWidget(
                        title = "Base & Categorias",
                        value = "${users.size} / ${categories.size}",
                        subtitle = "Clientes • Categorias",
                        badgeText = "${categories.count { !it.id.startsWith("default_") }} na nuvem",
                        badgeAlert = false,
                        icon = Icons.Filled.Group,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = { onOpenTab(2) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_kpi_users_cats")
                    )
                }
            }
        }

        // 1.5. MK Inteligence Native C++17 / JNI Telemetry Widget
        item {
            val mkSnap = MetricsNativeBridge.getTelemetrySnapshot()
            val topCat = MetricsNativeBridge.resolveCategoryName(mkSnap.topCategoryHash) ?: "Aprendendo"
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_mk_native_telemetry_widget"),
                shape = MaterialTheme.shapes.large,
                accentColor = MaterialTheme.colorScheme.primary,
                onClick = { onOpenTab(6) }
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "MK Intelligence • Desempenho",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                        ) {
                            Text(
                                text = "Ativa",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${mkSnap.totalCapturedEvents}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.Bold
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Interações",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${mkSnap.aiQueriesCount} / ${mkSnap.aiRecommendationClicks}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.Bold
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Consultas / Cliques IA",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topCat,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Afinidade Top",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Quick Actions Deck (2x2 glass shortcuts)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Ações Rápidas",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionGlassTile(
                        icon = Icons.Filled.AddCircle,
                        title = "Nova Oferta",
                        subtitle = "Link + foto auto",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onCreateOffer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_new_offer")
                    )
                    QuickActionGlassTile(
                        icon = Icons.Filled.Category,
                        title = "Nova Categoria",
                        subtitle = "Ícone + nuvem",
                        accent = MaterialTheme.colorScheme.secondary,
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
                        title = "Disparar Push",
                        subtitle = "Por segmento",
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
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onTriggerWorkerSync,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_sync")
                    )
                }
            }
        }

        // 3. Immediate Attention Widget
        item {
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_attention_widget"),
                shape = MaterialTheme.shapes.large,
                accentColor = if (lowStockOffers.isNotEmpty() || pendingOrders.isNotEmpty()) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.secondary
                }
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (lowStockOffers.isEmpty() && pendingOrders.isEmpty()) {
                                    Icons.Filled.CheckCircle
                                } else {
                                    Icons.Filled.WarningAmber
                                },
                                contentDescription = null,
                                tint = if (lowStockOffers.isEmpty() && pendingOrders.isEmpty()) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Atenção Imediata",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "${lowStockOffers.size + pendingOrders.size} pendências",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (lowStockOffers.isEmpty() && pendingOrders.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Operação saudável — sem ofertas críticas ou pedidos pendentes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    } else {
                        if (lowStockOffers.isNotEmpty()) {
                            Text(
                                text = "Estoque Crítico (<= 5 un.)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            lowStockOffers.take(3).forEach { offer ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                            modifier = Modifier.height(34.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                        ) {
                                            Text("+5", style = MaterialTheme.typography.labelMedium)
                                        }
                                        TextButton(
                                            onClick = { onQuickPauseOffer(offer.id) },
                                            modifier = Modifier.height(34.dp),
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
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            pendingOrders.take(3).forEach { order ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                        modifier = Modifier.height(34.dp),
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

        // 4. Performance Pulse Widget
        item {
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_performance_pulse_widget"),
                shape = MaterialTheme.shapes.large,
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text("Pulso de Performance", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Índice de eficiência: ${summary.efficiencyScore.toInt()}/100",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { onOpenTab(6) }) {
                            Text("Ver Analytics")
                        }
                    }

                    val totalPlatformClicks = globalAnalytics.platformBreakdown.sumOf { it.clicks }.coerceAtLeast(1)
                    if (globalAnalytics.platformBreakdown.isEmpty()) {
                        Text(
                            text = "Os gráficos por loja aparecerão assim que houver cliques rastreados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        globalAnalytics.platformBreakdown.take(4).forEach { row ->
                            val fraction = (row.clicks.toFloat() / totalPlatformClicks.toFloat()).coerceIn(0f, 1f)
                            val accent = platformAccentColor(row.platform)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(row.platform.displayName, style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = "${row.clicks} cliques • ${Formatters.formatBrl(row.commission)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = InterFontFamily).tabularNumbers(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = accent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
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
    FrostedGlassCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        accentColor = accent,
        onClick = onClick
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
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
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
                        style = MaterialTheme.typography.labelSmall,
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

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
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

@Composable
private fun QuickActionGlassTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FrostedGlassCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        accentColor = accent,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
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
