package io.github.zzeehhqo59.yt.feature.search

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

data class SearchError(val kind: FailureKind, val code: String, val traceId: String, val loadingMore: Boolean)
data class SearchUiState(
    val input: String = "",
    val submitted: String = "",
    val items: List<VideoSummary> = emptyList(),
    val next: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: SearchError? = null,
    val suggestions: List<String> = emptyList()
)
