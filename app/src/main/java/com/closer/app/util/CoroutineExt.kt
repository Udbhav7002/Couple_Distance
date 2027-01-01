package com.closer.app.util

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], but never swallows [CancellationException] so Kotlin
 * structured concurrency and coroutine timeouts keep working properly.
 */
suspend inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}
