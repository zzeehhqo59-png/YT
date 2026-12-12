package io.github.zzeehhqo59.yt.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor

class HomeViewModel(extractor: VideoExtractor, diagnostics: DiagnosticStore) : ViewModel() {
    private val feed = FeedController(viewModelScope, diagnostics, Operation.HOME_FEED) { query, token ->
        extractor.search(query, token)
    }
    val state = feed.state
    fun select(topic: BrowseTopic, thai: Boolean) = feed.open(topic.query(thai))
    fun refresh() = feed.refresh()
    fun more() = feed.more()
    fun retry() = feed.retry()
}
