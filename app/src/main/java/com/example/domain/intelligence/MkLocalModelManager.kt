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
 * Lightweight Firebase AI Logic Runtime & Connectivity Manager for MK Intelligence.
 *
 * Local `.litertlm` model downloading has been removed by design — MK Intelligence runs
 * exclusively on Firebase AI Logic (Gemini) + local semantic memory, live clock, full catalog
 * awareness, and real-time internet search.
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
                    "${current.activeGeminiModelLabel} (Firebase AI)"
                } else {
                    "Sem conexão • Firebase AI Logic"
                },
                statusMessage = if (!isOffline) {
                    "MK Intelligence conectada ao Firebase AI Logic (${current.activeGeminiModelLabel})."
                } else {
                    "Conecte-se à internet para conversar com o Gemini via Firebase AI Logic."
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
        val cleanLabel = activeGeminiModelLabel.ifBlank { "Gemini Flash" }
        _status.update {
            it.copy(
                lastTokensPerSecond = tps,
                lastFirstTokenLatencyMs = firstTokenMs.coerceAtLeast(1L),
                distilledKnowledgeCount = max(it.distilledKnowledgeCount, distilledKnowledgeTotal),
                activeGeminiModelLabel = cleanLabel,
                activeBackend = "$cleanLabel (Firebase AI)",
                isGeminiCloudAvailable = !isDeviceCurrentlyOffline(),
                statusMessage = "Ativo com $cleanLabel via Firebase AI Logic."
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
