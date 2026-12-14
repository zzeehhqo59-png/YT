package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

data class FeedError(val kind: FailureKind, val code: String, val traceId: String)
data class FeedState(
    val items: List<VideoSummary> = emptyList(),
    val next: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val autoLoadAllowed: Boolean = true,
    val error: FeedError? = null,
    val fromDisk: Boolean = false,
    val feedKey: String? = null
) {
    fun append(page: io.github.zzeehhqo59.yt.core.model.VideoPage): FeedState =
        copy(items = (items + page.items).distinctBy { it.id }.take(300),
            next = page.continuation?.takeUnless { it == next || (items + page.items).distinctBy { video -> video.id }.size >= 300 },
            autoLoadAllowed = page.items.any { candidate -> items.none { it.id == candidate.id } },
            loading = false, loadingMore = false, loaded = true, error = null, fromDisk = false)
}
