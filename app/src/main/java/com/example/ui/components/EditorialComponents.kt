package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.designsystem.FrostedGlassCard
import com.example.core.designsystem.HeroCountdownArcCanvas
import com.example.core.designsystem.LumeLottieEmptyBadge
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.RiveInteractiveDealBadge
import com.example.core.designsystem.SpringAnimatedActionIcon
import com.example.core.model.RiveDealMood
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.LiveMercadoLivreItem
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlatformAmazon
import com.example.ui.theme.PlatformMagalu
import com.example.ui.theme.PlatformMercadoLivre
import com.example.ui.theme.PlatformShopee
import com.example.ui.theme.tabularNumbers
import com.example.util.Formatters
import kotlinx.coroutines.delay

fun platformAccentColor(platform: AffiliatePlatform): Color = when (platform) {
    AffiliatePlatform.MERCADO_LIVRE -> PlatformMercadoLivre
    AffiliatePlatform.AMAZON -> PlatformAmazon
    AffiliatePlatform.SHOPEE -> PlatformShopee
    AffiliatePlatform.MAGALU -> PlatformMagalu
}

@Composable
fun PlatformBadge(
    platform: AffiliatePlatform,
    modifier: Modifier = Modifier
) {
    val dotColor = platformAccentColor(platform)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(
            width = 0.9.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.50f),
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = platform.displayName.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun DiscountStamp(
    discountPercent: Long,
    isFlash: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isFlash) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
        } else {
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
        },
        border = BorderStroke(
            width = 0.8.dp,
            color = Color.White.copy(alpha = 0.34f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isFlash) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Oferta relâmpago",
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            Text(
                text = "-${discountPercent}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isFlash) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.background
            )
        }
    }
}

