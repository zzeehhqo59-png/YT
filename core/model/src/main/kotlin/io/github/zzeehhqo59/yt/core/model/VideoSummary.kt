package io.github.zzeehhqo59.yt.core.model

/** Stable YT-owned models, independent of any extraction library. */
data class VideoSummary(
    val id: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long?
)

data class VideoPage(val items: List<VideoSummary>, val continuation: String?)
