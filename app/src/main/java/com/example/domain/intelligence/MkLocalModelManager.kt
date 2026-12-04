package com.example.domain.intelligence

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Lightweight Cloudflare Workers AI Runtime & Connectivity Manager for MK Intelligence.
 *
 * MK Intelligence runs exclusively on Cloudflare Workers AI (`frontmk-mk-ai` / Granite 4.0 Micro)
 * with server-side MCP catalog, price history, and shared cloud memory (`mk_global_memory`).
 */
@Singleton
class MkLocalModelManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _status = MutableStateFlow(MkLocalModelRuntimeStatus())
    val status: StateFlow<MkLocalModelRuntimeStatus> = _status.asStateFlow()

    init {
        refreshConnectivityStatus()
    }

    fun isDeviceCurrentlyOffline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val net = cm.activeNetwork ?: return true
            val caps = cm.getNetworkCapabilities(net) ?: return true
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun refreshConnectivityStatus() {
        val isOffline = isDeviceCurrentlyOffline()
        _status.update { current ->
            current.copy(
                isGeminiCloudAvailable = !isOffline,
                activeBackend = if (!isOffline) {
                    "${current.activeGeminiModelLabel} (Cloudflare Workers AI)"
                } else {
                    "Sem conexão • Cloudflare Workers AI"
                },
                statusMessage = if (!isOffline) {
                    "MK Intelligence conectada ao Cloudflare Workers AI (${current.activeGeminiModelLabel})."
                } else {
                    "Conecte-se à internet para conversar com a MK Intelligence via Cloudflare Workers AI."
                }
            )
        }
    }

    fun recordGeminiCloudTurn(
        approxTokens: Int,
        elapsedMillis: Long,
        firstTokenMs: Long,
        distilledKnowledgeTotal: Int,
        activeGeminiModelLabel: String = _status.value.activeGeminiModelLabel
    ) {
        val sec = (elapsedMillis.coerceAtLeast(50L)) / 1000.0
        val tps = ((approxTokens.coerceAtLeast(1) / sec) * 10.0).roundToInt() / 10.0
        val cleanLabel = activeGeminiModelLabel.ifBlank { MkGeminiCloudBridge.WORKERS_AI_MODEL_LABEL }
        _status.update {
            it.copy(
                lastTokensPerSecond = tps,
                lastFirstTokenLatencyMs = firstTokenMs.coerceAtLeast(1L),
                distilledKnowledgeCount = max(it.distilledKnowledgeCount, distilledKnowledgeTotal),
                activeGeminiModelLabel = cleanLabel,
                activeBackend = "$cleanLabel (Cloudflare Workers AI)",
                isGeminiCloudAvailable = !isDeviceCurrentlyOffline(),
                statusMessage = "Ativo com $cleanLabel via Cloudflare Workers AI."
            )
        }
    }

    fun resetConversationSession() {
        refreshConnectivityStatus()
    }

    fun cancelActiveGeneration() {
        // Generation cancellation is handled cooperatively by the active coroutine job
    }
}
