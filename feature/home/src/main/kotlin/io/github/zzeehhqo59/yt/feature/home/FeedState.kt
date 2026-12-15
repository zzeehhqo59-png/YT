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
    fun append(page: io.github.zzeehhqo59.yt.core.model.VideoPage): FeedState {
        val known = items.mapTo(hashSetOf()) { it.id }
        val added = page.items.filter { known.add(it.id) }
        val merged = (items + added).take(300)
        return copy(items = merged,
            next = page.continuation?.takeUnless { it == next || merged.size >= 300 },
            autoLoadAllowed = added.isNotEmpty(),
            loading = false, loadingMore = false, loaded = true, error = null, fromDisk = false)
    }
}
