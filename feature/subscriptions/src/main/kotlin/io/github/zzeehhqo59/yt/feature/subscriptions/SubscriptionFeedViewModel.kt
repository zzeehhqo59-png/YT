package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.cache.CachePolicy
import io.github.zzeehhqo59.yt.core.cache.FeedDiskCache
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.ChannelProvider
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SubscriptionFeedState(
    val items: List<VideoSummary> = emptyList(),
    val loading: Boolean = false,
    val scanned: Int = 0,
    val total: Int = 0,
    val failed: Int = 0,
    val cached: Boolean = false,
    val hasMore: Boolean = false,
    val channelIds: List<String> = emptyList(),
    val generation: Int = 0
)

internal fun chronological(items: List<VideoSummary>): List<VideoSummary> =
    items.sortedWith(compareByDescending<VideoSummary> { it.publishedAtMillis ?: Long.MIN_VALUE }
        .thenBy { it.id }).distinctBy { it.id }.take(300)

class SubscriptionFeedViewModel(private val provider: ChannelProvider,
                                private val disk: FeedDiskCache,
                                private val diagnostics: DiagnosticStore) : ViewModel() {
    private data class Entry(val items: List<VideoSummary>, val token: String?, val cached: Boolean)
    private val entries = linkedMapOf<String, Entry>()
    private val visited = linkedSetOf<String>()
    private val failures = linkedSetOf<String>()
    private var ids = emptyList<String>()
    private var fetchOrder = emptyList<String>()
    private var job: Job? = null
    private var lastLoad = 0L
    private var generation = 0
    private var opened = false
    private var clearing = false
    private var reopen = false
    private val diskLock = Mutex()
    private val mutable = MutableStateFlow(SubscriptionFeedState())
    val state = mutable.asStateFlow()

    fun open(channelIds: List<String>, priority: List<String> = channelIds) {
        val next = channelIds.distinct().sorted()
        fetchOrder = (priority.filter { it in next } + next).distinct()
        if (clearing) { ids = next; reopen = true; return }
        if (opened && ids == next) return
        opened = true
        generation++
        job?.cancel()
        ids = next
        entries.clear(); visited.clear(); failures.clear()
        mutable.value = SubscriptionFeedState(total = ids.size, channelIds = ids)
        load(force = false)
    }

    fun refresh(priority: List<String> = fetchOrder) {
        if (clearing) return
        fetchOrder = (priority.filter { it in ids } + ids).distinct()
        job?.cancel()
        generation++
        visited.clear(); failures.clear()
        // Keep visible entries while new first pages arrive; never carry over old tokens.
        entries.replaceAll { _, entry -> entry.copy(token = null, cached = true) }
        load(force = true)
    }

    fun more() {
        if (job?.isActive == true) return
        load(force = false)
    }

    fun retry() {
        if (job?.isActive == true) return
        visited.removeAll(failures)
        failures.clear()
        load(force = true)
    }

    private fun publish(loading: Boolean) {
        val all = chronological(entries.values.flatMap { it.items })
        // Keep only the latest 300 rows in RAM across every source.
        val keep = all.mapTo(hashSetOf()) { it.id }
        entries.replaceAll { _, entry -> entry.copy(items = entry.items.filter { it.id in keep }) }
        mutable.value = SubscriptionFeedState(all, loading, visited.size, ids.size, failures.size,
            entries.values.any { it.cached && it.items.isNotEmpty() },
            ids.any { it !in visited } || entries.any { (id, entry) ->
                id !in failures && (entry.token != null || entry.cached)
            }, ids, generation)
    }

    private fun load(force: Boolean) {
        if (clearing) return
        if (ids.isEmpty()) { publish(false); return }
        val selected = ids
        publish(true)
        job = viewModelScope.launch {
            try {
                val pending = fetchOrder.filter { it in selected && it !in visited }.take(8)
                val paging = pending.isEmpty()
                val targets = if (!paging) pending else entries.entries.filter {
                    it.key !in failures && (it.value.token != null || it.value.cached)
                }.take(4).map { it.key }
                // Show saved rows before making network calls.
                val snapshots = if (!paging) diskLock.withLock { withContext(Dispatchers.IO) {
                    targets.associateWith { id ->
                        try { disk.read(id) } catch (_: Exception) {
                            diagnostics.report(ErrorCode.CACHE_READ, Operation.FEED_CACHE); null
                        }
                    }
                } } else emptyMap()
                ensureActive()
                if (ids != selected) return@launch
                for ((id, saved) in snapshots) {
                    if (saved != null && entries[id] == null) entries[id] = Entry(saved.items, null, true)
                }
                publish(true)
                for (id in targets) {
                    ensureActive()
                    if (ids != selected) return@launch
                    val previous = entries[id]
                    val snapshot = snapshots[id]
                    if (!force && !paging && snapshot != null && CachePolicy.fresh(snapshot.savedAt, System.currentTimeMillis())) {
                        visited.add(id)
                        publish(true)
                        continue
                    }
                    val token = if (paging) previous?.token else null
                    try {
                        val page = provider.uploads(id, token)
                        ensureActive()
                        if (ids != selected) return@launch
                        val owned = page.items.map { video -> if (video.channelUrl.isNullOrBlank()) video.copy(channelUrl = "https://www.youtube.com/channel/$id") else video }
                        val rows = if (token == null) owned else previous.orEmptyItems() + owned
                        val merged = chronological(rows)
                        entries[id] = Entry(merged.take(CachePolicy.MAX_ITEMS),
                            page.continuation?.takeUnless { it == token || page.items.isEmpty() || merged.size >= CachePolicy.MAX_ITEMS }, false)
                        visited.add(id)
                        failures.remove(id)
                        if (token == null) try {
                            diskLock.withLock { withContext(Dispatchers.IO) { disk.write(id, owned) } }
                        } catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
                    } catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) {
                        ensureActive()
                        visited.add(id); failures.add(id)
                        val kind = (failure as? ExtractionFailure)?.kind
                        if (kind == FailureKind.EXPIRED_PAGE && previous != null) {
                            entries[id] = previous.copy(token = null, cached = true)
                        }
                        val code = when (kind) {
                            FailureKind.NETWORK -> ErrorCode.NETWORK
                            FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                            FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                            else -> ErrorCode.EXTRACTION
                        }
                        diagnostics.report(code, Operation.SUBSCRIPTION_FEED)
                        // Do not hammer the provider when the network or quota is unavailable.
                        if (kind == FailureKind.NETWORK || kind == FailureKind.RATE_LIMITED) break
                    }
                    publish(true)
                }
                lastLoad = System.nanoTime()
            } finally {
                if (isActive && ids == selected) publish(false)
            }
        }
    }

    suspend fun repairAvatars(rows: List<io.github.zzeehhqo59.yt.core.database.SubscriptionRow>, library: io.github.zzeehhqo59.yt.core.database.LocalLibrary) {
        for (row in rows.filter { it.avatarUrl.isNullOrBlank() }) {
            while (state.value.loading) delay(150)
            val fromFeed = entries[row.id]?.items?.firstNotNullOfOrNull { it.channelAvatarUrl?.takeIf { url -> url.isNotBlank() } }
            if (fromFeed != null) { library.fillSubscriptionAvatar(row.id, fromFeed); continue }
            try {
                val info = provider.channel("https://www.youtube.com/channel/" + row.id)
                if (info.id == row.id) info.avatarUrl?.takeIf { it.startsWith("https://") }?.let { library.fillSubscriptionAvatar(row.id, it) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                val kind = (error as? ExtractionFailure)?.kind
                if (kind == FailureKind.NETWORK || kind == FailureKind.RATE_LIMITED) break
            }
            delay(500)
        }
    }

    private fun Entry?.orEmptyItems() = this?.items.orEmpty()
    fun trimMemory() {
        // Current visible rows are retained; the disk cache is the reusable source.
        if (job?.isActive != true) entries.entries.removeAll { it.value.items.isEmpty() && it.value.token == null }
    }

    suspend fun clearCache() {
        if (clearing) return
        clearing = true
        reopen = false
        try {
            job?.cancel()
            diskLock.withLock { withContext(Dispatchers.IO) { disk.clear() } }
            entries.clear(); visited.clear(); failures.clear()
            opened = false
            mutable.value = SubscriptionFeedState(total = ids.size, channelIds = ids)
        } finally {
            clearing = false
            if (reopen) {
                opened = false
                open(ids)
            }
        }
    }
}
