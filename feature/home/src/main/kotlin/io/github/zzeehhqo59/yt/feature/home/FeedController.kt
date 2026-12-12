package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Main-thread controller shared by home and channel. A failed refresh retains previous content. */
internal class FeedController(
    private val scope: CoroutineScope,
    private val diagnostics: DiagnosticStore,
    private val operation: Operation,
    private val fetch: suspend (String, String?) -> VideoPage
) {
    private data class Cache(val state: FeedState, val timestamp: Long)
    private val cache = LinkedHashMap<String, Cache>(8, 0.75f, true)
    private val mutable = MutableStateFlow(FeedState())
    val state = mutable.asStateFlow()
    private var key: String? = null
    private var job: Job? = null
    private var failedMore = false

    fun open(value: String) {
        if (key == value) {
            val cached = cache[value]
            val current = mutable.value
            if (!current.loading && !current.loadingMore && current.error == null && cached != null && System.nanoTime() - cached.timestamp > 5 * 60_000_000_000L) refresh()
            return
        }
        job?.cancel()
        key = value
        val cached = cache[value]
        mutable.value = cached?.state ?: FeedState()
        if (cached == null || System.nanoTime() - cached.timestamp > 5 * 60_000_000_000L) refresh()
    }
    fun refresh() = load(false)
    fun more() {
        val s = mutable.value
        if (s.loading || s.loadingMore || s.next == null) return
        load(true)
    }
    fun retry() {
        if (failedMore && mutable.value.error?.kind != FailureKind.EXPIRED_PAGE) more() else refresh()
    }
    private fun load(more: Boolean) {
        val k = key ?: return
        val old = mutable.value
        val token = if (more) old.next ?: return else null
        job?.cancel()
        mutable.value = old.copy(loading = !more, loadingMore = more, error = null)
        job = scope.launch {
            try {
                val page = fetch(k, token)
                val next = if (more) old.append(page) else FeedState(
                    items = page.items.distinctBy { it.id }.take(300), next = page.continuation?.takeIf { page.items.size < 300 }, loaded = true)
                mutable.value = next
                cache[k] = Cache(next, System.nanoTime())
                while (cache.size > 8) cache.remove(cache.keys.first())
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                val kind = (error as? ExtractionFailure)?.kind ?: FailureKind.PROVIDER
                val code = when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                    FailureKind.PROVIDER -> ErrorCode.EXTRACTION
                }
                val event = diagnostics.report(code, operation)
                failedMore = more
                mutable.value = old.copy(loading = false, loadingMore = false, error = FeedError(kind, code.id, event.traceId))
            }
        }
    }
    fun clear() { job?.cancel(); key = null; mutable.value = FeedState() }
}
