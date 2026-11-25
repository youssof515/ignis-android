package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Waits between tries: the first try, then 3 more after 0.5 s, 1 s and 2 s. */
val NETWORK_RETRY_DELAYS_MS: List<Long> = listOf(500L, 1_000L, 2_000L)

/** True for "no connection" problems only (unknown host, timeout, refused). Wrong credentials are never retried. */
fun Throwable.isNetworkError(): Boolean =
    generateSequence(this) { it.cause }.take(10).any {
        it is UnknownHostException || it is InterruptedIOException || it is ConnectException ||
            (it is AuthException && it.error == AuthError.Network)
    }

/** Runs [block]; while it fails with a network error, waits and tries again (up to 3 more times). */
suspend fun <T> retryOnNetwork(
    delaysMs: List<Long> = NETWORK_RETRY_DELAYS_MS,
    isRetryable: (Throwable) -> Boolean = { it.isNetworkError() },
    block: suspend () -> T,
): T {
    for (wait in delaysMs) {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isRetryable(e)) throw e
            delay(wait)
        }
    }
    return block()
}

/** Same as [retryOnNetwork] for calls that return a Result instead of throwing. */
suspend fun <T> retryResultOnNetwork(
    delaysMs: List<Long> = NETWORK_RETRY_DELAYS_MS,
    block: suspend () -> Result<T>,
): Result<T> {
    for (wait in delaysMs) {
        val result = block()
        val error = result.exceptionOrNull() ?: return result
        if (!error.isNetworkError()) return result
        delay(wait)
    }
    return block()
}