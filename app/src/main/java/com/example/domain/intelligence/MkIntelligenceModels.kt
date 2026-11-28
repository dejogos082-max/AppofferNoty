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

/**
 * Local on-device open LLM model catalog (.litertlm INT4 quantized format).
 * None of these multi-hundred-MB / multi-GB files are bundled inside the APK.
 */
enum class MkLocalModelId(
    val id: String,
    val displayName: String,
    val family: String,
    val quantization: String,
    val fileName: String,
    val approxSizeBytes: Long,
    val minRecommendedRamMb: Int,
    val downloadUrl: String,
    val expectedSha256: String,
    val description: String
) {
    GEMMA_3_4B_IT_INT4(
        id = "gemma_3_4b_it_int4",
        displayName = "Gemma 3 4B Instruct (INT4)",
        family = "Gemma 3",
        quantization = "INT4",
        fileName = "gemma3-4b-it-int4.litertlm",
        approxSizeBytes = 2_480_000_000L,
        minRecommendedRamMb = 5500,
        downloadUrl = "https://huggingface.co/litert-community/Gemma3-4B-IT/resolve/main/gemma3-4b-it-int4.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Modelo principal recomendado: excelente português brasileiro, raciocínio contextual e uso de ferramentas."
    ),
    QWEN_2_5_3B_IT_INT4(
        id = "qwen_2_5_3b_it_int4",
        displayName = "Qwen 2.5 3B Instruct (INT4)",
        family = "Qwen 2.5",
        quantization = "INT4",
        fileName = "qwen2.5-3b-instruct-int4.litertlm",
        approxSizeBytes = 1_890_000_000L,
        minRecommendedRamMb = 4500,
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-3B-Instruct/resolve/main/qwen2.5-3b-instruct-int4.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Forte capacidade analítica em português, comparações técnicas de produtos e ótimo equilíbrio de RAM."
    ),
    GEMMA_3_1B_IT_INT4(
        id = "gemma_3_1b_it_int4",
        displayName = "Gemma 3 1B Instruct (INT4)",
        family = "Gemma 3",
        quantization = "INT4",
        fileName = "gemma3-1b-it-int4.litertlm",
        approxSizeBytes = 685_000_000L,
        minRecommendedRamMb = 3000,
        downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Ultracompacto e veloz para aparelhos com menos RAM, mantendo conversação natural 100% offline."
    ),
    LLAMA_3_2_3B_IT_INT4(
        id = "llama_3_2_3b_it_int4",
        displayName = "Llama 3.2 3B Instruct (INT4)",
        family = "Llama 3.2",
        quantization = "INT4",
        fileName = "llama3.2-3b-instruct-int4.litertlm",
        approxSizeBytes = 1_950_000_000L,
        minRecommendedRamMb = 5000,
        downloadUrl = "https://huggingface.co/litert-community/Llama-3.2-3B-Instruct/resolve/main/llama3.2-3b-instruct-int4.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Alternativa aberta com boa fluência conversacional e explicações detalhadas."
    );

    val recommended: Boolean
        get() = this == GEMMA_3_4B_IT_INT4

    val estimatedSizeMb: Int
        get() = (approxSizeBytes / (1024L * 1024L)).toInt()

    val minRamGb: Int
        get() = ((minRecommendedRamMb + 512) / 1024).coerceAtLeast(3)

    val strengthsPtBr: String
        get() = description
}

/**
 * Android hardware & thermal optimization profile for local inference.
 */
enum class MkPerformanceProfile(
    val label: String,
    val shortLabel: String,
    val maxContextTokens: Int,
    val topK: Int,
    val topP: Double,
    val temperature: Double,
    val preferGpu: Boolean,
    val description: String
) {
    ECONOMY(
        label = "Perfil Econômico",
        shortLabel = "Econômico",
        maxContextTokens = 1024,
        topK = 20,
        topP = 0.88,
        temperature = 0.65,
        preferGpu = false,
        description = "CPU otimizada, menor consumo de bateria e RAM controlada (contexto 1024 tokens)."
    ),
    BALANCED(
        label = "Perfil Equilibrado",
        shortLabel = "Equilibrado",
        maxContextTokens = 2048,
        topK = 32,
        topP = 0.92,
        temperature = 0.72,
        preferGpu = true,
        description = "GPU com fallback automático para CPU, contexto 2048 tokens e fluidez ideal."
    ),
    HIGH_PERFORMANCE(
        label = "Alto Desempenho",
        shortLabel = "Desempenho",
        maxContextTokens = 4096,
        topK = 40,
        topP = 0.95,
        temperature = 0.78,
        preferGpu = true,
        description = "Prioridade total GPU OpenCL, contexto amplo (4096 tokens) e respostas profundas."
    );

    val contextWindowTokens: Int
        get() = maxContextTokens
}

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
 * Real on-device tools that MK Intelligence executes locally against app repositories.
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

data class MkLocalModelRuntimeStatus(
    val selectedModel: MkLocalModelId = MkLocalModelId.GEMMA_3_4B_IT_INT4,
    val installedModelIds: Set<String> = emptySet(),
    val activeModelPath: String? = null,
    val activeModelVersion: String = "v1.0-int4-litertlm",
    val activeModelSha256: String = "",
    val isEngineInitialized: Boolean = false,
    val isInitializing: Boolean = false,
    val activeBackend: String = "CPU (Local)", // "GPU OpenCL (LiteRT-LM)" | "CPU XNNPACK (LiteRT-LM)" | "Motor Neural Local"
    val isDownloading: Boolean = false,
    val downloadingModelId: String? = null,
    val downloadProgressFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val availableStorageBytes: Long = 0L,
    val totalDeviceRamMb: Int = 4096,
    val availableDeviceRamMb: Int = 2048,
    val processAllocatedRamMb: Int = 64,
    val thermalStatusLabel: String = "Normal",
    val performanceProfile: MkPerformanceProfile = MkPerformanceProfile.BALANCED,
    val lastTokensPerSecond: Double = 0.0,
    val lastFirstTokenLatencyMs: Long = 0L,
    val isOfflineReady: Boolean = true,
    val exportedLoraExamplesCount: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val sha256Verified: Boolean
        get() = activeModelSha256.isNotBlank()

    val downloadProgress: Float
        get() = downloadProgressFraction.coerceIn(0f, 1f)

    val isModelDownloaded: Boolean
        get() = selectedModel.id in installedModelIds

    val installedSizeMb: Double
        get() = selectedModel.approxSizeBytes.toDouble() / (1024.0 * 1024.0)
}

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
    val modelBackendLabel: String = "Local",
    val tokensPerSecond: Double = 0.0,
    val userFeedback: Int = 0, // 0 = none, 1 = positive, -1 = negative/corrected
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
    val isDeviceOffline: Boolean = false
)

