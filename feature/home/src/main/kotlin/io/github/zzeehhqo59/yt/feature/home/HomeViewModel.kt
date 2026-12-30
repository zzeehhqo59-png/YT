package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import io.github.zzeehhqo59.yt.engine.recommendation.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class FeedCacheClearState { IDLE, CLEARING, CLEARED, FAILED }

class HomeViewModel(extractor: VideoExtractor, private val diagnostics: DiagnosticStore,
                    disk: HomeFeedCache, private val library: LocalLibrary,
                    private val recommendations: RecommendationStore) : ViewModel() {
    private val engine = RecommendationEngine(extractor, diagnostics)
    private var selected: Pair<BrowseTopic, Boolean>? = null
    private var activeKey: String? = null
    private var policy: List<Any>? = null
    private var exploreQuery: String? = null
    private var exploreTurn = (System.currentTimeMillis() / 60_000L % 8).toInt()
    private val feed = FeedController(viewModelScope, diagnostics, Operation.HOME_FEED, disk,
        freshOnly = true) { key, token ->
        val prefs = recommendations.state.value ?: RecommendationSettings(enabled = false)
        val topic = BrowseTopic.valueOf(key.substringBefore(':'))
        val thai = key.endsWith(":th")
        if (topic == BrowseTopic.HOME) engine.personalizedHome(token, library.state.value, prefs)
        else if (topic == BrowseTopic.DISCOVER) {
            val choices = if (thai) listOf("คลิปใหม่วันนี้", "เทคโนโลยี วิทยาศาสตร์", "เที่ยวไทย อาหาร", "เกม ดนตรี", "สารคดี เรื่องน่ารู้", "ข่าวบันเทิง", "สัตว์ ธรรมชาติ", "งานอดิเรก ไลฟ์สไตล์")
                else listOf("new videos today", "science technology", "travel food", "gaming music", "documentary discoveries", "entertainment", "animals nature", "hobbies lifestyle")
            val query = if (token == null) choices[Math.floorMod(exploreTurn++, choices.size)].also { exploreQuery = it }
                else requireNotNull(exploreQuery)
            extractor.search(query, token)
        } else extractor.search(topic.query(thai), token)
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
            // Purge old legacy feed snapshots; never read or write them in fresh-only mode.
            try { feed.clearStored() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
        }
        viewModelScope.launch {
            combine(recommendations.state.map { it?.let { p -> listOf(p.enabled, p.resetAt, p.refreshAt, p.shortTermResetAt) } }.distinctUntilChanged(),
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

    }

    fun select(topic: BrowseTopic, thai: Boolean) {
        selected = topic to thai
        open(topic, thai)
    }

    private fun open(topic: BrowseTopic, thai: Boolean) {
        val p = recommendations.state.value ?: return
        if (!library.state.value.loaded && library.state.value.error == null) return
        val effective = if (topic.name in p.hiddenFeedTopics) BrowseTopic.HOME else topic
        val key = effective.name + if (thai) ":th" else ":en"
        activeKey = key
        feed.open(key)
    }

    fun refresh() {
        val before = activeKey
        selected?.let { open(it.first, it.second) }
        if (before != null && before == activeKey) feed.refresh()
    }
    fun deactivate() {
        selected = null
        // Keep just the visible feed and its cursor in this VM, never a cold-start snapshot.
        if (!feed.suspendVisiblePage()) {
            activeKey = null
            exploreQuery = null
        }
    }
    fun more() = feed.more()
    fun retry() = feed.retry()
    fun trimMemory() {
        if (selected == null) {
            feed.clear()
            activeKey = null
            exploreQuery = null
        }
        feed.trimMemory()
    }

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

}
