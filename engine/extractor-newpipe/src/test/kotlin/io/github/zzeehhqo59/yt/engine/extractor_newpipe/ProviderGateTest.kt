package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import kotlinx.coroutines.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderGateTest {
    @Test fun priorityIsBoundedAndNormalWorkCannotStarve() = runBlocking {
        withTimeout(2000) {
            val gate = ProviderGate()
            val order = mutableListOf<String>()
            gate.acquire(false)
            val jobs = (listOf("normal" to false) + (1..5).map { "p$it" to true }).map { (name, priority) ->
                launch(start = CoroutineStart.UNDISPATCHED) {
                    gate.acquire(priority)
                    try { order.add(name) } finally { gate.release() }
                }
            }
            gate.release()
            jobs.joinAll()
            assertEquals(listOf("p1", "p2", "p3", "normal", "p4", "p5"), order)
        }
    }
    @Test fun cancelledWaiterDoesNotLeakPermit() = runBlocking {
        withTimeout(2000) {
            val gate = ProviderGate()
            gate.acquire(false)
            val cancelled = launch(start = CoroutineStart.UNDISPATCHED) { gate.acquire(true); gate.release() }
            cancelled.cancelAndJoin()
            gate.release()
            gate.acquire(false)
            gate.release()
        }
    }
}
