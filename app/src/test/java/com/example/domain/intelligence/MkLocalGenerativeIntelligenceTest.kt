package com.example.domain.intelligence

import com.example.data.local.AppPreferences
import com.example.data.local.NotificationFrequency
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.data.model.PromoCampaign
import com.example.domain.mcp.McpCatalogSnapshot
import com.example.domain.mcp.MkOpenMcpServer
import com.example.nativeengine.MetricsNativeBridge
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MkLocalGenerativeIntelligenceTest {

    @Test
    fun realSemanticEmbeddings_distinguishPortugueseDomainsWithoutRandomHashes() {
        val mobileSim = MetricsNativeBridge.computeSemanticCosine(
            "celular smartphone android 5g",
            "telefone iphone galaxy camera bateria"
        )
        val unrelatedSim = MetricsNativeBridge.computeSemanticCosine(
            "celular smartphone android 5g",
            "panela pressao fritadeira airfryer cozinha"
        )
        assertTrue(
            "Expected trained domain embedding similarity ($mobileSim) > unrelated ($unrelatedSim)",
            mobileSim > unrelatedSim + 0.20
        )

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
    fun geminiCloudBridge_detectsHttp404AndAppCheckErrorsAndOrdersFallbackChain() {
        assertEquals("gemini-3.8-flash", MkGeminiCloudBridge.FALLBACK_CANDIDATES.first().modelName)
        assertTrue(MkGeminiCloudBridge.FALLBACK_CANDIDATES.size >= 4)

        assertTrue(MkGeminiCloudBridge.isModelNotFound404(RuntimeException("HTTP 404: models/gemini-3.8-flash is not found")))
        assertTrue(MkGeminiCloudBridge.isModelNotFound404(IllegalStateException("NOT_FOUND: model not found for API version")))
        assertFalse(MkGeminiCloudBridge.isModelNotFound404(RuntimeException("HTTP 403 App Check token rejected")))

        assertTrue(MkGeminiCloudBridge.isAppCheckTokenError(RuntimeException("Firebase App Check token is invalid.")))
        assertTrue(MkGeminiCloudBridge.isAppCheckTokenError(RuntimeException("HTTP 403: X-Firebase-AppCheck attestation failed")))
        assertFalse(MkGeminiCloudBridge.isAppCheckTokenError(RuntimeException("HTTP 404 model not found")))

        val working = MkGeminiCloudBridge.FALLBACK_CANDIDATES[2]
        val ordered = MkGeminiCloudBridge.buildOrderedCandidateList(working)
        assertEquals(working, ordered.first())
        assertEquals(MkGeminiCloudBridge.FALLBACK_CANDIDATES.size, ordered.size)
    }

    @Test
    fun autonomousSourceAndCategorySelection_choosesModeAndCategoryAutomaticallyFromPrompt() {
        val categories = listOf("Tecnologia", "Casa", "Moda", "Games")

        val discountQuery = "Me mostra o maior desconto relâmpago em tecnologia hoje"
        val discountSelection = MkLocalToolOrchestrator.selectAutonomousSourceAndCategory(
            rawQuery = discountQuery,
            parsedIntent = MkIntelligenceIntentParser.parse(discountQuery, availableCategoryNames = categories),
            convIntent = MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
            liveMercadoLivreCount = 0,
            availableCategoryNames = categories
        )
        assertEquals(MkSourceMode.CATALOG_MAX_DISCOUNT, discountSelection.sourceMode)
        assertEquals("Tecnologia", discountSelection.selectedCategory)

        val mlQuery = "Quero comparar preços ao vivo no Mercado Livre de airfryer para casa"
        val mlSelection = MkLocalToolOrchestrator.selectAutonomousSourceAndCategory(
            rawQuery = mlQuery,
            parsedIntent = MkIntelligenceIntentParser.parse(mlQuery, availableCategoryNames = categories),
            convIntent = MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
            liveMercadoLivreCount = 5,
            availableCategoryNames = categories
        )
        assertEquals(MkSourceMode.CATALOG_PLUS_ML, mlSelection.sourceMode)
        assertEquals("Casa", mlSelection.selectedCategory)

        val generalQuery = "Procurando um notebook bom"
        val generalSelection = MkLocalToolOrchestrator.selectAutonomousSourceAndCategory(
            rawQuery = generalQuery,
            parsedIntent = MkIntelligenceIntentParser.parse(generalQuery, availableCategoryNames = categories),
            convIntent = MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
            liveMercadoLivreCount = 0,
            availableCategoryNames = categories
        )
        assertEquals(MkSourceMode.ALL_SOURCES, generalSelection.sourceMode)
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

        val cleanText = MkRichResponseFormatter.toCleanPlainText(noisyResponse)
        assertFalse("Must not contain raw asterisks", cleanText.contains("*"))
        assertFalse("Must not contain backticks", cleanText.contains("`"))
        assertFalse("Must hide snake_case tool names from text", cleanText.contains("pesquisar_ofertas"))
        assertFalse("Must hide C++17 from conversational text", cleanText.contains("C++17"))
        assertFalse("Must hide Room from conversational text", cleanText.contains("Room"))
        assertFalse("Must hide RAG from conversational text", cleanText.contains("RAG"))

        val blocks = MkRichResponseFormatter.parseBlocks(noisyResponse)
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is MkResponseVisualBlock.SummaryParagraph)
        assertTrue(blocks[1] is MkResponseVisualBlock.BulletItem)
        assertTrue(blocks[2] is MkResponseVisualBlock.BulletItem)
        assertTrue(blocks[3] is MkResponseVisualBlock.ClosingQuestion)

        val summary = blocks[0] as MkResponseVisualBlock.SummaryParagraph
        assertTrue(summary.segments.any { it.isBold && it.text.contains("Notebook Lenovo Ryzen 7") })
        assertTrue(summary.segments.all { !it.text.contains("*") })

        val bullet1 = blocks[1] as MkResponseVisualBlock.BulletItem
        assertEquals("Aderência ao pedido (94%)", bullet1.boldTitle)
        assertTrue(bullet1.bodySegments.any { it.isBold && it.text == "Tecnologia" })
        assertTrue(bullet1.bodySegments.all { !it.text.contains("*") })
    }

    @Test
    fun cloudRuntimeStatus_reflectsFirebaseAiLogicOnlyArchitecture() {
        val status = MkLocalModelRuntimeStatus()
        assertTrue("Gemini Cloud should be available by default", status.isGeminiCloudAvailable)
        assertTrue(status.activeBackend.contains("Firebase AI"))
        assertTrue(status.activeGeminiModelLabel.contains("Gemini"))
    }

    @Test
    fun localOutputGuard_detectsLoopsEchoesAndExtractsThinkBlocks() {
        val rawWithThink = "<think>Verificando o horário local e o catálogo antes de responder.</think>Oi! Agora são 18:30 e o catálogo está cheio de novidades."
        val (think, visible) = MkLocalOutputGuard.splitThinkAndAnswer(rawWithThink)
        assertTrue(think != null && think.contains("horário local"))
        assertFalse(visible.contains("<think>"))
        assertTrue(visible.startsWith("Oi! Agora são 18:30"))

        val looped = "Olá! Posso te ajudar com ofertas hoje mesmo no aplicativo. Olá! Posso te ajudar com ofertas hoje mesmo no aplicativo."
        assertTrue(MkLocalOutputGuard.detectStreamingLoop(looped))
        val normal = "Hoje é terça-feira e temos ótimas ofertas de tecnologia e casa no catálogo."
        assertFalse(MkLocalOutputGuard.detectStreamingLoop(normal))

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
    fun superContextPrompt_givesAiLiveClockFullCatalogThinkingWebAndExactUserPrompt() {
        val nowSnap = MkLocalContextHelper.captureCurrentDateTime(1_764_640_800_000L)
        assertTrue(nowSnap.time24h.matches(Regex("""\d{2}:\d{2}""")))
        assertTrue(MkLocalContextHelper.isDateOrTimeQuestion("que horas sao agora"))
        assertTrue(MkLocalContextHelper.isCatalogExplorationQuestion("quais categorias existem no catalogo"))

        val sampleOffers = listOf(
            AffiliateOffer(
                id = "off_1",
                title = "Smartphone Galaxy A55 5G",
                category = "Tecnologia",
                originalPrice = 2499.0,
                promoPrice = 1699.0,
                discountPercent = 32,
                flashDeal = true,
                active = true
            ),
            AffiliateOffer(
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

    @Test
    fun notificationSettingsAndPrivacyIdConsent_enforceQuietHoursFrequencyAndOptInMasking() {
        val base = AppPreferences(
            notificationsMasterEnabled = true,
            notificationFrequency = NotificationFrequency.EVERY_3_HOURS,
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietEndHour = 7,
            lastNotifiedTimestampMillis = 0L
        )
        // Overnight quiet window 22h..07h
        assertTrue(base.isWithinQuietHours(23))
        assertTrue(base.isWithinQuietHours(2))
        assertFalse(base.isWithinQuietHours(14))

        // Inside quiet hours blocks notification
        assertFalse(base.shouldDispatchNotification(isUrgent = false, nowMillis = 20_000_000L, currentHour24 = 23))
        // Outside quiet hours but within 3h cooldown blocks notification
        assertFalse(
            base.copy(lastNotifiedTimestampMillis = 19_000_000L)
                .shouldDispatchNotification(isUrgent = false, nowMillis = 20_000_000L, currentHour24 = 14)
        )
        // Outside quiet hours and past 3h cooldown allows notification
        assertTrue(base.shouldDispatchNotification(isUrgent = false, nowMillis = 20_000_000L, currentHour24 = 14))

        // Master switch OFF blocks even urgent notifications
        assertFalse(
            base.copy(notificationsMasterEnabled = false)
                .shouldDispatchNotification(isUrgent = true, nowMillis = 20_000_000L, currentHour24 = 14)
        )

        // URGENT_ONLY frequency blocks non-urgent and allows urgent
        val urgentOnly = base.copy(notificationFrequency = NotificationFrequency.URGENT_ONLY, quietHoursEnabled = false)
        assertFalse(urgentOnly.shouldDispatchNotification(isUrgent = false, nowMillis = 20_000_000L, currentHour24 = 14))
        assertTrue(urgentOnly.shouldDispatchNotification(isUrgent = true, nowMillis = 20_000_000L, currentHour24 = 14))

        // Privacy ID defaults to opt-in OFF and masks ID when granted
        val defaultPrivacy = AppPreferences()
        assertFalse(defaultPrivacy.privacyIdConsentGranted)
        assertEquals("Coleta desativada", defaultPrivacy.maskedPrivacyId())

        val consentedPrivacy = AppPreferences(
            privacyIdConsentGranted = true,
            privacyAnonymousId = "fmk-anon-1234567890abcdef"
        )
        val masked = consentedPrivacy.maskedPrivacyId()
        assertTrue(masked.startsWith("fmk-anon"))
        assertTrue(masked.contains("…"))
        assertTrue(masked.endsWith("cdef"))
    }

    @Test
    fun openMcpServer_sanitizesPublicUrlsAndExposesAllSevenOpenTools() {
        assertEquals(7, MkOpenMcpServer.EXPOSED_TOOL_SUMMARIES.size)
        assertEquals(
            "https://my-worker.workers.dev/mcp",
            MkOpenMcpServer.sanitizeMcpEndpointUrl("https://my-worker.workers.dev/")
        )
        assertEquals(
            "https://my-worker.workers.dev/mcp",
            MkOpenMcpServer.sanitizeMcpEndpointUrl("https://my-worker.workers.dev/mcp")
        )
        assertEquals("", MkOpenMcpServer.sanitizeMcpEndpointUrl("ftp://invalid.example.com"))

        // Verify JSON-RPC dispatcher when org.json implementation is available on classpath
        val snapshot = McpCatalogSnapshot(
            offers = listOf(
                AffiliateOffer(
                    id = "off_tv",
                    title = "Smart TV 4K 55 Polegadas OLED",
                    category = "Tecnologia",
                    originalPrice = 4200.0,
                    promoPrice = 2899.0,
                    discountPercent = 31,
                    flashDeal = true,
                    active = true,
                    platform = "Mercado Livre"
                )
            ),
            categories = listOf(
                OfferCategory(id = "cat_tec", name = "Tecnologia", active = true)
            ),
            campaigns = listOf(
                PromoCampaign(id = "camp_1", title = "Semana Flash FrontMK", message = "Até 50% OFF")
            )
        )
        val rpcResult = runCatching {
            MkOpenMcpServer.handleJsonRpc("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{}}""", snapshot)
        }.getOrNull()
        if (rpcResult != null) {
            val json = Json { ignoreUnknownKeys = true }
            val initResp = json.parseToJsonElement(rpcResult).jsonObject
            assertEquals("2.0", initResp["jsonrpc"]?.jsonPrimitive?.content)
            val serverName = initResp["result"]?.jsonObject?.get("serverInfo")?.jsonObject?.get("name")?.jsonPrimitive?.content
            assertEquals("frontmk-offers-open-mcp", serverName)

            val toolsRaw = MkOpenMcpServer.handleJsonRpc("""{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""", snapshot)
            val tools = json.parseToJsonElement(toolsRaw!!).jsonObject["result"]?.jsonObject?.get("tools")?.jsonArray
            assertEquals(7, tools?.size)
        }
    }
}
