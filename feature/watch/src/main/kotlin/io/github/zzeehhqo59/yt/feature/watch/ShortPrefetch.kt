package io.github.zzeehhqo59.yt.feature.watch

import android.os.SystemClock
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.PlaybackPlan
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import kotlinx.coroutines.*

/** Main-thread single-slot metadata/stream-plan prefetch. No second decoder or media disk cache. */
internal class ShortPrefetch(private val scope: CoroutineScope, private val extractor: PlaybackExtractor,
                             private val diagnostics: DiagnosticStore) {
    private data class Slot(val id: String, val created: Long, val task: Deferred<PlaybackPlan?>)
    private var slot: Slot? = null
    private var retryAfter = 0L

    fun schedule(id: String, operation: Operation = Operation.SHORTS_PREFETCH) {
        val now = SystemClock.elapsedRealtime()
        if (now < retryAfter) return
        val old = slot
        if (old?.id == id && now - old.created < TTL) return
        clear()
        val task = scope.async {
            delay(1_000)
            try {
                extractor.playback(id).takeIf { it.video.id == id && it.options.isNotEmpty() }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                val kind = (error as? ExtractionFailure)?.kind
                retryAfter = SystemClock.elapsedRealtime() + if (kind == FailureKind.RATE_LIMITED) 60_000 else 30_000
                diagnostics.report(if (kind == FailureKind.RATE_LIMITED) ErrorCode.RATE_LIMITED else ErrorCode.PREFETCH,
                    operation)
                if (kind == FailureKind.RATE_LIMITED) throw error
                null
            }
        }
        slot = Slot(id, now, task)
    }

    fun retain(id: String) {
        if (slot?.id != id) clear()
    }

    suspend fun take(id: String): PlaybackPlan? {
        val candidate = slot ?: return null
        if (candidate.id != id || SystemClock.elapsedRealtime() - candidate.created >= TTL) {
            clear()
            return null
        }
        return try {
            // Promotion reuses the same request; cancellation of the prefetch itself is a cache miss.
            candidate.task.await()
        } catch (cancel: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            if (slot === candidate) slot = null
        }
    }

    fun clear() { slot?.task?.cancel(); slot = null }

    private companion object { const val TTL = 60_000L }
}
