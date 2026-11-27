package com.example.domain.intelligence

import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.nativeengine.MkNativeTelemetrySnapshot

enum class MkSourceMode(
    val code: Int,
    val shortLabel: String,
    val description: String
) {
    ALL_SOURCES(
        code = 0,
        shortLabel = "Todas as Fontes",
        description = "Catálogo, suas preferências e busca ampliada"
    ),
    CATALOG_MAX_DISCOUNT(
        code = 1,
        shortLabel = "Maior Desconto",
        description = "Foco nos maiores descontos disponíveis agora"
    ),
    CATALOG_PLUS_ML(
        code = 2,
        shortLabel = "Catálogo + ML",
        description = "Catálogo do app + ofertas ao vivo no Mercado Livre"
    )
}

enum class MkIntentPriority(
    val code: Int,
    val label: String
) {
    BEST_VALUE(0, "Melhor Custo-Benefício"),
    HIGHEST_DISCOUNT(1, "Maior Desconto"),
    LOWEST_PRICE(2, "Menor Preço"),
    PREMIUM_TOP(3, "Top / Premium"),
    FLASH_URGENT(4, "Relâmpago / Urgente")
}

enum class MkBudgetTier(
    val label: String,
    val minPrice: Double,
    val maxPrice: Double
) {
    ANY("Qualquer valor", 0.0, 0.0),
    UP_TO_300("Até R$ 300", 0.0, 300.0),
    UP_TO_1000("Até R$ 1.000", 0.0, 1000.0),
    UP_TO_2500("Até R$ 2.500", 0.0, 2500.0),
    UP_TO_5000("Até R$ 5.000", 0.0, 5000.0),
    ABOVE_5000("Acima de R$ 5.000", 5000.0, 0.0)
}

/**
 * Automatic quick-filter chips that translate directly into natural-language
 * refinements over the catalog.
 */
data class MkQuickFilterChip(
    val id: String,
    val label: String,
    val naturalFragment: String,
    val iconKey: String
)

object MkDefaultQuickFilterChips {
    val items: List<MkQuickFilterChip> = listOf(
        MkQuickFilterChip(
            id = "best_prices",
            label = "Melhores Preços",
            naturalFragment = "com melhores preços e menor valor",
            iconKey = "PRICE"
        ),
        MkQuickFilterChip(
            id = "gamer_notebooks",
            label = "Notebooks Gamer",
            naturalFragment = "notebook gamer em promoção",
            iconKey = "LAPTOP"
        ),
        MkQuickFilterChip(
            id = "deals_of_day",
            label = "Ofertas do Dia",
            naturalFragment = "melhores ofertas do dia com bom desconto",
            iconKey = "TODAY"
        ),
        MkQuickFilterChip(
            id = "highest_discount",
            label = "Maior Desconto",
            naturalFragment = "maior desconto disponível",
            iconKey = "DISCOUNT"
        ),
        MkQuickFilterChip(
            id = "value_phones",
            label = "Celulares Custo-Benefício",
            naturalFragment = "celular smartphone melhor custo benefício",
            iconKey = "PHONE"
        ),
        MkQuickFilterChip(
            id = "flash_now",
            label = "Relâmpago Agora",
            naturalFragment = "oferta relâmpago acabando agora",
            iconKey = "FLASH"
        ),
        MkQuickFilterChip(
            id = "bluetooth_audio",
            label = "Fones Bluetooth",
            naturalFragment = "fone bluetooth em promoção",
            iconKey = "AUDIO"
        ),
        MkQuickFilterChip(
            id = "home_kitchen",
            label = "Casa & Cozinha",
            naturalFragment = "ofertas para casa e cozinha",
            iconKey = "HOME"
        )
    )

    fun buildNaturalQuery(activeChipIds: Set<String>, baseUserPrompt: String = ""): String {
        val selectedChips = items.filter { it.id in activeChipIds }
        val chipQuery = selectedChips.joinToString(" ") { it.naturalFragment }.trim()
        val cleanBase = baseUserPrompt.trim()
        return when {
            cleanBase.isNotBlank() && chipQuery.isNotBlank() -> "$cleanBase $chipQuery"
            cleanBase.isNotBlank() -> cleanBase
            chipQuery.isNotBlank() -> "Quero $chipQuery"
            else -> ""
        }
    }
}

/**
 * Human-readable reasoning step displayed inside the collapsible "Pensamento 💭" panel.
 */
data class MkThinkingStep(
    val id: String,
    val title: String,
    val detail: String,
    val isCompleted: Boolean = true
)

/**
 * Shared real-time collective memory item learned across all users.
 */
