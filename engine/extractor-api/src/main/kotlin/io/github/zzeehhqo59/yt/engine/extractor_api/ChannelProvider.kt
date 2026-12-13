package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylistPage

interface ChannelProvider {
    suspend fun channel(url: String): ChannelSummary
    suspend fun uploads(channelId: String, continuation: String? = null): VideoPage
    suspend fun playlists(channelId: String, continuation: String? = null): ChannelPlaylistPage = ChannelPlaylistPage(emptyList(), null)
    suspend fun playlistVideos(playlistUrl: String, continuation: String? = null): VideoPage = VideoPage(emptyList(), null)
    suspend fun content(channelId: String, tab: String, continuation: String? = null): VideoPage =
        if (tab == "videos") uploads(channelId, continuation) else VideoPage(emptyList(), null)
}
