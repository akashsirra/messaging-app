package com.akashsirra.damn

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal class PreviewHttpFailure(val status: Int, message: String) : IllegalStateException(message) {
    val stopsPolling: Boolean get() = status == 401 || status == 403
}

internal class PreviewPollBackoff(private val intervalMs: Long) {
    private var waitMs = intervalMs

    init { require(intervalMs in 1..30_000) }

    fun afterSuccess(): Long {
        waitMs = intervalMs
        return waitMs
    }

    fun afterFailure(): Long {
        waitMs = (waitMs * 2).coerceAtMost(30_000)
        return waitMs
    }
}

internal suspend fun pollPreview(intervalMs: Long, refresh: suspend () -> Unit, onError: (Exception) -> Unit) {
    val backoff = PreviewPollBackoff(intervalMs)
    while (currentCoroutineContext().isActive) {
        val next = try {
            refresh()
            backoff.afterSuccess()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onError(error)
            if (error is PreviewHttpFailure && error.stopsPolling) return
            backoff.afterFailure()
        }
        delay(next)
    }
}

internal fun <T> acceptPreviewSnapshot(visible: List<T>, fetched: List<T>, startedAt: Long, confirmedRevision: Long): List<T> =
    if (startedAt == confirmedRevision) fetched else visible

internal fun <T, K> appendConfirmedPreviewItem(visible: List<T>, confirmed: T, key: (T) -> K): List<T> =
    (visible.filterNot { key(it) == key(confirmed) } + confirmed).takeLast(200)
