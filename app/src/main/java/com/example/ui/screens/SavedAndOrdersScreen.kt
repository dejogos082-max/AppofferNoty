package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AlertEvaluationResult
import com.example.data.model.AffiliateOffer
import com.example.data.model.CartItem
import com.example.data.model.FavoriteOffer
import com.example.data.model.HistoryEntry
import com.example.data.model.OrderStatus
import com.example.data.model.ProductAlert
import com.example.data.model.TrackedOrder
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.RollingNumericText
import com.example.ui.components.DiscountStamp
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.PlatformBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SavedAndOrdersScreen(
    isSignedIn: Boolean,
    favorites: List<FavoriteOffer>,
    cartItems: List<CartItem>,
    productAlerts: List<ProductAlert>,
    historyEntries: List<HistoryEntry>,
    orders: List<TrackedOrder>,
    onAuthSuccess: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemoveFavorite: (FavoriteOffer) -> Unit,
    onUpdateCartQuantity: (String, Long) -> Unit,
    onRemoveCartItem: (String) -> Unit,
    onCheckoutCart: () -> Unit,
    onRemoveProductAlert: (ProductAlert) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier,
    isOfflineMode: Boolean = false,
    liveOffersById: Map<String, AffiliateOffer> = emptyMap(),
    evaluateAlert: (ProductAlert, AffiliateOffer?) -> AlertEvaluationResult? = { _, _ -> null },
    onEditProductAlert: (ProductAlert) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val dateFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR")) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("saved_orders_screen")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Salvos & Carrinho",
            style = MaterialTheme.typography.headlineLarge
        )

        if (isOfflineMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Modo offline • Favoritos salvos disponíveis para consulta",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        if (!isSignedIn) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (favorites.isNotEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_favorites_banner"),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${favorites.size} favorito(s) disponíveis offline neste aparelho",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    items(favorites, key = { "offline_${it.offerId.ifBlank { it.id }}" }) { fav ->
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlatformBadge(platform = fav.platformEnum())
                                    if (fav.discountPercent > 0) {
                                        DiscountStamp(discountPercent = fav.discountPercent, isFlash = false)
                                    }
                                }
                                Text(
                                    text = fav.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Formatters.formatBrl(fav.promoPrice),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Button(
                                        onClick = { onOpenUrl(fav.affiliateUrl) },
                                        modifier = Modifier.height(44.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Abrir oferta")
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    GuestSignInCard(
                        title = "Salve ofertas, monte seu carrinho e ative alertas",
                        subtitle = "Você pode navegar livremente pela Vitrine e Busca sem login. Entre com o Google apenas quando quiser sincronizar seus itens na nuvem.",
                        highlights = listOf(
                            "Salvar promoções favoritas em qualquer dispositivo",
                            "Montar carrinho multiplataforma com cálculo de economia",
                            "Configurar alertas com preço-alvo exato e notificações",
                            "Acompanhar histórico de cliques e status de pedidos em tempo real"
                        ),
                        onAuthSuccess = onAuthSuccess
                    )
                }
            }
            return
        }

        val cartBadgeCount = cartItems.sumOf { it.quantity.toInt() }
        val tabs = listOf(
            "Favoritos (${favorites.size})" to "tab_favorites",
            "Carrinho ($cartBadgeCount)" to "tab_cart",
            "Alertas (${productAlerts.size})" to "tab_alerts",
            "Histórico" to "tab_history",
            "Pedidos (${orders.size})" to "tab_orders"
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tabs.size) { index ->
                val (label, tag) = tabs[index]
                FilterChip(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag(tag)
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(LumeMotionTokens.gentleEffects()) togetherWith fadeOut(LumeMotionTokens.gentleEffects())
            },
            modifier = Modifier.weight(1f),
            label = "savedTabTransition"
        ) { currentTab ->
            when (currentTab) {
                0 -> FavoritesTabContent(
                    favorites = favorites,
                    onOpenUrl = onOpenUrl,
                    onRemoveFavorite = onRemoveFavorite,
                    onExploreDeals = onExploreDeals,
                    modifier = Modifier.fillMaxSize()
                )

                1 -> CartTabContent(
                    cartItems = cartItems,
                    onOpenUrl = onOpenUrl,
                    onUpdateQuantity = onUpdateCartQuantity,
                    onRemoveItem = onRemoveCartItem,
                    onCheckoutCart = onCheckoutCart,
                    onExploreDeals = onExploreDeals,
                    modifier = Modifier.fillMaxSize()
                )

                2 -> ProductAlertsTabContent(
                    productAlerts = productAlerts,
                    liveOffersById = liveOffersById,
                    evaluateAlert = evaluateAlert,
                    onEditAlert = onEditProductAlert,
                    onOpenUrl = onOpenUrl,
                    onRemoveAlert = onRemoveProductAlert,
                    onExploreDeals = onExploreDeals,
                    modifier = Modifier.fillMaxSize()
                )

                3 -> HistoryTabContent(
                    historyEntries = historyEntries,
                    dateFormatter = dateFormatter,
                    onOpenUrl = onOpenUrl,
                    onDeleteHistory = onDeleteHistory,
                    onExploreDeals = onExploreDeals,
                    modifier = Modifier.fillMaxSize()
                )

                else -> OrdersTabContent(
                    orders = orders,
                    dateFormatter = dateFormatter,
                    onCancelOrder = onCancelOrder,
                    onExploreDeals = onExploreDeals,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun FavoritesTabContent(
    favorites: List<FavoriteOffer>,
    onOpenUrl: (String) -> Unit,
    onRemoveFavorite: (FavoriteOffer) -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (favorites.isEmpty()) {
            item {
                EditorialEmptyState(
                    icon = Icons.Filled.Favorite,
                    title = "Nenhum favorito salvo",
                    subtitle = "Toque no ícone de coração em qualquer oferta da Vitrine ou Busca para acompanhar preços e cupons aqui.",
                    actionLabel = "Explorar Vitrine",
                    onAction = onExploreDeals
                )
            }
        } else {
            items(favorites, key = { it.offerId.ifBlank { it.id } }) { fav ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                PlatformBadge(platform = fav.platformEnum())
                                if (fav.discountPercent > 0) {
                                    DiscountStamp(discountPercent = fav.discountPercent, isFlash = false)
                                }
                            }
                            IconButton(
                                onClick = { onRemoveFavorite(fav) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = "Remover favorito",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = fav.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Formatters.formatBrl(fav.promoPrice),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(
                                onClick = { onOpenUrl(fav.affiliateUrl) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Abrir oferta")
                                Spacer(Modifier.size(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CartTabContent(
    cartItems: List<CartItem>,
    onOpenUrl: (String) -> Unit,
    onUpdateQuantity: (String, Long) -> Unit,
    onRemoveItem: (String) -> Unit,
    onCheckoutCart: () -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalPromo = cartItems.sumOf { it.promoPrice * it.quantity }
    val totalOriginal = cartItems.sumOf { maxOf(it.originalPrice, it.promoPrice) * it.quantity }
    val totalSavings = (totalOriginal - totalPromo).coerceAtLeast(0.0)

    BoxWithConstraints(modifier = modifier) {
        val useSideBySide = maxWidth >= 720.dp && cartItems.isNotEmpty()

        if (useSideBySide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                CartSummaryCard(
                    totalPromo = totalPromo,
                    totalSavings = totalSavings,
                    totalUnits = cartItems.sumOf { it.quantity },
                    onCheckoutCart = onCheckoutCart,
                    modifier = Modifier.weight(0.4f)
                )
                LazyColumn(
                    modifier = Modifier.weight(0.6f),
                    contentPadding = PaddingValues(bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(cartItems, key = { it.offerId.ifBlank { it.id } }) { item ->
                        CartItemCard(
                            item = item,
                            onOpenUrl = onOpenUrl,
                            onUpdateQuantity = onUpdateQuantity,
                            onRemoveItem = onRemoveItem
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (cartItems.isEmpty()) {
                    item {
                        EditorialEmptyState(
                            icon = Icons.Filled.ShoppingCart,
                            title = "Seu carrinho está vazio",
                            subtitle = "Adicione ofertas da Vitrine ou do Mercado Livre ao carrinho para comparar economia total e registrar seus pedidos.",
                            actionLabel = "Explorar Ofertas",
                            onAction = onExploreDeals
                        )
                    }
                } else {
                    item {
                        CartSummaryCard(
                            totalPromo = totalPromo,
                            totalSavings = totalSavings,
                            totalUnits = cartItems.sumOf { it.quantity },
                            onCheckoutCart = onCheckoutCart
                        )
                    }

                    items(cartItems, key = { it.offerId.ifBlank { it.id } }) { item ->
                        CartItemCard(
                            item = item,
                            onOpenUrl = onOpenUrl,
                            onUpdateQuantity = onUpdateQuantity,
                            onRemoveItem = onRemoveItem
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartSummaryCard(
    totalPromo: Double,
    totalSavings: Double,
    totalUnits: Long,
    onCheckoutCart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TOTAL DO CARRINHO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    RollingNumericText(
                        text = Formatters.formatBrl(totalPromo),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                if (totalSavings > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "Economia ${Formatters.formatBrl(totalSavings)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            Button(
                onClick = onCheckoutCart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("checkout_cart_button"),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Registrar Pedidos do Carrinho ($totalUnits)")
            }
        }
    }
}

@Composable
private fun CartItemCard(
    item: CartItem,
    onOpenUrl: (String) -> Unit,
    onUpdateQuantity: (String, Long) -> Unit,
    onRemoveItem: (String) -> Unit
) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                PlatformBadge(platform = item.platformEnum())
                                if (item.discountPercent > 0) {
                                    DiscountStamp(discountPercent = item.discountPercent, isFlash = false)
                                }
                            }
                            IconButton(
                                onClick = { onRemoveItem(item.offerId) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Remover do carrinho",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = Formatters.formatBrl(item.promoPrice * item.quantity),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (item.quantity > 1L) {
                                    Text(
                                        text = "${item.quantity}x ${Formatters.formatBrl(item.promoPrice)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { onUpdateQuantity(item.offerId, item.quantity - 1L) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Diminuir quantidade")
                                }
                                Text(
                                    text = item.quantity.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                                IconButton(
                                    onClick = { onUpdateQuantity(item.offerId, item.quantity + 1L) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Aumentar quantidade")
                                }
                                IconButton(
                                    onClick = { onOpenUrl(item.affiliateUrl) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Abrir loja"
                                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductAlertsTabContent(
    productAlerts: List<ProductAlert>,
    liveOffersById: Map<String, AffiliateOffer>,
    evaluateAlert: (ProductAlert, AffiliateOffer?) -> AlertEvaluationResult?,
    onEditAlert: (ProductAlert) -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemoveAlert: (ProductAlert) -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (productAlerts.isEmpty()) {
            item {
                EditorialEmptyState(
                    icon = Icons.Filled.NotificationsActive,
                    title = "Nenhum produto monitorado",
                    subtitle = "Toque no ícone de sino em qualquer produto para definir um preço-alvo e receber alertas quando o valor cair ou o estoque ficar baixo.",
                    actionLabel = "Explorar Vitrine",
                    onAction = onExploreDeals
                )
            }
        } else {
            items(productAlerts, key = { it.offerId.ifBlank { it.id } }) { alert ->
                val liveOffer = liveOffersById[alert.offerId]
                val evaluation = evaluateAlert(alert, liveOffer)
                val currentPrice = liveOffer?.promoPrice ?: alert.watchedPrice
                val targetPrice = alert.effectiveTargetPrice()
                val reached = evaluation?.isTargetReached == true

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (reached) 1.5.dp else 1.dp,
                        if (reached) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                PlatformBadge(platform = alert.platformEnum())
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (reached) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (reached) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = if (reached) "ALVO ATINGIDO!" else "MONITORANDO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (reached) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onRemoveAlert(alert) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Desativar alerta do produto",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "PREÇO ATUAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.formatBrl(currentPrice),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "PREÇO-ALVO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = Formatters.formatBrl(targetPrice),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (evaluation != null) {
                            val remainingDrop = (evaluation.currentPrice - evaluation.targetPrice).coerceAtLeast(0.0)
                            LinearProgressIndicator(
                                progress = { evaluation.progressToTarget.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = if (reached) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = evaluation.triggeredReason
                                    ?: if (remainingDrop > 0.0) {
                                        "Faltam ${Formatters.formatBrl(remainingDrop)} para atingir seu preço-alvo"
                                    } else {
                                        "Monitorando queda de preço, oferta relâmpago e estoque baixo"
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                        ) {
                            OutlinedButton(
                                onClick = { onEditAlert(alert) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.Edit, null, Modifier.size(15.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Editar Alvo")
                            }
                            Button(
                                onClick = { onOpenUrl(alert.affiliateUrl) },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Abrir")
                                Spacer(Modifier.size(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTabContent(
    historyEntries: List<HistoryEntry>,
    dateFormatter: SimpleDateFormat,
    onOpenUrl: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (historyEntries.isEmpty()) {
            item {
                EditorialEmptyState(
                    icon = Icons.Filled.History,
                    title = "Histórico vazio",
                    subtitle = "Cada clique em link afiliado ou pedido registrado enquanto conectado fica salvo automaticamente aqui.",
                    actionLabel = "Descobrir ofertas",
                    onAction = onExploreDeals
                )
            }
        } else {
            items(historyEntries, key = { it.id }) { entry ->
                val dateStr = dateFormatter.format(entry.visitedAt?.toDate() ?: Date())
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${entry.actionEnum().displayName.uppercase()} • $dateStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.platformEnum().displayName} • ${Formatters.formatBrl(entry.promoPrice)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onOpenUrl(entry.affiliateUrl) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Reabrir oferta"
                            )
                        }
                        IconButton(
                            onClick = { onDeleteHistory(entry.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Excluir do histórico",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersTabContent(
    orders: List<TrackedOrder>,
    dateFormatter: SimpleDateFormat,
    onCancelOrder: (String) -> Unit,
    onExploreDeals: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (orders.isEmpty()) {
            item {
                EditorialEmptyState(
                    icon = Icons.Filled.LocalShipping,
                    title = "Nenhum pedido rastreado",
                    subtitle = "Ao comprar por um link afiliado ou finalizar o carrinho, acompanhe atualizações de entrega em tempo real aqui.",
                    actionLabel = "Ir para Vitrine",
                    onAction = onExploreDeals
                )
            }
        } else {
            items(orders, key = { it.id }) { order ->
                OrderTrackingCard(
                    order = order,
                    dateFormatter = dateFormatter,
                    onCancelOrder = { onCancelOrder(order.id) }
                )
            }
        }
    }
}

@Composable
private fun OrderTrackingCard(
    order: TrackedOrder,
    dateFormatter: SimpleDateFormat,
    onCancelOrder: () -> Unit
) {
    val status = order.statusEnum()
    val updatedStr = dateFormatter.format(order.updatedAt?.toDate() ?: order.createdAt?.toDate() ?: Date())
    val statusColor = when (status) {
        OrderStatus.DELIVERED -> MaterialTheme.colorScheme.secondary
        OrderStatus.SHIPPED, OrderStatus.CONFIRMED -> MaterialTheme.colorScheme.primary
        OrderStatus.CANCELLED -> MaterialTheme.colorScheme.error
        OrderStatus.PENDING -> MaterialTheme.colorScheme.tertiary
    }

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlatformBadge(platform = order.platformEnum())
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = status.displayName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = order.offerTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = order.trackingNote.ifBlank { "Status atualizado em tempo real" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = Formatters.formatBrl(order.amount),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Atualizado $updatedStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (status == OrderStatus.PENDING) {
                    OutlinedButton(
                        onClick = onCancelOrder,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Cancelar")
                    }
                }
            }
        }
    }
}
