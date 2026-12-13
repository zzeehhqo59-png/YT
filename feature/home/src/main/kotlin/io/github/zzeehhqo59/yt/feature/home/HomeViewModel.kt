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
    private var policy: Pair<Boolean, Long>? = null
    private val feed = FeedController(viewModelScope, diagnostics, Operation.HOME_FEED, disk,
        persist = { !it.startsWith(PERSONAL) }) { key, token ->
        val preferences = recommendations.state.value ?: RecommendationSettings(enabled = false)
        if (key.startsWith(PERSONAL)) {
            val thai = key.endsWith(":th")
            engine.home(BrowseTopic.DISCOVER.query(thai), BrowseTopic.TRAVEL.query(thai), token,
                library.state.value, preferences)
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
    }

    fun select(topic: BrowseTopic, thai: Boolean) {
        selected = topic to thai
        open(topic, thai)
    }

    private fun open(topic: BrowseTopic, thai: Boolean) {
        val p = recommendations.state.value ?: return
        if (!library.state.value.loaded && library.state.value.error == null) return
        val key = if (topic == BrowseTopic.DISCOVER && p.enabled)
            PERSONAL + p.resetAt + if (thai) ":th" else ":en"
        else topic.query(thai)
        activeKey = key
        feed.open(key)
    }

    fun refresh() { if (activeKey == null) selected?.let { open(it.first, it.second) } else feed.refresh() }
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
