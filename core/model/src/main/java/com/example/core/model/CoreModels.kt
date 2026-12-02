package com.example.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Typed feature flags controlled dynamically via Firebase Remote Config
 * without requiring an APK update.
 */
@Serializable
data class RemoteFeatureFlags(
    val flashBannerEnabled: Boolean = true,
    val flashBannerHeadline: String = "Curadoria Relâmpago • Descontos Verificados",
    val mlLiveSearchEnabled: Boolean = true,
    val pagingPageSize: Int = 12,
    val hotDealMinDiscount: Int = 25,
    val syncIntervalMinutes: Long = 30L,
    val riveBadgeUrl: String = "",
    val r2MediaWorkerUrl: String = "https://appoffer-media-api.frontmk-rafael.workers.dev"
)

@Serializable
data class RemoteConfigDiagnostics(
    val flags: RemoteFeatureFlags = RemoteFeatureFlags(),
    val sourceLabel: String = "Padrão local embutido",
    val lastFetchMillis: Long = 0L,
    val isRefreshing: Boolean = false,
    val lastError: String? = null
)

@Serializable
data class AppCheckStatusInfo(
    val providerName: String = "Inicializando…",
    val isDebugProvider: Boolean = true,
    val initialized: Boolean = false
)

/**
 * Interactive state-machine moods shared between Rive runtime and native Compose Canvas fallback.
 */
enum class RiveDealMood(val label: String) {
    IDLE("Destaque"),
    SAVED("Salvo"),
    CART_ADDED("No Carrinho"),
    ALERT_ACTIVE("Monitorando"),
    FLASH_HOT("Relâmpago")
}

// --- Mercado Livre Public API DTOs (Kotlin Serialization) ---

@Serializable
data class MlCategoryDto(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = ""
)

@Serializable
data class MlSearchResponseDto(
    @SerialName("site_id") val siteId: String = "MLB",
    @SerialName("results") val results: List<MlItemDto> = emptyList()
)

@Serializable
data class MlItemDto(
    @SerialName("id") val id: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("price") val price: Double = 0.0,
    @SerialName("original_price") val originalPrice: Double? = null,
    @SerialName("thumbnail") val thumbnail: String = "",
    @SerialName("permalink") val permalink: String = "",
    @SerialName("category_id") val categoryId: String = "",
    @SerialName("available_quantity") val availableQuantity: Int = 1,
    @SerialName("shipping") val shipping: MlShippingDto? = null
)

@Serializable
data class MlShippingDto(
    @SerialName("free_shipping") val freeShipping: Boolean = false
)

@Serializable
data class LiveMercadoLivreItem(
    val id: String,
    val title: String,
    val price: Double,
    val originalPrice: Double,
    val discountPercent: Int,
    val thumbnailUrl: String,
    val permalink: String,
    val categoryId: String,
    val availableQuantity: Int,
    val freeShipping: Boolean
)

@Serializable
data class MercadoLivreCategory(
    val id: String,
    val name: String
)
