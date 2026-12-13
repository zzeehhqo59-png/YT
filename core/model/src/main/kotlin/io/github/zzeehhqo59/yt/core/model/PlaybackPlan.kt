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

/** Signed stream URLs are memory-only and are not part of UI state or backup data. */
class PlaybackAudioTrack(val id: String, val label: String, val language: String?, val original: Boolean, val url: String)
class PlaybackCaption(val id: String, val label: String, val language: String, val automatic: Boolean,
                      val mimeType: String, val url: String)
data class VideoDescription(val text: String, val html: Boolean)

class PlaybackPlan(val video: VideoSummary, val options: List<PlaybackOption>, val related: List<VideoSummary> = emptyList(),
                   val audioTracks: List<PlaybackAudioTrack> = emptyList(), val captions: List<PlaybackCaption> = emptyList(),
                   val description: VideoDescription? = null)
