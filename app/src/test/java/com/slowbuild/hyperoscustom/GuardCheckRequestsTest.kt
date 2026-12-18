package com.slowbuild.hyperoscustom

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class GuardCheckRequestsTest {
    @Test fun mergesPollObserverAndManualWithoutLosingManualFeedback() = runBlocking {
        val requests = GuardCheckRequests()
        val seen = Channel<GuardCheckRequests.Request>(Channel.UNLIMITED)
        val worker = launch(start = CoroutineStart.LAZY) { requests.consume { seen.send(it) } }
        requests.request(repair = false)
        requests.request(manual = true)
        requests.request()
        assertTrue(requests.hasPendingManual)
        worker.start()
        assertEquals(GuardCheckRequests.Request(repair = true, manual = true), withTimeout(2_000L) { seen.receive() })
        assertFalse(requests.hasPendingManual)
        assertTrue(seen.tryReceive().isFailure)
        worker.cancelAndJoin()
    }

    @Test fun keepsOnePendingPassWhileFirstRepairIsInFlight() = runBlocking {
        val requests = GuardCheckRequests()
        val finishFirst = CompletableDeferred<Unit>()
        val seen = Channel<GuardCheckRequests.Request>(Channel.UNLIMITED)
        var calls = 0
        val worker = launch {
            requests.consume {
                seen.send(it)
                if (++calls == 1) finishFirst.await()
            }
        }
        requests.request(manual = true)
        assertTrue(withTimeout(2_000L) { seen.receive() }.manual)
        repeat(10) { requests.request(repair = false) }
        requests.request()
        assertTrue(seen.tryReceive().isFailure)
        finishFirst.complete(Unit)
        assertEquals(GuardCheckRequests.Request(repair = true, manual = false), withTimeout(2_000L) { seen.receive() })
        assertTrue(seen.tryReceive().isFailure)
        worker.cancelAndJoin()
    }

    @Test fun cancelledWorkerDoesNotDrainStalePendingRepairsAfterRestart() = runBlocking {
        val old = GuardCheckRequests()
        val began = CompletableDeferred<Unit>()
        var calls = 0
        val worker = launch {
            old.consume { calls++; began.complete(Unit); awaitCancellation() }
        }
        old.request()
        withTimeout(2_000L) { began.await() }
        old.request(manual = true)
        worker.cancelAndJoin()
        assertEquals(1, calls)

        val fresh = GuardCheckRequests()
        val seen = Channel<GuardCheckRequests.Request>()
        val restarted = launch { fresh.consume { seen.send(it) } }
        fresh.request(repair = false)
        assertEquals(GuardCheckRequests.Request(repair = false, manual = false), withTimeout(2_000L) { seen.receive() })
        restarted.cancelAndJoin()
    }
}
