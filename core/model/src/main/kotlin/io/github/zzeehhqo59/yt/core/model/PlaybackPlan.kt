package io.github.zzeehhqo59.yt.core.model

enum class SourceKind { PROGRESSIVE, MERGED, HLS, DASH }

/** Ephemeral URLs are deliberately not exposed via a data-class toString or persisted. */
class PlaybackOption(
    val id: String,
    val height: Int?,
    val kind: SourceKind,
    val videoUrl: String,
    val audioUrl: String? = null
) {
    init {
        require(id.isNotBlank())
        require(height == null || height > 0)
        require((kind == SourceKind.MERGED) == (audioUrl != null))
    }
}

class PlaybackPlan(val video: VideoSummary, val options: List<PlaybackOption>, val related: List<VideoSummary> = emptyList())
