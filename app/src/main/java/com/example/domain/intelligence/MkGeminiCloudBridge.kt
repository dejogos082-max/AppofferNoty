package com.example.domain.intelligence

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Selectable connection strategy for Gemini inside MK Intelligence.
 *
 * GitHub sync checkpoint (2026-12-04):
 * AUTO routes to the FrontMK Cloudflare Workers AI endpoint when configured.
 * Firebase AI Logic is only used when explicitly selected or when no Worker URL exists.
 */
enum class MkGeminiTransportMode(
    val shortLabel: String,
    val description: String
) {
    AUTO(
        shortLabel = "Híbrido Auto",
        description = "Usa Cloudflare Workers AI. Firebase AI Logic só quando selecionado manualmente."
    ),
    FIREBASE_AI_LOGIC(
        shortLabel = "Firebase AI",
        description = "Usa diretamente Firebase AI Logic (Google AI) sem chave no app."
    ),
    FRONTMK_GATEWAY(
        shortLabel = "Gateway FrontMK",
        description = "Usa streaming SSE via servidor FrontMK autenticado com sua conta (sem depender de App Check)."
    );

    fun nextMode(): MkGeminiTransportMode {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class MkGeminiBackendChannel(val displaySuffix: String) {
    FIREBASE_DEVELOPER_API("Firebase AI"),
    FRONTMK_WORKER_GATEWAY("Cloudflare Workers AI")
}

sealed interface MkGeminiTurnResult {
    data class Success(
        val fullText: String,
        val approxTokens: Int,
        val firstTokenLatencyMs: Long,
        val activeModelDisplayLabel: String,
        val activeChannel: MkGeminiBackendChannel = MkGeminiBackendChannel.FIREBASE_DEVELOPER_API
    ) : MkGeminiTurnResult

    data class Failure(
        val userFacingMessage: String,
        val technicalCause: String
    ) : MkGeminiTurnResult
}

data class GeminiModelCandidate(
    val modelName: String,
    val displayLabel: String
)

private data class FirebaseModelKey(
    val channel: MkGeminiBackendChannel,
    val candidate: GeminiModelCandidate
)

/**
 * Resilient Hybrid Gemini Cloud Bridge for MK Intelligence.
 *
 * Security guarantee: zero API keys exist in the APK.
 *
 * Execution tiers:
 * 1. Firebase AI Logic — Developer API backend (`GenerativeBackend.googleAI()`)
 * 2. Firebase AI Logic — Vertex AI backend (`GenerativeBackend.vertexAI()`)
 * 3. FrontMK Secure Worker SSE Gateway (`POST <workerBaseUrl>/ai/chat`, authenticated via
 *    Firebase Auth ID token, where the upstream key lives strictly in server-side Worker Secrets).
 */
@Singleton
class MkGeminiCloudBridge @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val firebaseAuth: FirebaseAuth
) {
    private val modelCache = ConcurrentHashMap<FirebaseModelKey, GenerativeModel>()

    @Volatile
    private var resolvedWorkingCandidate: GeminiModelCandidate? = null

    @Volatile
    private var lastActiveChannel: MkGeminiBackendChannel = MkGeminiBackendChannel.FIREBASE_DEVELOPER_API

    fun currentActiveModelLabel(): String =
        resolvedWorkingCandidate?.displayLabel ?: PRIMARY_MODEL_LABEL

    fun currentActiveChannel(): MkGeminiBackendChannel = lastActiveChannel

    private fun getOrCreateFirebaseModel(
        channel: MkGeminiBackendChannel,
        candidate: GeminiModelCandidate
    ): GenerativeModel {
        val key = FirebaseModelKey(channel, candidate)
        return modelCache.getOrPut(key) {
            Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = candidate.modelName,
                generationConfig = generationConfig {
                    temperature = 0.72f
                    topP = 0.92f
                    topK = 40
                },
                systemInstruction = content {
                    text(BUILD_SYSTEM_INSTRUCTION)
                }
            )
        }
    }

    /**
     * Streams a real multi-turn conversational response from Gemini across the selected
     * [transportMode] fallback chain, with 60-second timeout and cooperative cancellation.
     */
    suspend fun streamResponse(
        userMessage: String,
        recentHistory: List<MkChatMessage>,
        memoryContext: String,
        offerCatalogContext: String?,
        isShoppingIntent: Boolean,
        liveContextSummary: String = "",
        transportMode: MkGeminiTransportMode = MkGeminiTransportMode.AUTO,
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult {
        val trimmedHistory = recentHistory
            .filter { it.id != "mk_welcome" && it.text.isNotBlank() && !it.isStreaming }
            .takeLast(8)

        val enrichedPrompt = buildEnrichedPrompt(
            userMessage = userMessage,
            memoryContext = memoryContext,
            offerCatalogContext = offerCatalogContext,
            isShoppingIntent = isShoppingIntent,
            liveContextSummary = liveContextSummary
        )

        val gatewayBaseUrl = MK_AI_WORKER_BASE_URL
        val executionPlan = buildTransportExecutionPlan(
            mode = transportMode,
            hasGatewayUrl = !gatewayBaseUrl.isNullOrBlank()
        )

        var lastFailure: MkGeminiTurnResult.Failure? = null

        for (channel in executionPlan) {
            val attemptResult = when (channel) {
                MkGeminiBackendChannel.FIREBASE_DEVELOPER_API -> streamViaFirebaseChannel(
                    channel = channel,
                    enrichedPrompt = enrichedPrompt,
                    trimmedHistory = trimmedHistory,
                    onPartialText = onPartialText
                )

                MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY -> streamViaFrontMkGateway(
                    workerBaseUrl = gatewayBaseUrl,
                    userQuery = userMessage,
                    enrichedPrompt = enrichedPrompt,
                    trimmedHistory = trimmedHistory,
                    onPartialText = onPartialText
                )
            }

            when (attemptResult) {
                is MkGeminiTurnResult.Success -> {
                    lastActiveChannel = attemptResult.activeChannel
                    return attemptResult
                }

                is MkGeminiTurnResult.Failure -> {
                    lastFailure = attemptResult
                    Log.w(
                        TAG,
                        "Gemini channel ${channel.name} failed (${attemptResult.technicalCause}); advancing fallback plan if available."
                    )
                }
            }
        }

        return lastFailure ?: MkGeminiTurnResult.Failure(
            userFacingMessage = "Não consegui conectar ao Gemini por nenhum canal disponível agora. Verifique sua conexão e tente novamente.",
            technicalCause = "No Gemini transport channel succeeded for mode=${transportMode.name}"
        )
    }

    private suspend fun streamViaFirebaseChannel(
        channel: MkGeminiBackendChannel,
        enrichedPrompt: String,
        trimmedHistory: List<MkChatMessage>,
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult {
        val historyContents = buildList<Content> {
            trimmedHistory.forEach { msg ->
                val role = if (msg.isUser) "user" else "model"
                add(
                    content(role) {
                        text(MkRichResponseFormatter.toCleanPlainText(msg.text).take(600))
                    }
                )
            }
        }

        val candidatesToTry = buildOrderedCandidateList(resolvedWorkingCandidate)
        var last404Error: Exception? = null

        for (candidate in candidatesToTry) {
            val startMs = System.currentTimeMillis()
            var firstTokenLatencyMs = 0L
            val accumulated = StringBuilder()

            try {
                val model = getOrCreateFirebaseModel(channel, candidate)
                val chat = model.startChat(history = historyContents)

                withTimeout(TIMEOUT_MS) {
                    chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                        val chunkText = chunk.text.orEmpty()
                        if (chunkText.isNotEmpty()) {
                            if (firstTokenLatencyMs == 0L) {
                                firstTokenLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            }
                            accumulated.append(chunkText)
                            onPartialText(
                                MkRichResponseFormatter.sanitizeConversationalJargon(accumulated.toString())
                            )
                        }
                    }
                }

                val finalClean = MkRichResponseFormatter.sanitizeConversationalJargon(accumulated.toString()).trim()
                if (finalClean.isNotBlank()) {
                    resolvedWorkingCandidate = candidate
                    val approxTokens = max(1, finalClean.split(Regex("\\s+")).size)
                    return MkGeminiTurnResult.Success(
                        fullText = finalClean,
                        approxTokens = approxTokens,
                        firstTokenLatencyMs = firstTokenLatencyMs.coerceAtLeast(1L),
                        activeModelDisplayLabel = candidate.displayLabel,
                        activeChannel = channel
                    )
                }

                return MkGeminiTurnResult.Failure(
                    userFacingMessage = "O Gemini retornou uma resposta vazia. Tente reformular sua pergunta.",
                    technicalCause = "Empty response text from ${candidate.modelName} (${channel.name})"
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out after ${TIMEOUT_MS}ms on ${candidate.modelName}", e)
                return MkGeminiTurnResult.Failure(
                    userFacingMessage = "A resposta do Gemini demorou mais de 60 segundos. Verifique sua conexão e tente novamente.",
                    technicalCause = "TimeoutCancellationException (${candidate.modelName})"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (accumulated.isEmpty() && isModelNotFound404(e)) {
                    Log.w(TAG, "HTTP 404 for ${candidate.modelName} on ${channel.name}; trying next model.", e)
                    if (resolvedWorkingCandidate == candidate) {
                        resolvedWorkingCandidate = null
                    }
                    last404Error = e
                    continue
                }

                Log.e(TAG, "Firebase AI Logic (${channel.name}) failed on ${candidate.modelName}", e)
                val userMsg = if (isAppCheckTokenError(e)) {
                    buildString {
                        appendLine("O Firebase App Check recusou o token de segurança deste aparelho.")
                        appendLine("• Híbrido Auto usa Cloudflare Workers AI e não deve depender do Firebase App Check.")
                        append("• Firebase AI Logic é uma opção separada; selecione-a manualmente apenas se quiser validar o App Check deste aparelho.")
                    }
                } else {
                    "Não consegui consultar o Gemini agora (${e.localizedMessage?.take(120) ?: "erro de conexão"})."
                }
                return MkGeminiTurnResult.Failure(
                    userFacingMessage = userMsg,
                    technicalCause = "${e.javaClass.simpleName} (${channel.name}/${candidate.modelName}): ${e.localizedMessage.orEmpty()}"
                )
            }
        }

        return MkGeminiTurnResult.Failure(
            userFacingMessage = "Nenhum modelo Gemini respondeu no endpoint ${channel.displaySuffix} (HTTP 404).",
            technicalCause = "All Gemini fallback models returned 404 on ${channel.name}: ${last404Error?.localizedMessage.orEmpty()}"
        )
    }

    private suspend fun streamViaFrontMkGateway(
        workerBaseUrl: String?,
        userQuery: String,
        enrichedPrompt: String,
        trimmedHistory: List<MkChatMessage>,
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult = withContext(Dispatchers.IO) {
        val baseUrl = workerBaseUrl?.trimEnd('/')
        if (baseUrl.isNullOrBlank()) {
            return@withContext MkGeminiTurnResult.Failure(
                userFacingMessage = "O endpoint Cloudflare Workers AI ainda não tem URL configurada.",
                technicalCause = "Missing Worker base URL for Cloudflare Workers AI"
            )
        }

        val currentUser = firebaseAuth.currentUser
        if (currentUser == null) {
            return@withContext MkGeminiTurnResult.Failure(
                userFacingMessage = "Entre na sua conta pelo Perfil para usar o Gateway FrontMK (protegido por autenticação).",
                technicalCause = "Unauthenticated user cannot call FrontMK AI Gateway"
            )
        }

        val idToken = runCatching { currentUser.getIdToken(false).await()?.token }.getOrNull()
        if (idToken.isNullOrBlank()) {
            return@withContext MkGeminiTurnResult.Failure(
                userFacingMessage = "Não foi possível renovar sua sessão de autenticação para o Gateway FrontMK.",
                technicalCause = "Firebase ID token unavailable for FrontMK AI Gateway"
            )
        }

        val startMs = System.currentTimeMillis()
        var firstTokenLatencyMs = 0L
        val accumulated = StringBuilder()
        var activeModelName = "cloudflare-workers-ai"

        try {
            val payload = JSONObject().apply {
                put("model", activeModelName)
                put("systemInstruction", BUILD_SYSTEM_INSTRUCTION)
                put("prompt", enrichedPrompt)
                put("query", userQuery.trim().take(1200))
                val histArr = JSONArray()
                trimmedHistory.forEach { msg ->
                    histArr.put(
                        JSONObject().apply {
                            put("role", if (msg.isUser) "user" else "model")
                            put("text", MkRichResponseFormatter.toCleanPlainText(msg.text).take(600))
                        }
                    )
                }
                put("history", histArr)
            }

            val request = Request.Builder()
                .url("$baseUrl/ai/mk-chat")
                .header("Authorization", "Bearer $idToken")
                .header("Accept", "text/event-stream")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            withTimeout(TIMEOUT_MS) {
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty().take(200)
                        val friendly = when (response.code) {
                            401, 403 -> "Sua sessão expirou no Gateway FrontMK. Faça login novamente no Perfil."
                            503 -> "O Worker de IA está ativo, mas o binding Workers AI ainda não está configurado."
                            else -> "Cloudflare Workers AI retornou erro HTTP ${response.code}."
                        }
                        return@withTimeout MkGeminiTurnResult.Failure(
                            userFacingMessage = friendly,
                            technicalCause = "FrontMK Gateway HTTP ${response.code}: $errBody"
                        )
                    }

                    val headerModel = response.header("X-FrontMK-Model")?.trim()
                    if (!headerModel.isNullOrBlank()) {
                        activeModelName = headerModel
                    }

                    val bodyStream = response.body?.byteStream()
                        ?: return@withTimeout MkGeminiTurnResult.Failure(
                            userFacingMessage = "Cloudflare Workers AI não enviou dados de resposta.",
                            technicalCause = "Empty response stream from FrontMK Gateway"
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
                                if (extracted.textDelta.isNotEmpty()) {
                                    if (firstTokenLatencyMs == 0L) {
                                        firstTokenLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                                    }
                                    accumulated.append(extracted.textDelta)
                                    onPartialText(
                                        MkRichResponseFormatter.sanitizeConversationalJargon(accumulated.toString())
                                    )
                                }
                            }
                        }
                    }

                    val finalClean = MkRichResponseFormatter.sanitizeConversationalJargon(accumulated.toString()).trim()
                    if (finalClean.isBlank()) {
                        return@withTimeout MkGeminiTurnResult.Failure(
                            userFacingMessage = "Cloudflare Workers AI retornou uma resposta vazia.",
                            technicalCause = "Empty SSE output from FrontMK Gateway"
                        )
                    }

                    val matchedCandidate = FALLBACK_CANDIDATES.firstOrNull { it.modelName == activeModelName }
                        ?: GeminiModelCandidate(activeModelName, activeModelName)
                    resolvedWorkingCandidate = matchedCandidate
                    val approxTokens = max(1, finalClean.split(Regex("\\s+")).size)
                    MkGeminiTurnResult.Success(
                        fullText = finalClean,
                        approxTokens = approxTokens,
                        firstTokenLatencyMs = firstTokenLatencyMs.coerceAtLeast(1L),
                        activeModelDisplayLabel = matchedCandidate.displayLabel,
                        activeChannel = MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            MkGeminiTurnResult.Failure(
                userFacingMessage = "Cloudflare Workers AI demorou mais de 60 segundos para responder.",
                technicalCause = "TimeoutCancellationException (FrontMK Gateway)"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloudflare Workers AI streaming failed", e)
            MkGeminiTurnResult.Failure(
                userFacingMessage = "Falha ao conectar no Gateway FrontMK (${e.localizedMessage?.take(100) ?: "erro de rede"}).",
                technicalCause = "${e.javaClass.simpleName} (FrontMK Gateway): ${e.localizedMessage.orEmpty()}"
            )
        }
    }

    private fun buildEnrichedPrompt(
        userMessage: String,
        memoryContext: String,
        offerCatalogContext: String?,
        isShoppingIntent: Boolean,
        liveContextSummary: String
    ): String = buildString {
        if (liveContextSummary.isNotBlank()) {
            appendLine("[CONTEXTO AO VIVO: DATA/HORA, MAPA DO CATÁLOGO, PENSAMENTO E INTERNET]")
            appendLine(liveContextSummary.trim())
            appendLine()
        }
        // Persistent MK memory is cloud-only. Workers AI retrieves shared cloud context server-side.
        if (isShoppingIntent && !offerCatalogContext.isNullOrBlank()) {
            appendLine("[OFERTAS REAIS VERIFICADAS NO CATÁLOGO DO APP]")
            appendLine(offerCatalogContext.trim())
            appendLine("Regra crítica: cite APENAS produtos, preços e descontos presentes na lista acima. Nunca invente valores ou lojas.")
            appendLine()
        } else {
            appendLine("[MODO CONVERSA LIVRE]")
            appendLine("Responda de forma natural, inteligente, variada e espontânea ao pedido exato do usuário, usando data/hora, internet ou mapa do catálogo apenas quando fizer sentido para a pergunta.")
            appendLine()
        }
        append("Mensagem atual do usuário: ")
        append(userMessage.trim())
    }

    data class ParsedSseDelta(
        val textDelta: String,
        val modelName: String? = null
    )

    companion object {
        private const val TAG = "MkGeminiCloudBridge"
        private const val MK_AI_WORKER_BASE_URL = "https://frontmk-mk-ai.frontmk-rafael.workers.dev"
        const val MODEL_NAME = "gemini-3.8-flash"
        const val PRIMARY_MODEL_LABEL = "Gemini 3.8 Flash"
        private const val TIMEOUT_MS = 60_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        val FALLBACK_CANDIDATES: List<GeminiModelCandidate> = listOf(
            GeminiModelCandidate("gemini-3.8-flash", "Gemini 3.8 Flash"),
            GeminiModelCandidate("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"),
            GeminiModelCandidate("gemini-3-flash-preview", "Gemini 3 Flash"),
            GeminiModelCandidate("gemini-2.5-flash", "Gemini 2.5 Flash"),
            GeminiModelCandidate("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite")
        )

        fun buildOrderedCandidateList(cachedWorking: GeminiModelCandidate?): List<GeminiModelCandidate> {
            if (cachedWorking == null) return FALLBACK_CANDIDATES
            return listOf(cachedWorking) + FALLBACK_CANDIDATES.filter { it != cachedWorking }
        }

        /**
         * Pure transport execution plan builder (unit-testable on JVM).
         */
        fun buildTransportExecutionPlan(
            mode: MkGeminiTransportMode,
            hasGatewayUrl: Boolean
        ): List<MkGeminiBackendChannel> = when (mode) {
            MkGeminiTransportMode.AUTO -> if (hasGatewayUrl) {
                // Do not silently fall back to Firebase AI Logic: App Check can reject
                // the device token and mask the actual Cloudflare gateway failure.
                listOf(MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY)
            } else {
                listOf(MkGeminiBackendChannel.FIREBASE_DEVELOPER_API)
            }

            MkGeminiTransportMode.FIREBASE_AI_LOGIC -> listOf(
                MkGeminiBackendChannel.FIREBASE_DEVELOPER_API
            )

            MkGeminiTransportMode.FRONTMK_GATEWAY -> listOf(
                MkGeminiBackendChannel.FRONTMK_WORKER_GATEWAY
            )
        }

        /**
         * Parses normalized SSE `data:` JSON frames returned by the FrontMK AI Gateway.
         */
        fun extractTextFromSsePayload(rawJson: String): ParsedSseDelta? {
            if (rawJson.isBlank() || rawJson == "[DONE]") return null
            return runCatching {
                val obj = Json.parseToJsonElement(rawJson).jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val model = obj["model"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                if (text.isEmpty() && model == null) null else ParsedSseDelta(text, model)
            }.getOrNull()
        }

        fun isModelNotFound404(error: Throwable): Boolean {
            return generateSequence(error) { it.cause }.any { cause ->
                val msg = "${cause.javaClass.simpleName} ${cause.message.orEmpty()}".lowercase()
                msg.contains("404") ||
                    msg.contains("not_found") ||
                    msg.contains("not found") ||
                    msg.contains("is not supported for generatecontent") ||
                    msg.contains("unknown model") ||
                    msg.contains("model not found")
            }
        }

        fun isAppCheckTokenError(error: Throwable): Boolean {
            return generateSequence(error) { it.cause }.any { cause ->
                val msg = "${cause.javaClass.simpleName} ${cause.message.orEmpty()}".lowercase()
                msg.contains("app check") ||
                    msg.contains("appcheck") ||
                    msg.contains("token is invalid") ||
                    msg.contains("attestation") ||
                    (msg.contains("403") && msg.contains("token"))
            }
        }

        private val BUILD_SYSTEM_INSTRUCTION = """
            Você é a MK Intelligence, a inteligência artificial do aplicativo FrontMK Offers.
            Sua personalidade: você é como um irmão mais novo curioso, inteligente, educado, espontâneo, amigável e direto nas explicações.
            Regras obrigatórias:
            1. Responda naturalmente a qualquer assunto — saudações como "olá", bate-papo casual, curiosidades, ciência, tecnologia, conselhos, estudos ou compras.
            2. Quando o usuário NÃO pedir produto, oferta ou preço, converse livremente como um chat inteligente de verdade — nunca transforme um "olá" ou uma pergunta geral em busca de produtos.
            3. Você escolhe automaticamente as categorias e fontes mais adequadas ao pedido do usuário. Quando houver ofertas verificadas no contexto, analise com sinceridade, destaque os pontos fortes e nunca invente preços, descontos ou estoque.
            4. Organize respostas informativas de forma limpa e legível: resumo direto no início, tópicos curtos com "• Rótulo: detalhe" quando ajudar, e uma pergunta natural de continuidade no final quando fizer sentido (para um simples "olá", seja leve e natural sem excesso de tópicos).
            5. Nunca use sequências de asteriscos decorativos (como **** ou ******), crases ou nomes internos de código/ferramentas no texto.
            6. Nunca finja ter consciência humana ou emoções biológicas reais, e admita com transparência quando não souber algo.
        """.trimIndent()
    }
}
