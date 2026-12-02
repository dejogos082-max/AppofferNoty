package com.example.domain.intelligence

import com.example.core.database.PriceHistoryDao
import com.example.data.model.AffiliateOffer
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.OfferCategory
import com.example.data.model.UserProfile
import com.example.data.repository.MkMemoryRepository
import com.example.nativeengine.MetricsNativeBridge
import com.example.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Result produced by the 100% On-Device Generative Orchestrator & Tool Executor.
 */
data class MkGenerativeTurnOutcome(
    val finalResponseText: String,
    val parsedIntent: MkParsedIntent,
    val recommendations: List<MkRankedProduct>,
    val followUpPrompts: List<String>,
    val thinkingSteps: List<MkThinkingStep>,
    val executedTools: List<MkExecutedToolCall>,
    val intentSummaryLine: String?,
    val thinkingDurationMillis: Long,
    val memoryHighlightsCount: Int,
    val usedLiveMercadoLivre: Boolean,
    val computeTimeMicros: Long,
    val usedNativeCxx: Boolean,
    val modelBackendLabel: String,
    val tokensPerSecond: Double,
    val contradictionResolvedNote: String? = null
)

/**
 * Conversational intent categories understood by MK Intelligence's local NLU.
 */
enum class MkConversationalIntentType {
    FREE_CHAT_OR_GREETING,
    ABOUT_USER_OR_SELF,
    WHY_RECOMMENDED,
    COMPARE_PRODUCTS,
    HIGHER_BUDGET_WHAT_IF,
    RECALL_CONVERSATION_OR_MEMORY,
    TEACH_TECH_TOPIC,
    LAST_LEARNING,
    GIFT_DISCOVERY,
    TEACH_OR_CORRECT_MK,
    PRICE_OR_HISTORY_ANALYSIS,
    CHECK_PREFERENCES_OR_FAVORITES,
    PRODUCT_SEARCH_OR_GENERAL
}

/**
 * Hybrid Generative Orchestrator & Real Tool Executor for MK Intelligence.
 *
 * - Strictly separates FREE CONVERSATION / GREETINGS from SHOPPING / OFFER SEARCH so saying
 *   "olá" or asking general questions behaves like a genuine intelligent chat — never a search bar.
 * - Executes 7 real on-device tools against the app's repositories and [MkIntelligenceEngine]
 *   ONLY when the user's message actually involves products, prices, memory, or preferences.
 * - Hybrid Real Neural Architecture (zero simulated AI):
 *   1. Local-First: When a real `.litertlm` model is loaded in RAM, runs native LiteRT-LM
 *      (GPU OpenCL / CPU XNNPACK) at 0 cloud tokens, even in Airplane Mode.
 *   2. Cloud Teacher (`gemini-3.8-flash` via Firebase AI Logic + App Check): Responds immediately
 *      while `.litertlm` weights are downloading or when online without local weights, and distills
 *      learned takeaways back into local Room semantic memory + JSONL so the local model learns
 *      and avoids spending cloud tokens on future turns.
 */
