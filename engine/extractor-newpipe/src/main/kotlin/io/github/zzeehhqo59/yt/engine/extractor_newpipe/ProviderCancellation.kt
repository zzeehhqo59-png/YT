package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Bridge synchronous NewPipe requests to cancellation, retaining the provider gate until the blocking call exits. */
internal object ProviderCancellation {
    private class Ticket {
        val cancelled = AtomicBoolean(false)
        val call = AtomicReference<Call?>()
        fun cancel() { cancelled.set(true); call.get()?.cancel() }
    }
    private val current = ThreadLocal<Ticket>()

    suspend fun <T> run(block: () -> T): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val ticket = Ticket()
            continuation.invokeOnCancellation { ticket.cancel() }
            current.set(ticket)
            try {
                if (continuation.isActive) continuation.resumeWith(runCatching { checkActive(); block() })
            } finally { current.remove() }
        }
    }

    fun register(call: Call) {
        val ticket = current.get() ?: return
        ticket.call.set(call)
        if (ticket.cancelled.get()) call.cancel()
    }
    fun clear(call: Call) { current.get()?.call?.compareAndSet(call, null) }
    fun checkActive() {
        if (current.get()?.cancelled?.get() == true) throw InterruptedIOException("Provider request cancelled")
    }
}
