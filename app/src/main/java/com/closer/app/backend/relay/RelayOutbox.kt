package com.closer.app.backend.relay

import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Signal raised when a relay returns HTTP 429 so outbox flushing stops immediately. */
internal class RelayRateLimitException(val retryAfterMs: Long) : java.io.IOException("Relay rate limited")

/**
 * Deduplicated, single-flight offline write queue for [LiveRelayBackend].
 * - Stores at most one pending write per `(coupleId, kind)` (latest wins).
 * - Uses a single [flushMutex] covering the entire network flush so concurrent
 *   reconnects never double-send queued nudges.
 * - Stops immediately on HTTP 429 instead of hammering the remaining items.
 */
internal class RelayOutbox(
    private val loadRaw: () -> String?,
    private val saveRaw: (String) -> Unit,
    private val maxItems: Int = 12,
) {
    private val stateMutex = Mutex()
    private val flushMutex = Mutex()

    @Volatile
    var pendingCount: Int = loadUnsafe().size
        private set

    private fun loadUnsafe(): MutableList<JSONObject> {
        val raw = loadRaw() ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { arr.getJSONObject(it) }
        }.getOrElse { mutableListOf() }
    }

    private fun saveUnsafe(items: List<JSONObject>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        saveRaw(arr.toString())
        pendingCount = items.size
    }

    suspend fun enqueue(coupleId: String, kind: String, payload: JSONObject, targetBaseUrl: String = "") =
        stateMutex.withLock {
            val list = loadUnsafe()
            list.removeAll {
                it.optString("coupleId") == coupleId &&
                    it.optString("kind") == kind &&
                    it.optString("baseUrl") == targetBaseUrl
            }
            list.add(
                JSONObject()
                    .put("id", java.util.UUID.randomUUID().toString())
                    .put("coupleId", coupleId)
                    .put("kind", kind)
                    .put("baseUrl", targetBaseUrl)
                    .put("payload", payload),
            )
            saveUnsafe(list.takeLast(maxItems))
        }

    suspend fun removeForCouple(coupleId: String) = stateMutex.withLock {
        val list = loadUnsafe()
        if (list.removeAll { it.optString("coupleId") == coupleId }) {
            saveUnsafe(list)
        }
    }

    suspend fun clear() = stateMutex.withLock {
        saveUnsafe(emptyList())
    }

    /**
     * Flushes pending items in FIFO order under a single-flight lock.
     * Drops malformed entries, skips entries belonging to a different `baseUrl`,
     * and removes only delivered entry IDs (so concurrent identical writes are kept).
     * Returns `true` if rate-limited so callers can back off before retrying.
     */
    suspend fun flush(
        activeBaseUrl: String = "",
        sender: suspend (coupleId: String, kind: String, payload: JSONObject) -> Unit,
    ): Boolean {
        if (!flushMutex.tryLock()) return false
        try {
            val snapshot = stateMutex.withLock { loadUnsafe().toList() }
            if (snapshot.isEmpty()) return false

            val removeIds = mutableSetOf<String>()
            val removeFallback = mutableListOf<JSONObject>()
            var rateLimited = false
            for (entry in snapshot) {
                val entryBase = entry.optString("baseUrl")
                if (activeBaseUrl.isNotEmpty() && entryBase.isNotEmpty() && entryBase != activeBaseUrl) {
                    continue
                }
                val id = entry.optString("id")
                val targetCouple = entry.optString("coupleId")
                val kind = entry.optString("kind")
                val payload = entry.optJSONObject("payload")
                if (payload == null) {
                    if (id.isNotEmpty()) removeIds.add(id) else removeFallback.add(entry)
                    continue
                }
                val result = suspendRunCatching { sender(targetCouple, kind, payload) }
                if (result.isSuccess) {
                    if (id.isNotEmpty()) removeIds.add(id) else removeFallback.add(entry)
                } else if (result.exceptionOrNull() is RelayRateLimitException) {
                    rateLimited = true
                    break
                } else if (result.exceptionOrNull() is RelayPermanentException) {
                    if (id.isNotEmpty()) removeIds.add(id) else removeFallback.add(entry)
                }
            }

            if (removeIds.isNotEmpty() || removeFallback.isNotEmpty()) {
                stateMutex.withLock {
                    val remaining = loadUnsafe().filterNot { existing ->
                        val id = existing.optString("id")
                        (id.isNotEmpty() && id in removeIds) || removeFallback.any { done ->
                            done.optString("id").isEmpty() &&
                                done.optString("coupleId") == existing.optString("coupleId") &&
                                done.optString("kind") == existing.optString("kind") &&
                                done.optJSONObject("payload")?.toString() == existing.optJSONObject("payload")?.toString()
                        }
                    }
                    saveUnsafe(remaining)
                }
            }
            return rateLimited
        } finally {
            flushMutex.unlock()
        }
    }
}

/** Signal raised for non-retryable 4xx errors so outbox entries are dropped instead of looping. */
internal class RelayPermanentException(message: String) : java.io.IOException(message)