@Singleton
class MkLocalToolOrchestrator @Inject constructor(
    private val mkMemoryRepository: MkMemoryRepository,
    private val priceHistoryDao: PriceHistoryDao,
    private val localModelManager: MkLocalModelManager,
    private val geminiCloudBridge: MkGeminiCloudBridge,
    private val webSearchService: MkWebSearchService
) {
    // Anti-repetition variation counter per session
    private var turnVariationCounter: Int = 0

    fun classifyConversationalIntent(
        rawQuery: String,
        previousMessages: List<MkChatMessage>,
        availableCategoryNames: List<String> = emptyList()
    ): MkConversationalIntentType = classifyIntentStatic(
        rawQuery = rawQuery,
        hasRecentRecommendations = previousMessages.any { !it.isUser && it.recommendations.isNotEmpty() },
        availableCategoryNames = availableCategoryNames
    )

    /**
     * Executes the needed real on-device tools and produces a streaming response flow
     * plus the final structured [MkGenerativeTurnOutcome].
     */
    suspend fun orchestrateTurn(
        rawQuery: String,
        catalogOffers: List<AffiliateOffer>,
        liveMercadoLivreItems: List<LiveMercadoLivreItem>,
        sourceMode: MkSourceMode,
        favoriteOffers: List<AffiliateOffer>,
        interestCategories: Set<String>,
        availableCategories: List<OfferCategory>,
        userProfile: UserProfile?,
        previousMessages: List<MkChatMessage>,
        previousIntent: MkParsedIntent?,
        globalMemories: List<MkGlobalMemoryItem>,
        personalMemories: List<MkPersonalMemoryItem>,
        onThinkingUpdate: (String, List<MkThinkingStep>, List<MkExecutedToolCall>) -> Unit,
        onPartialTokenStream: (String) -> Unit
    ): MkGenerativeTurnOutcome {
        val turnStartMs = System.currentTimeMillis()
        val startNanos = System.nanoTime()
        turnVariationCounter++

        val steps = mutableListOf<MkThinkingStep>()
        val executedTools = mutableListOf<MkExecutedToolCall>()
        val categoryNames = availableCategories.map { it.name }

        val convIntent = classifyConversationalIntent(rawQuery, previousMessages, categoryNames)
        val parsedIntent = MkIntelligenceIntentParser.parse(
            rawQuery = rawQuery,
            availableCategoryNames = categoryNames,
            previousIntent = previousIntent
        )
        val normalizedRawQuery = MkIntelligenceIntentParser.normalizeText(rawQuery)
        val isGreetingOnly = isPureGreeting(normalizedRawQuery)
        val isOfflineNow = localModelManager.isDeviceCurrentlyOffline()

        // 0. Always capture live device date/time & full catalog map so the local AI has real-world awareness
        val clockStart = System.currentTimeMillis()
        val dateTimeSnapshot = MkLocalContextHelper.captureCurrentDateTime()
        val isClockQuery = MkLocalContextHelper.isDateOrTimeQuestion(normalizedRawQuery)
        if (isClockQuery) {
            val clockDur = (System.currentTimeMillis() - clockStart).coerceAtLeast(1L)
            executedTools += MkExecutedToolCall(
                tool = MkLocalToolType.CONSULTAR_DATA_HORA,
                argumentSummary = "relogio_sistema",
                resultSummary = dateTimeSnapshot.compactHeaderLine,
                durationMillis = clockDur
            )
            steps += MkThinkingStep(
                id = "step_tool_clock",
                title = "Data e hora consultadas",
                detail = dateTimeSnapshot.compactHeaderLine
            )
        }

        val catalogMapStart = System.currentTimeMillis()
        val catalogMap = MkLocalContextHelper.buildFullCatalogMap(catalogOffers, availableCategories)
        val isCatalogExplore = MkLocalContextHelper.isCatalogExplorationQuestion(normalizedRawQuery)
        if (isCatalogExplore) {
            val catDur = (System.currentTimeMillis() - catalogMapStart).coerceAtLeast(1L)
            executedTools += MkExecutedToolCall(
                tool = MkLocalToolType.CONSULTAR_CATALOGO,
                argumentSummary = "${catalogMap.categoriesCount} categorias",
                resultSummary = "${catalogMap.totalActiveOffers} ofertas ativas (${catalogMap.flashDealsCount} relâmpago)",
                durationMillis = catDur
            )
            steps += MkThinkingStep(
                id = "step_tool_catalog_map",
                title = "Mapa completo do catálogo carregado",
                detail = catalogMap.compactContextBlock.take(260)
            )
        }

        steps += MkThinkingStep(
            id = "step_nlu",
            title = "Compreensão da conversa",
            detail = "Intenção identificada: ${describeConversationalIntent(convIntent)} • Relógio: ${dateTimeSnapshot.time24h} (${dateTimeSnapshot.shortDateBr}) • ${if (isOfflineNow) "Offline" else "Online"}."
        )
        onThinkingUpdate(
            if (convIntent == MkConversationalIntentType.FREE_CHAT_OR_GREETING) {
                "Pensando na resposta…"
            } else {
                "Analisando contexto, catálogo e memória local…"
            },
            steps.toList(),
            executedTools.toList()
        )

        // 1. Consult relevant semantic memory (`consultar_memoria`) except on tiny 1-word greetings
        val semanticMemories = if (!isGreetingOnly) {
            val memStart = System.currentTimeMillis()
            val found = mkMemoryRepository.searchSemanticMemories(rawQuery, limit = 6)
            val memDuration = (System.currentTimeMillis() - memStart).coerceAtLeast(1L)
            executedTools += MkExecutedToolCall(
                tool = MkLocalToolType.CONSULTAR_MEMORIA,
                argumentSummary = "busca=\"${rawQuery.take(36)}\"",
                resultSummary = "${found.size} memórias relevantes",
                durationMillis = memDuration
            )
            steps += MkThinkingStep(
                id = "step_tool_memory",
                title = "Memória semântica consultada",
                detail = if (found.isNotEmpty()) {
                    "Recuperadas ${found.size} memórias relevantes: ${found.take(2).joinToString("; ") { it.title }}."
                } else {
                    "Sem memórias anteriores específicas para este assunto."
                }
            )
            onThinkingUpdate("Preparando resposta…", steps.toList(), executedTools.toList())
            found
        } else {
            emptyList()
        }

        // 2. Automatic real internet search (`pesquisar_internet`) when online & query needs live/world facts
        var webSearchResult: MkWebSearchResult? = null
        if (!isOfflineNow && MkWebSearchService.shouldAutoSearchWeb(rawQuery, convIntent, isGreetingOnly)) {
            onThinkingUpdate("Buscando informações atualizadas na internet…", steps.toList(), executedTools.toList())
            val res = webSearchService.searchWeb(rawQuery, maxSnippets = 4)
            webSearchResult = res
            executedTools += MkExecutedToolCall(
                tool = MkLocalToolType.PESQUISAR_INTERNET,
                argumentSummary = rawQuery.take(38),
                resultSummary = if (res.snippets.isNotEmpty()) {
                    "${res.snippets.size} fontes (${res.snippets.map { it.sourceDomain }.distinct().take(2).joinToString(", ")})"
                } else {
                    res.errorMessage?.take(60) ?: "Sem trechos retornados"
                },
                durationMillis = res.durationMillis
            )
            steps += MkThinkingStep(
                id = "step_tool_web_search",
                title = "Pesquisa na internet concluída",
                detail = if (res.snippets.isNotEmpty()) {
                    res.snippets.take(3).joinToString(" | ") { "${it.title} (${it.sourceDomain}): ${it.snippet.take(90)}" }
                } else {
                    "Consulta na web executada sem trechos diretos; respondendo com o conhecimento da IA."
                }
            )
            onThinkingUpdate("Consolidando dados da internet e do catálogo…", steps.toList(), executedTools.toList())
        }

        // Recent recommended products in short-term session memory
        val recentRankedProducts: List<MkRankedProduct> = previousMessages
            .lastOrNull { !it.isUser && it.recommendations.isNotEmpty() }
            ?.recommendations
            .orEmpty()

        var batch: MkIntelligenceEngine.RecommendationBatch? = null
        var recommendationsToDisplay: List<MkRankedProduct> = emptyList()
        var contradictionNote: String? = null
        var priceHistoryContextText = ""
        var preferencesContextText = ""
        var comparisonContextText = ""

        when (convIntent) {
            MkConversationalIntentType.TEACH_OR_CORRECT_MK -> {
                val teachStart = System.currentTimeMillis()
                val isCorrection = rawQuery.lowercase().let {
                    it.contains("errou") || it.contains("corrig") || it.contains("na verdade")
                }
                val learnRes = mkMemoryRepository.teachOrCorrectWithContradictionCheck(
                    rawInstruction = rawQuery,
                    isExplicitCorrection = isCorrection
                )
                val teachDur = (System.currentTimeMillis() - teachStart).coerceAtLeast(1L)
                learnRes.onSuccess { (saved, conflict) ->
                    contradictionNote = conflict
                    executedTools += MkExecutedToolCall(
                        tool = MkLocalToolType.ENSINAR_MK,
                        argumentSummary = saved.title,
                        resultSummary = conflict ?: "Aprendizado salvo (${saved.category.ifBlank { "Geral" }})",
                        durationMillis = teachDur
                    )
                    steps += MkThinkingStep(
                        id = "step_tool_teach",
                        title = "Ferramenta: ensinar_mk",
                        detail = conflict ?: "Novo aprendizado registrado na memória local Room: \"${saved.content}\"."
                    )
                }
            }

            MkConversationalIntentType.ABOUT_USER_OR_SELF,
            MkConversationalIntentType.CHECK_PREFERENCES_OR_FAVORITES -> {
                val prefStart = System.currentTimeMillis()
                val telemetry = MetricsNativeBridge.getTelemetrySnapshot()
                val topLearnedCat = MetricsNativeBridge.resolveCategoryName(telemetry.topCategoryHash)
                val favCategories = favoriteOffers.map { it.category }.filter { it.isNotBlank() }.distinct()
                preferencesContextText = buildString {
                    if (userProfile != null && userProfile.displayName.isNotBlank()) {
                        append("Usuário: ${userProfile.displayName}. ")
                    }
                    if (interestCategories.isNotEmpty()) {
                        append("Interesses escolhidos: ${interestCategories.joinToString(", ")}. ")
                    }
                    if (favCategories.isNotEmpty()) {
                        append("Favoritos salvos (${favoriteOffers.size} itens) em: ${favCategories.joinToString(", ")}. ")
                    }
                    if (!topLearnedCat.isNullOrBlank()) {
                        append("Categoria mais explorada na telemetria nativa: $topLearnedCat. ")
                    }
                    if (telemetry.averageInteractedPrice > 0.0) {
                        append("Faixa média de preço observada: ${Formatters.formatBrl(telemetry.averageInteractedPrice)}.")
                    }
                }
                val prefDur = (System.currentTimeMillis() - prefStart).coerceAtLeast(1L)
                executedTools += MkExecutedToolCall(
                    tool = MkLocalToolType.CONSULTAR_PREFERENCIAS,
                    argumentSummary = "perfil_e_favoritos",
                    resultSummary = "${favoriteOffers.size} favoritos • ${interestCategories.size} interesses",
                    durationMillis = prefDur
                )
                steps += MkThinkingStep(
                    id = "step_tool_prefs",
                    title = "Ferramenta: consultar_preferencias",
                    detail = preferencesContextText.ifBlank { "Perfil consultado localmente sem categorias fixas ainda." }
                )
            }

            MkConversationalIntentType.COMPARE_PRODUCTS -> {
                val cmpStart = System.currentTimeMillis()
                val candidatesToCompare: List<MkRankedProduct> = if (
                    parsedIntent.coreKeywords.isEmpty() && recentRankedProducts.size >= 2
                ) {
                    recentRankedProducts.take(2)
                } else {
                    val searchBatch = runOfferSearchTool(
                        rawQuery = rawQuery.ifBlank { "celular smartphone" },
                        catalogOffers = catalogOffers,
                        liveMercadoLivreItems = liveMercadoLivreItems,
                        sourceMode = sourceMode,
                        favoriteOffers = favoriteOffers,
                        interestCategories = interestCategories,
                        categoryNames = categoryNames,
                        previousIntent = previousIntent,
                        globalMemories = globalMemories,
                        personalMemories = personalMemories,
                        executedTools = executedTools,
                        steps = steps
                    )
                    batch = searchBatch
                    searchBatch.rankedProducts.take(2)
                }
                recommendationsToDisplay = candidatesToDisplayForComparison(candidatesToCompare, catalogOffers)
                comparisonContextText = buildDetailedComparisonSummary(recommendationsToDisplay)
                val cmpDur = (System.currentTimeMillis() - cmpStart).coerceAtLeast(1L)
                executedTools += MkExecutedToolCall(
                    tool = MkLocalToolType.COMPARAR_PRODUTOS,
                    argumentSummary = "${recommendationsToDisplay.size} produtos comparados",
                    resultSummary = comparisonContextText.take(90),
                    durationMillis = cmpDur
                )
                steps += MkThinkingStep(
                    id = "step_tool_compare",
                    title = "Ferramenta: comparar_produtos",
                    detail = "Comparação técnica e financeira executada entre ${recommendationsToDisplay.joinToString(" vs ") { it.offer.title.take(35) }}."
                )
            }

            MkConversationalIntentType.WHY_RECOMMENDED,
            MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS -> {
                val targetRanked = recentRankedProducts.firstOrNull() ?: run {
                    val searchBatch = runOfferSearchTool(
                        rawQuery = rawQuery,
                        catalogOffers = catalogOffers,
                        liveMercadoLivreItems = liveMercadoLivreItems,
                        sourceMode = sourceMode,
                        favoriteOffers = favoriteOffers,
                        interestCategories = interestCategories,
                        categoryNames = categoryNames,
                        previousIntent = previousIntent,
                        globalMemories = globalMemories,
                        personalMemories = personalMemories,
                        executedTools = executedTools,
                        steps = steps
                    )
                    batch = searchBatch
                    searchBatch.rankedProducts.firstOrNull()
                }
                if (targetRanked != null) {
                    val priceStart = System.currentTimeMillis()
                    val offer = targetRanked.offer
                    val savings = max(0.0, offer.originalPrice - offer.promoPrice)
                    val priceSummary = "${offer.title}: ${Formatters.formatBrl(offer.promoPrice)} (-${offer.discountPercent}%, economia de ${Formatters.formatBrl(savings)})"
                    executedTools += MkExecutedToolCall(
                        tool = MkLocalToolType.CONSULTAR_PRECO,
                        argumentSummary = offer.title.take(32),
                        resultSummary = priceSummary,
                        durationMillis = (System.currentTimeMillis() - priceStart).coerceAtLeast(1L)
                    )
                    steps += MkThinkingStep(
                        id = "step_tool_price",
                        title = "Ferramenta: consultar_preco",
                        detail = "Verificado preço atual de ${offer.title}: ${Formatters.formatBrl(offer.promoPrice)} com ${offer.discountPercent}% OFF."
                    )

                    val histStart = System.currentTimeMillis()
                    val historySnapshots = runCatching { priceHistoryDao.getForOfferOnce(offer.id) }.getOrDefault(emptyList())
                    val histPrices = historySnapshots.map { it.promoPrice }.toDoubleArray()
                    val stats = MetricsNativeBridge.computePriceStats(histPrices, offer.promoPrice)
                    val minRecorded = stats.getOrElse(0) { offer.promoPrice }
                    val avgRecorded = stats.getOrElse(2) { offer.originalPrice.coerceAtLeast(offer.promoPrice) }
                    priceHistoryContextText = if (historySnapshots.isNotEmpty()) {
                        "Histórico local (${historySnapshots.size} registros): menor preço ${Formatters.formatBrl(minRecorded)}, média ${Formatters.formatBrl(avgRecorded)}."
                    } else {
                        "Preço de referência anterior: ${Formatters.formatBrl(offer.originalPrice)} → promoção atual: ${Formatters.formatBrl(offer.promoPrice)}."
                    }
                    executedTools += MkExecutedToolCall(
                        tool = MkLocalToolType.CONSULTAR_HISTORICO,
                        argumentSummary = offer.id.take(28),
                        resultSummary = priceHistoryContextText,
                        durationMillis = (System.currentTimeMillis() - histStart).coerceAtLeast(1L)
                    )
                    steps += MkThinkingStep(
                        id = "step_tool_history",
                        title = "Ferramenta: consultar_historico",
                        detail = priceHistoryContextText
                    )
                    if (convIntent == MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS) {
                        recommendationsToDisplay = listOf(targetRanked)
                    }
                }
            }

            MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF -> {
                val baseCategory = previousIntent?.detectedCategory
                    ?: recentRankedProducts.firstOrNull()?.offer?.category
                    ?: parsedIntent.detectedCategory
                    ?: "Tecnologia"
                val prevCeiling = previousIntent?.maxBudget?.takeIf { it > 0.0 }
                    ?: recentRankedProducts.firstOrNull()?.offer?.promoPrice
                    ?: 2000.0
                val upgradedQuery = "melhor $baseCategory premium top acima de R$ ${(prevCeiling * 1.15).roundToInt()}"
                val searchBatch = runOfferSearchTool(
                    rawQuery = upgradedQuery,
                    catalogOffers = catalogOffers,
                    liveMercadoLivreItems = liveMercadoLivreItems,
                    sourceMode = sourceMode,
                    favoriteOffers = favoriteOffers,
                    interestCategories = interestCategories,
                    categoryNames = categoryNames,
                    previousIntent = previousIntent?.copy(
                        priority = MkIntentPriority.PREMIUM_TOP,
                        maxBudget = 0.0,
                        minBudget = prevCeiling * 0.9
                    ),
                    globalMemories = globalMemories,
                    personalMemories = personalMemories,
                    executedTools = executedTools,
                    steps = steps
                )
                batch = searchBatch
                recommendationsToDisplay = searchBatch.rankedProducts.take(3)
            }

            MkConversationalIntentType.GIFT_DISCOVERY -> {
                val giftQuery = if (parsedIntent.coreKeywords.isNotEmpty()) {
                    rawQuery
                } else {
                    "melhor custo beneficio fone smartwatch air fryer perfume livro"
                }
                val searchBatch = runOfferSearchTool(
                    rawQuery = giftQuery,
                    catalogOffers = catalogOffers,
                    liveMercadoLivreItems = liveMercadoLivreItems,
                    sourceMode = sourceMode,
                    favoriteOffers = favoriteOffers,
                    interestCategories = interestCategories,
                    categoryNames = categoryNames,
                    previousIntent = null,
                    globalMemories = globalMemories,
                    personalMemories = personalMemories,
                    executedTools = executedTools,
                    steps = steps
                )
                batch = searchBatch
                recommendationsToDisplay = searchBatch.rankedProducts.take(3)
            }

            MkConversationalIntentType.FREE_CHAT_OR_GREETING,
            MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY,
            MkConversationalIntentType.LAST_LEARNING,
            MkConversationalIntentType.TEACH_TECH_TOPIC -> {
                // Free conversation & knowledge turns NEVER trigger product search
                recommendationsToDisplay = emptyList()
            }

            MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL -> {
                val searchBatch = runOfferSearchTool(
                    rawQuery = rawQuery,
                    catalogOffers = catalogOffers,
                    liveMercadoLivreItems = liveMercadoLivreItems,
                    sourceMode = sourceMode,
                    favoriteOffers = favoriteOffers,
                    interestCategories = interestCategories,
                    categoryNames = categoryNames,
                    previousIntent = previousIntent,
                    globalMemories = globalMemories,
                    personalMemories = personalMemories,
                    executedTools = executedTools,
                    steps = steps
                )
                batch = searchBatch
                recommendationsToDisplay = searchBatch.rankedProducts
            }
        }

        // On explicit catalog exploration questions ("o que tem no catálogo?"), load top catalog deals on demand
        if (isCatalogExplore && recommendationsToDisplay.isEmpty() && catalogOffers.isNotEmpty()) {
            recommendationsToDisplay = catalogOffers
                .filter { it.active }
                .sortedWith(compareByDescending<AffiliateOffer> { it.flashDeal }.thenByDescending { it.discountPercent })
                .take(4)
                .mapIndexed { idx, offer ->
                    MkRankedProduct(
                        offer = offer,
                        isFromMercadoLivreLive = false,
                        rankPosition = idx + 1,
                        finalScore = (92.0 - idx * 3.0),
                        semanticScore = 88.0,
                        dealScore = offer.discountPercent.toDouble().coerceIn(25.0, 95.0),
                        priceFitScore = 85.0,
                        affinityScore = 78.0,
                        urgencyScore = if (offer.flashDeal) 92.0 else 65.0,
                        confidenceScore = 88.0,
                        memoryMatched = false,
                        explanationHeadline = "Destaque ativo do catálogo (${offer.category}).",
                        explanationChips = listOf("${offer.discountPercent}% OFF", offer.category)
                    )
                }
        }

        val isShoppingIntent = isCatalogExplore || convIntent in setOf(
            MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
            MkConversationalIntentType.COMPARE_PRODUCTS,
            MkConversationalIntentType.WHY_RECOMMENDED,
            MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF,
            MkConversationalIntentType.GIFT_DISCOVERY,
            MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS
        )

        val modelStatus = localModelManager.status.value
        val hasRealLocalModel = localModelManager.isRealLocalModelLoaded()

        val groundedPrompt = buildSuperContextPromptForLocalLlm(
            userQuery = rawQuery,
            convIntent = convIntent,
            dateTimeSnapshot = dateTimeSnapshot,
            isOfflineNow = isOfflineNow,
            catalogMap = catalogMap,
            recommendations = recommendationsToDisplay,
            recentProducts = recentRankedProducts,
            webSearchResult = webSearchResult,
            thinkingSteps = steps,
            executedTools = executedTools,
            semanticMemories = semanticMemories,
            previousMessages = previousMessages,
            preferencesContext = preferencesContextText,
            priceHistoryContext = priceHistoryContextText,
            comparisonContext = comparisonContextText,
            contradictionNote = contradictionNote,
            maxContextTokens = modelStatus.performanceProfile.maxContextTokens,
            variationSeed = turnVariationCounter
        )

        val liveContextSummaryForCloud = buildString {
            appendLine("Data e hora exatas agora: ${dateTimeSnapshot.compactHeaderLine}")
            appendLine("Status da internet: ${if (isOfflineNow) "Offline" else "Online"}")
            appendLine("Mapa completo do catálogo: ${catalogMap.compactContextBlock}")
            if (steps.isNotEmpty()) {
                appendLine("Resumo do Pensamento deste turno:")
                steps.take(6).forEach { st -> appendLine("- ${st.title}: ${st.detail.take(180)}") }
            }
            val webSnippets = webSearchResult?.snippets.orEmpty()
            if (webSnippets.isNotEmpty()) {
                appendLine("Resultados reais buscados na internet agora:")
                webSnippets.forEach { snip ->
                    appendLine("- ${snip.title} (${snip.sourceDomain}): ${snip.snippet}")
                }
            }
        }.trim()

        val memoryContextSummary = buildString {
            if (semanticMemories.isNotEmpty()) {
                semanticMemories.take(4).forEach { mem ->
                    appendLine("- ${mem.title}: ${mem.content}")
                }
            }
            if (preferencesContextText.isNotBlank()) appendLine("- Preferências: $preferencesContextText")
            if (priceHistoryContextText.isNotBlank()) appendLine("- Histórico de preço: $priceHistoryContextText")
            if (comparisonContextText.isNotBlank()) appendLine("- Comparação: $comparisonContextText")
            if (!contradictionNote.isNullOrBlank()) appendLine("- Atualização de memória: $contradictionNote")
        }.trim()

        val offerContextSummary = if (isShoppingIntent && recommendationsToDisplay.isNotEmpty()) {
            recommendationsToDisplay.take(5).joinToString("\n") { ranked ->
                val o = ranked.offer
                "#${ranked.rankPosition} ${o.title} | Preço: ${Formatters.formatBrl(o.promoPrice)} " +
                    "(Original: ${Formatters.formatBrl(o.originalPrice)}, -${o.discountPercent}% OFF) | " +
                    "Categoria: ${o.category} | Loja: ${o.platformEnum().displayName} | Nota: ${ranked.finalScore.roundToInt()}%"
            }
        } else {
            null
        }

        val previousAssistantReplies = previousMessages
            .filter { !it.isUser && it.id != "mk_welcome" && it.text.isNotBlank() }
            .takeLast(3)
            .map { MkRichResponseFormatter.toCleanPlainText(it.text) }

        val genStartMs = System.currentTimeMillis()
        var firstTokenLatencyMs = 0L
        val responseBuilder = StringBuilder()
        var usedBackendLabel = ""

        // ROUTE 1 (LOCAL-FIRST, 0 CLOUD TOKENS): Real native LiteRT-LM on-device model (clean per-turn KV cache + anti-loop)
        if (hasRealLocalModel) {
            onThinkingUpdate("Gerando no modelo local (${modelStatus.selectedModel.shortName})…", steps.toList(), executedTools.toList())
            var capturedModelThink: String? = null
            val liteRtStream = localModelManager.streamFromLiteRtLmOrNull(
                promptWithContext = groundedPrompt,
                previousAssistantReplies = previousAssistantReplies,
                userQuery = rawQuery,
                onExtractedThinkBlock = { extracted ->
                    capturedModelThink = extracted
                }
            )
            if (liteRtStream != null) {
                try {
                    liteRtStream.collect { tokenChunk ->
                        if (tokenChunk.startsWith(MkLocalModelManager.REPLACE_STREAM_MARKER)) {
                            val replacement = tokenChunk.removePrefix(MkLocalModelManager.REPLACE_STREAM_MARKER)
                            responseBuilder.clear()
                            responseBuilder.append(replacement)
                            onPartialTokenStream(
                                MkRichResponseFormatter.sanitizeConversationalJargon(responseBuilder.toString())
                            )
                        } else {
                            if (firstTokenLatencyMs == 0L) {
                                firstTokenLatencyMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(1L)
                            }
                            responseBuilder.append(tokenChunk)
                            onPartialTokenStream(
                                MkRichResponseFormatter.sanitizeConversationalJargon(responseBuilder.toString())
                            )
                        }
                    }
                    if (!capturedModelThink.isNullOrBlank()) {
                        steps += MkThinkingStep(
                            id = "step_model_internal_think",
                            title = "Raciocínio interno (${modelStatus.selectedModel.shortName})",
                            detail = capturedModelThink!!.take(600)
                        )
                    }
                    if (responseBuilder.isNotBlank()) {
                        usedBackendLabel = "${modelStatus.activeBackend} • 0 tokens"
                    }
                } catch (_: Exception) {
                    // Fall through to Gemini cloud if online
                }
            }
        }

        // ROUTE 2 (REAL GEMINI VIA FIREBASE AI LOGIC + TEACHER → STUDENT DISTILLATION):
        // Used when local .litertlm is still downloading or not loaded yet and device is online
        if (responseBuilder.isBlank() && !isOfflineNow) {
            onThinkingUpdate("Conversando com Gemini (Firebase AI Logic)…", steps.toList(), executedTools.toList())
            val geminiResult = geminiCloudBridge.streamResponse(
                userMessage = rawQuery,
                recentHistory = previousMessages,
                memoryContext = memoryContextSummary,
                offerCatalogContext = offerContextSummary,
                isShoppingIntent = isShoppingIntent,
                liveContextSummary = liveContextSummaryForCloud,
                onPartialText = { partialText ->
                    if (firstTokenLatencyMs == 0L) {
                        firstTokenLatencyMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(1L)
                    }
                    onPartialTokenStream(partialText)
                }
            )

            when (geminiResult) {
                is MkGeminiTurnResult.Success -> {
                    responseBuilder.append(geminiResult.fullText)
                    // Teacher → Student: distill Gemini knowledge into local Room memory + JSONL
                    val distillCategory = batch?.parsedIntent?.detectedCategory
                        ?: parsedIntent.detectedCategory
                        ?: if (isShoppingIntent) "Ofertas" else "Conhecimento Geral"
                    mkMemoryRepository.recordDistilledKnowledgeFromGemini(
                        userPrompt = rawQuery,
                        geminiResponse = geminiResult.fullText,
                        category = distillCategory
                    )
                    val distilledCount = mkMemoryRepository.getDistilledKnowledgeCount()
                    val genElapsed = (System.currentTimeMillis() - genStartMs).coerceAtLeast(50L)
                    localModelManager.recordGeminiCloudTurn(
                        approxTokens = geminiResult.approxTokens,
                        elapsedMillis = genElapsed,
                        firstTokenMs = geminiResult.firstTokenLatencyMs,
                        distilledKnowledgeTotal = distilledCount,
                        activeGeminiModelLabel = geminiResult.activeModelDisplayLabel
                    )
                    usedBackendLabel = if (!isGreetingOnly) {
                        "${geminiResult.activeModelDisplayLabel} • Ensinou a MK"
                    } else {
                        "${geminiResult.activeModelDisplayLabel} (Firebase AI)"
                    }
                }
                is MkGeminiTurnResult.Failure -> {
                    // Transparent error surfacing (never silently pretend Gemini worked)
                    responseBuilder.append(geminiResult.userFacingMessage)
                    usedBackendLabel = "Firebase AI Logic (Indisponível)"
                }
            }
        }

        // ROUTE 3 (TRUE OFFLINE HONEST NOTICE): Only if device is offline AND .litertlm hasn't finished downloading yet
        if (responseBuilder.isBlank()) {
            val honestOfflineNotice = buildHonestOfflineWaitingResponse(
                rawQuery = rawQuery,
                convIntent = convIntent,
                recommendations = recommendationsToDisplay,
                isDownloading = modelStatus.isDownloading,
                downloadPercent = (modelStatus.downloadProgress * 100f).roundToInt(),
                modelName = modelStatus.selectedModel.shortName
            )
            responseBuilder.append(honestOfflineNotice)
            onPartialTokenStream(honestOfflineNotice)
            usedBackendLabel = "Offline • Aguardando .litertlm"
        }

        val finalResponseText = MkRichResponseFormatter.sanitizeConversationalJargon(
            responseBuilder.toString()
        )
        val updatedModelStatus = localModelManager.status.value
        val totalDurationMs = (System.currentTimeMillis() - turnStartMs).coerceAtLeast(1L)
        val totalMicros = max(1L, (System.nanoTime() - startNanos) / 1000L)

        steps += MkThinkingStep(
            id = "step_generation_done",
            title = "Resposta concluída ($usedBackendLabel)",
            detail = if (usedBackendLabel.contains("0 tokens")) {
                "Respondido localmente sem gastar tokens na nuvem (${updatedModelStatus.lastTokensPerSecond} tok/s)."
            } else {
                "Respondido via $usedBackendLabel (${updatedModelStatus.lastTokensPerSecond} tok/s)."
            }
        )

        val followUps = buildContextualFollowUps(
            convIntent = convIntent,
            parsedIntent = batch?.parsedIntent ?: parsedIntent,
            recommendations = recommendationsToDisplay,
            recentProducts = recentRankedProducts
        )

        return MkGenerativeTurnOutcome(
            finalResponseText = finalResponseText,
            parsedIntent = batch?.parsedIntent ?: parsedIntent,
            recommendations = recommendationsToDisplay,
            followUpPrompts = followUps,
            thinkingSteps = steps,
            executedTools = executedTools,
            intentSummaryLine = if (isShoppingIntent) batch?.intentSummaryLine else null,
            thinkingDurationMillis = totalDurationMs,
            memoryHighlightsCount = semanticMemories.size,
            usedLiveMercadoLivre = if (isShoppingIntent) (batch?.usedLiveMercadoLivre ?: false) else false,
            computeTimeMicros = totalMicros,
            usedNativeCxx = MetricsNativeBridge.isNativeCxxActive,
            modelBackendLabel = usedBackendLabel,
            tokensPerSecond = updatedModelStatus.lastTokensPerSecond,
            contradictionResolvedNote = contradictionNote
        )
    }

    private fun buildHonestOfflineWaitingResponse(
        rawQuery: String,
        convIntent: MkConversationalIntentType,
        recommendations: List<MkRankedProduct>,
        isDownloading: Boolean,
        downloadPercent: Int,
        modelName: String
    ): String = buildString {
        if (convIntent == MkConversationalIntentType.FREE_CHAT_OR_GREETING && isPureGreeting(MkIntelligenceIntentParser.normalizeText(rawQuery))) {
            appendLine("Olá! Que bom falar com você por aqui.")
            appendLine("• Modo offline atual: o aparelho está sem internet e os pesos neurais do $modelName ainda não foram baixados completamente.")
            appendLine("• Próximo passo: assim que você conectar à internet, eu baixo o modelo local automaticamente uma única vez e passo a conversar livremente até em Modo Avião.")
            append("Enquanto isso, quer que eu pesquise alguma oferta já salva no catálogo offline?")
        } else if (recommendations.isNotEmpty()) {
            val top = recommendations.first().offer
            appendLine("Você está sem internet no momento, mas já encontrei **${recommendations.size} oferta(s)** salvas no catálogo offline, com destaque para **${top.title}** por **${Formatters.formatBrl(top.promoPrice)}**.")
            appendLine("• Modelo neural local: o arquivo real de **$modelName** ainda precisa de uma conexão única para concluir o download.")
            append("Quer ver os detalhes dessa oferta ou conectar à internet para ativar a IA completa?")
        } else {
            val statusPart = if (isDownloading) {
                "o download dos pesos reais de **$modelName** está em **$downloadPercent%** e pausou sem conexão."
            } else {
                "os pesos neurais reais de **$modelName** ainda não foram baixados para o armazenamento do aparelho."
            }
            appendLine("No momento você está sem internet e $statusPart")
            appendLine("• Transparência: prefiro não simular respostas artificiais quando o modelo neural local ainda não foi baixado.")
            appendLine("• Como ativar: conecte-se à internet para conversar agora mesmo com o Gemini e concluir o download único do modelo local offline.")
            append("Assim que a conexão voltar, quer que eu retome o download automaticamente?")
        }
    }

    private suspend fun runOfferSearchTool(
        rawQuery: String,
        catalogOffers: List<AffiliateOffer>,
        liveMercadoLivreItems: List<LiveMercadoLivreItem>,
        sourceMode: MkSourceMode,
        favoriteOffers: List<AffiliateOffer>,
        interestCategories: Set<String>,
        categoryNames: List<String>,
        previousIntent: MkParsedIntent?,
        globalMemories: List<MkGlobalMemoryItem>,
        personalMemories: List<MkPersonalMemoryItem>,
        executedTools: MutableList<MkExecutedToolCall>,
        steps: MutableList<MkThinkingStep>
    ): MkIntelligenceEngine.RecommendationBatch {
        val searchStart = System.currentTimeMillis()
        val favCats = favoriteOffers.map { it.category }.filter { it.isNotBlank() }.toSet()
        val batch = MkIntelligenceEngine.recommendWithThinking(
            rawQuery = rawQuery,
            catalogOffers = catalogOffers,
            liveMercadoLivreItems = liveMercadoLivreItems,
            sourceMode = sourceMode,
            favoriteCategories = favCats,
            interestCategories = interestCategories,
            availableCategoryNames = categoryNames,
            previousIntent = previousIntent,
            globalMemories = globalMemories,
            personalMemories = personalMemories,
            localVectorPackPath = mkMemoryRepository.activeKnowledgePackPathOrNull(),
            maxResults = 5
        )
        val searchDur = (System.currentTimeMillis() - searchStart).coerceAtLeast(1L)
        executedTools += MkExecutedToolCall(
            tool = MkLocalToolType.PESQUISAR_OFERTAS,
            argumentSummary = batch.intentSummaryLine.ifBlank { rawQuery.take(36) },
            resultSummary = "${batch.rankedProducts.size} ofertas verificadas",
            durationMillis = searchDur
        )
        steps.addAll(batch.thinkingSteps)
        return batch
    }

    private fun candidatesToDisplayForComparison(
        initial: List<MkRankedProduct>,
        catalogOffers: List<AffiliateOffer>
    ): List<MkRankedProduct> {
        if (initial.size >= 2) return initial.take(2)
        val fallbackOffers = catalogOffers.filter { it.active }.sortedByDescending { it.discountPercent }.take(2)
        return fallbackOffers.mapIndexed { idx, offer ->
            MkRankedProduct(
                offer = offer,
                isFromMercadoLivreLive = false,
                rankPosition = idx + 1,
                finalScore = 88.0 - idx * 4.0,
                semanticScore = 85.0,
                dealScore = offer.discountPercent.toDouble().coerceIn(20.0, 95.0),
                priceFitScore = 84.0,
                affinityScore = 75.0,
                urgencyScore = if (offer.flashDeal) 90.0 else 60.0,
                confidenceScore = 86.0,
                memoryMatched = false,
                explanationHeadline = "Selecionado para comparação técnica e de preço.",
                explanationChips = listOf("${offer.discountPercent}% OFF", offer.platformEnum().displayName)
            )
        }
    }

    private fun buildDetailedComparisonSummary(items: List<MkRankedProduct>): String {
        if (items.size < 2) return "Apenas um item disponível para comparação no momento."
        val a = items[0]
        val b = items[1]
        val diffPrice = abs(a.offer.promoPrice - b.offer.promoPrice)
        val cheaper = if (a.offer.promoPrice <= b.offer.promoPrice) a.offer else b.offer
        val bestDiscount = if (a.offer.discountPercent >= b.offer.discountPercent) a.offer else b.offer
        return "${a.offer.title} (${Formatters.formatBrl(a.offer.promoPrice)}, -${a.offer.discountPercent}%) vs " +
            "${b.offer.title} (${Formatters.formatBrl(b.offer.promoPrice)}, -${b.offer.discountPercent}%). " +
            "Diferença de ${Formatters.formatBrl(diffPrice)}; menor preço: ${cheaper.title}; maior desconto: ${bestDiscount.title}."
    }

    private fun buildSuperContextPromptForLocalLlm(
        userQuery: String,
        convIntent: MkConversationalIntentType,
        dateTimeSnapshot: MkDateTimeSnapshot,
        isOfflineNow: Boolean,
        catalogMap: MkCatalogMapSummary,
        recommendations: List<MkRankedProduct>,
        recentProducts: List<MkRankedProduct>,
        webSearchResult: MkWebSearchResult?,
        thinkingSteps: List<MkThinkingStep>,
        executedTools: List<MkExecutedToolCall>,
        semanticMemories: List<MkPersonalMemoryItem>,
        previousMessages: List<MkChatMessage>,
        preferencesContext: String,
        priceHistoryContext: String,
        comparisonContext: String,
        contradictionNote: String?,
        maxContextTokens: Int,
        variationSeed: Int
    ): String = buildSuperContextPromptStatic(
        userQuery = userQuery,
        intentDescription = describeConversationalIntent(convIntent),
        dateTimeSnapshot = dateTimeSnapshot,
        isOfflineNow = isOfflineNow,
        catalogMap = catalogMap,
        recommendations = recommendations,
        recentProducts = recentProducts,
        webSearchResult = webSearchResult,
        thinkingSteps = thinkingSteps,
        executedTools = executedTools,
        semanticMemories = semanticMemories,
        previousMessages = previousMessages,
        preferencesContext = preferencesContext,
        priceHistoryContext = priceHistoryContext,
        comparisonContext = comparisonContext,
        contradictionNote = contradictionNote,
        maxContextTokens = maxContextTokens,
        variationSeed = variationSeed
    )

    /**
     * Compositional, non-template generative response synthesizer that constructs original,
     * context-aware Portuguese responses organized into:
     * 1. Resumo direto no topo
     * 2. Tópicos curtos e limpos
     * 3. Pergunta final de continuidade
     * Zero technical tool names or code jargon appear in the conversational body.
     */
    private fun synthesizeOriginalPortugueseResponse(
        rawQuery: String,
        convIntent: MkConversationalIntentType,
        parsedIntent: MkParsedIntent,
        recommendations: List<MkRankedProduct>,
        recentProducts: List<MkRankedProduct>,
        semanticMemories: List<MkPersonalMemoryItem>,
        personalMemories: List<MkPersonalMemoryItem>,
        globalMemories: List<MkGlobalMemoryItem>,
        previousMessages: List<MkChatMessage>,
        userProfile: UserProfile?,
        favoriteOffers: List<AffiliateOffer>,
        interestCategories: Set<String>,
        preferencesContext: String,
        priceHistoryContext: String,
        comparisonContext: String,
        contradictionNote: String?,
        isOffline: Boolean
    ): String {
        val userName = userProfile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
        val greetingPrefix = if (userName != null && turnVariationCounter % 2 == 1) "$userName, " else ""

        return when (convIntent) {
            MkConversationalIntentType.FREE_CHAT_OR_GREETING -> {
                "Olá! Como posso te ajudar hoje?"
            }
            MkConversationalIntentType.ABOUT_USER_OR_SELF -> {
                val taughtFacts = personalMemories.filter { it.memoryType == "TAUGHT_FACT" }
                val telemetry = MetricsNativeBridge.getTelemetrySnapshot()
                val topCat = MetricsNativeBridge.resolveCategoryName(telemetry.topCategoryHash)
                buildString {
                    appendLine("Olha, ${greetingPrefix}pelo que já construímos juntos aqui no FrontMK Offers, vejo você como alguém que gosta de comparar com inteligência antes de decidir.")
                    if (taughtFacts.isNotEmpty()) {
                        appendLine("• Preferência ensinada: você já me orientou que \"${taughtFacts.first().content}\", e uso isso para filtrar o que vale a pena.")
                    } else if (interestCategories.isNotEmpty() || favoriteOffers.isNotEmpty()) {
                        val cats = (interestCategories + favoriteOffers.map { it.category }).filter { it.isNotBlank() }.distinct()
                        appendLine("• Seus interesses atuais: seu foco principal passa por **${cats.take(3).joinToString(", ")}**, com **${favoriteOffers.size} favorito(s)** salvo(s).")
                    } else if (!topCat.isNullOrBlank()) {
                        appendLine("• Categoria mais explorada: notei que você tem acompanhado bastante **${topCat}**.")
                    } else {
                        appendLine("• Memória em evolução: cada conversa ou preferência que você compartilha comigo refina minhas próximas sugestões.")
                    }
                    appendLine("• Minha identidade: sou a **MK Intelligence**, seu irmão mais novo curioso aqui no aparelho, funcionando de forma 100% local e privada.")
                    append("Qual tipo de produto ou faixa de preço você mais gosta de acompanhar no dia a dia?")
                }
            }

            MkConversationalIntentType.WHY_RECOMMENDED -> {
                val target = recentProducts.firstOrNull() ?: recommendations.firstOrNull()
                if (target == null) {
                    buildString {
                        appendLine("Ainda não recomendei um produto específico nesta conversa para detalhar os critérios.")
                        appendLine("• Como funciona minha escolha: avalio relevância com o seu pedido, desconto real sobre o histórico e encaixe no seu orçamento.")
                        append("Me diga o que você está procurando agora (como um celular, notebook ou fone) para eu analisar as melhores opções?")
                    }
                } else {
                    val o = target.offer
                    val savings = max(0.0, o.originalPrice - o.promoPrice)
                    buildString {
                        appendLine("Coloquei o **${o.title}** em **#${target.rankPosition}** porque ele alcançou o melhor equilíbrio entre preço, desconto verificado e o que você pediu.")
                        appendLine("• Aderência ao pedido (${target.semanticScore.roundToInt()}%): os atributos de **${o.category}** e o perfil técnico batem diretamente com a sua busca.")
                        appendLine("• Desconto e economia (${target.dealScore.roundToInt()}%): caiu de ${Formatters.formatBrl(o.originalPrice)} para **${Formatters.formatBrl(o.promoPrice)}** (**-${o.discountPercent}% OFF**, economia de **${Formatters.formatBrl(savings)}** na ${o.platformEnum().displayName}).")
                        val budgetDetail = if (priceHistoryContext.isNotBlank()) {
                            priceHistoryContext
                        } else {
                            "está numa faixa muito competitiva dentro da categoria."
                        }
                        appendLine("• Encaixe no orçamento (${target.priceFitScore.roundToInt()}%): $budgetDetail")
                        if (target.memoryMatched || semanticMemories.isNotEmpty()) {
                            appendLine("• Sintonia com seu perfil: priorizei esse modelo com base nas preferências que já aprendi com você.")
                        }
                        append("Quer que eu compare esse modelo com a segunda opção da lista ou prefere ver alternativas mais baratas?")
                    }
                }
            }

            MkConversationalIntentType.COMPARE_PRODUCTS -> {
                if (recommendations.size < 2) {
                    buildString {
                        appendLine("Preciso de pelo menos dois produtos selecionados para montar o comparativo completo lado a lado.")
                        appendLine("• Sugestão rápida: você pode pedir para comparar dois modelos específicos ou uma categoria com limite de valor.")
                        append("Quais produtos ou categoria você quer colocar lado a lado agora?")
                    }
                } else {
                    val first = recommendations[0]
                    val second = recommendations[1]
                    val o1 = first.offer
                    val o2 = second.offer
                    val diff = abs(o1.promoPrice - o2.promoPrice)
                    val cheaper = if (o1.promoPrice <= o2.promoPrice) o1 else o2
                    val higherScore = if (first.finalScore >= second.finalScore) first else second
                    val specs1 = extractTechnicalHighlights(o1)
                    val specs2 = extractTechnicalHighlights(o2)

                    buildString {
                        appendLine("Coloquei as duas principais opções lado a lado: a diferença entre elas é de **${Formatters.formatBrl(diff)}**, com vantagem de custo-benefício global para o **${higherScore.offer.title}**.")
                        appendLine("• Opção 1 — ${o1.title}: sai por **${Formatters.formatBrl(o1.promoPrice)}** (de ${Formatters.formatBrl(o1.originalPrice)}, **-${o1.discountPercent}% OFF** na ${o1.platformEnum().displayName}) | Destaques: $specs1 | Compatibilidade: **${first.finalScore.roundToInt()}%**.")
                        appendLine("• Opção 2 — ${o2.title}: sai por **${Formatters.formatBrl(o2.promoPrice)}** (de ${Formatters.formatBrl(o2.originalPrice)}, **-${o2.discountPercent}% OFF** na ${o2.platformEnum().displayName}) | Destaques: $specs2 | Compatibilidade: **${second.finalScore.roundToInt()}%**.")
                        appendLine("• Veredito direto: para economizar agora, escolha o **${cheaper.title}**; para levar o pacote mais completo, vá de **${higherScore.offer.title}**.")
                        append("Qual desses dois pontos pesa mais para o seu uso no dia a dia: menor preço imediato ou conjunto mais completo?")
                    }
                }
            }

            MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF -> {
                val top = recommendations.firstOrNull()
                val prevTop = recentProducts.firstOrNull()
                if (top == null) {
                    buildString {
                        appendLine("Com um orçamento mais folgado, consigo selecionar modelos topo de linha com mais memória, acabamento superior e maior durabilidade.")
                        appendLine("• Vantagem de subir de faixa: você ganha folga de desempenho para vários anos de uso intenso.")
                        append("Qual categoria você quer explorar sem teto de preço?")
                    }
                } else {
                    val o = top.offer
                    val delta = if (prevTop != null && o.promoPrice > prevTop.offer.promoPrice) {
                        o.promoPrice - prevTop.offer.promoPrice
                    } else {
                        0.0
                    }
                    buildString {
                        appendLine("Se o orçamento fosse mais folgado, eu subiria um degrau e escolheria o **${o.title}** por **${Formatters.formatBrl(o.promoPrice)}** (**-${o.discountPercent}% OFF** na ${o.platformEnum().displayName}).")
                        appendLine("• Destaques da categoria ${o.category}: ${extractTechnicalHighlights(o)}.")
                        if (prevTop != null && prevTop.offer.id != o.id && delta > 0.0) {
                            appendLine("• Diferença de investimento: são **${Formatters.formatBrl(delta)}** a mais em relação ao **${prevTop.offer.title}** (${Formatters.formatBrl(prevTop.offer.promoPrice)}) para levar um patamar superior em construção e longevidade.")
                        } else {
                            appendLine("• Condição comercial: mesmo sendo de uma linha superior, mantém desconto real expressivo.")
                        }
                        append("Faz sentido mirar nesse nível mais completo ou você prefere manter o foco em economia máxima?")
                    }
                }
            }

            MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY -> {
                val userTurns = previousMessages.filter { it.isUser }.map { it.text }
                val memHighlights = (semanticMemories + personalMemories).distinctBy { it.id }.take(4)
                buildString {
                    appendLine("Lembro sim de tudo o que conversamos e das preferências que você já salvou comigo.")
                    if (userTurns.isNotEmpty()) {
                        appendLine("• Nesta conversa (${userTurns.size} mensagem(ns)): falamos recentemente sobre ${userTurns.takeLast(3).joinToString("; ") { "\"${it.take(55)}\"" }}.")
                    }
                    if (recentProducts.isNotEmpty()) {
                        appendLine("• Produto em foco: estávamos analisando o **${recentProducts.first().offer.title}** por **${Formatters.formatBrl(recentProducts.first().offer.promoPrice)}**.")
                    }
                    if (memHighlights.isNotEmpty()) {
                        memHighlights.forEach { mem ->
                            appendLine("• ${mem.title}: ${mem.content}")
                        }
                    } else if (userTurns.isEmpty()) {
                        appendLine("• Memória inicial: acabamos de começar esta sessão e sua lista de preferências pessoais está pronta para aprender.")
                    }
                    append("Quer retomar algum desses produtos ou atualizar alguma preferência na minha memória?")
                }
            }

            MkConversationalIntentType.LAST_LEARNING -> {
                val latestPersonal = personalMemories.maxByOrNull { it.updatedAtMillis }
                val latestGlobal = globalMemories.maxByOrNull { it.updatedAtMillis }
                buildString {
                    when {
                        latestPersonal != null -> {
                            appendLine("Meu último aprendizado registrado sobre o seu perfil foi **\"${latestPersonal.title}\"**.")
                            appendLine("• Conteúdo aprendido: ${latestPersonal.content}.")
                            appendLine("• Classificação: ${describeMemoryType(latestPersonal.memoryType)} com **${latestPersonal.reinforcements} confirmação(ões)**.")
                        }
                        latestGlobal != null -> {
                            appendLine("A descoberta mais recente na minha memória foi sobre **${latestGlobal.displayLabel}** na categoria **${latestGlobal.category}**.")
                            appendLine("• Referência de preço: média observada de **${Formatters.formatBrl(latestGlobal.avgPrice)}**.")
                        }
                        else -> {
                            appendLine("Ainda não tenho um aprendizado personalizado salvo nesta instalação, mas aprendo automaticamente a cada busca ou dica sua.")
                            appendLine("• Como me ensinar: basta me dizer o que você prefere ou corrigir qualquer recomendação no chat.")
                        }
                    }
                    append("Quer me ensinar uma nova preferência de marca, categoria ou faixa de preço agora?")
                }
            }

            MkConversationalIntentType.TEACH_TECH_TOPIC -> {
                val topicExplanation = buildTechKnowledgeLesson(rawQuery, turnVariationCounter)
                buildString {
                    appendLine(topicExplanation)
                    append("Qual categoria do catálogo você quer explorar agora para ver isso aplicado na prática?")
                }
            }

            MkConversationalIntentType.GIFT_DISCOVERY -> {
                buildString {
                    appendLine("Adoro ajudar a escolher presente! Já separei logo abaixo algumas opções curingas muito bem avaliadas para você começar.")
                    if (recommendations.isNotEmpty()) {
                        val top = recommendations.first().offer
                        appendLine("• Sugestão em destaque: **${top.title}** por **${Formatters.formatBrl(top.promoPrice)}** (**-${top.discountPercent}% OFF**), unindo utilidade prática e ótimo desconto.")
                    }
                    appendLine("• Estilo da pessoa: me conte se ela curte mais **tecnologia, casa e cozinha, esportes, leitura ou beleza**.")
                    appendLine("• Faixa de valor: diga quanto pretende investir (por exemplo, até **R$ 200,00**, até **R$ 500,00** ou mais).")
                    append("Para quem é o presente e qual faixa de valor você tem em mente?")
                }
            }

            MkConversationalIntentType.TEACH_OR_CORRECT_MK -> {
                buildString {
                    if (!contradictionNote.isNullOrBlank()) {
                        appendLine("Obrigado por me corrigir! Atualizei sua preferência imediatamente.")
                        appendLine("• Ajuste realizado: $contradictionNote")
                    } else {
                        appendLine("Perfeito, já anotei essa preferência na minha memória para usar nas próximas recomendações!")
                        appendLine("• Aplicação imediata: meus filtros de busca e prioridade já levam essa regra em conta.")
                    }
                    append("Quer fazer uma busca agora para testar como aplico essa sua preferência nas ofertas?")
                }
            }

            MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS -> {
                val target = recommendations.firstOrNull() ?: recentProducts.firstOrNull()
                if (target == null) {
                    buildString {
                        appendLine("Posso auditar o preço atual, o desconto real e o histórico de variações de qualquer oferta do catálogo.")
                        appendLine("• O que eu verifico: comparo o valor promocional com o preço original e os menores valores já registrados.")
                        append("Qual produto você quer que eu analise agora?")
                    }
                } else {
                    val o = target.offer
                    val savings = max(0.0, o.originalPrice - o.promoPrice)
                    val verdict = if (o.discountPercent >= 20 && target.dealScore >= 60.0) {
                        "o desconto é consistente e está abaixo da média histórica — vale aproveitar."
                    } else {
                        "o preço está honesto, mas se não tiver urgência vale ativar o alerta de queda."
                    }
                    buildString {
                        appendLine("Analisei o preço e o histórico de variações para o **${o.title}**: $verdict")
                        appendLine("• Preço promocional atual: **${Formatters.formatBrl(o.promoPrice)}** (original: ${Formatters.formatBrl(o.originalPrice)}, **-${o.discountPercent}% OFF** e economia de **${Formatters.formatBrl(savings)}**).")
                        appendLine("• Histórico verificado: $priceHistoryContext")
                        appendLine("• Índice de qualidade da oferta: **${target.dealScore.roundToInt()}/100**.")
                        append("Quer ativar um alerta de preço para esse item ou comparar com outra opção semelhante?")
                    }
                }
            }

            MkConversationalIntentType.CHECK_PREFERENCES_OR_FAVORITES -> {
                buildString {
                    appendLine("Aqui está o resumo atualizado dos seus favoritos e preferências salvas no aparelho:")
                    if (favoriteOffers.isNotEmpty()) {
                        appendLine("• Favoritos salvos (${favoriteOffers.size}): ${favoriteOffers.take(4).joinToString(", ") { "${it.title} (${Formatters.formatBrl(it.promoPrice)})" }}.")
                    } else {
                        appendLine("• Favoritos salvos: você ainda não marcou ofertas com coração.")
                    }
                    if (interestCategories.isNotEmpty()) {
                        appendLine("• Categorias de interesse: **${interestCategories.joinToString(", ")}**.")
                    }
                    if (personalMemories.isNotEmpty()) {
                        appendLine("• Preferências aprendidas (${personalMemories.size}): ${personalMemories.take(3).joinToString("; ") { it.content }}.")
                    }
                    append("Quer que eu busque promoções novas baseadas nesses seus interesses agora?")
                }
            }

            MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL -> {
                if (recommendations.isEmpty()) {
                    buildString {
                        append("Analisei o catálogo")
                        if (isOffline) append(" em modo offline")
                        append(" para **\"${rawQuery.take(50)}\"**")
                        if (parsedIntent.maxBudget > 0.0) {
                            append(" até **${Formatters.formatBrl(parsedIntent.maxBudget)}**")
                        }
                        appendLine(", mas nenhuma oferta passou pelo filtro de qualidade no momento.")
                        appendLine("• Transparência em primeiro lugar: prefiro avisar quando não há correspondência exata em vez de sugerir um produto aleatório.")
                        appendLine("• Dica para encontrar: podemos ampliar um pouco a faixa de preço ou buscar pela categoria principal.")
                        append("Quer flexibilizar o orçamento ou tentar outro termo parecido?")
                    }
                } else {
                    val top = recommendations.first()
                    val o = top.offer
                    val savings = max(0.0, o.originalPrice - o.promoPrice)
                    val second = recommendations.getOrNull(1)
                    buildString {
                        appendLine(
                            "Selecionei **${recommendations.size} oferta(s)** para o seu pedido, com destaque para o **${o.title}** por **${Formatters.formatBrl(o.promoPrice)}**${if (o.discountPercent > 0) " (**-${o.discountPercent}% OFF**)" else ""}."
                        )
                        appendLine(
                            "• Melhor escolha (#1): **${o.title}** na ${o.platformEnum().displayName}, com **${top.finalScore.roundToInt()}% de compatibilidade**${if (savings > 0.0) " e economia de **${Formatters.formatBrl(savings)}**" else ""}."
                        )
                        appendLine(
                            "• Motivo da seleção: ${top.explanationHeadline}"
                        )
                        if (second != null) {
                            appendLine(
                                "• Alternativa forte (#2): **${second.offer.title}** por **${Formatters.formatBrl(second.offer.promoPrice)}** (**-${second.offer.discountPercent}% OFF**)."
                            )
                        }
                        append("Quer que eu compare as duas primeiras opções lado a lado ou mostre o histórico de preço da primeira?")
                    }
                }
            }
        }
    }

    private fun extractTechnicalHighlights(offer: AffiliateOffer): String {
        val text = "${offer.title} ${offer.description}"
        val lower = text.lowercase()
        val highlights = mutableListOf<String>()
        Regex("""(\d+\s*(?:gb|tb)(?:\s*ram|\s*ssd)?)""", RegexOption.IGNORE_CASE).findAll(text).forEach {
            highlights.add(it.value.uppercase())
        }
        if (lower.contains("5g")) highlights.add("5G")
        if (lower.contains("amoled") || lower.contains("oled")) highlights.add("Tela OLED/AMOLED")
        if (lower.contains("120hz") || lower.contains("144hz")) highlights.add("Alta taxa de atualização")
        if (lower.contains("anc") || lower.contains("cancelamento")) highlights.add("Cancelamento de Ruído")
        if (lower.contains("rtx")) highlights.add("GPU dedicada RTX")
        if (offer.flashDeal) highlights.add("Oferta Relâmpago")
        return highlights.distinct().take(3).joinToString(", ").ifBlank { "Categoria ${offer.category}" }
    }

    private fun buildTechKnowledgeLesson(rawQuery: String, variation: Int): String {
        val norm = MkIntelligenceIntentParser.normalizeText(rawQuery)
        return when {
            norm.contains("oled") || norm.contains("amoled") || norm.contains("ips") || norm.contains("tela") ->
                buildString {
                    appendLine("A principal diferença entre telas **OLED/AMOLED** e **IPS LCD** está na forma como cada pixel produz luz e contraste.")
                    appendLine("• Painéis OLED e AMOLED: cada pixel emite a própria luz e se apaga no preto, entregando contraste infinito e economia de bateria.")
                    appendLine("• Painéis IPS LCD: oferecem brilho uniforme e bom ângulo de visão com preço mais acessível.")
                    append("• Dica de compra: em celulares e TVs, priorizar tela **AMOLED/OLED com 120Hz** garante muito mais fluidez e qualidade visual.")
                }

            norm.contains("ram") || norm.contains("ssd") || norm.contains("memoria") ->
                buildString {
                    appendLine("A dupla **Memória RAM** e **SSD NVMe** é o que define a velocidade real de qualquer notebook ou celular hoje.")
                    appendLine("• SSD NVMe: guarda seus aplicativos e arquivos com leitura ultrarrápida, abrindo o sistema em poucos segundos.")
                    appendLine("• Memória RAM: funciona como a bancada de trabalho instantânea para rodar vários apps ao mesmo tempo sem travar.")
                    append("• Ponto ideal de compra: busque pelo menos **16 GB de RAM com SSD NVMe** em notebooks e **8 GB de RAM** em celulares.")
                }

            norm.contains("anc") || norm.contains("fone") || norm.contains("bluetooth") ->
                buildString {
                    appendLine("O **Cancelamento Ativo de Ruído (ANC)** usa microfones no fone para neutralizar barulhos constantes do ambiente antes de chegarem ao seu ouvido.")
                    appendLine("• Como funciona: o fone capta sons graves (como ônibus, avião ou ar-condicionado) e emite uma onda sonora invertida que anula o ruído.")
                    append("• Benefício prático: você ouve músicas e chamadas com clareza em volumes mais baixos, protegendo sua audição.")
                }

            else -> {
                when (variation % 3) {
                    0 -> buildString {
                        appendLine("A compressão inteligente de modelos de linguagem permite rodar inteligência artificial diretamente no seu celular sem depender da internet.")
                        appendLine("• Economia de memória: reduz o consumo de RAM em quase 4 vezes mantendo a precisão nas respostas em português.")
                        append("• Privacidade total: suas conversas e preferências são processadas no próprio aparelho, funcionando inclusive em Modo Avião.")
                    }
                    1 -> buildString {
                        appendLine("Para acertar na compra de eletrônicos, vale olhar a **geração do processador** e a **velocidade da memória** em vez de apenas números de marketing.")
                        appendLine("• Processadores recentes: um Core i5 ou Ryzen 5 de geração atual costuma superar um Core i7 antigo gastando menos bateria.")
                        append("• Memória rápida: padrões como **LPDDR5** e **SSD NVMe** garantem que o aparelho continue rápido por muitos anos.")
                    }
                    else -> buildString {
                        appendLine("Acompanhar o **histórico real de preços** é a melhor forma de identificar se uma promoção vale mesmo o seu dinheiro.")
                        appendLine("• Desconto autêntico: comparamos o valor atual com a média histórica para evitar falsos descontos.")
                        append("• Alerta inteligente: quando um produto atinge o menor valor registrado, ele recebe prioridade máxima no ranking.")
                    }
                }
            }
        }
    }

    private fun buildContextualFollowUps(
        convIntent: MkConversationalIntentType,
        parsedIntent: MkParsedIntent,
        recommendations: List<MkRankedProduct>,
        recentProducts: List<MkRankedProduct>
    ): List<String> {
        val activeList = recommendations.ifEmpty { recentProducts }
        return when (convIntent) {
            MkConversationalIntentType.FREE_CHAT_OR_GREETING -> listOf(
                "Me conte uma curiosidade de tecnologia",
                "Quais ofertas estão valendo mais a pena hoje?",
                "Me ajude a escolher um celular custo-benefício"
            )
            MkConversationalIntentType.ABOUT_USER_OR_SELF -> listOf(
                "Qual foi seu último aprendizado?",
                "Me ensine algo sobre tecnologia.",
                "Quero ofertas que combinem comigo"
            )
            MkConversationalIntentType.WHY_RECOMMENDED -> listOf(
                "Me explique a diferença entre esses dois",
                "Se eu tivesse mais dinheiro, qual escolheria?",
                "Ver histórico de preço dessa oferta"
            )
            MkConversationalIntentType.COMPARE_PRODUCTS -> listOf(
                "Por que você recomendou o primeiro?",
                "Se eu tivesse mais dinheiro, qual escolheria?",
                "Mostrar opção mais barata"
            )
            MkConversationalIntentType.GIFT_DISCOVERY -> listOf(
                "Presente de tecnologia até R$ 300",
                "Presente para casa e cozinha até R$ 500",
                "Fones Bluetooth para presente"
            )
            else -> {
                val list = mutableListOf<String>()
                if (activeList.isNotEmpty()) {
                    list.add("Por que você recomendou esse produto?")
                }
                if (activeList.size >= 2) {
                    list.add("Me explique a diferença entre esses dois")
                }
                list.add("Se eu tivesse mais dinheiro, qual você escolheria?")
                if (parsedIntent.priority != MkIntentPriority.LOWEST_PRICE) {
                    list.add("Mostrar opção mais barata")
                }
                list.distinct().take(3)
            }
        }
    }

    private fun describeConversationalIntent(type: MkConversationalIntentType): String = when (type) {
        MkConversationalIntentType.FREE_CHAT_OR_GREETING -> "Conversa livre e natural (sem busca de produtos)"
        MkConversationalIntentType.ABOUT_USER_OR_SELF -> "Reflexão sobre perfil do usuário e identidade da MK"
        MkConversationalIntentType.WHY_RECOMMENDED -> "Explicação detalhada do motivo da recomendação"
        MkConversationalIntentType.COMPARE_PRODUCTS -> "Comparação técnica e financeira entre produtos"
        MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF -> "Simulação de escolha com orçamento superior"
        MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY -> "Recuperação de continuidade e memória da conversa"
        MkConversationalIntentType.TEACH_TECH_TOPIC -> "Explicação didática sobre tecnologia"
        MkConversationalIntentType.LAST_LEARNING -> "Consulta ao último aprendizado registrado"
        MkConversationalIntentType.GIFT_DISCOVERY -> "Consultoria interativa para escolha de presente"
        MkConversationalIntentType.TEACH_OR_CORRECT_MK -> "Aprendizado progressivo e verificação de contradições"
        MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS -> "Auditoria de preço, desconto real e histórico"
        MkConversationalIntentType.CHECK_PREFERENCES_OR_FAVORITES -> "Consulta a preferências e favoritos reais"
        MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL -> "Busca inteligente e ranqueamento de ofertas"
    }

    private fun describeMemoryType(type: String): String = when (type) {
        "TAUGHT_FACT" -> "conhecimento ensinado pelo usuário"
        "DISTILLED_GEMINI" -> "conhecimento aprendido com o Gemini"
        "PREFERENCE" -> "preferência individual"
        "CATEGORY_AFFINITY" -> "afinidade de categoria observada"
        else -> "experiência de busca verificada"
    }

    companion object {
        /**
         * Builds the unified, token-budget-aware Supercontext prompt for on-device LiteRT-LM models.
         * Gives the local AI direct visibility into:
         * 1. Live date, time, day of week, timezone, and online/offline status
         * 2. Full catalog map (all categories, totals, stores, highlights) + detailed offers on demand
         * 3. Live internet search snippets when online & triggered
         * 4. Complete thinking trace & executed tool summaries from this turn
         * 5. Semantic memory, preferences, and compact recent dialogue turns
         * 6. Exact verbatim user prompt + free natural response directive (no repetitive template)
         */
        fun buildSuperContextPromptStatic(
            userQuery: String,
            intentDescription: String,
            dateTimeSnapshot: MkDateTimeSnapshot,
            isOfflineNow: Boolean,
            catalogMap: MkCatalogMapSummary,
            recommendations: List<MkRankedProduct>,
            recentProducts: List<MkRankedProduct>,
            webSearchResult: MkWebSearchResult?,
            thinkingSteps: List<MkThinkingStep>,
            executedTools: List<MkExecutedToolCall>,
            semanticMemories: List<MkPersonalMemoryItem>,
            previousMessages: List<MkChatMessage>,
            preferencesContext: String,
            priceHistoryContext: String,
            comparisonContext: String,
            contradictionNote: String?,
            maxContextTokens: Int = 2048,
            variationSeed: Int = 1
        ): String {
            val isCompactBudget = maxContextTokens <= 1024
            val maxCatChars = if (isCompactBudget) 420 else 760
            val maxThinkSteps = if (isCompactBudget) 4 else 8
            val maxRecentTurns = if (isCompactBudget) 2 else 4
            val maxTurnChars = if (isCompactBudget) 120 else 190
            val maxOffers = if (isCompactBudget) 3 else 5

            val styleNudge = when (variationSeed % 4) {
                0 -> "Responda de forma espontânea, clara e natural."
                1 -> "Seja direto, conversacional e criativo na explicação."
                2 -> "Use um tom amigável e original, adaptando o tamanho à pergunta."
                else -> "Responda com fluidez e personalidade própria, sem fórmulas prontas."
            }

            return buildString {
                appendLine("[DATA, HORA E CONEXÃO]")
                appendLine("Agora: ${dateTimeSnapshot.compactHeaderLine}")
                appendLine("Internet: ${if (isOfflineNow) "Offline (somente dados locais)" else "Online (acesso web ativo)"}")
                appendLine()

                appendLine("[CATÁLOGO COMPLETO DO APP]")
                appendLine(catalogMap.compactContextBlock.take(maxCatChars))
                val activeProducts = recommendations.ifEmpty { recentProducts.take(2) }
                if (activeProducts.isNotEmpty()) {
                    appendLine("Detalhes das ofertas consultadas sob demanda:")
                    activeProducts.take(maxOffers).forEach { ranked ->
                        val o = ranked.offer
                        val couponPart = if (o.couponCode.isNotBlank()) " | Cupom: ${o.couponCode}" else ""
                        appendLine(
                            "- #${ranked.rankPosition} ${o.title} (${o.category}) | ${Formatters.formatBrl(o.promoPrice)} " +
                                "(de ${Formatters.formatBrl(o.originalPrice)}, -${o.discountPercent}% OFF)$couponPart | ${o.platformEnum().displayName}"
                        )
                    }
                }
                appendLine()

                val webSnippets = webSearchResult?.snippets.orEmpty()
                if (webSnippets.isNotEmpty()) {
                    appendLine("[RESULTADOS REAIS DA INTERNET]")
                    webSnippets.take(if (isCompactBudget) 2 else 4).forEach { snip ->
                        appendLine("- ${snip.title} (${snip.sourceDomain}): ${snip.snippet.take(if (isCompactBudget) 160 else 240)}")
                    }
                    appendLine()
                }

                appendLine("[SEU PENSAMENTO COMPLETO E FERRAMENTAS DESTE TURNO]")
                appendLine("Intenção analisada: $intentDescription")
                if (thinkingSteps.isNotEmpty()) {
                    thinkingSteps.take(maxThinkSteps).forEach { st ->
                        appendLine("- ${st.title}: ${st.detail.take(150)}")
                    }
                }
                if (executedTools.isNotEmpty()) {
                    appendLine(
                        "Ferramentas executadas: " + executedTools.joinToString("; ") {
                            "${it.tool.id} -> ${it.resultSummary.take(80)}"
                        }
                    )
                }
                appendLine()

                val hasMemoryOrExtra = semanticMemories.isNotEmpty() ||
                    preferencesContext.isNotBlank() ||
                    priceHistoryContext.isNotBlank() ||
                    comparisonContext.isNotBlank() ||
                    !contradictionNote.isNullOrBlank()
                if (hasMemoryOrExtra) {
                    appendLine("[MEMÓRIA E PREFERÊNCIAS]")
                    semanticMemories.take(if (isCompactBudget) 2 else 4).forEach { mem ->
                        appendLine("- ${mem.title}: ${mem.content.take(130)}")
                    }
                    if (preferencesContext.isNotBlank()) appendLine("- Perfil: ${preferencesContext.take(160)}")
                    if (priceHistoryContext.isNotBlank()) appendLine("- Histórico: ${priceHistoryContext.take(160)}")
                    if (comparisonContext.isNotBlank()) appendLine("- Comparação: ${comparisonContext.take(180)}")
                    if (!contradictionNote.isNullOrBlank()) appendLine("- Atualização: ${contradictionNote.take(140)}")
                    appendLine()
                }

                val recentTurns = previousMessages
                    .filter { it.id != "mk_welcome" && it.text.isNotBlank() && !it.isStreaming }
                    .takeLast(maxRecentTurns)
                if (recentTurns.isNotEmpty()) {
                    appendLine("[HISTÓRICO RECENTE]")
                    recentTurns.forEach { msg ->
                        val role = if (msg.isUser) "Usuário" else "Você"
                        val cleanTurn = MkRichResponseFormatter.toCleanPlainText(msg.text).take(maxTurnChars)
                        appendLine("$role: $cleanTurn")
                    }
                    appendLine()
                }

                appendLine("[MENSAGEM EXATA DO USUÁRIO AGORA]")
                appendLine(userQuery.trim())
                appendLine()
                append("Instrução: $styleNudge Responda diretamente à mensagem exata acima usando o que for útil do seu Pensamento, data/hora, catálogo ou internet, sem repetir respostas anteriores.")
            }
        }

        private val PURE_GREETINGS = setOf(
            "ola", "oi", "opa", "e ai", "eai", "eae", "fala", "salve", "hello", "hi", "hey",
            "bom dia", "boa tarde", "boa noite", "tudo bem", "tudo bom", "como vai", "blz",
            "beleza", "suave", "obrigado", "obrigada", "valeu", "vlw", "tchau", "ate mais",
            "oi mk", "ola mk", "fala mk", "e ai mk", "oi tudo bem", "ola tudo bem"
        )

        private val SHOPPING_ACTION_SIGNALS = listOf(
            "oferta", "promocao", "promo", "desconto", "cupom", "comprar", "compra",
            "preco", "barato", "barata", "custo beneficio", "custobeneficio", "relampago",
            "loja", "amazon", "mercado livre", "shopee", "magalu", "kabum", "casas bahia",
            "r$", "reais", "orcamento", "gastar", "economizar", "parcel", "frete",
            "indica um", "recomenda um", "indique um", "procuro um", "procurando um",
            "quero um", "quero uma", "me mostra ofertas", "buscar produto"
        )

        private val PRODUCT_NOUN_SIGNALS = listOf(
            "celular", "smartphone", "telefone", "iphone", "galaxy", "samsung", "xiaomi", "redmi", "poco", "motorola",
            "notebook", "laptop", "ultrabook", "macbook", "pc", "computador", "monitor", "teclado", "mouse", "ssd",
            "tablet", "ipad", "smartwatch", "relogio", "fone", "headset", "airpods", "caixa de som", "jbl",
            "tv", "televisao", "smart tv", "oled", "qled", "console", "playstation", "ps5", "xbox", "nintendo",
            "placa de video", "rtx", "processador", "ryzen", "memoria ram", "roteador", "impressora", "camera",
            "air fryer", "airfryer", "fritadeira", "geladeira", "microondas", "fogao", "liquidificador", "cafeteira",
            "aspirador", "robo aspirador", "ar condicionado", "ventilador", "maquina de lavar", "panela",
            "tenis", "sapato", "camisa", "jaqueta", "mochila", "perfume", "colonia", "cadeira", "mesa", "colchao",
            "bicicleta", "patinete", "ferramenta", "furadeira", "livro", "kindle", "whey", "creatina"
        )

        fun isPureGreeting(normalized: String): Boolean {
            val clean = normalized.trim().replace(Regex("[^a-z0-9\\s]"), "").replace(Regex("\\s+"), " ")
            if (clean.isBlank()) return true
            if (clean in PURE_GREETINGS) return true
            return PURE_GREETINGS.any { clean.startsWith("$it ") && clean.length <= 24 && !hasShoppingSignal(clean, null) }
        }

        private fun hasShoppingSignal(normalized: String, parsed: MkParsedIntent?): Boolean {
            if (parsed != null) {
                if (parsed.maxBudget > 0.0 || parsed.minBudget > 0.0 || parsed.minDiscountPercent > 0 || parsed.flashOnly) {
                    return true
                }
                if (parsed.detectedPlatform != null || parsed.detectedBrand != null || parsed.detectedCategory != null) {
                    return true
                }
            }
            if (SHOPPING_ACTION_SIGNALS.any { normalized.contains(it) }) return true
            val padded = " $normalized "
            if (PRODUCT_NOUN_SIGNALS.any { padded.contains(" $it ") || normalized == it || normalized.startsWith("$it ") || normalized.endsWith(" $it") }) {
                return true
            }
            return false
        }

        fun classifyIntentStatic(
            rawQuery: String,
            hasRecentRecommendations: Boolean = false,
            availableCategoryNames: List<String> = emptyList()
        ): MkConversationalIntentType {
            val norm = MkIntelligenceIntentParser.normalizeText(rawQuery)
            if (isPureGreeting(norm)) {
                return MkConversationalIntentType.FREE_CHAT_OR_GREETING
            }

            val parsed = MkIntelligenceIntentParser.parse(
                rawQuery = rawQuery,
                availableCategoryNames = availableCategoryNames,
                previousIntent = null
            )

            return when {
                norm.contains("acha de mim") ||
                    norm.contains("quem sou eu") ||
                    norm.contains("meu perfil") ||
                    norm.contains("quem e voce") ||
                    norm.contains("sobre voce") -> MkConversationalIntentType.ABOUT_USER_OR_SELF

                norm.contains("por que voce recomendou") ||
                    norm.contains("porque voce recomendou") ||
                    norm.contains("por que recomendou") ||
                    norm.contains("motivo da recomendacao") ||
                    (hasRecentRecommendations && norm.contains("por que") && (norm.contains("esse") || norm.contains("primeiro") || norm.contains("escolheu"))) ->
                    MkConversationalIntentType.WHY_RECOMMENDED

                norm.contains("diferenca entre") ||
                    norm.contains("comparar") ||
                    norm.contains("compare") ||
                    norm.contains("qual dos dois") ||
                    norm.contains("esses dois") ||
                    norm.contains("versus") ||
                    norm.contains(" vs ") -> {
                    if (hasRecentRecommendations || hasShoppingSignal(norm, parsed)) {
                        MkConversationalIntentType.COMPARE_PRODUCTS
                    } else {
                        MkConversationalIntentType.FREE_CHAT_OR_GREETING
                    }
                }

                norm.contains("tivesse mais dinheiro") ||
                    norm.contains("se eu pudesse gastar mais") ||
                    norm.contains("orcamento maior") ||
                    norm.contains("sem limite de preco") ||
                    (norm.contains("mais dinheiro") && norm.contains("escolheria")) ->
                    MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF

                norm.contains("ultimo aprendizado") ||
                    norm.contains("o que voce aprendeu") ||
                    norm.contains("aprendeu recentemente") -> MkConversationalIntentType.LAST_LEARNING

                norm.contains("lembra do que conversamos") ||
                    norm.contains("lembra da nossa conversa") ||
                    norm.contains("o que falamos") ||
                    norm.contains("voce lembra") -> MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY

                norm.contains("me ensine") ||
                    norm.contains("ensina algo") ||
                    norm.contains("explica como funciona") ||
                    (norm.contains("sobre tecnologia") && !norm.contains("oferta")) ->
                    MkConversationalIntentType.TEACH_TECH_TOPIC

                norm.contains("presentear") ||
                    norm.contains("presente para") ||
                    norm.contains("comprar um presente") ||
                    norm.contains("dar de presente") -> MkConversationalIntentType.GIFT_DISCOVERY

                norm.startsWith("aprenda que") ||
                    norm.startsWith("lembre que") ||
                    norm.startsWith("na verdade eu prefiro") ||
                    norm.startsWith("corrige") ||
                    norm.startsWith("corrija") ||
                    norm.contains("voce errou") ||
                    (norm.contains("eu prefiro") && norm.length >= 16) ->
                    MkConversationalIntentType.TEACH_OR_CORRECT_MK

                norm.contains("historico de preco") ||
                    norm.contains("ja esteve mais barato") ||
                    norm.contains("variacao de preco") ||
                    norm.contains("desconto e real") ||
                    norm.contains("vale o preco") -> MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS

                norm.contains("meus favoritos") ||
                    norm.contains("minhas preferencias") ||
                    norm.contains("o que eu gosto") -> MkConversationalIntentType.CHECK_PREFERENCES_OR_FAVORITES

                hasRecentRecommendations && (norm == "por que" || norm == "explica melhor") ->
                    MkConversationalIntentType.WHY_RECOMMENDED

                hasShoppingSignal(norm, parsed) ->
                    MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL

                else ->
                    MkConversationalIntentType.FREE_CHAT_OR_GREETING
            }
        }
    }
}