@Composable
fun FlashHeroBanner(
    offer: AffiliateOffer?,
    onOpenOffer: (AffiliateOffer) -> Unit,
    onExploreSearch: () -> Unit,
    modifier: Modifier = Modifier,
    remoteHeadline: String = "",
    riveBadgeUrl: String = ""
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(offer?.id, offer?.flashEndsAtMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val remainingRatio = remember(offer?.flashEndsAtMillis, nowMillis) {
        val endsAt = offer?.flashEndsAtMillis ?: 0L
        if (endsAt <= nowMillis) 0.15f
        else ((endsAt - nowMillis).toFloat() / (6f * 3_600_000f)).coerceIn(0.08f, 1f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(208.dp)
            .testTag("flash_hero_banner")
            .clickable {
                if (offer != null) onOpenOffer(offer) else onExploreSearch()
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = Color(0xFF141413),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_editorial_hero_1795673231035),
                contentDescription = "Capa editorial de ofertas relâmpago",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xF0111113),
                                Color(0xD8111113),
                                Color(0x45111113)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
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
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (offer != null) "RELÂMPAGO • ${offer.discountPercent}% OFF" else "DESTAQUES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        if (offer != null && offer.flashEndsAtMillis > nowMillis) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xAA000000),
                                border = BorderStroke(1.dp, Color(0x44FFFFFF))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    HeroCountdownArcCanvas(
                                        progress = remainingRatio,
                                        ringColor = MaterialTheme.colorScheme.primary,
                                        size = 18.dp
                                    )
                                    Text(
                                        text = Formatters.formatCountdown(offer.flashEndsAtMillis, nowMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFF7F4EE)
                                    )
                                }
                            }
                        }
                    }

                    RiveInteractiveDealBadge(
                        mood = if (offer?.flashDeal == true) RiveDealMood.FLASH_HOT else RiveDealMood.IDLE,
                        remoteRiveUrl = riveBadgeUrl,
                        badgeSize = 30.dp,
                        showPillLabel = false
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = offer?.title ?: remoteHeadline.ifBlank { "Melhores ofertas de hoje" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF7F4EE),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (offer != null) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = Formatters.formatBrl(offer.promoPrice),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.Bold
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (offer.originalPrice > offer.promoPrice) {
                                Text(
                                    text = Formatters.formatBrl(offer.originalPrice),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        textDecoration = TextDecoration.LineThrough
                                    ).tabularNumbers(),
                                    color = Color(0xFFB5AFA6)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Preços atualizados em tempo real.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD6D0C7),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = offer?.let {
                            if (it.stockCount in 1..10) "${it.platformEnum().displayName} • ${it.stockCount} un."
                            else it.platformEnum().displayName
                        } ?: "ML • Amazon • Shopee • Magalu",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD6D0C7),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF7F4EE)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (offer != null) "Ver oferta" else "Explorar",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF141413)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = Color(0xFF141413)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditorialOfferCard(
    offer: AffiliateOffer,
    isFavorite: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    onOpenAffiliate: () -> Unit,
    onAddToCart: () -> Unit,
    onRegisterOrder: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAlert: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onSelectDetail: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    val platformAccent = platformAccentColor(offer.platformEnum())

    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offer_card_${offer.id}"),
        shape = MaterialTheme.shapes.medium,
        accentColor = platformAccent,
        isSelected = isSelected,
        onClick = onSelectDetail,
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
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.56f))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.62f),
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
                                )
                            ),
                            shape = RoundedCornerShape(15.dp)
                        )
                ) {
                    SmartOfferImage(
                        imageUrl = offer.imageUrl,
                        affiliateUrl = offer.affiliateUrl,
                        contentDescription = offer.title,
                        contentScale = ContentScale.Crop,
                        fallbackIconSize = 30.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (offer.discountPercent > 0L) {
                        DiscountStamp(
                            discountPercent = offer.discountPercent,
                            isFlash = offer.flashDeal,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlatformBadge(platform = offer.platformEnum())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onShare != null) {
                                IconButton(
                                    onClick = onShare,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("share_button_${offer.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = "Compartilhar oferta",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = onToggleAlert,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("alert_button_${offer.id}")
                            ) {
                                SpringAnimatedActionIcon(
                                    isActive = hasAlert,
                                    activeIcon = Icons.Filled.NotificationsActive,
                                    inactiveIcon = Icons.Outlined.NotificationsNone,
                                    contentDescription = if (hasAlert) "Configurar alerta de preço" else "Receber alerta deste produto"
                                )
                            }
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("favorite_button_${offer.id}")
                            ) {
                                SpringAnimatedActionIcon(
                                    isActive = isFavorite,
                                    activeIcon = Icons.Filled.Favorite,
                                    inactiveIcon = Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (isFavorite) "Remover dos favoritos" else "Salvar nos favoritos"
                                )
                            }
                        }
                    }

                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Formatters.formatBrl(offer.promoPrice),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (offer.originalPrice > offer.promoPrice) {
                            Text(
                                text = Formatters.formatBrl(offer.originalPrice),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (offer.stockCount <= 10 || offer.couponCode.isNotBlank() || offer.category.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (offer.stockCount <= 10) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.30f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = if (offer.stockCount <= 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (offer.stockCount > 0) "${offer.stockCount} un." else "Esgotado",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(
                        text = offer.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (offer.couponCode.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.36f))
                        ) {
                            Text(
                                text = offer.couponCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenAffiliate,
                    enabled = offer.stockCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_offer_button_${offer.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        text = "Ver oferta",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
                OutlinedButton(
                    onClick = onAddToCart,
                    enabled = offer.stockCount > 0,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_cart_button_${offer.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isInCart) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    SpringAnimatedActionIcon(
                        isActive = isInCart,
                        activeIcon = Icons.Filled.ShoppingCart,
                        inactiveIcon = Icons.Filled.AddShoppingCart,
                        contentDescription = "Adicionar ao carrinho",
                        inactiveTint = MaterialTheme.colorScheme.onSurface,
                        iconSize = 18.dp
                    )
                }
                OutlinedButton(
                    onClick = onRegisterOrder,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("register_order_button_${offer.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = "Registrar pedido",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Pedido",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun LiveMercadoLivreCard(
    item: LiveMercadoLivreItem,
    isFavorite: Boolean,
    isInCart: Boolean,
    hasAlert: Boolean,
    isAdminUnlocked: Boolean,
    onOpenLink: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToCart: () -> Unit,
    onToggleAlert: () -> Unit,
    onImportToCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    FrostedGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ml_live_card_${item.id}"),
        shape = MaterialTheme.shapes.medium,
        accentColor = PlatformMercadoLivre,
        onClick = onOpenLink,
        ambientBackdrop = if (item.thumbnailUrl.isNotBlank()) {
            {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            null
        }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                ) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.discountPercent > 0) {
                        DiscountStamp(
                            discountPercent = item.discountPercent.toLong(),
                            isFlash = false,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlatformBadge(platform = AffiliatePlatform.MERCADO_LIVRE)
                        if (item.freeShipping) {
                            Icon(
                                imageVector = Icons.Outlined.LocalShipping,
                                contentDescription = "Frete grátis",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = Formatters.formatBrl(item.price),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold
                            ).tabularNumbers(),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.originalPrice > item.price) {
                            Text(
                                text = Formatters.formatBrl(item.originalPrice),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ).tabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenLink,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onBackground,
                        contentColor = MaterialTheme.colorScheme.background
                    )
                ) {
                    Text("Abrir no ML", style = MaterialTheme.typography.labelLarge)
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    SpringAnimatedActionIcon(
                        isActive = isFavorite,
                        activeIcon = Icons.Filled.Favorite,
                        inactiveIcon = Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remover favorito" else "Salvar promoção"
                    )
                }
                IconButton(
                    onClick = onAddToCart,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    SpringAnimatedActionIcon(
                        isActive = isInCart,
                        activeIcon = Icons.Filled.ShoppingCart,
                        inactiveIcon = Icons.Filled.AddShoppingCart,
                        contentDescription = "Adicionar ao carrinho"
                    )
                }
                IconButton(
                    onClick = onToggleAlert,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    SpringAnimatedActionIcon(
                        isActive = hasAlert,
                        activeIcon = Icons.Filled.NotificationsActive,
                        inactiveIcon = Icons.Outlined.NotificationsNone,
                        contentDescription = if (hasAlert) "Remover alerta" else "Ativar alerta de preço"
                    )
                }
                if (isAdminUnlocked) {
                    OutlinedButton(
                        onClick = onImportToCatalog,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(
                            text = "Importar",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorialEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                LumeLottieEmptyBadge(size = 76.dp)
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
