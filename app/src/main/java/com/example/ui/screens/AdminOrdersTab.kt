package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.model.OrderStatus
import com.example.data.model.TrackedOrder
import com.example.data.model.UserProfile
import com.example.ui.components.PlatformBadge
import com.example.ui.components.platformAccentColor
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ProgressOrderStages = listOf(
    OrderStatus.PENDING,
    OrderStatus.CONFIRMED,
    OrderStatus.SHIPPED,
    OrderStatus.DELIVERED
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AdminOrdersTab(
    orders: List<TrackedOrder>,
    users: List<UserProfile>,
    onUpdateOrderStatus: (String, OrderStatus, String) -> Unit,
    onAdvanceOrderStatus: (TrackedOrder) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var groupByStatus by remember { mutableStateOf(true) }
    var editingOrder by remember { mutableStateOf<TrackedOrder?>(null) }
    val collapsedGroups = remember { mutableStateMapOf<OrderStatus, Boolean>() }

    val usersById = remember(users) {
        users.associateBy { it.userId.ifBlank { it.id } }
    }
    val dateFormatter = remember {
        SimpleDateFormat("dd/MM • HH:mm", Locale.forLanguageTag("pt-BR"))
    }

    val totalCount = orders.size
    val pendingActionCount = remember(orders) {
        orders.count { it.statusEnum() == OrderStatus.PENDING || it.statusEnum() == OrderStatus.CONFIRMED }
    }
    val deliveredCount = remember(orders) {
        orders.count { it.statusEnum() == OrderStatus.DELIVERED }
    }
    val grossVolume = remember(orders) {
        orders.filter { it.statusEnum() != OrderStatus.CANCELLED }.sumOf { it.amount }
    }

    val filteredOrders = remember(orders, searchQuery, statusFilter, usersById) {
        val q = searchQuery.trim().lowercase()
        orders.filter { order ->
            val statusMatches = statusFilter == null || order.statusEnum() == statusFilter
            if (!statusMatches) return@filter false
            if (q.isBlank()) return@filter true

            val customer = usersById[order.userId]
            order.offerTitle.lowercase().contains(q) ||
                order.id.lowercase().contains(q) ||
                order.trackingNote.lowercase().contains(q) ||
                order.platformEnum().displayName.lowercase().contains(q) ||
                customer?.displayName?.lowercase()?.contains(q) == true ||
                customer?.email?.lowercase()?.contains(q) == true
        }
    }

    val groupedSections = remember(filteredOrders) {
        OrderStatus.entries.mapNotNull { status ->
            val itemsForStatus = filteredOrders.filter { it.statusEnum() == status }
            if (itemsForStatus.isEmpty()) null else status to itemsForStatus
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_orders_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Summary KPI Grid at top
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrderKpiCard(
                        icon = Icons.Filled.ShoppingBag,
                        label = "Total de Pedidos",
                        value = totalCount.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    OrderKpiCard(
                        icon = Icons.Filled.Schedule,
                        label = "Em Andamento",
                        value = pendingActionCount.toString(),
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrderKpiCard(
                        icon = Icons.Filled.CheckCircle,
                        label = "Entregues",
                        value = deliveredCount.toString(),
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    OrderKpiCard(
                        icon = Icons.Filled.Payments,
                        label = "Volume Ativo",
                        value = Formatters.formatBrl(grossVolume),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Search bar + View mode toggle + Status filter chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar por produto, código, cliente ou rastreio…") },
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
                        .testTag("admin_orders_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = groupByStatus,
                        onClick = { groupByStatus = true },
                        leadingIcon = {
                            Icon(Icons.Filled.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Agrupado") },
                        modifier = Modifier.testTag("admin_orders_grouped_toggle")
                    )
                    FilterChip(
                        selected = !groupByStatus,
                        onClick = { groupByStatus = false },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Lista") },
                        modifier = Modifier.testTag("admin_orders_list_toggle")
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${filteredOrders.size} exibido(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("Todos ($totalCount)") }
                        )
                    }
                    items(OrderStatus.entries) { st ->
                        val count = orders.count { it.statusEnum() == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text("${st.displayName} ($count)") },
                            modifier = Modifier.testTag("admin_order_filter_${st.name}")
                        )
                    }
                }
            }
        }

        // 3. Orders List (Grouped by Status or Flat)
        if (filteredOrders.isEmpty()) {
            item {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = if (orders.isEmpty()) {
                            "Nenhum pedido registrado ainda. Quando usuários registrarem pedidos, você poderá acompanhar e atualizar cada etapa em tempo real aqui."
                        } else {
                            "Nenhum pedido encontrado para a busca ou status selecionado."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else if (groupByStatus && statusFilter == null) {
            groupedSections.forEach { (status, groupOrders) ->
                val isCollapsed = collapsedGroups[status] == true
                val groupSubtotal = groupOrders.sumOf { it.amount }

                item(key = "group_header_${status.name}") {
                    OrderStatusGroupHeader(
                        status = status,
                        count = groupOrders.size,
                        subtotal = groupSubtotal,
                        collapsed = isCollapsed,
                        onToggle = { collapsedGroups[status] = !isCollapsed }
                    )
                }

                if (!isCollapsed) {
                    items(groupOrders, key = { it.id }) { order ->
                        AdminOrderCard(
                            order = order,
                            customer = usersById[order.userId],
                            dateLabel = order.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "Recente",
                            onAdvance = { onAdvanceOrderStatus(order) },
                            onEditTracking = { editingOrder = order }
                        )
                    }
                }
            }
        } else {
            items(filteredOrders, key = { it.id }) { order ->
                AdminOrderCard(
                    order = order,
                    customer = usersById[order.userId],
                    dateLabel = order.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "Recente",
                    onAdvance = { onAdvanceOrderStatus(order) },
                    onEditTracking = { editingOrder = order }
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // 4. Compact ModalBottomSheet for editing status & tracking note
    editingOrder?.let { target ->
        OrderTrackingEditorSheet(
            order = target,
            customer = usersById[target.userId],
            onDismiss = { editingOrder = null },
            onSave = { nextStatus, nextNote ->
                onUpdateOrderStatus(target.id, nextStatus, nextNote)
                editingOrder = null
            }
        )
    }
}

@Composable
private fun OrderKpiCard(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    FrostedGlassCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        accentColor = accent
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold
                    ).tabularNumbers(),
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
}

@Composable
private fun OrderStatusGroupHeader(
    status: OrderStatus,
    count: Int,
    subtotal: Double,
    collapsed: Boolean,
    onToggle: () -> Unit
) {
    val accent = orderStatusColor(status)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .testTag("order_group_header_${status.name}"),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = status.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.formatBrl(subtotal),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ).tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (collapsed) "Expandir grupo" else "Recolher grupo",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AdminOrderCard(
    order: TrackedOrder,
    customer: UserProfile?,
    dateLabel: String,
    onAdvance: () -> Unit,
    onEditTracking: () -> Unit
) {
    val status = order.statusEnum()
    val statusAccent = orderStatusColor(status)
    val shortCode = remember(order.id) {
        order.id.takeLast(6).uppercase(Locale.US).ifBlank { "PEDIDO" }
    }
    val nextActionLabel = when (status) {
        OrderStatus.PENDING -> "Confirmar Pedido"
        OrderStatus.CONFIRMED -> "Marcar Enviado"
        OrderStatus.SHIPPED -> "Marcar Entregue"
        OrderStatus.DELIVERED, OrderStatus.CANCELLED -> null
    }

    FrostedGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_order_card_${order.id}"),
        shape = MaterialTheme.shapes.large,
        accentColor = platformAccentColor(order.platformEnum())
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Platform + Order Code + Timestamp + Amount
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
                    PlatformBadge(platform = order.platformEnum())
                    Text(
                        text = "#$shortCode • $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = Formatters.formatBrl(order.amount),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold
                    ).tabularNumbers(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Product title & customer line
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = order.offerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            customer != null && customer.displayName.isNotBlank() && customer.email.isNotBlank() ->
                                "${customer.displayName} • ${customer.email}"
                            customer != null && customer.displayName.isNotBlank() -> customer.displayName
                            customer != null && customer.email.isNotBlank() -> customer.email
                            else -> "Cliente registrado"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Visual 4-Step Status Timeline (or Cancelled banner)
            if (status == OrderStatus.CANCELLED) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cancel,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Pedido cancelado",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                OrderStatusTimeline(currentStatus = status)
            }

            // Tracking note box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalShipping,
                        contentDescription = null,
                        tint = statusAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = order.trackingNote.ifBlank { "Sem observação de rastreio ainda." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Action bar: Quick Advance + Edit Status / Tracking Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (nextActionLabel != null) {
                    Button(
                        onClick = onAdvance,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("admin_advance_order_${order.id}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(
                            text = nextActionLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onEditTracking,
                    modifier = Modifier
                        .then(if (nextActionLabel == null) Modifier.fillMaxWidth() else Modifier)
                        .height(44.dp)
                        .testTag("admin_edit_order_tracking_${order.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (nextActionLabel == null) "Alterar Status / Rastreio" else "Rastreio")
                }
            }
        }
    }
}

@Composable
private fun OrderStatusTimeline(currentStatus: OrderStatus) {
    val activeIndex = ProgressOrderStages.indexOf(currentStatus).coerceAtLeast(0)
    val activeColor = orderStatusColor(currentStatus)
    val inactiveTrack = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProgressOrderStages.forEachIndexed { index, _ ->
                val isCompleted = index < activeIndex
                val isCurrent = index == activeIndex
                val dotColor = if (isCompleted || isCurrent) activeColor else inactiveTrack

                Box(
                    modifier = Modifier
                        .size(if (isCurrent) 22.dp else 18.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCompleted || isCurrent) dotColor
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCompleted || (isCurrent && currentStatus == OrderStatus.DELIVERED)) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    } else if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onPrimary)
                        )
                    }
                }

                if (index < ProgressOrderStages.lastIndex) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .padding(horizontal = 3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (index < activeIndex) activeColor else inactiveTrack)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ProgressOrderStages.forEachIndexed { index, stage ->
                val shortLabel = when (stage) {
                    OrderStatus.PENDING -> "Aguardando"
                    OrderStatus.CONFIRMED -> "Confirmado"
                    OrderStatus.SHIPPED -> "Enviado"
                    OrderStatus.DELIVERED -> "Entregue"
                    OrderStatus.CANCELLED -> "Cancelado"
                }
                val isReached = index <= activeIndex
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (index == activeIndex) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isReached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = when (index) {
                        0 -> TextAlign.Start
                        ProgressOrderStages.lastIndex -> TextAlign.End
                        else -> TextAlign.Center
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OrderTrackingEditorSheet(
    order: TrackedOrder,
    customer: UserProfile?,
    onDismiss: () -> Unit,
    onSave: (OrderStatus, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember(order.id) { mutableStateOf(order.statusEnum()) }
    var trackingNote by remember(order.id) { mutableStateOf(order.trackingNote) }

    val quickTemplates = remember {
        listOf(
            "Pedido confirmado pelo parceiro afiliado",
            "Pedido despachado e em transporte",
            "Saiu para entrega ao destinatário",
            "Pedido entregue com sucesso",
            "Pedido cancelado pela moderação"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Atualizar Pedido e Rastreio",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = buildString {
                    append(order.offerTitle)
                    customer?.displayName?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text("Status do Pedido", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OrderStatus.entries.forEach { st ->
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = {
                            selectedStatus = st
                            if (trackingNote.isBlank() || quickTemplates.contains(trackingNote)) {
                                trackingNote = defaultNoteFor(st)
                            }
                        },
                        label = { Text(st.displayName) },
                        modifier = Modifier.testTag("sheet_order_status_${st.name}")
                    )
                }
            }

            OutlinedTextField(
                value = trackingNote,
                onValueChange = { if (it.length <= 240) trackingNote = it },
                label = { Text("Nota de rastreio / observação") },
                placeholder = { Text("Ex.: Código de rastreio BR123456 ou status de envio") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_tracking_note_input")
            )

            Text(
                text = "Mensagens rápidas:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickTemplates) { template ->
                    FilterChip(
                        selected = trackingNote == template,
                        onClick = { trackingNote = template },
                        label = { Text(template, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        val finalNote = trackingNote.trim().ifBlank { defaultNoteFor(selectedStatus) }
                        onSave(selectedStatus, finalNote)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_order_tracking_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Salvar Atualização")
                }
            }
        }
    }
}

@Composable
private fun orderStatusColor(status: OrderStatus): Color = when (status) {
    OrderStatus.PENDING -> MaterialTheme.colorScheme.tertiary
    OrderStatus.CONFIRMED -> MaterialTheme.colorScheme.primary
    OrderStatus.SHIPPED -> MaterialTheme.colorScheme.primary
    OrderStatus.DELIVERED -> MaterialTheme.colorScheme.secondary
    OrderStatus.CANCELLED -> MaterialTheme.colorScheme.error
}

private fun defaultNoteFor(status: OrderStatus): String = when (status) {
    OrderStatus.PENDING -> "Aguardando confirmação"
    OrderStatus.CONFIRMED -> "Pedido confirmado pelo parceiro afiliado"
    OrderStatus.SHIPPED -> "Pedido despachado e em transporte"
    OrderStatus.DELIVERED -> "Pedido entregue com sucesso"
    OrderStatus.CANCELLED -> "Pedido cancelado pela moderação"
}
