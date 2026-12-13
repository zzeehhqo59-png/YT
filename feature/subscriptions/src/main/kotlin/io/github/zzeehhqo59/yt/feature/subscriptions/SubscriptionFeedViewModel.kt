package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.cache.CachePolicy
import io.github.zzeehhqo59.yt.core.cache.FeedCache
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SubscriptionFeedState(
    val channelIds: List<String> = emptyList(),
    val items: List<VideoSummary> = emptyList(),
    val loading: Boolean = false,
    val checked: Int = 0,
    val failures: Int = 0,
    val hasMore: Boolean = false,
    val fromCache: Boolean = false,
    val loaded: Boolean = false
)

/** Fetch bounded channel batches. Tokens are memory-only; no unbounded background polling. */
class SubscriptionFeedViewModel(
    private val provider: ChannelProvider,
    private val diagnostics: DiagnosticStore,
    private val cache: FeedCache
) : ViewModel() {
    private val mutable = MutableStateFlow(SubscriptionFeedState())
    val state = mutable.asStateFlow()
    private var ids = emptyList<String>()
    private var job: Job? = null
    private var lastRefresh = 0L
    private val rows = linkedMapOf<String, List<VideoSummary>>()
    private val tokens = linkedMapOf<String, String>()
    private val attempted = linkedSetOf<String>()
    private val failed = linkedSetOf<String>()
    private val firstPage = hashSetOf<String>()
    private var cached = false

    fun open(channelIds: List<String>) {
        val next = channelIds.distinct()
        if (next == ids && mutable.value.loaded) {
            if (!mutable.value.loading && !CachePolicy.fresh(lastRefresh, System.currentTimeMillis())) refresh()
            return
        }
        if (next == ids && mutable.value.loading) return
        job?.cancel()
        ids = next
        rows.clear(); tokens.clear(); attempted.clear(); failed.clear(); firstPage.clear()
        cached = false
        mutable.value = SubscriptionFeedState(channelIds = ids)
        if (ids.isEmpty()) { publish(false); return }
        start(reset = true, restore = true, force = false)
    }

    fun refresh() = start(reset = true, restore = false, force = true)
    fun more() {
        if (!mutable.value.loading && mutable.value.hasMore) start(reset = false, restore = false, force = false)
    }

    private fun start(reset: Boolean, restore: Boolean, force: Boolean) {
        if (ids.isEmpty()) return
        job?.cancel()
        val target = ids.toList()
        if (reset) {
            tokens.clear(); attempted.clear(); failed.clear(); firstPage.clear()
        }
        publish(true)
        job = viewModelScope.launch {
            if (restore) {
                val snapshots = withContext(Dispatchers.IO) {
                    target.take(24).mapNotNull { id -> read(id)?.let { id to it } }
                }
                ensureActive()
                snapshots.forEach { (id, saved) -> rows[id] = saved.items }
                cached = snapshots.isNotEmpty()
                publish(true)
            }
            val unseen = target.filterNot { it in attempted }.take(BATCH)
            val batch = if (unseen.isNotEmpty()) unseen.map { it to null }
                else tokens.entries.take(BATCH).map { it.key to it.value }
            for ((id, continuation) in batch) {
                ensureActive()
                attempted.add(id)
                try {
                    val saved = if (continuation == null && !force) withContext(Dispatchers.IO) { read(id) } else null
                    if (saved != null && CachePolicy.fresh(saved.savedAt, System.currentTimeMillis())) {
                        rows[id] = saved.items
                        cached = true
                        // Defer requesting a continuation until the user asks for more.
                    } else {
                        val page = provider.uploads(id, continuation)
                        ensureActive()
                        rows[id] = if (continuation == null) page.items.take(50)
                            else (rows[id].orEmpty() + page.items).distinctBy { it.id }.take(100)
                        if (continuation == null) {
                            firstPage.add(id)
                            withContext(Dispatchers.IO) {
                                try { cache.write(id, page.items) }
                                catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
                            }
                        }
                        val token = page.continuation?.takeUnless { it == continuation }
                        if (token == null || rows[id].orEmpty().size >= 100) tokens.remove(id)
                        else tokens[id] = token
                        failed.remove(id)
                    }
                } catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) {
                    failed.add(id)
                    tokens.remove(id)
                    val kind = (failure as? ExtractionFailure)?.kind
                    val code = when (kind) {
                        FailureKind.NETWORK -> ErrorCode.NETWORK
                        FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                        FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                        else -> ErrorCode.EXTRACTION
                    }
                    diagnostics.report(code, Operation.CHANNEL_UPLOADS)
                    if (kind == FailureKind.RATE_LIMITED) break
                }
                ensureActive()
                publish(true)
            }
            lastRefresh = System.currentTimeMillis()
            publish(false)
        }
    }

    private fun read(id: String): FeedCache.Snapshot? = try { cache.read(id) }
        catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_READ, Operation.FEED_CACHE); null }

    private fun publish(loading: Boolean) {
        val items = SubscriptionFeedOrder.merge(rows.values)
        mutable.value = SubscriptionFeedState(ids, items, loading, attempted.size, failed.size,
            ids.any { it !in attempted } || (tokens.isNotEmpty() && items.size < SubscriptionFeedOrder.MAX_ITEMS),
            cached && rows.keys.any { it !in firstPage }, loaded = !loading)
    }

    companion object { private const val BATCH = 6 }
}
