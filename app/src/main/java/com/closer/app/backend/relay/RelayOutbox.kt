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

    suspend fun enqueue(coupleId: String, kind: String, payload: JSONObject) =
        stateMutex.withLock {
            val list = loadUnsafe()
            list.removeAll { it.optString("coupleId") == coupleId && it.optString("kind") == kind }
            list.add(
                JSONObject()
                    .put("coupleId", coupleId)
                    .put("kind", kind)
                    .put("payload", payload),
            )
            saveUnsafe(list.takeLast(maxItems))
        }

    suspend fun clear() = stateMutex.withLock {
        saveUnsafe(emptyList())
    }

    /**
     * Flushes pending items in FIFO order under a single-flight lock.
     * Returns `true` if rate-limited so callers can back off before retrying.
     */
    suspend fun flush(
        sender: suspend (coupleId: String, kind: String, payload: JSONObject) -> Unit,
    ): Boolean {
        if (!flushMutex.tryLock()) return false
        try {
            val snapshot = stateMutex.withLock { loadUnsafe().toList() }
            if (snapshot.isEmpty()) return false

            val delivered = mutableListOf<JSONObject>()
            var rateLimited = false
            for (entry in snapshot) {
                val targetCouple = entry.optString("coupleId")
                val kind = entry.optString("kind")
                val payload = entry.optJSONObject("payload") ?: continue
                val result = suspendRunCatching { sender(targetCouple, kind, payload) }
                if (result.isSuccess) {
                    delivered.add(entry)
                } else if (result.exceptionOrNull() is RelayRateLimitException) {
                    rateLimited = true
                    break
                }
            }

            if (delivered.isNotEmpty()) {
                stateMutex.withLock {
                    val remaining = loadUnsafe().filterNot { existing ->
                        delivered.any { done ->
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
