package io.github.zzeehhqo59.yt.core.model

/** Stable YT-owned models, independent of any extraction library. */
data class VideoSummary(
    val id: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val viewCount: Long? = null,
    val isShort: Boolean = false,
    val publishedLabel: String? = null,
    val channelUrl: String? = null,
    val channelAvatarUrl: String? = null,
    val publishedAtMillis: Long? = null,
    val membersOnly: Boolean = false
)

data class VideoPage(val items: List<VideoSummary>, val continuation: String?)
