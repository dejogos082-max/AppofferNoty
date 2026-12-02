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
 * Real on-device open LLM model catalog (4 verified public `.litertlm` repositories hosted by
 * Hugging Face `litert-community`, executed natively by LiteRT-LM on GPU OpenCL / CPU XNNPACK).
 */
enum class MkLocalModelId(
    val id: String,
    val displayName: String,
    val shortName: String,
    val family: String,
    val quantization: String,
    val hfRepoId: String,
    val fallbackHfRepos: List<String>,
    val fileName: String,
    val approxSizeBytes: Long,
    val minRecommendedRamMb: Int,
    val downloadUrl: String,
    val expectedSha256: String,
    val description: String,
    val reasoningStyleLabel: String,
    val isPublicUngated: Boolean = true
) {
    QWEN_2_5_1_5B_INT8(
        id = "qwen_2_5_1_5b_litertlm",
        displayName = "Qwen 2.5 1.5B Instruct (LiteRT-LM)",
        shortName = "Qwen 2.5 1.5B",
        family = "Qwen 2.5",
        quantization = "Q8_EKV4096",
        hfRepoId = "litert-community/Qwen2.5-1.5B-Instruct",
        fallbackHfRepos = emptyList(),
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        approxSizeBytes = 1_600_000_000L,
        minRecommendedRamMb = 4500,
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Modelo local recomendado: ótimo português brasileiro, conversa natural e raciocínio de ofertas 100% offline.",
        reasoningStyleLabel = "Conversa & Análise Completa",
        isPublicUngated = true
    ),
    DEEPSEEK_R1_1_5B_INT8(
        id = "deepseek_r1_1_5b_litertlm",
        displayName = "DeepSeek R1 Distill Qwen 1.5B (LiteRT-LM)",
        shortName = "DeepSeek R1 1.5B",
        family = "DeepSeek R1",
        quantization = "Q8_EKV4096",
        hfRepoId = "litert-community/DeepSeek-R1-Distill-Qwen-1.5B",
        fallbackHfRepos = emptyList(),
        fileName = "DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
        approxSizeBytes = 1_650_000_000L,
        minRecommendedRamMb = 4500,
        downloadUrl = "https://huggingface.co/litert-community/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Especialista em raciocínio lógico e comparações detalhadas de custo-benefício 100% no dispositivo.",
        reasoningStyleLabel = "Raciocínio Estruturado",
        isPublicUngated = true
    ),
    GEMMA_4_E2B_IT(
        id = "gemma_4_e2b_litertlm",
        displayName = "Gemma 4 E2B Instruct (LiteRT-LM)",
        shortName = "Gemma 4 E2B",
        family = "Gemma 4",
        quantization = "INT4_MIXED",
        hfRepoId = "litert-community/gemma-4-E2B-it-litert-lm",
        fallbackHfRepos = listOf("litert-community/gemma-4-E4B-it-litert-lm"),
        fileName = "gemma-4-E2B-it.litertlm",
        approxSizeBytes = 1_900_000_000L,
        minRecommendedRamMb = 6000,
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Modelo oficial Google Gemma 4 otimizado em formato .litertlm para respostas ricas e fluentes offline.",
        reasoningStyleLabel = "Qualidade Google Edge",
        isPublicUngated = true
    ),
    SMOLLM2_360M_INT8(
        id = "smollm2_360m_litertlm",
        displayName = "SmolLM2 360M Instruct (LiteRT-LM)",
        shortName = "SmolLM2 360M",
        family = "SmolLM2",
        quantization = "Q8_EKV4096",
        hfRepoId = "litert-community/SmolLM2-360M-Instruct",
        fallbackHfRepos = listOf("litert-community/Qwen2.5-0.5B-Instruct", "litert-community/SmolLM2-135M-Instruct"),
        fileName = "SmolLM2-360M-Instruct.litertlm",
        approxSizeBytes = 380_000_000L,
        minRecommendedRamMb = 2500,
        downloadUrl = "https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/main/SmolLM2-360M-Instruct.litertlm",
        expectedSha256 = "auto_verify_sha256",
        description = "Ultracompacto para download rápido e celulares com pouca RAM ou controle térmico ativo.",
        reasoningStyleLabel = "Ultracompacto & Leve",
        isPublicUngated = true
    );

    val recommended: Boolean
        get() = this == QWEN_2_5_1_5B_INT8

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

data class MkLocalModelRuntimeStatus(
    val selectedModel: MkLocalModelId = MkLocalModelId.QWEN_2_5_1_5B_INT8,
    val installedModelIds: Set<String> = emptySet(),
    val partialDownloadedBytesByModel: Map<String, Long> = emptyMap(),
    val modelSha256ById: Map<String, String> = emptyMap(),
    val isAutoModelSelectionEnabled: Boolean = true,
    val autoSelectionReason: String = "Selecionando o melhor modelo .litertlm real para a RAM do seu aparelho",
    val activeModelPath: String? = null,
    val activeModelVersion: String = "litertlm-real-v2",
    val activeModelSha256: String = "",
    val isEngineInitialized: Boolean = false,
    val isInitializing: Boolean = false,
    val activeBackend: String = "Gemini 3.8 Flash (Firebase AI)",
    val activeGeminiModelLabel: String = "Gemini 3.8 Flash",
    val isGeminiCloudAvailable: Boolean = true,
    val localTurnsSavedCount: Int = 0,
    val distilledKnowledgeCount: Int = 0,
    val estimatedTokensSavedLocally: Int = 0,
    val isDownloading: Boolean = false,
    val isReconnectingDownload: Boolean = false,
    val reconnectAttempt: Int = 0,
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
    val isOfflineReady: Boolean = false,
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

    val installedModelsCount: Int
        get() = installedModelIds.size

    fun isModelFileReady(modelId: MkLocalModelId): Boolean = modelId.id in installedModelIds

    fun partialBytesFor(modelId: MkLocalModelId): Long = partialDownloadedBytesByModel[modelId.id] ?: 0L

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

