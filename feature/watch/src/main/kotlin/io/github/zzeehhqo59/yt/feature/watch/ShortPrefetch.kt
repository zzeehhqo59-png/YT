package io.github.zzeehhqo59.yt.feature.watch

import android.os.SystemClock
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.PlaybackPlan
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import kotlinx.coroutines.*

/** Main-thread bounded plan window. One background worker, no extra player or decoder. */
internal class ShortPrefetch(private val scope: CoroutineScope, private val extractor: PlaybackExtractor,
                             private val diagnostics: DiagnosticStore) {
    private data class Slot(val created: Long, val plan: CompletableDeferred<PlaybackPlan?>)
    private val slots = linkedMapOf<String, Slot>()
    private var worker: Job? = null
    private var warming: Job? = null
    private var wanted = emptyList<String>()
    private var loadingId: String? = null
    private var retryAfter = 0L

    fun schedule(id: String, operation: Operation = Operation.SHORTS_PREFETCH) = scheduleWindow(listOf(id), 1, 0, operation) {}

    fun scheduleWindow(ids: List<String>, count: Int, warmCount: Int,
                       operation: Operation = Operation.SHORTS_PREFETCH,
                       warm: suspend (PlaybackPlan) -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now < retryAfter) return
        val next = ids.distinct().take(count.coerceIn(0, 3))
        if (next == wanted && (worker?.isActive == true || next.all { slots[it]?.let { s -> now - s.created < TTL && s.plan.isCompleted && !s.plan.isCancelled } == true })) return
        worker?.cancel(); warming?.cancel()
        loadingId = null
        wanted = next
        slots.entries.removeAll { (id, slot) ->
            val remove = id !in next || now - slot.created >= TTL || !slot.plan.isCompleted || slot.plan.isCancelled
            if (remove) slot.plan.cancel()
            remove
        }
        next.forEach { id -> slots.putIfAbsent(id, Slot(now, CompletableDeferred())) }
        val batch = next.mapNotNull { id -> slots[id]?.let { id to it } }
        worker = scope.launch {
            try {
            for ((index, item) in batch.withIndex()) {
                val (id, slot) = item
                try {
                    val plan = if (slot.plan.isCompleted) slot.plan.await() else {
                        loadingId = id
                        val value = extractor.playback(id).takeIf { it.video.id == id && it.options.isNotEmpty() }
                        ensureActive()
                        loadingId = null
                        slot.plan.complete(value)
                        value
                    }
                    ensureActive()
                    if (index < warmCount && plan != null && slots[id] === slot) {
                        // Bytes are a separate cancellable job: promotion never waits for byte warmup.
                        warming?.join()
                        warming = scope.launch { warm(plan) }
                    }
                } catch (cancel: CancellationException) { throw cancel }
                catch (error: Exception) {
                    loadingId = null
                    val limited = (error as? ExtractionFailure)?.kind == FailureKind.RATE_LIMITED
                    retryAfter = SystemClock.elapsedRealtime() + if (limited) 60_000 else 10_000
                    diagnostics.report(if (limited) ErrorCode.RATE_LIMITED else ErrorCode.PREFETCH, operation)
                    if (limited) slot.plan.completeExceptionally(error) else slot.plan.complete(null)
                    if (limited) {
                        batch.drop(index + 1).forEach { (_, pending) -> pending.plan.completeExceptionally(error) }
                        break
                    }
                }
            }
            } finally {
                // An interrupted or rate-limited batch must not leave a waiter unresolved.
                batch.forEach { (_, slot) -> if (!slot.plan.isCompleted) slot.plan.cancel() }
            }
        }
    }
    /** Keep a completed or in-flight target only; other background requests cannot delay a swipe. */
    fun retain(id: String) {
        warming?.cancel()
        if (loadingId != id) {
            worker?.cancel(); worker = null; loadingId = null
            if (slots[id]?.plan?.isCompleted != true) slots.remove(id)?.plan?.cancel()
        }
        slots.entries.removeAll { (key, slot) ->
            if (key == id || (slot.plan.isCompleted && !slot.plan.isCancelled)) false
            else { slot.plan.cancel(); true }
        }
        wanted = emptyList()
    }
    suspend fun take(id: String): PlaybackPlan? {
        val slot = slots[id] ?: return null
        if (SystemClock.elapsedRealtime() - slot.created >= TTL) { slots.remove(id)?.plan?.cancel(); return null }
        return try {
            // Reuse the actual request instead of issuing a duplicate on a slow connection.
            withTimeoutOrNull(4_000L) { slot.plan.await() }
        } catch (cancel: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            if (slots[id] === slot) {
                slots.remove(id)
                worker?.cancel(); worker = null; loadingId = null
                warming?.cancel(); warming = null
                slots.entries.removeAll { (_, other) -> if (!other.plan.isCompleted) { other.plan.cancel(); true } else false }
            }
        }
    }
    fun clear() {
        worker?.cancel(); warming?.cancel(); worker = null; warming = null; loadingId = null
        slots.values.forEach { it.plan.cancel() }; slots.clear(); wanted = emptyList()
    }
    private companion object { const val TTL = 60_000L }
}
