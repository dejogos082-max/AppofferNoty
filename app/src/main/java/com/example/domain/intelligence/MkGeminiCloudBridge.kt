package com.example.domain.intelligence

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlin.math.max

/**
 * Transport mode for MK Intelligence.
 * Uses exclusively Cloudflare Workers AI (`frontmk-mk-ai`) without requiring user login.
 */
enum class MkGeminiTransportMode(
    val shortLabel: String,
    val description: String
) {
    CLOUDFLARE_WORKERS_AI(
        shortLabel = "Workers AI",
        description = "Usa exclusivamente Cloudflare Workers AI sem necessidade de login."
    );

    fun nextMode(): MkGeminiTransportMode = CLOUDFLARE_WORKERS_AI
}

enum class MkGeminiBackendChannel(val displaySuffix: String) {
    FRONTMK_WORKER_GATEWAY("Cloudflare Workers AI")
}

/**
 * Autonomous card curation decision returned by Cloudflare Workers AI (0 to 5 real catalog IDs).
 */
data class MkAiCardSelection(
    val hasExplicitDirective: Boolean = false,
    val showCards: Boolean = false,
    val selectedOfferIds: List<String> = emptyList()
)

/**
 * Compact catalog candidate forwarded to Cloudflare Workers AI so the model can choose
 * exact real catalog IDs to display as editorial cards in the chat.
 */
data class MkCatalogCandidateDto(
    val id: String,
    val title: String,
    val promoPrice: Double,
    val originalPrice: Double,
    val discountPercent: Long,
    val category: String,
    val platform: String,
    val flashDeal: Boolean = false,
    val couponCode: String = ""
)

sealed interface MkGeminiTurnResult {
    data class Success(
        val fullText: String,
        val approxTokens: Int,
        val firstTokenLatencyMs: Long,
        val activeModelDisplayLabel: String,
        val activeChannel: MkGeminiBackendChannel = MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY,
        val cardSelection: MkAiCardSelection = MkAiCardSelection()
    ) : MkGeminiTurnResult

    data class Failure(
        val userFacingMessage: String,
        val technicalCause: String
    ) : MkGeminiTurnResult
}

data class MkWorkerHealthStatus(
    val ok: Boolean,
    val service: String,
    val model: String,
    val workersAiConfigured: Boolean,
    val httpCode: Int,
    val errorMessage: String? = null
)

/**
 * Cloudflare Workers AI Cloud Bridge for MK Intelligence.
 *
 * Security guarantee: zero private API keys or Worker secrets exist in the APK.
 *
 * Exclusive backend:
 * - Dedicated FrontMK Cloudflare Workers AI endpoint (`POST <workerBaseUrl>/ai/mk-chat`),
 *   public read-only access without requiring login, running `@cf/ibm-granite/granite-4.0-h-micro`
 *   with server-side read-only MCP catalog, price history, and `mk_global_memory` retrieval.
 */
