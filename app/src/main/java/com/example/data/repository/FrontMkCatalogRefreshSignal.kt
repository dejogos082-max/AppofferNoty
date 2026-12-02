package com.example.data.repository

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight app-wide signal emitted whenever an admin creates, edits, toggles, or deletes
 * catalog offers so the Vitrine refreshes immediately without keeping a continuous real-time
 * Firestore listener open during scrolling.
 */
@Singleton
class FrontMkCatalogRefreshSignal @Inject constructor() {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun notifyCatalogMutated(reason: String) {
        _events.tryEmit(reason)
    }
}
