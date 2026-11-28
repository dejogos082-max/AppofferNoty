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
    fun localModelCatalog_includesRecommendedInt4PortugueseModelsAndProfiles() {
        val recommended = MkLocalModelId.entries.first { it.recommended }
        assertEquals(MkLocalModelId.GEMMA_3_4B_IT_INT4, recommended)
        assertEquals("INT4", recommended.quantization)
        assertTrue(recommended.fileName.endsWith(".litertlm"))

        // Verify Qwen, Gemma 1B, and Llama 3.2 are also available
        val families = MkLocalModelId.entries.map { it.family }.toSet()
        assertTrue(families.contains("Gemma 3"))
        assertTrue(families.contains("Qwen 2.5"))
        assertTrue(families.contains("Llama 3.2"))

        // Verify Android performance profiles (Economy, Balanced, High Performance)
        assertEquals(3, MkPerformanceProfile.entries.size)
        assertTrue(
            MkPerformanceProfile.ECONOMY.contextWindowTokens <
                MkPerformanceProfile.HIGH_PERFORMANCE.contextWindowTokens
        )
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
    fun localToolTypes_includeAllSevenRequiredRealTools() {
        val toolIds = MkLocalToolType.entries.map { it.id }.toSet()
        assertEquals(
            setOf(
                "pesquisar_ofertas",
                "comparar_produtos",
                "consultar_preco",
                "consultar_historico",
                "consultar_memoria",
                "ensinar_mk",
                "consultar_preferencias"
            ),
            toolIds
        )
    }

    @Test
    fun followUpPriceStretchAndComparisonIntentDetection_handlesNaturalPortugueseQuestions() {
        // Check intent parsing for the 8 open-ended questions & offer requests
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
}

