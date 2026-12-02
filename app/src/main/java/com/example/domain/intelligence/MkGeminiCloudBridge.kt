package com.example.domain.intelligence

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

sealed interface MkGeminiTurnResult {
    data class Success(
        val fullText: String,
        val approxTokens: Int,
        val firstTokenLatencyMs: Long,
        val activeModelDisplayLabel: String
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

/**
 * Cloud Gemini bridge powered exclusively by Firebase AI Logic (`Firebase.ai` + App Check).
 *
 * - Defaults to `gemini-3.8-flash` (zero API keys in APK) and automatically falls back across
 *   supported Gemini Flash models on the Firebase AI Logic Google AI backend if an HTTP 404
 *   (model not found) is returned by the project's endpoint, caching the first working model.
 * - Detects Firebase App Check token errors and guides the user directly to
 *   Perfil -> Configurações -> Firebase App Check.
 */
@Singleton
class MkGeminiCloudBridge @Inject constructor() {

    private val modelCache = ConcurrentHashMap<GeminiModelCandidate, GenerativeModel>()

    @Volatile
    private var resolvedWorkingCandidate: GeminiModelCandidate? = null

    fun currentActiveModelLabel(): String =
        resolvedWorkingCandidate?.displayLabel ?: PRIMARY_MODEL_LABEL

    private fun getOrCreateModel(candidate: GeminiModelCandidate): GenerativeModel {
        return modelCache.getOrPut(candidate) {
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
     * Streams a real multi-turn conversational response from Gemini via Firebase AI Logic
     * with automatic HTTP 404 model fallback, 60-second timeout, and cooperative cancellation.
     */
    suspend fun streamResponse(
        userMessage: String,
        recentHistory: List<MkChatMessage>,
        memoryContext: String,
        offerCatalogContext: String?,
        isShoppingIntent: Boolean,
        liveContextSummary: String = "",
        onPartialText: (String) -> Unit
    ): MkGeminiTurnResult {
        val historyContents = buildList<Content> {
            recentHistory
                .filter { it.id != "mk_welcome" && it.text.isNotBlank() && !it.isStreaming }
                .takeLast(8)
                .forEach { msg ->
                    val role = if (msg.isUser) "user" else "model"
                    add(
                        content(role) {
                            text(MkRichResponseFormatter.toCleanPlainText(msg.text).take(600))
                        }
                    )
                }
        }

        val enrichedPrompt = buildString {
            if (liveContextSummary.isNotBlank()) {
                appendLine("[CONTEXTO AO VIVO: DATA/HORA, MAPA DO CATÁLOGO, PENSAMENTO E INTERNET]")
                appendLine(liveContextSummary.trim())
                appendLine()
            }
            if (memoryContext.isNotBlank()) {
                appendLine("[MEMÓRIA LOCAL RECUPERADA DO USUÁRIO]")
                appendLine(memoryContext.trim())
                appendLine()
            }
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

        val candidatesToTry = buildOrderedCandidateList(resolvedWorkingCandidate)
        var last404Error: Exception? = null

        for (candidate in candidatesToTry) {
            val startMs = System.currentTimeMillis()
            var firstTokenLatencyMs = 0L
            val accumulated = StringBuilder()

            try {
                val model = getOrCreateModel(candidate)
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
                        activeModelDisplayLabel = candidate.displayLabel
                    )
                }

                return MkGeminiTurnResult.Failure(
                    userFacingMessage = "O Gemini retornou uma resposta vazia. Tente reformular sua pergunta.",
                    technicalCause = "Empty response text from ${candidate.modelName}"
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out after ${TIMEOUT_MS}ms on ${candidate.modelName}", e)
                return MkGeminiTurnResult.Failure(
                    userFacingMessage = "A resposta do Gemini demorou mais de 60 segundos. Verifique sua conexão e tente novamente.",
                    technicalCause = "TimeoutCancellationException (${candidate.modelName})"
                )
            } catch (e: CancellationException) {
                // ALWAYS re-throw CancellationException to preserve cooperative cancellation
                throw e
            } catch (e: Exception) {
                if (accumulated.isEmpty() && isModelNotFound404(e)) {
                    Log.w(
                        TAG,
                        "HTTP 404 / model unavailable for ${candidate.modelName}; trying next fallback model.",
                        e
                    )
                    if (resolvedWorkingCandidate == candidate) {
                        resolvedWorkingCandidate = null
                    }
                    last404Error = e
                    continue
                }

                Log.e(TAG, "Firebase AI Logic (Gemini) generation failed on ${candidate.modelName}", e)
                val userMsg = if (isAppCheckTokenError(e)) {
                    buildString {
                        appendLine("O Firebase App Check recusou o token de segurança deste aparelho.")
                        appendLine("• Como resolver em segundos: abra **Perfil → Configurações → Firebase App Check**.")
                        appendLine("• Se você instalou o APK direto no celular: mantenha o **Play Integrity** ativado ou copie o **Token Debug** exibido lá e cadastre no Firebase Console (App Check → Gerenciar tokens de depuração).")
                        append("Depois toque em **Testar Token** para validar.")
                    }
                } else {
                    "Não consegui consultar o Gemini agora (${e.localizedMessage?.take(120) ?: "erro de conexão"})."
                }
                return MkGeminiTurnResult.Failure(
                    userFacingMessage = userMsg,
                    technicalCause = "${e.javaClass.simpleName} (${candidate.modelName}): ${e.localizedMessage.orEmpty()}"
                )
            }
        }

        Log.e(TAG, "All Gemini fallback candidates returned HTTP 404", last404Error)
        return MkGeminiTurnResult.Failure(
            userFacingMessage = "Nenhum modelo Gemini respondeu no endpoint do Firebase AI Logic (HTTP 404). Verifique se a API Firebase AI Logic está ativada no projeto Firebase.",
            technicalCause = "All Gemini fallback models returned 404: ${last404Error?.localizedMessage.orEmpty()}"
        )
    }

    companion object {
        private const val TAG = "MkGeminiCloudBridge"
        const val MODEL_NAME = "gemini-3.8-flash"
        const val PRIMARY_MODEL_LABEL = "Gemini 3.8 Flash"
        private const val TIMEOUT_MS = 60_000L

        /**
         * Ordered Gemini fallback chain on Firebase AI Logic (`GenerativeBackend.googleAI()`):
         * 1. Primary default (`gemini-3.8-flash`)
         * 2. Supported Flash-Lite & Gemini 3/2.5 Flash fallbacks if a model ID returns HTTP 404
         */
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
            Você é a MK Intelligence, a inteligência artificial do aplicativo FrontMK Offers, conectada ao Firebase AI Logic (Gemini).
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