data class MkGlobalMemoryItem(
    val id: String = "",
    val topicKey: String = "",
    val displayLabel: String = "",
    val category: String = "",
    val preferredTerms: List<String> = emptyList(),
    val winningOfferId: String = "",
    val winningOfferTitle: String = "",
    val avgPrice: Double = 0.0,
    val avgDiscount: Int = 0,
    val usageCount: Int = 1,
    val confidenceScore: Double = 70.0,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Personal preference or taught fact stored without cap locally & synced to user's cloud profile.
 */
data class MkPersonalMemoryItem(
    val id: String = "",
    val memoryType: String = "PREFERENCE", // PREFERENCE | TAUGHT_FACT | QUERY_OUTCOME | CATEGORY_AFFINITY
    val title: String = "",
    val content: String = "",
    val category: String = "",
    val keywords: List<String> = emptyList(),
    val priceReference: Double = 0.0,
    val reinforcements: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * On-demand expandable knowledge capacity tiers (up to 500 MB stored on device).
 * Presented with clean, user-friendly names without technical jargon.
 */
enum class MkKnowledgePackTier(
    val targetMb: Int,
    val label: String,
    val subtitle: String
) {
    ESSENTIAL(4, "Essencial", "Leve e imediato (~4 MB)"),
    BALANCED(64, "Equilibrado", "Mais sinônimos e comparações (64 MB)"),
    ADVANCED(250, "Avançado", "Compreensão ampliada de ofertas (250 MB)"),
    MAXIMUM(500, "Máximo", "Capacidade completa no aparelho (500 MB)")
}

data class MkKnowledgePackStatus(
    val activeTier: MkKnowledgePackTier? = null,
    val installedBytes: Long = 0L,
    val isBuilding: Boolean = false,
    val buildingTargetTier: MkKnowledgePackTier? = null,
    val progressFraction: Float = 0f,
    val errorMessage: String? = null
) {
    val installedMb: Double
        get() = installedBytes.toDouble() / (1024.0 * 1024.0)
}

data class MkParsedIntent(
    val rawQuery: String,
    val normalizedQuery: String,
    val coreKeywords: List<String>,
    val expandedTerms: Set<String>,
    val detectedCategory: String? = null,
    val detectedPlatform: AffiliatePlatform? = null,
    val detectedBrand: String? = null,
    val minBudget: Double = 0.0,
    val maxBudget: Double = 0.0,
    val minDiscountPercent: Int = 0,
    val flashOnly: Boolean = false,
    val priority: MkIntentPriority = MkIntentPriority.BEST_VALUE,
    val isFollowUpRefinement: Boolean = false
)

data class MkRankedProduct(
    val offer: AffiliateOffer,
    val isFromMercadoLivreLive: Boolean,
    val rankPosition: Int,
    val finalScore: Double,
    val semanticScore: Double,
    val dealScore: Double,
    val priceFitScore: Double,
    val affinityScore: Double,
    val urgencyScore: Double,
    val confidenceScore: Double = finalScore,
    val memoryMatched: Boolean = false,
    val explanationHeadline: String,
    val explanationChips: List<String>
)

data class MkChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val intentSummary: String? = null,
    val recommendations: List<MkRankedProduct> = emptyList(),
    val followUpPrompts: List<String> = emptyList(),
    val thinkingSteps: List<MkThinkingStep> = emptyList(),
    val thinkingDurationMillis: Long = 0L,
    val memoryHighlightsCount: Int = 0,
    val usedLiveMercadoLivre: Boolean = false,
    val computeTimeMicros: Long = 0L,
    val usedNativeCxx: Boolean = false
)

data class MkGuidedFilterState(
    val selectedCategory: String? = null,
    val selectedBudget: MkBudgetTier = MkBudgetTier.ANY,
    val selectedPriority: MkIntentPriority = MkIntentPriority.BEST_VALUE
)

data class MkIntelligenceUiState(
    val messages: List<MkChatMessage> = emptyList(),
    val sourceMode: MkSourceMode = MkSourceMode.ALL_SOURCES,
    val isAnalyzing: Boolean = false,
    val currentThinkingLabel: String = "",
    val activeThinkingSteps: List<MkThinkingStep> = emptyList(),
    val activeQuickChipIds: Set<String> = emptySet(),
    val guidedState: MkGuidedFilterState = MkGuidedFilterState(),
    val telemetry: MkNativeTelemetrySnapshot = MkNativeTelemetrySnapshot(),
    val topLearnedCategoryName: String? = null,
    val lastParsedIntent: MkParsedIntent? = null,
    val globalMemories: List<MkGlobalMemoryItem> = emptyList(),
    val personalMemories: List<MkPersonalMemoryItem> = emptyList(),
    val totalMemoryCount: Int = 0,
    val knowledgePackStatus: MkKnowledgePackStatus = MkKnowledgePackStatus()
)
