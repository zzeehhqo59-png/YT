package io.github.zzeehhqo59.yt

import kotlinx.coroutines.*
import okhttp3.Call
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** One worker-owned active call, cancelled even when response reading is blocked. */
internal class DownloadCalls {
    private val cancelled = AtomicBoolean(false)
    private val active = AtomicReference<Call?>()
    fun register(call: Call) {
        active.set(call)
        if (cancelled.get()) call.cancel()
    }
    fun cancel() { cancelled.set(true); active.getAndSet(null)?.cancel() }
}

internal suspend fun <T> withDownloadCalls(block: suspend (DownloadCalls) -> T): T = coroutineScope {
    val calls = DownloadCalls()
    val watcher = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally { calls.cancel() }
    }
    try { block(calls) } finally { watcher.cancel(); calls.cancel() }
}
