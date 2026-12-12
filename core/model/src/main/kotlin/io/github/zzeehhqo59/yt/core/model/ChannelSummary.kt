package io.github.zzeehhqo59.yt.core.model

data class ChannelSummary(
    val id: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long?,
    val description: String?,
    val hasVideos: Boolean
)
