package com.example.domain.intelligence

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * JVM unit tests covering MK Intelligence Cloudflare Workers AI integration:
 * - Endpoint and model configuration (`frontmk-mk-ai` + `@cf/ibm-granite/granite-4.0-h-micro`)
 * - Exclusive Cloudflare Workers AI routing with zero authentication required
 * - `/health` response parsing and real HTTP integration without Authorization header
 * - Lean prompt construction (avoiding duplicate catalog bloat)
 * - Granular HTTP & network error handling without exposing sensitive details
 */
class MkWorkersAiBridgeTest {

    @Test
    fun workerEndpointAndModelConstants_matchDedicatedCloudflareInfrastructure() {
        assertEquals(
            "https://frontmk-mk-ai.frontmk-rafael.workers.dev",
            MkGeminiCloudBridge.MK_AI_WORKER_BASE_URL
        )
        assertEquals(
            "@cf/ibm-granite/granite-4.0-h-micro",
            MkGeminiCloudBridge.WORKERS_AI_MODEL_ID
        )
    }

    @Test
    fun transportRouting_usesCloudflareWorkersAiExclusivelyWithNoOtherProviders() {
        assertEquals(
            listOf(MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI),
            MkGeminiTransportMode.entries
        )
        assertEquals(
            listOf(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY),
            MkGeminiBackendChannel.entries
        )

        val withUrl = MkGeminiCloudBridge.buildTransportExecutionPlan(
            mode = MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI,
            hasGatewayUrl = true
        )
        assertEquals(listOf(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY), withUrl)

        val withoutUrl = MkGeminiCloudBridge.buildTransportExecutionPlan(
            mode = MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI,
            hasGatewayUrl = false
        )
        assertTrue(withoutUrl.isEmpty())
    }