@Singleton
class MkGeminiCloudBridge @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    @Volatile
    private var lastActiveModelLabel: String = WORKERS_AI_MODEL_LABEL

    fun currentActiveModelLabel(): String = lastActiveModelLabel

    fun currentActiveChannel(): MkGeminiBackendChannel = MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY

    /**
     * Checks `GET /health` on the dedicated MK Intelligence Cloudflare Worker.
     */
    suspend fun checkWorkerHealth(
        workerBaseUrl: String = MK_AI_WORKER_BASE_URL
    ): MkWorkerHealthStatus = withContext(Dispatchers.IO) {
        val baseUrl = workerBaseUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            return@withContext MkWorkerHealthStatus(
                ok = false,
                service = "frontmk-mk-ai",
                model = "",
                workersAiConfigured = false,
                httpCode = 0,
                errorMessage = "URL do Worker não configurada."
            )
        }

        val request = Request.Builder()
            .url("$baseUrl/health")
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            withTimeout(HEALTH_TIMEOUT_MS) {
                okHttpClient.newCall(request).execute().use { response ->
                    val bodyText = response.body?.string().orEmpty()
                    parseHealthResponse(response.code, bodyText)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MkWorkerHealthStatus(
                ok = false,
                service = "frontmk-mk-ai",
                model = "",
                workersAiConfigured = false,
                httpCode = 0,
                errorMessage = mapNetworkFailureMessage(e)
            )
        }
    }

    /**
     * Sends a multi-turn conversational request exclusively to Cloudflare Workers AI
     * without requiring user login, with 60-second timeout and cooperative cancellation.
     */
    suspend fun streamResponse(
        userMessage: String,
        recentHistory: List<MkChatMessage>,
        memoryContext: String,
        offerCatalogContext: String?,
        isShoppingIntent: Boolean,
        liveContextSummary: String = "",
        transportMode: MkGeminiTransportMode = MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI,
        workerBaseUrlOverride: String? = null,
        catalogCandidates: List<MkCatalogCandidateDto> = emptyList(),
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult {
        val trimmedHistory = recentHistory
            .filter { it.id != "mk_welcome" && it.text.isNotBlank() && !it.isStreaming }
            .takeLast(8)

        val gatewayBaseUrl = workerBaseUrlOverride ?: MK_AI_WORKER_BASE_URL
        val executionPlan = buildTransportExecutionPlan(
            mode = transportMode,
            hasGatewayUrl = gatewayBaseUrl.isNotBlank()
        )
        if (executionPlan.isEmpty()) {
            return MkGeminiTurnResult.Failure(
                userFacingMessage = "O endereço do Cloudflare Workers AI não está configurado.",
                technicalCause = "Missing Worker base URL for Cloudflare Workers AI"
            )
        }

        val workerPrompt = buildWorkerPrompt(
            userMessage = userMessage,
            memoryContext = memoryContext,
            liveContextSummary = liveContextSummary,
            catalogCandidates = catalogCandidates
        )

        return streamViaFrontMkGateway(
            workerBaseUrl = gatewayBaseUrl,
            userQuery = userMessage,
            workerPrompt = workerPrompt,
            trimmedHistory = trimmedHistory,
            catalogCandidates = catalogCandidates,
            onPartialText = onPartialText
        )
    }

    private suspend fun streamViaFrontMkGateway(
        workerBaseUrl: String?,
        userQuery: String,
        workerPrompt: String,
        trimmedHistory: List<MkChatMessage>,
        catalogCandidates: List<MkCatalogCandidateDto>,
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult = withContext(Dispatchers.IO) {
        val baseUrl = workerBaseUrl?.trim()?.trimEnd('/')
        if (baseUrl.isNullOrBlank()) {
            return@withContext MkGeminiTurnResult.Failure(
                userFacingMessage = "O endereço do Cloudflare Workers AI não está configurado.",
                technicalCause = "Missing Worker base URL for Cloudflare Workers AI"
            )
        }

        val payloadJson = buildWorkerRequestPayload(
            userQuery = userQuery,
            workerPrompt = workerPrompt,
            trimmedHistory = trimmedHistory,
            catalogCandidates = catalogCandidates
        )

        val startMs = System.currentTimeMillis()
        var firstTokenLatencyMs = 0L
        val accumulated = StringBuilder()
        var activeModelName = WORKERS_AI_MODEL_ID
        var serverCardSelection: MkAiCardSelection? = null

        try {
            val request = Request.Builder()
                .url("$baseUrl/ai/mk-chat")
                .header("Accept", "text/event-stream")
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            return@withContext withTimeout(TIMEOUT_MS) {
                okHttpClient.newCall(request).execute().use { response ->
                    val statusCode = response.code
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty().take(500)
                        return@withTimeout mapWorkerHttpError(statusCode, errBody)
                    }

                    val headerModel = response.header("X-FrontMK-Model")?.trim()
                    if (!headerModel.isNullOrBlank()) {
                        activeModelName = headerModel
                    }

                    val bodyStream = response.body?.byteStream()
                        ?: return@withTimeout MkGeminiTurnResult.Failure(
                            userFacingMessage = "Cloudflare Workers AI não enviou dados de resposta.",
                            technicalCause = "Empty response stream from FrontMK Workers AI"
                        )

                    BufferedReader(InputStreamReader(bodyStream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val dataPayload = trimmed.removePrefix("data:").trim()
                            if (dataPayload.isEmpty() || dataPayload == "[DONE]") continue
                            val extracted = extractTextFromSsePayload(dataPayload)
                            if (extracted != null) {
                                if (extracted.modelName != null) {
                                    activeModelName = extracted.modelName
                                }
                                if (extracted.cardSelection != null) {
                                    serverCardSelection = extracted.cardSelection
                                }
                                if (extracted.textDelta.isNotEmpty()) {
                                    if (firstTokenLatencyMs == 0L) {
                                        firstTokenLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                                    }
                                    accumulated.append(extracted.textDelta)
                                    val visiblePartial = stripCardDirectiveForDisplay(accumulated.toString())
                                    if (visiblePartial.isNotBlank()) {
                                        onPartialText(
                                            MkRichResponseFormatter.sanitizeConversationalJargon(visiblePartial)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val (strippedText, clientParsedSelection) = extractCardSelectionFromText(accumulated.toString())
                    val effectiveCardSelection = when {
                        serverCardSelection?.hasExplicitDirective == true -> serverCardSelection!!
                        clientParsedSelection.hasExplicitDirective -> clientParsedSelection
                        else -> serverCardSelection ?: MkAiCardSelection()
                    }

                    val finalClean = MkRichResponseFormatter.sanitizeConversationalJargon(strippedText).trim()
                    if (finalClean.isBlank()) {
                        return@withTimeout MkGeminiTurnResult.Failure(
                            userFacingMessage = "Cloudflare Workers AI retornou uma resposta vazia. Tente reformular sua pergunta.",
                            technicalCause = "Empty SSE output from FrontMK Workers AI"
                        )
                    }

                    val displayLabel = if (activeModelName == WORKERS_AI_MODEL_ID) {
                        WORKERS_AI_MODEL_LABEL
                    } else {
                        activeModelName
                    }
                    lastActiveModelLabel = displayLabel
                    val approxTokens = max(1, finalClean.split(Regex("\\s+")).size)
                    MkGeminiTurnResult.Success(
                        fullText = finalClean,
                        approxTokens = approxTokens,
                        firstTokenLatencyMs = firstTokenLatencyMs.coerceAtLeast(1L),
                        activeModelDisplayLabel = displayLabel,
                        activeChannel = MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY,
                        cardSelection = effectiveCardSelection
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            MkGeminiTurnResult.Failure(
                userFacingMessage = "A resposta da MK Intelligence (Cloudflare Workers AI) demorou mais de 60 segundos. Verifique sua conexão e tente novamente.",
                technicalCause = "TimeoutCancellationException (FrontMK Workers AI)"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloudflare Workers AI request failed", e)
            MkGeminiTurnResult.Failure(
                userFacingMessage = "Falha ao conectar ao Cloudflare Workers AI: ${mapNetworkFailureMessage(e)}",
                technicalCause = "${e.javaClass.simpleName} (FrontMK Workers AI): ${e.localizedMessage.orEmpty()}"
            )
        }
    }

    data class ParsedSseDelta(
        val textDelta: String,
        val modelName: String? = null,
        val cardSelection: MkAiCardSelection? = null
    )

    companion object {
        private const val TAG = "MkWorkersAiBridge"
        const val MK_AI_WORKER_BASE_URL = "https://frontmk-mk-ai.frontmk-rafael.workers.dev"
        const val WORKERS_AI_MODEL_ID = "@cf/ibm-granite/granite-4.0-h-micro"
        const val WORKERS_AI_MODEL_LABEL = "Granite 4.0 Micro"
        private const val TIMEOUT_MS = 60_000L
        private const val HEALTH_TIMEOUT_MS = 10_000L
        private const val MAX_WORKER_PROMPT_CHARS = 3500
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Pure transport execution plan builder (unit-testable on JVM).
         * Exclusively uses Cloudflare Workers AI — no fallback to any other AI provider.
         */
        fun buildTransportExecutionPlan(
            mode: MkGeminiTransportMode = MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI,
            hasGatewayUrl: Boolean
        ): List<MkGeminiBackendChannel> = when (mode) {
            MkGeminiTransportMode.CLOUDFLARE_WORKERS_AI -> if (hasGatewayUrl) {
                listOf(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY)
            } else {
                emptyList()
            }
        }

        /**
         * Builds a compact prompt specifically for the Cloudflare Workers AI backend so we do not
         * duplicate the full catalog dump (which the Worker retrieves live from Firestore via MCP).
         */
        fun buildWorkerPrompt(
            userMessage: String,
            memoryContext: String = "",
            liveContextSummary: String = "",
            catalogCandidates: List<MkCatalogCandidateDto> = emptyList()
        ): String {
            val compactLive = extractCompactWorkerContext(liveContextSummary)
            return buildString {
                if (compactLive.isNotBlank()) {
                    appendLine("[CONTEXTO DO APARELHO]")
                    appendLine(compactLive)
                    appendLine()
                }
                if (memoryContext.isNotBlank()) {
                    appendLine("[PREFERÊNCIAS / CONTEXTO DA SESSÃO]")
                    appendLine(memoryContext.trim().take(700))
                    appendLine()
                }
                if (catalogCandidates.isNotEmpty()) {
                    appendLine("[CURADORIA DE CARDS — ESCOLHA DE 0 A 5 IDs REAIS OU NONE]")
                    catalogCandidates.take(10).forEach { c ->
                        appendLine("- id=${c.id} | ${c.title.take(64)} | ${c.category} | -${c.discountPercent}%")
                    }
                    appendLine("Finalize sua resposta com [[MK_CARDS: id1, id2]] (até 5 IDs acima) ou [[MK_CARDS: NONE]] se não precisar de cards.")
                    appendLine()
                }
                append("Mensagem atual do usuário: ")
                append(userMessage.trim().take(1200))
            }.trim().take(MAX_WORKER_PROMPT_CHARS)
        }

        private fun extractCompactWorkerContext(liveContextSummary: String): String {
            if (liveContextSummary.isBlank()) return ""
            val keptLines = liveContextSummary
                .lineSequence()
                .map { it.trim() }
                .filter { line ->
                    line.startsWith("Agora:") ||
                        line.startsWith("Conexão:") ||
                        (line.startsWith("•") && line.contains("(") && line.contains(")") && !line.contains("R$"))
                }
                .take(6)
                .toList()
            return keptLines.joinToString("\n").take(900)
        }

        fun buildWorkerRequestPayload(
            userQuery: String,
            workerPrompt: String,
            trimmedHistory: List<MkChatMessage>,
            catalogCandidates: List<MkCatalogCandidateDto> = emptyList()
        ): String {
            return buildJsonObject {
                put("query", userQuery.trim().take(1200))
                put("prompt", workerPrompt.trim().take(MAX_WORKER_PROMPT_CHARS))
                put(
                    "history",
                    buildJsonArray {
                        trimmedHistory.takeLast(8).forEach { msg ->
                            val cleanText = MkRichResponseFormatter.toCleanPlainText(msg.text).trim().take(600)
                            if (cleanText.isNotEmpty()) {
                                addJsonObject {
                                    put("role", if (msg.isUser) "user" else "model")
                                    put("text", cleanText)
                                }
                            }
                        }
                    }
                )
                if (catalogCandidates.isNotEmpty()) {
                    put(
                        "catalogCandidates",
                        buildJsonArray {
                            catalogCandidates.take(12).forEach { candidate ->
                                addJsonObject {
                                    put("id", candidate.id.take(120))
                                    put("title", candidate.title.take(140))
                                    put("promoPrice", candidate.promoPrice)
                                    put("originalPrice", candidate.originalPrice)
                                    put("discountPercent", candidate.discountPercent)
                                    put("category", candidate.category.take(60))
                                    put("platform", candidate.platform.take(40))
                                    put("flashDeal", candidate.flashDeal)
                                    if (candidate.couponCode.isNotBlank()) {
                                        put("couponCode", candidate.couponCode.take(40))
                                    }
                                }
                            }
                        }
                    )
                }
            }.toString()
        }

        fun parseWorkerErrorMessage(rawBody: String): String? {
            if (rawBody.isBlank()) return null
            return runCatching {
                val obj = Json.parseToJsonElement(rawBody).jsonObject
                obj["error"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.take(180)
            }.getOrNull()
        }

        fun mapWorkerHttpError(httpCode: Int, rawBody: String): MkGeminiTurnResult.Failure {
            val serverError = parseWorkerErrorMessage(rawBody)
            val friendly = when (httpCode) {
                400 -> serverError ?: "A mensagem enviada não pôde ser processada pelo servidor. Tente reformular."
                401, 403 -> "O Worker Cloudflare Workers AI ainda está exigindo autorização (HTTP $httpCode). Atualize o deploy do Worker frontmk-mk-ai."
                413 -> "Sua mensagem ou histórico ficou grande demais para envio. Tente resumir a pergunta."
                429 -> serverError ?: "Limite temporário de uso atingido na MK Intelligence. Aguarde alguns instantes e tente novamente."
                502 -> serverError ?: "Cloudflare Workers AI não conseguiu gerar uma resposta válida neste momento. Tente novamente."
                503 -> serverError ?: "O serviço de IA da MK Intelligence está temporariamente indisponível. Tente novamente em instantes."
                504 -> serverError ?: "O serviço de IA demorou além do tempo limite para responder. Tente novamente."
                else -> "Cloudflare Workers AI retornou erro HTTP $httpCode. Tente novamente em instantes."
            }
            return MkGeminiTurnResult.Failure(
                userFacingMessage = friendly,
                technicalCause = "FrontMK Workers AI HTTP $httpCode: ${serverError ?: rawBody.take(160)}"
            )
        }

        fun parseHealthResponse(httpCode: Int, rawBody: String): MkWorkerHealthStatus {
            if (httpCode !in 200..299) {
                return MkWorkerHealthStatus(
                    ok = false,
                    service = "frontmk-mk-ai",
                    model = "",
                    workersAiConfigured = false,
                    httpCode = httpCode,
                    errorMessage = parseWorkerErrorMessage(rawBody) ?: "HTTP $httpCode"
                )
            }
            return runCatching {
                val obj = Json.parseToJsonElement(rawBody).jsonObject
                MkWorkerHealthStatus(
                    ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
                    service = obj["service"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    model = obj["model"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    workersAiConfigured = obj["workersAiConfigured"]?.jsonPrimitive?.booleanOrNull == true,
                    httpCode = httpCode
                )
            }.getOrElse {
                MkWorkerHealthStatus(
                    ok = false,
                    service = "frontmk-mk-ai",
                    model = "",
                    workersAiConfigured = false,
                    httpCode = httpCode,
                    errorMessage = "Resposta /health inválida"
                )
            }
        }

        fun mapNetworkFailureMessage(error: Throwable): String = when (error) {
            is UnknownHostException -> "sem conexão com a internet ou DNS indisponível."
            is SocketTimeoutException -> "tempo limite de rede esgotado. Tente novamente."
            is ConnectException -> "não foi possível alcançar o servidor agora."
            is SSLException -> "falha na verificação segura (TLS/HTTPS) da conexão."
            is IOException -> "instabilidade na conexão de rede."
            else -> "erro temporário de comunicação. Tente novamente."
        }

        private val CARD_DIRECTIVE_REGEX = Regex("""\[\[\s*MK_CARDS\s*:\s*([^\]]*)\s*\]\]""", RegexOption.IGNORE_CASE)
        private val PARTIAL_CARD_TAG_REGEX = Regex("""\[\[\s*MK_CARDS[^\]]*$""", RegexOption.IGNORE_CASE)

        /**
         * Strips complete or in-progress `[[MK_CARDS: ...]]` tags so technical directives never appear in chat.
         */
        fun stripCardDirectiveForDisplay(rawText: String): String = rawText
            .replace(CARD_DIRECTIVE_REGEX, "")
            .replace(PARTIAL_CARD_TAG_REGEX, "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        /**
         * Defensively parses and strips `[[MK_CARDS: ...]]` directives directly from answer text
         * (caps at 5 unique offer IDs; recognizes `NONE` / `NENHUM` to suppress cards completely).
         */
        fun extractCardSelectionFromText(rawText: String): Pair<String, MkAiCardSelection> {
            val matches = CARD_DIRECTIVE_REGEX.findAll(rawText).toList()
            val cleaned = stripCardDirectiveForDisplay(rawText)
            if (matches.isEmpty()) {
                return cleaned to MkAiCardSelection(
                    hasExplicitDirective = false,
                    showCards = false,
                    selectedOfferIds = emptyList()
                )
            }
            val rawDirective = matches.last().groupValues.getOrNull(1)?.trim().orEmpty()
            val upper = rawDirective.uppercase()
            if (rawDirective.isBlank() || upper == "NONE" || upper == "NENHUM" || upper == "NULL" || upper == "0") {
                return cleaned to MkAiCardSelection(
                    hasExplicitDirective = true,
                    showCards = false,
                    selectedOfferIds = emptyList()
                )
            }
            val ids = rawDirective
                .split(Regex("""[\s,;]+"""))
                .map { it.trim().trim('"', '\'', '`', '[', ']', '(', ')') }
                .filter { it.isNotBlank() }
                .distinct()
                .take(5)

            return cleaned to MkAiCardSelection(
                hasExplicitDirective = true,
                showCards = ids.isNotEmpty(),
                selectedOfferIds = ids
            )
        }

        /**
         * Parses normalized SSE `data:` JSON frames returned by the FrontMK Workers AI endpoint.
         */
        fun extractTextFromSsePayload(rawJson: String): ParsedSseDelta? {
            if (rawJson.isBlank() || rawJson == "[DONE]") return null
            return runCatching {
                val obj = Json.parseToJsonElement(rawJson).jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val model = obj["model"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val cardSelectionObj = obj["cardSelection"]?.jsonObject
                val parsedSelection = cardSelectionObj?.let { sel ->
                    val hasDirective = sel["hasExplicitDirective"]?.jsonPrimitive?.booleanOrNull == true
                    val showCards = sel["showCards"]?.jsonPrimitive?.booleanOrNull == true
                    val offerIds = sel["offerIds"]?.jsonArray
                        ?.mapNotNull { el -> el.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() } }
                        ?.distinct()
                        ?.take(5)
                        .orEmpty()
                    MkAiCardSelection(
                        hasExplicitDirective = hasDirective,
                        showCards = showCards && offerIds.isNotEmpty(),
                        selectedOfferIds = offerIds
                    )
                }
                if (text.isEmpty() && model == null && parsedSelection == null) {
                    null
                } else {
                    ParsedSseDelta(
                        textDelta = text,
                        modelName = model,
                        cardSelection = parsedSelection
                    )
                }
            }.getOrNull()
        }
    }
}
