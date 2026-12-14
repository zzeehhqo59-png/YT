package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One provider call at a time. FIFO within each class, bounded priority burst, no polling. */
internal class ProviderGate {
    private class Ticket(val priority: Boolean, val ready: CompletableDeferred<Unit> = CompletableDeferred())
    private val lock = Any()
    private val pending = ArrayDeque<Ticket>()
    private var held = false
    private var priorityBurst = 0

    suspend fun acquire(priority: Boolean) {
        currentCoroutineContext().ensureActive()
        val ticket = synchronized(lock) {
            if (!held) {
                held = true
                priorityBurst = 0
                null
            } else Ticket(priority).also { pending.addLast(it) }
        } ?: return
        try {
            ticket.ready.await()
            currentCoroutineContext().ensureActive()
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            synchronized(lock) {
                // If granted just before cancellation, hand off the permit rather than leak it.
                if (!pending.remove(ticket)) releaseLocked()
            }
            throw cancel
        }
    }

    fun release() = synchronized(lock) { releaseLocked() }

    private fun releaseLocked() {
        check(held)
        if (pending.isEmpty()) {
            held = false
            priorityBurst = 0
            return
        }
        val urgent = pending.indexOfFirst { it.priority }
        val normal = pending.indexOfFirst { !it.priority }
        val index = if (urgent >= 0 && (normal < 0 || priorityBurst < 3)) urgent else normal
        val next = pending.removeAt(index)
        priorityBurst = if (next.priority) (priorityBurst + 1).coerceAtMost(3) else 0
        next.ready.complete(Unit)
    }
}
