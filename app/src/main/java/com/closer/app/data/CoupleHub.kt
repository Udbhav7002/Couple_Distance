package com.closer.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-wide in-memory hub sharing the latest [CoupleState], observer status,
 * and last-sync timestamp between [LiveModeService], [Refresher], and [AppViewModel].
 * Avoids duplicate listeners and avoids writing ephemeral sync timestamps to DataStore.
 */
class CoupleHub {
    private val _state = MutableStateFlow<CoupleState?>(null)
    val state: StateFlow<CoupleState?> = _state.asStateFlow()

    private val _observerActive = MutableStateFlow(false)
    val observerActive: StateFlow<Boolean> = _observerActive.asStateFlow()

    private val _lastSyncAtMs = MutableStateFlow(0L)
    val lastSyncAtMs: StateFlow<Long> = _lastSyncAtMs.asStateFlow()

    val isObserverActive: Boolean get() = _observerActive.value

    fun setObserverActive(active: Boolean) {
        _observerActive.value = active
    }

    fun publish(newState: CoupleState?, syncTimestampMs: Long = System.currentTimeMillis()) {
        _state.value = newState
        if (newState != null) {
            _lastSyncAtMs.value = maxOf(_lastSyncAtMs.value, syncTimestampMs)
        }
    }

    fun current(coupleId: String): CoupleState? =
        _state.value?.takeIf { it.coupleId == coupleId }

    fun clear() {
        _state.value = null
        _lastSyncAtMs.value = 0L
    }
}
