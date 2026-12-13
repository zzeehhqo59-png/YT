package io.github.zzeehhqo59.yt.core.model

data class ChannelSummary(
    val id: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val subscriberCount: Long?,
    val description: String?,
    val hasVideos: Boolean,
    val handle: String? = null,
    val verified: Boolean? = null,
    val canonicalUrl: String? = null,
    val availableTabs: Set<String> = if (hasVideos) setOf("videos") else emptySet()
)
