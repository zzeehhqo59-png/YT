package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import kotlinx.coroutines.*
import io.github.zzeehhqo59.yt.core.cache.CachePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Main-thread controller; disk operations run on IO. Only home has persistent storage. */
internal class FeedController(
    private val scope: CoroutineScope,
    private val diagnostics: DiagnosticStore,
    private val operation: Operation,
    private val disk: HomeFeedCache? = null,
    private val persist: (String) -> Boolean = { true },
    private val diskReadKey: (String) -> String = { it },
    private val freshOnly: Boolean = false,
    private val fetch: suspend (String, String?) -> VideoPage
) {
    private data class Cache(val state: FeedState, val timestamp: Long)
    private val cache = LinkedHashMap<String, Cache>(8, 0.75f, true)
    private val mutable = MutableStateFlow(FeedState())
    val state = mutable.asStateFlow()
    private var key: String? = null
    private var job: Job? = null
    private var failedMore = false
    private var clearing = false
    private val diskLock = Mutex()

    fun open(value: String) {
        // Re-entering a visible destination is not a refresh request.
        if (key == value) return
        job?.cancel()
        key = value
        failedMore = false
        val cached = if (freshOnly) null else cache[value]
        mutable.value = cached?.state ?: FeedState(feedKey = value)
        if (clearing) return
        if (cached != null && fresh(cached)) return
        load(false, restoreDisk = !freshOnly && cached == null && disk != null)
    }

    private fun fresh(cached: Cache) = System.nanoTime() - cached.timestamp <= CachePolicy.FRESH_MS * 1_000_000L
    fun refresh() = load(false)
    fun refreshIfIdle() { if (!mutable.value.loading && !mutable.value.loadingMore) refresh() }
    fun more() {
        val s = mutable.value
        if (s.loading || s.loadingMore || s.next == null) return
        load(true)
    }
    fun retry() {
        if (failedMore && mutable.value.error?.kind != FailureKind.EXPIRED_PAGE) more() else refresh()
    }

    private fun load(more: Boolean, restoreDisk: Boolean = false) {
        if (clearing) return
        val k = key ?: return
        val old = mutable.value
        val token = if (more) old.next ?: return else null
        job?.cancel()
        mutable.value = if (freshOnly && !more) FeedState(loading = true, feedKey = k)
            else old.copy(loading = !more, loadingMore = more, error = null)
        job = scope.launch {
            val startedAt = System.nanoTime()
            try {
                if (restoreDisk && disk != null) {
                    val saved = try { diskLock.withLock { withContext(Dispatchers.IO) { disk.read(diskReadKey(k)) } } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_READ, Operation.FEED_CACHE); null }
                    ensureActive()
                    if (saved != null && key == k) {
                        val age = System.currentTimeMillis() - saved.savedAt
                        val fresh = diskReadKey(k) == k && CachePolicy.fresh(saved.savedAt, System.currentTimeMillis())
                        val restored = FeedState(items = saved.items, loaded = true, loading = !fresh, fromDisk = true)
                        mutable.value = restored
                        if (fresh) {
                            cache[k] = Cache(restored, System.nanoTime() - age.coerceAtLeast(0) * 1_000_000L)
                            while (cache.size > 8) cache.remove(cache.keys.first())
                            return@launch
                        }
                    }
                }
                val page = fetch(k, token)
                ensureActive()
                if (key != k) return@launch
                val next = if (more) old.append(page) else FeedState(
                    items = page.items.distinctBy { it.id }.take(300),
                    next = page.continuation?.takeIf { page.items.size < 300 }, loaded = true, feedKey = k)
                mutable.value = next
                diagnostics.observe(operation, (System.nanoTime() - startedAt) / 1_000_000L, page.items.size)
                failedMore = false
                if (!freshOnly) {
                    cache[k] = Cache(next, if (more) cache[k]?.timestamp ?: System.nanoTime() else System.nanoTime())
                    while (cache.size > 8) cache.remove(cache.keys.first())
                }
                // First-page refresh only. Never restore a process-local continuation token from disk.
                if (!freshOnly && !more && disk != null && persist(k)) {
                    try { diskLock.withLock { withContext(Dispatchers.IO) { disk.write(k, next.items) } } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                ensureActive()
                if (key != k) return@launch
                val kind = (error as? ExtractionFailure)?.kind ?: FailureKind.PROVIDER
                val code = when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                    FailureKind.PROVIDER -> ErrorCode.EXTRACTION
                }
                val reason = when (kind) {
                    FailureKind.NETWORK -> io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticReason.NETWORK
                    FailureKind.RATE_LIMITED -> io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticReason.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticReason.EXPIRED_PAGE
                    FailureKind.PROVIDER -> io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticReason.PROVIDER
                }
                val event = diagnostics.report(code, operation, reason, (System.nanoTime() - startedAt) / 1_000_000L)
                failedMore = more
                mutable.value = mutable.value.copy(loading = false, loadingMore = false,
                    error = FeedError(kind, code.id, event.traceId))
            }
        }
    }

    fun trimMemory() { val active = key?.let { cache[it] }; cache.clear(); if (active != null) key?.let { cache[it] = active } }

    /** Release work competing with video playback without throwing away a good visible page. */
    fun suspendVisiblePage(): Boolean {
        val page = mutable.value
        if (key == null || !page.loaded || page.items.isEmpty()) {
            clear()
            return false
        }
        job?.cancel()
        job = null
        mutable.value = page.copy(loading = false, loadingMore = false)
        return true
    }

    fun clear() { job?.cancel(); key = null; mutable.value = FeedState(); failedMore = false }

    /** Cancel requests and serialize deletion with disk writes, without waiting for network IO. */
    suspend fun clearStored() {
        if (clearing) return
        clearing = true
        job?.cancel()
        cache.clear()
        key = null
        failedMore = false
        mutable.value = FeedState()
        try {
            if (disk != null) diskLock.withLock { withContext(Dispatchers.IO) { disk.clear() } }
        } finally {
            clearing = false
            // If the user navigated to Home during clearing, load the newly selected topic.
            if (key != null) refresh()
        }
    }
}
