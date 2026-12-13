package io.github.zzeehhqo59.yt.core.model

data class ChannelPlaylist(val id: String, val title: String, val url: String,
                           val thumbnailUrl: String?, val videoCount: Long?)
data class ChannelPlaylistPage(val items: List<ChannelPlaylist>, val continuation: String?)
