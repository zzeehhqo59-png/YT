package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import io.github.zzeehhqo59.yt.engine.recommendation.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class FeedCacheClearState { IDLE, CLEARING, CLEARED, FAILED }

class HomeViewModel(extractor: VideoExtractor, private val diagnostics: DiagnosticStore,
                    disk: HomeFeedCache, private val library: LocalLibrary,
                    private val recommendations: RecommendationStore) : ViewModel() {
    private val engine = RecommendationEngine(extractor, diagnostics)
    private var selected: Pair<BrowseTopic, Boolean>? = null
    private var activeKey: String? = null
    private var policy: Pair<Boolean, Long>? = null
    private val discoveryQueries = mutableMapOf<String, String>()
    private var turn = (System.currentTimeMillis() / 60_000L % 8).toInt()
    private var signalsDirty = false
    private val feed = FeedController(viewModelScope, diagnostics, Operation.HOME_FEED, disk,
        persist = { !it.startsWith(PERSONAL) },
        diskReadKey = { key -> if (key.startsWith(PERSONAL)) BrowseTopic.DISCOVER.query(key.endsWith(":th")) else key }) { key, token ->
        val preferences = recommendations.state.value ?: RecommendationSettings(enabled = false)
        if (key.startsWith(PERSONAL)) {
            val thai = key.endsWith(":th")
            val choices = if (thai) listOf("คลิปใหม่วันนี้", "เทคโนโลยี วิทยาศาสตร์", "เที่ยวไทย อาหาร", "เกม ดนตรี", "สารคดี เรื่องน่ารู้", "ข่าวบันเทิง", "สัตว์ ธรรมชาติ", "งานอดิเรก ไลฟ์สไตล์")
                else listOf("new videos today", "science technology", "travel food", "gaming music", "documentary discoveries", "entertainment", "animals nature", "hobbies lifestyle")
            val query = if (token == null) choices[Math.floorMod(turn++, choices.size)].also { discoveryQueries[key] = it }
                else discoveryQueries[key] ?: BrowseTopic.DISCOVER.query(thai)
            engine.home(query, BrowseTopic.TRAVEL.query(thai), token,
                library.state.value, preferences) { publicPage ->
                // Cache only the anonymous discovery snapshot, never the personalized ordering.
                try {
                    withContext(Dispatchers.IO) {
                        synchronized(disk) {
                            ensureActive()
                            disk.write(BrowseTopic.DISCOVER.query(thai), publicPage.items)
                        }
                    }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
            }
        } else extractor.search(key, token)
    }
    private val mutableClear = MutableStateFlow(FeedCacheClearState.IDLE)
    val cacheClear = mutableClear.asStateFlow()
    val state = combine(feed.state, recommendations.state) { raw, settings ->
        if (settings == null) FeedState(loading = true)
        else raw.copy(items = raw.items.filter(settings::allows))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FeedState(loading = true))
    val personalized = recommendations.state.map { it?.enabled == true }.stateIn(viewModelScope,
        SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch {
            combine(recommendations.state.map { it?.let { p -> p.enabled to p.resetAt } }.distinctUntilChanged(),
                library.state.map { it.loaded || it.error != null }.distinctUntilChanged()) { p, ready -> p to ready }
                .collect { (next, ready) ->
                    if (next == null || !ready) return@collect
                    if (policy != null && policy != next) {
                        feed.clear()
                        feed.trimMemory()
                        activeKey = null
                    }
                    policy = next
                    selected?.let { (topic, thai) -> open(topic, thai) }
                }
        }
        viewModelScope.launch {
            library.state.filter { it.loaded }.map { snapshot ->
                listOf(snapshot.history.take(20).map { it.video.id }, snapshot.saved.take(20).map { it.video.id to it.kind },
                    snapshot.subscriptions.map { it.id }, snapshot.searches.take(10).map { it.query })
            }.distinctUntilChanged().drop(1).collect { signalsDirty = true }
        }
    }

    fun select(topic: BrowseTopic, thai: Boolean) {
        val same = selected == (topic to thai)
        val before = activeKey
        selected = topic to thai
        open(topic, thai)
        // Update on return to Home, never reset the scrolling list on every history checkpoint.
        if (topic == BrowseTopic.DISCOVER && signalsDirty && same && before == activeKey) {
            signalsDirty = false
            feed.refreshIfIdle()
        }
    }

    private fun open(topic: BrowseTopic, thai: Boolean) {
        val p = recommendations.state.value ?: return
        if (!library.state.value.loaded && library.state.value.error == null) return
        val key = if (topic == BrowseTopic.DISCOVER)
            PERSONAL + p.resetAt + ":" + p.enabled + if (thai) ":th" else ":en"
        else topic.query(thai)
        activeKey = key
        feed.open(key)
    }

    private fun hasLibrarySignals(snapshot: LibrarySnapshot, cutoff: Long): Boolean = snapshot.loaded && (
        snapshot.history.any { it.watchedAt > cutoff } || snapshot.saved.any { it.savedAt > cutoff } ||
            snapshot.subscriptions.any { it.subscribedAt > cutoff } || snapshot.searches.any { it.searchedAt > cutoff } ||
            snapshot.playlists.any { p -> p.videos.any { it.addedAt > cutoff } })

    fun refresh() {
        signalsDirty = false
        val before = activeKey
        selected?.let { open(it.first, it.second) }
        if (before != null && before == activeKey) feed.refresh()
    }
    fun more() = feed.more()
    fun retry() = feed.retry()
    fun trimMemory() = feed.trimMemory()

    suspend fun clearCacheAndAwait() {
        feed.clearStored()
        activeKey = null
    }

    fun clearCache() {
        if (mutableClear.value == FeedCacheClearState.CLEARING) return
        mutableClear.value = FeedCacheClearState.CLEARING
        viewModelScope.launch {
            try {
                clearCacheAndAwait()
                mutableClear.value = FeedCacheClearState.CLEARED
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE)
                mutableClear.value = FeedCacheClearState.FAILED
            }
        }
    }

    companion object { private const val PERSONAL = "yt-personal:" }
}
