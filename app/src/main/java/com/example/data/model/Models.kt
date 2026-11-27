package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AffiliatePlatform(val displayName: String, val shortCode: String) {
    MERCADO_LIVRE("Mercado Livre", "ML"),
    AMAZON("Amazon", "AMZ"),
    SHOPEE("Shopee", "SHP"),
    MAGALU("Magalu", "MGL");

    companion object {
        fun fromRaw(raw: String?): AffiliatePlatform =
            entries.firstOrNull { it.name == raw } ?: MERCADO_LIVRE
    }
}

enum class CustomerSegment(val displayName: String, val description: String) {
    ALL("Todos os Clientes", "Alcance global para toda a base ativa"),
    GENERAL("Explorador Geral", "Usuários com interesses variados"),
    TECH("Caçadores de Tech", "Alta afinidade com tecnologia, áudio e games"),
    VIP("Compradores VIP", "Alto engajamento e múltiplas conversões"),
    NEW("Novos Usuários", "Recém-chegados ao FrontMK Offers"),
    REACTIVATION("Reativação", "Clientes elegíveis para cupom de retorno");

    companion object {
        val userAssignable: List<CustomerSegment> = listOf(GENERAL, TECH, VIP, NEW, REACTIVATION)
        fun fromRaw(raw: String?): CustomerSegment =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class AccountStatus(val displayName: String) {
    ACTIVE("Ativa"),
    SUSPENDED("Suspensa");

    companion object {
        fun fromRaw(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class OrderStatus(val displayName: String) {
    PENDING("Aguardando"),
    CONFIRMED("Confirmado"),
    SHIPPED("Em transporte"),
    DELIVERED("Entregue"),
    CANCELLED("Cancelado");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class HistoryActionType(val displayName: String) {
    VIEW("Visualizou"),
    CLICK("Clicou no link"),
    CONVERSION("Pedido registrado");

    companion object {
        fun fromRaw(raw: String?): HistoryActionType =
            entries.firstOrNull { it.name == raw } ?: CLICK
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val segment: String = CustomerSegment.NEW.name,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val totalClicks: Long = 0L,
    val totalConversions: Long = 0L,
    val favoriteCategory: String = "Tecnologia",
    val flashAlertsEnabled: Boolean = true,
    val orderAlertsEnabled: Boolean = true,
    val promoAlertsEnabled: Boolean = true,
    val interestCategories: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun segmentEnum(): CustomerSegment = CustomerSegment.fromRaw(segment)
    fun statusEnum(): AccountStatus = AccountStatus.fromRaw(accountStatus)
}

@Keep
@IgnoreExtraProperties
data class AffiliateOffer(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val originalPrice: Double = 0.0,
    val promoPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val imageUrl: String = "",
    val affiliateUrl: String = "",
    val couponCode: String = "",
    val stockCount: Long = 0L,
    val flashDeal: Boolean = false,
    val flashEndsAtMillis: Long = 0L,
    val targetSegment: String = CustomerSegment.ALL.name,
    val active: Boolean = true,
    val clickCount: Long = 0L,
    val conversionCount: Long = 0L,
    val commissionRate: Double = 0.08,
    val externalId: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
    fun targetSegmentEnum(): CustomerSegment = CustomerSegment.fromRaw(targetSegment)
}

@Keep
@IgnoreExtraProperties
data class FavoriteOffer(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val title: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val promoPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val imageUrl: String = "",
    val affiliateUrl: String = "",
    @ServerTimestamp val savedAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
}

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val title: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val promoPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val quantity: Long = 1L,
    val imageUrl: String = "",
    val affiliateUrl: String = "",
    @ServerTimestamp val addedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
}

@Keep
@IgnoreExtraProperties
data class ProductAlert(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val title: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val watchedPrice: Double = 0.0,
    val targetPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val notifyPriceDrop: Boolean = true,
    val notifyFlashDeal: Boolean = true,
    val notifyLowStock: Boolean = true,
    val imageUrl: String = "",
    val affiliateUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
    fun effectiveTargetPrice(): Double = if (targetPrice > 0.0) targetPrice else watchedPrice * 0.95
}

@Keep
@IgnoreExtraProperties
data class PriceHistorySnapshot(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val promoPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val source: String = "SYNC",
    val offerActive: Boolean = true,
    @ServerTimestamp val recordedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HistoryEntry(
    @DocumentId val id: String = "",
    val offerId: String = "",
    val title: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val promoPrice: Double = 0.0,
    val actionType: String = HistoryActionType.CLICK.name,
    val affiliateUrl: String = "",
    @ServerTimestamp val visitedAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
    fun actionEnum(): HistoryActionType = HistoryActionType.fromRaw(actionType)
}

@Keep
@IgnoreExtraProperties
data class AnalyticsEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val offerId: String = "",
    val offerTitle: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val category: String = "Tecnologia",
    val eventType: String = "CLICK",
    val promoPrice: Double = 0.0,
    val estimatedCommission: Double = 0.0,
    val dayBucket: Long = 20780L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
}

@Keep
@IgnoreExtraProperties
data class TrackedOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val offerId: String = "",
    val offerTitle: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val amount: Double = 0.0,
    val status: String = OrderStatus.PENDING.name,
    val trackingNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
    fun statusEnum(): OrderStatus = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class PromoCampaign(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val targetSegment: String = CustomerSegment.ALL.name,
    val offerId: String = "",
    val platform: String = AffiliatePlatform.MERCADO_LIVRE.name,
    val active: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun platformEnum(): AffiliatePlatform = AffiliatePlatform.fromRaw(platform)
    fun targetSegmentEnum(): CustomerSegment = CustomerSegment.fromRaw(targetSegment)
}

typealias LiveMercadoLivreItem = com.example.core.model.LiveMercadoLivreItem
typealias MercadoLivreCategory = com.example.core.model.MercadoLivreCategory

val DefaultOfferCategories: List<String> = listOf(
    "Tecnologia",
    "Áudio",
    "Casa & Design",
    "Games",
    "Smartphones",
    "Moda",
    "Esportes",
    "Beleza"
)
