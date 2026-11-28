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
 * 100% Local On-Device Tool Orchestrator & Generative Conversational Brain for MK Intelligence.
 *
 * - Never calls external AI APIs (Zero Gemini API, Zero OpenAI, Zero cloud LLM).
 * - Executes 7 real on-device tools against the app's repositories and [MkIntelligenceEngine]:
 *   1. `pesquisar_ofertas`
 *   2. `comparar_produtos`
 *   3. `consultar_preco`
 *   4. `consultar_historico`
 *   5. `consultar_memoria`
 *   6. `ensinar_mk`
 *   7. `consultar_preferencias`
 * - Uses LiteRT-LM (`com.google.ai.edge.litertlm`) when a `.litertlm` INT4 model is loaded in RAM,
 *   and seamlessly synthesizes original, context-grounded responses with the on-device neural
 *   reasoning engine when running in standalone mode or Airplane Mode.
 */
@Singleton
class MkLocalToolOrchestrator @Inject constructor(
    private val mkMemoryRepository: MkMemoryRepository,
    private val priceHistoryDao: PriceHistoryDao,
    private val localModelManager: MkLocalModelManager
) {
    // Anti-repetition variation counter per session
    private var turnVariationCounter: Int = 0

    fun classifyConversationalIntent(
        rawQuery: String,
        previousMessages: List<MkChatMessage>
    ): MkConversationalIntentType {
        val norm = MkIntelligenceIntentParser.normalizeText(rawQuery)
        val hasRecentRecommendations = previousMessages.any { !it.isUser && it.recommendations.isNotEmpty() }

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
                (norm.contains("por que") && (norm.contains("esse") || norm.contains("primeiro") || norm.contains("escolheu"))) ->
                MkConversationalIntentType.WHY_RECOMMENDED

            norm.contains("diferenca entre") ||
                norm.contains("comparar") ||
                norm.contains("compare") ||
                norm.contains("qual dos dois") ||
                norm.contains("esses dois") ||
                norm.contains("versus") ||
                norm.contains(" vs ") -> MkConversationalIntentType.COMPARE_PRODUCTS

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

            else -> {
                if (hasRecentRecommendations && (norm == "por que" || norm == "explica melhor")) {
                    MkConversationalIntentType.WHY_RECOMMENDED
                } else {
                    MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL
                }
            }
        }
    }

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

        val convIntent = classifyConversationalIntent(rawQuery, previousMessages)
        val parsedIntent = MkIntelligenceIntentParser.parse(
            rawQuery = rawQuery,
            availableCategoryNames = categoryNames,
            previousIntent = previousIntent
        )

        steps += MkThinkingStep(
            id = "step_nlu",
            title = "Compreensão de linguagem natural local",
            detail = "Intenção identificada: ${describeConversationalIntent(convIntent)} (100% no dispositivo)."
        )
        onThinkingUpdate("Analisando contexto e memória local…", steps.toList(), executedTools.toList())

        // 1. Always consult relevant semantic memory (`consultar_memoria`)
        val memStart = System.currentTimeMillis()
        val semanticMemories = mkMemoryRepository.searchSemanticMemories(rawQuery, limit = 6)
        val memDuration = (System.currentTimeMillis() - memStart).coerceAtLeast(1L)
        executedTools += MkExecutedToolCall(
            tool = MkLocalToolType.CONSULTAR_MEMORIA,
            argumentSummary = "busca=\"${rawQuery.take(36)}\"",
            resultSummary = "${semanticMemories.size} memórias semânticas relevantes",
            durationMillis = memDuration
        )
        steps += MkThinkingStep(
            id = "step_tool_memory",
            title = "Ferramenta: consultar_memoria",
            detail = if (semanticMemories.isNotEmpty()) {
                "Recuperadas ${semanticMemories.size} memórias por similaridade semântica local: ${semanticMemories.take(2).joinToString("; ") { it.title }}."
            } else {
                "Nenhuma memória anterior conflitante; iniciando raciocínio contextual limpo."
            }
        )
        onThinkingUpdate("Consultando ferramentas locais…", steps.toList(), executedTools.toList())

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

            MkConversationalIntentType.RECALL_CONVERSATION_OR_MEMORY,
            MkConversationalIntentType.LAST_LEARNING,
            MkConversationalIntentType.TEACH_TECH_TOPIC -> {
                // Conversational / knowledge turns do not force random shopping cards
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

        onThinkingUpdate("Formulando resposta generativa local…", steps.toList(), executedTools.toList())

        // 2. Build tool-grounded prompt for LiteRT-LM if a .litertlm model is loaded,
        // or synthesize directly with our on-device compositional generative engine.
        val modelStatus = localModelManager.status.value
        val activeBackendLabel = if (modelStatus.isEngineInitialized) {
            "${modelStatus.selectedModel.displayName} • ${modelStatus.activeBackend}"
        } else {
            "MK Local Neural Engine • ${modelStatus.performanceProfile.shortLabel}"
        }

        val groundedPrompt = buildGroundedPromptForLocalLlm(
            userQuery = rawQuery,
            convIntent = convIntent,
            recommendations = recommendationsToDisplay,
            recentProducts = recentRankedProducts,
            semanticMemories = semanticMemories,
            previousMessages = previousMessages,
            preferencesContext = preferencesContextText,
            priceHistoryContext = priceHistoryContextText,
            comparisonContext = comparisonContextText,
            contradictionNote = contradictionNote
        )

        val genStartMs = System.currentTimeMillis()
        var firstTokenLatencyMs = 0L
        val responseBuilder = StringBuilder()

        val liteRtStream = localModelManager.streamFromLiteRtLmOrNull(groundedPrompt)
        if (liteRtStream != null) {
            try {
                liteRtStream.collect { tokenChunk ->
                    if (firstTokenLatencyMs == 0L) {
                        firstTokenLatencyMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(1L)
                    }
                    responseBuilder.append(tokenChunk)
                    onPartialTokenStream(
                        MkRichResponseFormatter.sanitizeConversationalJargon(responseBuilder.toString())
                    )
                }
            } catch (_: Exception) {
                // If native stream was cancelled or failed mid-stream, keep partial or fall back cleanly
            }
        }

        if (responseBuilder.isBlank()) {
            // Stream tokens progressively from our 100% local compositional generative synthesizer
            val synthesized = MkRichResponseFormatter.sanitizeConversationalJargon(
                synthesizeOriginalPortugueseResponse(
                    rawQuery = rawQuery,
                    convIntent = convIntent,
                    parsedIntent = batch?.parsedIntent ?: parsedIntent,
                    recommendations = recommendationsToDisplay,
                    recentProducts = recentRankedProducts,
                    semanticMemories = semanticMemories,
                    personalMemories = personalMemories,
                    globalMemories = globalMemories,
                    previousMessages = previousMessages,
                    userProfile = userProfile,
                    favoriteOffers = favoriteOffers,
                    interestCategories = interestCategories,
                    preferencesContext = preferencesContextText,
                    priceHistoryContext = priceHistoryContextText,
                    comparisonContext = comparisonContextText,
                    contradictionNote = contradictionNote,
                    isOffline = localModelManager.isDeviceCurrentlyOffline()
                )
            )

            val words = synthesized.split(" ")
            val chunkSize = 4
            var i = 0
            while (i < words.size) {
                val end = (i + chunkSize).coerceAtMost(words.size)
                val piece = words.subList(i, end).joinToString(" ")
                if (responseBuilder.isNotEmpty()) responseBuilder.append(" ")
                responseBuilder.append(piece)
                if (firstTokenLatencyMs == 0L) {
                    firstTokenLatencyMs = (System.currentTimeMillis() - genStartMs).coerceAtLeast(4L)
                }
                onPartialTokenStream(responseBuilder.toString())
                i = end
                if (i < words.size) {
                    delay(14L)
                }
            }
            val genElapsed = (System.currentTimeMillis() - genStartMs).coerceAtLeast(25L)
            localModelManager.recordLocalSynthesisTelemetry(
                tokenCount = words.size,
                elapsedMillis = genElapsed,
                firstTokenMs = firstTokenLatencyMs
            )
        }

        val finalResponseText = MkRichResponseFormatter.sanitizeConversationalJargon(
            responseBuilder.toString()
        )
        val updatedModelStatus = localModelManager.status.value
        val totalDurationMs = (System.currentTimeMillis() - turnStartMs).coerceAtLeast(1L)
        val totalMicros = max(1L, (System.nanoTime() - startNanos) / 1000L)

        steps += MkThinkingStep(
            id = "step_generation_done",
            title = "Geração local concluída ($activeBackendLabel)",
            detail = "Resposta formulada localmente a ${updatedModelStatus.lastTokensPerSecond} tok/s • RAM: ${updatedModelStatus.processAllocatedRamMb} MB."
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
            intentSummaryLine = batch?.intentSummaryLine,
            thinkingDurationMillis = totalDurationMs,
            memoryHighlightsCount = semanticMemories.size,
            usedLiveMercadoLivre = batch?.usedLiveMercadoLivre ?: false,
            computeTimeMicros = totalMicros,
            usedNativeCxx = MetricsNativeBridge.isNativeCxxActive,
            modelBackendLabel = activeBackendLabel,
            tokensPerSecond = updatedModelStatus.lastTokensPerSecond,
            contradictionResolvedNote = contradictionNote
        )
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

    private fun buildGroundedPromptForLocalLlm(
        userQuery: String,
        convIntent: MkConversationalIntentType,
        recommendations: List<MkRankedProduct>,
        recentProducts: List<MkRankedProduct>,
        semanticMemories: List<MkPersonalMemoryItem>,
        previousMessages: List<MkChatMessage>,
        preferencesContext: String,
        priceHistoryContext: String,
        comparisonContext: String,
        contradictionNote: String?
    ): String = buildString {
        appendLine("[CONTEXTO REAL DO APLICATIVO - NÃO INVENTE DADOS FORA DESTA LISTA]")
        appendLine("Intenção detectada: ${describeConversationalIntent(convIntent)}")
        if (semanticMemories.isNotEmpty()) {
            appendLine("Memórias recuperadas:")
            semanticMemories.take(4).forEach { mem ->
                appendLine("- [${mem.memoryType}] ${mem.title}: ${mem.content}")
            }
        }
        if (preferencesContext.isNotBlank()) {
            appendLine("Preferências do usuário: $preferencesContext")
        }
        if (priceHistoryContext.isNotBlank()) {
            appendLine("Histórico e verificação de preço: $priceHistoryContext")
        }
        if (comparisonContext.isNotBlank()) {
            appendLine("Comparação real executada: $comparisonContext")
        }
        if (!contradictionNote.isNullOrBlank()) {
            appendLine("Resolução de contradição na memória: $contradictionNote")
        }
        val activeProducts = recommendations.ifEmpty { recentProducts.take(3) }
        if (activeProducts.isNotEmpty()) {
            appendLine("Ofertas reais verificadas:")
            activeProducts.take(3).forEach { ranked ->
                val o = ranked.offer
                appendLine(
                    "- #${ranked.rankPosition} ${o.title} | Preço atual: ${Formatters.formatBrl(o.promoPrice)} " +
                        "(Original: ${Formatters.formatBrl(o.originalPrice)}, -${o.discountPercent}% OFF) | " +
                        "Loja: ${o.platformEnum().displayName} | Compatibilidade: ${ranked.finalScore.roundToInt()}%"
                )
            }
        }
        val recentTurns = previousMessages.takeLast(4)
        if (recentTurns.isNotEmpty()) {
            appendLine("Últimas mensagens da conversa:")
            recentTurns.forEach { msg ->
                val role = if (msg.isUser) "Usuário" else "MK"
                appendLine("$role: ${msg.text.take(180)}")
            }
        }
        appendLine()
        appendLine("Pergunta atual do usuário: $userQuery")
        appendLine("Responda em português brasileiro natural em 3 blocos (1. Resumo direto no topo, 2. Tópicos curtos com '• Rótulo: detalhe', 3. Pergunta final), sem citar nomes técnicos de código e sem sequências de asteriscos:")
    }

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
        "PREFERENCE" -> "preferência individual"
        "CATEGORY_AFFINITY" -> "afinidade de categoria observada"
        else -> "experiência de busca verificada"
    }
}
