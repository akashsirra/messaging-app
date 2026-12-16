package com.akashsirra.damn

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSyncTest {
    @Test fun backoffIsCappedAndResetOnRecovery() {
        val backoff = PreviewPollBackoff(3000)
        assertEquals(listOf(6000L, 12_000L, 24_000L, 30_000L, 30_000L), List(5) { backoff.afterFailure() })
        assertEquals(3000L, backoff.afterSuccess())
        assertEquals(6000L, backoff.afterFailure())
    }

    @Test fun snapshotThatPredatesASendCannotRemoveIt() {
        assertEquals(listOf(1, 2), acceptPreviewSnapshot(listOf(1, 2), listOf(1), 0, 1))
        assertEquals(listOf(1, 2, 3), acceptPreviewSnapshot(listOf(1, 2), listOf(1, 2, 3), 1, 1))
    }

    @Test fun acknowledgementIsDeduplicatedAndBounded() {
        assertEquals(listOf(1, 2), appendConfirmedPreviewItem(listOf(1, 2), 2) { it })
        assertEquals((2..201).toList(), appendConfirmedPreviewItem((1..200).toList(), 201) { it })
    }

    @Test fun authFailureStopsPollingWithoutRetrying() = runBlocking {
        var count = 0
        val failures = mutableListOf<Exception>()
        pollPreview(1, {
            count++
            throw PreviewHttpFailure(401, "Sign in again")
        }, { failures.add(it) })
        assertEquals(1, count)
        assertEquals(1, failures.size)
        assertTrue(PreviewHttpFailure(403, "Forbidden").stopsPolling)
        assertFalse(PreviewHttpFailure(503, "Server restarting").stopsPolling)
    }

    @Test fun cancellationIsNotReportedAsAnError() {
        var failed = false
        var cancelled = false
        try {
            runBlocking { pollPreview(1, { throw CancellationException("left conversation") }, { failed = true }) }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertFalse(failed)
    }
}
