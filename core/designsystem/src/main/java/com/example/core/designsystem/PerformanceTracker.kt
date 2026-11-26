package com.example.core.designsystem

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PerformanceSnapshot(
    val lastFeedSyncMs: Long = 0L,
    val lastSearchMs: Long = 0L,
    val nativeCallsCount: Int = 0
)

/**
 * Lightweight core/performance telemetry tracker measuring local cache sync,
 * search latency, and native C++17 NDK invocation counts.
 */
object PerformanceTracker {
    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot.asStateFlow()

    fun <T> measureFeedSync(block: () -> T): T {
        val start = SystemClock.elapsedRealtime()
        val result = block()
        val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        _snapshot.value = _snapshot.value.copy(lastFeedSyncMs = elapsed)
        return result
    }

    fun recordFeedSyncDuration(durationMs: Long) {
        _snapshot.value = _snapshot.value.copy(lastFeedSyncMs = durationMs.coerceAtLeast(1L))
    }

    fun recordSearchDuration(durationMs: Long) {
        _snapshot.value = _snapshot.value.copy(lastSearchMs = durationMs.coerceAtLeast(1L))
    }

    fun incrementNativeCalls() {
        _snapshot.value = _snapshot.value.copy(nativeCallsCount = _snapshot.value.nativeCallsCount + 1)
    }
}
