package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

/**
 * Resilient retry and rate-limit helper for real-device network calls.
 *
 * - Never swallows [CancellationException] so user-initiated cancel stops immediately.
 * - Handles HTTP 429 (Too Many Requests) by honoring the server's Retry-After header
 *   (clamped safely between 500 ms and 5 000 ms) or falling back to exponential backoff.
 * - Retries transient HTTP 408 / 5xx server errors and [IOException] (timeouts, socket drops).
 * - Fails fast on non-retryable 4xx client errors.
 */
object ApiRetryPolicy {

    const val DEFAULT_MAX_ATTEMPTS = 3
    private const val MIN_RETRY_AFTER_MS = 500L
    private const val MAX_RETRY_AFTER_MS = 5_000L

    suspend fun <T> executeWithRetry(
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
        initialDelayMs: Long = 450L,
        delayFn: suspend (Long) -> Unit = { delay(it) },
        block: suspend () -> T
    ): T {
        val attempts = maxAttempts.coerceAtLeast(1)
        var lastError: Throwable? = null
        var currentDelayMs = initialDelayMs.coerceAtLeast(0L)

        for (attempt in 1..attempts) {
            try {
                return block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (http: HttpException) {
                lastError = http
                val code = http.code()
                val isRateLimited = code == 429
                val isTransientServer = code == 408 || code in 500..599
                if ((!isRateLimited && !isTransientServer) || attempt >= attempts) {
                    throw http
                }
                val retryWaitMs = if (isRateLimited) {
                    parseRetryAfterMs(http) ?: (currentDelayMs * 2).coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
                } else {
                    currentDelayMs
                }
                if (retryWaitMs > 0L) {
                    delayFn(retryWaitMs)
                }
                currentDelayMs = (currentDelayMs * 2).coerceAtMost(MAX_RETRY_AFTER_MS)
            } catch (io: IOException) {
                lastError = io
                if (attempt >= attempts) {
                    throw io
                }
                if (currentDelayMs > 0L) {
                    delayFn(currentDelayMs)
                }
                currentDelayMs = (currentDelayMs * 2).coerceAtMost(MAX_RETRY_AFTER_MS)
            }
        }
        throw lastError ?: IllegalStateException("Ağ isteği başarısız oldu")
    }

    internal fun parseRetryAfterMs(http: HttpException): Long? {
        val header = runCatching {
            http.response()?.headers()?.get("Retry-After")
        }.getOrNull()?.trim() ?: return null
        val seconds = header.toLongOrNull() ?: return null
        if (seconds <= 0L) return MIN_RETRY_AFTER_MS
        return (seconds * 1_000L).coerceIn(MIN_RETRY_AFTER_MS, MAX_RETRY_AFTER_MS)
    }
}