    @Test
    fun unauthenticatedStreamAndHealthCalls_succeedWithoutAuthorizationHeader() = runTest {
        var receivedAuthHeader: String? = "NOT_CALLED"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/health") { exchange ->
            val body = """{"ok":true,"service":"frontmk-mk-ai","authRequired":false,"model":"@cf/ibm-granite/granite-4.0-h-micro","workersAiConfigured":true}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/ai/mk-chat") { exchange ->
            receivedAuthHeader = exchange.requestHeaders.getFirst("Authorization")
            val sse = "data: {\"text\":\"Olá! Resposta direta do Workers AI.\",\"model\":\"@cf/ibm-granite/granite-4.0-h-micro\"}\n\ndata: [DONE]\n\n".toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.responseHeaders.add("X-FrontMK-Model", "@cf/ibm-granite/granite-4.0-h-micro")
            exchange.sendResponseHeaders(200, sse.size.toLong())
            exchange.responseBody.use { it.write(sse) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val bridge = MkGeminiCloudBridge(OkHttpClient())

            val health = bridge.checkWorkerHealth(baseUrl)
            assertTrue(health.ok)
            assertEquals("frontmk-mk-ai", health.service)
            assertEquals("@cf/ibm-granite/granite-4.0-h-micro", health.model)
            assertTrue(health.workersAiConfigured)

            val partials = mutableListOf<String>()
            val result = bridge.streamResponse(
                userMessage = "oi",
                recentHistory = emptyList(),
                memoryContext = "",
                offerCatalogContext = null,
                isShoppingIntent = false,
                workerBaseUrlOverride = baseUrl,
                onPartialText = { partials += it }
            )

            assertNull("Must NOT require or send Authorization header", receivedAuthHeader)
            assertTrue("Expected Success without login, got $result", result is MkGeminiTurnResult.Success)
            val success = result as MkGeminiTurnResult.Success
            assertEquals("Olá! Resposta direta do Workers AI.", success.fullText)
            assertEquals(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY, success.activeChannel)
            assertEquals("Granite 4.0 Micro", success.activeModelDisplayLabel)
            assertTrue(partials.isNotEmpty())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun healthResponseParser_handlesHealthyDegradedAndMalformedPayloads() {
        val okStatus = MkGeminiCloudBridge.parseHealthResponse(
            httpCode = 200,
            rawBody = """{"ok":true,"service":"frontmk-mk-ai","model":"@cf/ibm-granite/granite-4.0-h-micro","workersAiConfigured":true}"""
        )
        assertTrue(okStatus.ok)
        assertEquals("frontmk-mk-ai", okStatus.service)
        assertEquals("@cf/ibm-granite/granite-4.0-h-micro", okStatus.model)
        assertTrue(okStatus.workersAiConfigured)
        assertEquals(200, okStatus.httpCode)

        val unavailable = MkGeminiCloudBridge.parseHealthResponse(
            httpCode = 503,
            rawBody = """{"ok":false,"error":"Service unavailable"}"""
        )
        assertFalse(unavailable.ok)
        assertEquals(503, unavailable.httpCode)
        assertEquals("Service unavailable", unavailable.errorMessage)

        val malformed = MkGeminiCloudBridge.parseHealthResponse(
            httpCode = 200,
            rawBody = "not-json"
        )
        assertFalse(malformed.ok)
        assertNotNull(malformed.errorMessage)
    }

    @Test
    fun workerHttpErrorMapper_mapsAllErrorCodesSafelyWithoutMaskingAsAppCheck() {
        val err401 = MkGeminiCloudBridge.mapWorkerHttpError(401, """{"ok":false,"error":"Authorization Bearer token is required"}""")
        assertTrue(err401.userFacingMessage.contains("frontmk-mk-ai", ignoreCase = true))
        assertFalse(err401.userFacingMessage.contains("App Check", ignoreCase = true))

        val err413 = MkGeminiCloudBridge.mapWorkerHttpError(413, """{"ok":false,"error":"Payload too large"}""")
        assertTrue(err413.userFacingMessage.contains("grande", ignoreCase = true))

        val err429 = MkGeminiCloudBridge.mapWorkerHttpError(
            429,
            """{"ok":false,"error":"Limite temporário de mensagens atingido."}"""
        )
        assertTrue(err429.userFacingMessage.contains("Limite", ignoreCase = true))

        val err502 = MkGeminiCloudBridge.mapWorkerHttpError(502, """{"ok":false,"error":"Workers AI retornou uma resposta vazia."}""")
        assertTrue(err502.userFacingMessage.contains("vazia", ignoreCase = true))

        val err503 = MkGeminiCloudBridge.mapWorkerHttpError(503, """{"ok":false,"error":"Binding missing"}""")
        assertEquals("Binding missing", err503.userFacingMessage)

        val err504 = MkGeminiCloudBridge.mapWorkerHttpError(504, "")
        assertTrue(err504.userFacingMessage.contains("tempo limite", ignoreCase = true))
    }

    @Test
    fun networkFailureMapper_returnsFriendlyMessagesForCommonConnectivityExceptions() {
        assertTrue(MkGeminiCloudBridge.mapNetworkFailureMessage(UnknownHostException("dns")).contains("internet", ignoreCase = true))
        assertTrue(MkGeminiCloudBridge.mapNetworkFailureMessage(SocketTimeoutException("timeout")).contains("tempo limite", ignoreCase = true))
        assertTrue(MkGeminiCloudBridge.mapNetworkFailureMessage(ConnectException("refused")).contains("alcançar", ignoreCase = true))
        assertTrue(MkGeminiCloudBridge.mapNetworkFailureMessage(SSLException("tls")).contains("TLS", ignoreCase = true))
    }

    @Test
    fun workerPromptBuilder_keepsCompactUsefulContextWithoutDuplicatingLargeCatalogDump() {
        val bloatedLiveSummary = """
            Agora: Sexta, 04/12/2026 às 14:30
            Conexão: online
            [CATÁLOGO COMPLETO DO APP]
            • Smartphone X — R$ 1.999,00 (-20%)
            • Notebook Y — R$ 4.999,00 (-15%)
            • Fone Z — R$ 199,00 (-30%)
        """.trimIndent()

        val prompt = MkGeminiCloudBridge.buildWorkerPrompt(
            userMessage = "Qual o histórico do notebook gamer?",
            memoryContext = "- Preferências: Tecnologia",
            liveContextSummary = bloatedLiveSummary
        )

        assertTrue(prompt.contains("Agora: Sexta, 04/12/2026"))
        assertTrue(prompt.contains("Preferências: Tecnologia"))
        assertTrue(prompt.contains("Qual o histórico do notebook gamer?"))
        assertFalse("Should not duplicate offer price lines already retrieved by Worker MCP", prompt.contains("R$ 1.999,00"))
        assertFalse(prompt.contains("R$ 4.999,00"))
    }

    @Test
    fun sseParser_parsesGraniteModelFrameAndIgnoresDoneAndInvalidFrames() {
        val frame = MkGeminiCloudBridge.extractTextFromSsePayload(
            """{"text":"O menor preço registrado foi R$ 5.299,00.","model":"@cf/ibm-granite/granite-4.0-h-micro"}"""
        )
        assertNotNull(frame)
        assertEquals("O menor preço registrado foi R$ 5.299,00.", frame?.textDelta)
        assertEquals("@cf/ibm-granite/granite-4.0-h-micro", frame?.modelName)

        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload("[DONE]"))
        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload(""))
        assertNull(MkGeminiCloudBridge.extractTextFromSsePayload("{broken"))
    }
}
