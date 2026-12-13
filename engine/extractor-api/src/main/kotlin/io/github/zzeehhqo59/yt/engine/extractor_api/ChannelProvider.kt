package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.core.model.VideoPage

interface ChannelProvider {
    suspend fun channel(url: String): ChannelSummary
    suspend fun uploads(channelId: String, continuation: String? = null): VideoPage
    suspend fun content(channelId: String, tab: String, continuation: String? = null): VideoPage =
        if (tab == "videos") uploads(channelId, continuation) else VideoPage(emptyList(), null)
}
