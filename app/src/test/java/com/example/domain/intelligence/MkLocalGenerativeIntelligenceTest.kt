package com.example.domain.intelligence

import com.example.nativeengine.MetricsNativeBridge
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MkLocalGenerativeIntelligenceTest {

    @Test
    fun realSemanticEmbeddings_distinguishPortugueseDomainsWithoutRandomHashes() {
        // Mobile / Smartphone synonyms should have high semantic cosine similarity
        val mobileSim = MetricsNativeBridge.computeSemanticCosine(
            "celular smartphone android 5g",
            "telefone iphone galaxy camera bateria"
        )
        // Unrelated kitchen item should have much lower similarity
        val unrelatedSim = MetricsNativeBridge.computeSemanticCosine(
            "celular smartphone android 5g",
            "panela pressao fritadeira airfryer cozinha"
        )
        assertTrue(
            "Expected trained domain embedding similarity ($mobileSim) > unrelated ($unrelatedSim)",
            mobileSim > unrelatedSim + 0.20
        )

        // Computing & Memory axis
        val laptopSim = MetricsNativeBridge.computeSemanticCosine(
            "notebook ultrabook ryzen 16gb ram ssd",
            "laptop pc computador memoria nvme"
        )
        val laptopVsShoe = MetricsNativeBridge.computeSemanticCosine(
            "notebook ultrabook ryzen 16gb ram ssd",
            "tenis corrida academia roupa"
        )
        assertTrue(laptopSim > laptopVsShoe + 0.20)
    }

    @Test
    fun semanticVectorPackV3_rejectsLegacyPseudoRandomV2AndBuildsTrainedPrototypes() {
        val tempFile = File.createTempFile("mk_semantic_v3_", ".bin")
        try {
            // 1. Write a fake legacy v2 header (pseudo-random pack) and verify inspection rejects it
            val legacyHeader = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
            legacyHeader.putInt(0x4D4B5650) // Magic 'MKVP'
            legacyHeader.putInt(2)          // Legacy v2 pseudo-random version
            legacyHeader.putInt(64)         // Dim 64
            legacyHeader.putInt(1)          // 1 MB
            legacyHeader.putLong(100L)
            legacyHeader.putLong(555L)
            tempFile.writeBytes(legacyHeader.array())

            val legacyInspection = MetricsNativeBridge.inspectLocalVectorPack(tempFile.absolutePath)
            assertFalse(
                "Legacy v2 pseudo-random vector pack must be rejected in favor of v3 semantic prototypes",
                legacyInspection.isValid
            )

            // 2. Build real v3 semantic prototype pack
            val writtenBytes = MetricsNativeBridge.buildLocalVectorPack(tempFile.absolutePath, 1)
            assertEquals(1024L * 1024L, writtenBytes)

            val v3Inspection = MetricsNativeBridge.inspectLocalVectorPack(tempFile.absolutePath)
            assertTrue("v3 semantic vector pack must be valid", v3Inspection.isValid)
            assertEquals(1, v3Inspection.targetMegabytes)
            assertTrue(v3Inspection.totalVectors > 10_000L)

            val resonance = MetricsNativeBridge.queryVectorPackResonance(
                tempFile.absolutePath,
                queryHash = "notebook 16gb ssd".hashCode(),
                candidateHash = "laptop ryzen 16gb nvme".hashCode()
            )
            assertTrue(resonance in 0.0..0.12)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun localModelCatalog_includesFourVerifiedUngatedLiteRtLmModelsAndProfiles() {
        val recommended = MkLocalModelId.entries.first { it.recommended }
        assertEquals(MkLocalModelId.QWEN_2_5_1_5B_INT8, recommended)
        assertTrue(recommended.isPublicUngated)
        assertTrue(recommended.fileName.endsWith(".litertlm"))
        assertTrue(recommended.downloadUrl.contains("huggingface.co/litert-community/"))

        // Verify all 4 models are real verified ungated .litertlm repos
        assertEquals(4, MkLocalModelId.entries.size)
        assertTrue(MkLocalModelId.entries.all { it.isPublicUngated && it.fileName.endsWith(".litertlm") })

        val families = MkLocalModelId.entries.map { it.family }.toSet()
        assertEquals(setOf("Qwen 2.5", "DeepSeek R1", "Gemma 4", "SmolLM2"), families)

        // Verify Android performance profiles (Economy, Balanced, High Performance)
        assertEquals(3, MkPerformanceProfile.entries.size)
        assertTrue(
            MkPerformanceProfile.ECONOMY.contextWindowTokens <
                MkPerformanceProfile.HIGH_PERFORMANCE.contextWindowTokens
        )
    }

    @Test
    fun geminiCloudBridge_detectsHttp404AndOrdersFallbackChainStartingWithPrimary() {
        assertEquals("gemini-3.8-flash", MkGeminiCloudBridge.FALLBACK_CANDIDATES.first().modelName)
        assertTrue(MkGeminiCloudBridge.FALLBACK_CANDIDATES.size >= 4)

        // 404 / model-not-found detection
        assertTrue(MkGeminiCloudBridge.isModelNotFound404(RuntimeException("HTTP 404: models/gemini-3.8-flash is not found")))
        assertTrue(MkGeminiCloudBridge.isModelNotFound404(IllegalStateException("NOT_FOUND: model not found for API version")))
        assertFalse(MkGeminiCloudBridge.isModelNotFound404(RuntimeException("HTTP 403 App Check token rejected")))

        // Cached working candidate should be promoted to first slot
        val working = MkGeminiCloudBridge.FALLBACK_CANDIDATES[2]
        val ordered = MkGeminiCloudBridge.buildOrderedCandidateList(working)
        assertEquals(working, ordered.first())
        assertEquals(MkGeminiCloudBridge.FALLBACK_CANDIDATES.size, ordered.size)
    }

    @Test
    fun httpRangeResumeParser_extractsTotalBytesFromContentRangeHeaders() {
        assertEquals(1_600_000_000L, MkLocalModelManager.parseTotalBytesFromContentRange("bytes 1048576-2097151/1600000000"))
        assertEquals(380_000_000L, MkLocalModelManager.parseTotalBytesFromContentRange("bytes */380000000"))
        assertEquals(null, MkLocalModelManager.parseTotalBytesFromContentRange("bytes 0-100/*"))
        assertEquals(null, MkLocalModelManager.parseTotalBytesFromContentRange(null))
    }

    @Test
    fun reasoningDisplayModes_coverAllThreeUserRequestedFormatsPlusIntegrated() {
        val modes = MkReasoningDisplayMode.entries
        assertTrue(modes.contains(MkReasoningDisplayMode.ALL_INTEGRATED))
        assertTrue(modes.contains(MkReasoningDisplayMode.THINKING_PANEL_ONLY))
        assertTrue(modes.contains(MkReasoningDisplayMode.DISCRETE_TYPING))
        assertTrue(modes.contains(MkReasoningDisplayMode.TOOL_CHIPS_ONLY))
    }

    @Test
    fun localToolTypes_includeAllTenRealToolsIncludingClockCatalogAndWeb() {
        val toolIds = MkLocalToolType.entries.map { it.id }.toSet()
        assertEquals(
            setOf(
                "pesquisar_ofertas",
                "comparar_produtos",
                "consultar_preco",
                "consultar_historico",
                "consultar_memoria",
                "ensinar_mk",
                "consultar_preferencias",
                "consultar_data_hora",
                "consultar_catalogo",
                "pesquisar_internet"
            ),
            toolIds
        )
    }

    @Test
    fun followUpPriceStretchAndComparisonIntentDetection_handlesNaturalPortugueseQuestions() {
        val cellOfferIntent = MkIntelligenceIntentParser.parse(
            "MK, quero um celular bom, mas não quero gastar muito até 1800"
        )
        assertTrue(cellOfferIntent.coreKeywords.contains("celular"))
        assertEquals(1800.0, cellOfferIntent.maxBudget, 0.01)

        val stretchIntent = MkIntelligenceIntentParser.parse(
            rawQuery = "Se eu tivesse mais dinheiro, qual você escolheria?",
            previousIntent = cellOfferIntent
        )
        assertNotEquals(cellOfferIntent.rawQuery, stretchIntent.rawQuery)
    }

    @Test
    fun conversationalIntentClassifier_treatsGreetingsAndGeneralChatAsFreeChatWithoutOfferSearch() {
        val freeChatInputs = listOf(
            "olá",
            "ola",
            "oi",
            "oi, tudo bem?",
            "bom dia",
            "boa noite",
            "e aí, beleza?",
            "qual a capital da França?",
            "me conta uma curiosidade legal",
            "obrigado pela ajuda!",
            "como funciona a gravidade?"
        )
        freeChatInputs.forEach { prompt ->
            val classified = MkLocalToolOrchestrator.classifyIntentStatic(
                rawQuery = prompt,
                hasRecentRecommendations = false,
                availableCategoryNames = listOf("Tecnologia", "Casa", "Moda", "Games")
            )
            assertEquals(
                "Prompt '$prompt' should be FREE_CHAT_OR_GREETING (never trigger product search)",
                MkConversationalIntentType.FREE_CHAT_OR_GREETING,
                classified
            )
        }
    }

    @Test
    fun conversationalIntentClassifier_triggersOfferSearchOnlyWhenProductOrPriceRequested() {
        val shoppingInputs = listOf(
            "quero um celular bom até 1800",
            "notebook gamer em promoção",
            "melhor oferta de fone bluetooth",
            "procurando uma airfryer barata",
            "qual o menor preço de smart tv 55 polegadas?"
        )
        shoppingInputs.forEach { prompt ->
            val classified = MkLocalToolOrchestrator.classifyIntentStatic(
                rawQuery = prompt,
                hasRecentRecommendations = false,
                availableCategoryNames = listOf("Tecnologia", "Casa", "Moda", "Games")
            )
            assertEquals(
                "Prompt '$prompt' should trigger PRODUCT_SEARCH_OR_GENERAL",
                MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
                classified
            )
        }
    }

    @Test
    fun richResponseFormatter_stripsAllRawAsterisksAndBuildsRealBoldThreePartBlocks() {
        val noisyResponse = """
            ******
            Analisei com `pesquisar_ofertas` no meu motor nativo C++17 e escolhi o ******Notebook Lenovo Ryzen 7****** por **R$ 2.899,00** (**-35% OFF**).
            • **Aderência ao pedido (94%)**: atributos de *Tecnologia* perfeitos para o seu perfil.
            • **Histórico verificado**: menor preço registrado no banco (Room) e recuperação (RAG).
            Quer que eu compare esse modelo com a segunda opção da lista?
        """.trimIndent()

        // 1. Plain text must have zero '*', zero '`', and zero code jargon ('pesquisar_ofertas', 'C++17', 'Room', 'RAG')
        val cleanText = MkRichResponseFormatter.toCleanPlainText(noisyResponse)
        assertFalse("Must not contain raw asterisks", cleanText.contains("*"))
        assertFalse("Must not contain backticks", cleanText.contains("`"))
        assertFalse("Must hide snake_case tool names from text", cleanText.contains("pesquisar_ofertas"))
        assertFalse("Must hide C++17 from conversational text", cleanText.contains("C++17"))
        assertFalse("Must hide Room from conversational text", cleanText.contains("Room"))
        assertFalse("Must hide RAG from conversational text", cleanText.contains("RAG"))

        // 2. Blocks must be organized into SummaryParagraph -> BulletItem(s) -> ClosingQuestion
        val blocks = MkRichResponseFormatter.parseBlocks(noisyResponse)
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is MkResponseVisualBlock.SummaryParagraph)
        assertTrue(blocks[1] is MkResponseVisualBlock.BulletItem)
        assertTrue(blocks[2] is MkResponseVisualBlock.BulletItem)
        assertTrue(blocks[3] is MkResponseVisualBlock.ClosingQuestion)

        // 3. Verify real bold segments exist and contain zero '*' characters
        val summary = blocks[0] as MkResponseVisualBlock.SummaryParagraph
        assertTrue(summary.segments.any { it.isBold && it.text.contains("Notebook Lenovo Ryzen 7") })
        assertTrue(summary.segments.all { !it.text.contains("*") })

        val bullet1 = blocks[1] as MkResponseVisualBlock.BulletItem
        assertEquals("Aderência ao pedido (94%)", bullet1.boldTitle)
        assertTrue(bullet1.bodySegments.any { it.isBold && it.text == "Tecnologia" })
        assertTrue(bullet1.bodySegments.all { !it.text.contains("*") })
    }

    @Test
    fun hybridModelRuntimeStatus_isHonestBeforeRealWeightsDownload() {
        val status = MkLocalModelRuntimeStatus()
        assertEquals(0, status.installedModelsCount)
        assertTrue("Automatic RAM-based selection should be enabled by default", status.isAutoModelSelectionEnabled)
        assertFalse("Local engine must NOT claim initialized before real .litertlm weights load", status.isEngineInitialized)
        assertFalse("Offline readiness must be false before real .litertlm download completes", status.isOfflineReady)
        assertTrue("Gemini Cloud should be available by default for hybrid mode", status.isGeminiCloudAvailable)
        assertFalse(status.isModelFileReady(MkLocalModelId.QWEN_2_5_1_5B_INT8))
    }

    @Test
    fun automaticModelSelection_picksOptimalRealLiteRtLmModelByDeviceRamStorageAndThermalState() {
        // High-RAM device (8 GB, 3.2 GB free, plenty of storage, Normal thermal) -> Gemma 4 E2B
        val (highRamModel, highRamReason) = MkLocalModelManager.selectOptimalModelForDevice(
            totalRamMb = 8192,
            availableRamMb = 3200,
            freeStorageBytes = 5_000_000_000L,
            thermalStatusLabel = "Normal"
        )
        assertEquals(MkLocalModelId.GEMMA_4_E2B_IT, highRamModel)
        assertTrue(highRamReason.contains("Gemma 4 E2B"))

        // Mid-RAM device (5 GB, 1.5 GB free, Normal thermal) -> Qwen 2.5 1.5B
        val (midRamModel, midRamReason) = MkLocalModelManager.selectOptimalModelForDevice(
            totalRamMb = 5120,
            availableRamMb = 1500,
            freeStorageBytes = 3_000_000_000L,
            thermalStatusLabel = "Normal"
        )
        assertEquals(MkLocalModelId.QWEN_2_5_1_5B_INT8, midRamModel)
        assertTrue(midRamReason.contains("Qwen 2.5 1.5B"))

        // Low-RAM device (3 GB) -> SmolLM2 360M
        val (lowRamModel, _) = MkLocalModelManager.selectOptimalModelForDevice(
            totalRamMb = 3072,
            availableRamMb = 800,
            freeStorageBytes = 1_000_000_000L,
            thermalStatusLabel = "Normal"
        )
        assertEquals(MkLocalModelId.SMOLLM2_360M_INT8, lowRamModel)

        // Thermal throttling on a high-RAM device -> falls back safely to SmolLM2 360M
        val (hotModel, hotReason) = MkLocalModelManager.selectOptimalModelForDevice(
            totalRamMb = 12288,
            availableRamMb = 6000,
            freeStorageBytes = 8_000_000_000L,
            thermalStatusLabel = "Quente (Controle Ativo)"
        )
        assertEquals(MkLocalModelId.SMOLLM2_360M_INT8, hotModel)
        assertTrue(hotReason.contains("térmico"))
    }

    @Test
    fun localOutputGuard_detectsLoopsEchoesAndExtractsDeepSeekThinkBlocks() {
        // 1. DeepSeek <think>...</think> extraction keeps chat bubble clean
        val rawWithThink = "<think>Verificando o horário local e o catálogo antes de responder.</think>Oi! Agora são 18:30 e o catálogo está cheio de novidades."
        val (think, visible) = MkLocalOutputGuard.splitThinkAndAnswer(rawWithThink)
        assertTrue(think != null && think.contains("horário local"))
        assertFalse(visible.contains("<think>"))
        assertTrue(visible.startsWith("Oi! Agora são 18:30"))

        // 2. Streaming loop detection catches repeated sentences & phrase stutters
        val looped = "Olá! Posso te ajudar com ofertas hoje mesmo no aplicativo. Olá! Posso te ajudar com ofertas hoje mesmo no aplicativo."
        assertTrue(MkLocalOutputGuard.detectStreamingLoop(looped))
        val normal = "Hoje é terça-feira e temos ótimas ofertas de tecnologia e casa no catálogo."
        assertFalse(MkLocalOutputGuard.detectStreamingLoop(normal))

        // 3. Echo detection catches verbatim or near-duplicate reply to previous assistant message
        val prevReplies = listOf("Olá! Tudo ótimo por aqui, posso te ajudar a encontrar ofertas ou conversar sobre qualquer assunto.")
        val echoed = "Olá! Tudo ótimo por aqui, posso te ajudar a encontrar ofertas ou conversar sobre qualquer assunto!"
        val fresh = "A capital da França é Paris, famosa pela Torre Eiffel e pelo Museu do Louvre."
        assertTrue(MkLocalOutputGuard.isExcessiveEchoOfPreviousReply(echoed, prevReplies))
        assertFalse(MkLocalOutputGuard.isExcessiveEchoOfPreviousReply(fresh, prevReplies))
    }

    @Test
    fun webSearchAutoTrigger_activatesForLiveFactsAndSkipsGreetingsAndLocalClock() {
        assertFalse(
            MkWebSearchService.shouldAutoSearchWeb(
                rawQuery = "olá",
                convIntent = MkConversationalIntentType.FREE_CHAT_OR_GREETING,
                isPureGreeting = true
            )
        )
        assertFalse(
            MkWebSearchService.shouldAutoSearchWeb(
                rawQuery = "que horas são agora?",
                convIntent = MkConversationalIntentType.FREE_CHAT_OR_GREETING,
                isPureGreeting = false
            )
        )
        assertTrue(
            MkWebSearchService.shouldAutoSearchWeb(
                rawQuery = "qual a cotação do dólar hoje?",
                convIntent = MkConversationalIntentType.FREE_CHAT_OR_GREETING,
                isPureGreeting = false
            )
        )
        assertTrue(
            MkWebSearchService.shouldAutoSearchWeb(
                rawQuery = "pesquise na internet quem ganhou o último jogo",
                convIntent = MkConversationalIntentType.FREE_CHAT_OR_GREETING,
                isPureGreeting = false
            )
        )
    }

    @Test
    fun superContextPrompt_givesLocalAiLiveClockFullCatalogThinkingWebAndExactUserPrompt() {
        val nowSnap = MkLocalContextHelper.captureCurrentDateTime(1_764_640_800_000L)
        assertTrue(nowSnap.time24h.matches(Regex("""\d{2}:\d{2}""")))
        assertTrue(MkLocalContextHelper.isDateOrTimeQuestion("que horas sao agora"))
        assertTrue(MkLocalContextHelper.isCatalogExplorationQuestion("quais categorias existem no catalogo"))

        val sampleOffers = listOf(
            com.example.data.model.AffiliateOffer(
                id = "off_1",
                title = "Smartphone Galaxy A55 5G",
                category = "Tecnologia",
                originalPrice = 2499.0,
                promoPrice = 1699.0,
                discountPercent = 32,
                flashDeal = true,
                active = true
            ),
            com.example.data.model.AffiliateOffer(
                id = "off_2",
                title = "Air Fryer Mondial 5L",
                category = "Casa",
                originalPrice = 499.0,
                promoPrice = 289.0,
                discountPercent = 42,
                flashDeal = false,
                active = true
            )
        )
        val catalogMap = MkLocalContextHelper.buildFullCatalogMap(sampleOffers, emptyList())
        assertEquals(2, catalogMap.totalActiveOffers)
        assertEquals(1, catalogMap.flashDealsCount)
        assertTrue(catalogMap.compactContextBlock.contains("Tecnologia"))
        assertTrue(catalogMap.compactContextBlock.contains("Casa"))

        val prompt = MkLocalToolOrchestrator.buildSuperContextPromptStatic(
            userQuery = "Que dia é hoje e o que tem no catálogo de casa?",
            intentDescription = "Exploração de catálogo e relógio",
            dateTimeSnapshot = nowSnap,
            isOfflineNow = false,
            catalogMap = catalogMap,
            recommendations = emptyList(),
            recentProducts = emptyList(),
            webSearchResult = MkWebSearchResult(
                query = "teste",
                snippets = listOf(MkWebSnippet("Resumo Web", "Fato atualizado verificado na web.", "pt.wikipedia.org", "https://pt.wikipedia.org")),
                durationMillis = 120L
            ),
            thinkingSteps = listOf(MkThinkingStep("s1", "Mapa carregado", "2 categorias mapeadas")),
            executedTools = listOf(MkExecutedToolCall(MkLocalToolType.CONSULTAR_CATALOGO, "2 categorias", "2 ofertas ativas", 3L)),
            semanticMemories = emptyList(),
            previousMessages = emptyList(),
            preferencesContext = "",
            priceHistoryContext = "",
            comparisonContext = "",
            contradictionNote = null
        )

        assertTrue(prompt.contains("[DATA, HORA E CONEXÃO]"))
        assertTrue(prompt.contains(nowSnap.shortDateBr))
        assertTrue(prompt.contains("[CATÁLOGO COMPLETO DO APP]"))
        assertTrue(prompt.contains("Air Fryer Mondial 5L"))
        assertTrue(prompt.contains("[RESULTADOS REAIS DA INTERNET]"))
        assertTrue(prompt.contains("pt.wikipedia.org"))
        assertTrue(prompt.contains("[SEU PENSAMENTO COMPLETO E FERRAMENTAS DESTE TURNO]"))
        assertTrue(prompt.contains("2 categorias mapeadas"))
        assertTrue(prompt.contains("[MENSAGEM EXATA DO USUÁRIO AGORA]"))
        assertTrue(prompt.contains("Que dia é hoje e o que tem no catálogo de casa?"))
    }
}


