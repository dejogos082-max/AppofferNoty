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
 * Human-readable reasoning step displayed inside the collapsible "Pensamento" panel.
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
    val memoryType: String = "PREFERENCE",
    val title: String = "",
    val content: String = "",
    val category: String = "",
    val keywords: List<String> = emptyList(),
    val priceReference: Double = 0.0,
    val reinforcements: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Expandable semantic memory capacity tiers stored on device for fast matching.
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

/**
 * User-selectable display mode for how thinking steps, typing indicator, and tool chips appear in chat.
 */
enum class MkReasoningDisplayMode(val label: String) {
    ALL_INTEGRATED("Tudo Integrado"),
    THINKING_PANEL_ONLY("Painel Pensamento"),
    DISCRETE_TYPING("Indicador Discreto"),
    TOOL_CHIPS_ONLY("Chips de Ferramentas")
}

/**
 * Real tools that MK Intelligence executes automatically against app repositories, clock, and internet.
 */
enum class MkLocalToolType(
    val toolName: String,
    val displayChip: String,
    val description: String
) {
    PESQUISAR_OFERTAS(
        toolName = "pesquisar_ofertas",
        displayChip = "pesquisar_ofertas",
        description = "Consulta e ranqueia ofertas reais com o MkIntelligenceEngine e motor C++17"
    ),
    COMPARAR_PRODUTOS(
        toolName = "comparar_produtos",
        displayChip = "comparar_produtos",
        description = "Compara especificações, preços, descontos e custo-benefício lado a lado"
    ),
    CONSULTAR_PRECO(
        toolName = "consultar_preco",
        displayChip = "consultar_preco",
        description = "Verifica preço atual, desconto real, economia em reais e cupom"
    ),
    CONSULTAR_HISTORICO(
        toolName = "consultar_historico",
        displayChip = "consultar_historico",
        description = "Analisa histórico real de preços e variações registradas"
    ),
    CONSULTAR_MEMORIA(
        toolName = "consultar_memoria",
        displayChip = "consultar_memoria",
        description = "Recupera memórias relevantes e aprendizados anteriores via embeddings locais"
    ),
    ENSINAR_MK(
        toolName = "ensinar_mk",
        displayChip = "ensinar_mk",
        description = "Aprende preferência ou correção verificando contradições na memória"
    ),
    CONSULTAR_PREFERENCIAS(
        toolName = "consultar_preferencias",
        displayChip = "consultar_preferencias",
        description = "Consulta categorias favoritas, perfil, alertas e afinidades aprendidas"
    ),
    CONSULTAR_DATA_HORA(
        toolName = "consultar_data_hora",
        displayChip = "consultar_data_hora",
        description = "Obtém data completa, hora exata, dia da semana e fuso horário do aparelho"
    ),
    CONSULTAR_CATALOGO(
        toolName = "consultar_catalogo",
        displayChip = "consultar_catalogo",
        description = "Lê o mapa completo de categorias, totais, faixas de preço e destaques do catálogo"
    ),
    PESQUISAR_INTERNET(
        toolName = "pesquisar_internet",
        displayChip = "pesquisar_internet",
        description = "Busca informações atualizadas em tempo real na internet quando conectado"
    );

    val id: String
        get() = toolName

    val displayLabel: String
        get() = displayChip
}

data class MkExecutedToolCall(
    val tool: MkLocalToolType,
    val argumentSummary: String,
    val resultSummary: String,
    val durationMillis: Long
) {
    val summaryResult: String
        get() = resultSummary

    val durationMs: Long
        get() = durationMillis
}

/**
 * Runtime status for MK Intelligence powered exclusively by Cloudflare Workers AI.
 */
data class MkLocalModelRuntimeStatus(
    val activeBackend: String = "Granite 4.0 Micro (Cloudflare Workers AI)",
    val activeGeminiModelLabel: String = "Granite 4.0 Micro",
    val isGeminiCloudAvailable: Boolean = true,
    val distilledKnowledgeCount: Int = 0,
    val lastTokensPerSecond: Double = 0.0,
    val lastFirstTokenLatencyMs: Long = 0L,
    val statusMessage: String? = "Cloudflare Workers AI pronto.",
    val errorMessage: String? = null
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
    val executedTools: List<MkExecutedToolCall> = emptyList(),
    val thinkingDurationMillis: Long = 0L,
    val memoryHighlightsCount: Int = 0,
    val usedLiveMercadoLivre: Boolean = false,
    val computeTimeMicros: Long = 0L,
    val usedNativeCxx: Boolean = false,
    val isStreaming: Boolean = false,
    val modelBackendLabel: String = "Granite 4.0 Micro • Cloudflare Workers AI",
    val tokensPerSecond: Double = 0.0,
    val userFeedback: Int = 0,
    val contradictionResolvedNote: String? = null
) {
    val modelBackendUsed: String
        get() = modelBackendLabel

    val userFeedbackRating: Int
        get() = userFeedback
}

data class MkGuidedFilterState(
    val selectedCategory: String? = null,
    val selectedBudget: MkBudgetTier = MkBudgetTier.ANY,
    val selectedPriority: MkIntentPriority = MkIntentPriority.BEST_VALUE
)

data class MkIntelligenceUiState(
    val messages: List<MkChatMessage> = emptyList(),
    val sourceMode: MkSourceMode = MkSourceMode.ALL_SOURCES,
    val reasoningDisplayMode: MkReasoningDisplayMode = MkReasoningDisplayMode.ALL_INTEGRATED,
    val isAnalyzing: Boolean = false,
    val isStreamingResponse: Boolean = false,
    val currentThinkingLabel: String = "",
    val activeThinkingSteps: List<MkThinkingStep> = emptyList(),
    val activeExecutedTools: List<MkExecutedToolCall> = emptyList(),
    val activeQuickChipIds: Set<String> = emptySet(),
    val guidedState: MkGuidedFilterState = MkGuidedFilterState(),
    val telemetry: MkNativeTelemetrySnapshot = MkNativeTelemetrySnapshot(),
    val topLearnedCategoryName: String? = null,
    val lastParsedIntent: MkParsedIntent? = null,
    val globalMemories: List<MkGlobalMemoryItem> = emptyList(),
    val personalMemories: List<MkPersonalMemoryItem> = emptyList(),
    val totalMemoryCount: Int = 0,
    val knowledgePackStatus: MkKnowledgePackStatus = MkKnowledgePackStatus(),
    val localModelStatus: MkLocalModelRuntimeStatus = MkLocalModelRuntimeStatus(),
    val geminiTransportMode: MkGeminiTransportMode = MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI,
    val isDeviceOffline: Boolean = false
)
