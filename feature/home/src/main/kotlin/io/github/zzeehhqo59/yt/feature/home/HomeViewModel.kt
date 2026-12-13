package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class FeedCacheClearState { IDLE, CLEARING, CLEARED, FAILED }

class HomeViewModel(extractor: VideoExtractor, private val diagnostics: DiagnosticStore,
                    disk: HomeFeedCache) : ViewModel() {
    private val feed = FeedController(viewModelScope, diagnostics, Operation.HOME_FEED, disk) { query, token ->
        extractor.search(query, token)
    }
    private val mutableClear = MutableStateFlow(FeedCacheClearState.IDLE)
    val cacheClear = mutableClear.asStateFlow()
    val state = feed.state
    fun select(topic: BrowseTopic, thai: Boolean) = feed.open(topic.query(thai))
    fun refresh() = feed.refresh()
    fun more() = feed.more()
    fun retry() = feed.retry()

    fun trimMemory() = feed.trimMemory()

    suspend fun clearCacheAndAwait() = feed.clearStored()

    fun clearCache() {
        if (mutableClear.value == FeedCacheClearState.CLEARING) return
        mutableClear.value = FeedCacheClearState.CLEARING
        viewModelScope.launch {
            try {
                feed.clearStored()
                mutableClear.value = FeedCacheClearState.CLEARED
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE)
                mutableClear.value = FeedCacheClearState.FAILED
            }
        }
    }
}
