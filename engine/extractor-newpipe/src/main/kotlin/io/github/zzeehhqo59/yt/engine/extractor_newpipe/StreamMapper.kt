package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.PlaybackPlan
import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.net.URI

internal object StreamMapper {
    private fun https(value: String?): String? = value?.takeIf {
        runCatching {
            val uri = URI(it)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
        }.getOrDefault(false)
    }
    private fun direct(stream: Stream): String? =
        if (stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP) https(stream.content) else null

    private fun height(stream: VideoStream): Int? =
        Regex("""^(\d{2,4})p(?:\d+)?$""").matchEntire(stream.resolution.orEmpty())
            ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

    private fun audio(streams: List<AudioStream>): String? =
        streams.filter { direct(it) != null && it.format in setOf(MediaFormat.M4A, MediaFormat.WEBMA, MediaFormat.WEBMA_OPUS) }
            .sortedWith(compareByDescending<AudioStream> { it.audioTrackType == AudioTrackType.ORIGINAL }
                .thenByDescending { it.audioTrackType == null }
                .thenByDescending { it.format == MediaFormat.M4A }
                .thenByDescending { it.averageBitrate })
            .firstOrNull()?.let(::direct)

    fun plan(info: StreamInfo, video: VideoSummary): PlaybackPlan {
        val candidates = mutableListOf<PlaybackOption>()
        val audioUrl = audio(info.audioStreams.orEmpty())
        fun add(stream: VideoStream, separate: Boolean) {
            val url = direct(stream) ?: return
            val h = height(stream) ?: return
            if (stream.format !in setOf(MediaFormat.MPEG_4, MediaFormat.WEBM)) return
            if (separate && audioUrl == null) return
            // Prefer MP4 for device compatibility and a combined source at equal resolution.
            val codec = if (stream.format == MediaFormat.MPEG_4) "mp4" else "webm"
            candidates += PlaybackOption(
                "${if (separate) "merged" else "direct"}:$codec:$h:${stream.id}", h,
                if (separate) SourceKind.MERGED else SourceKind.PROGRESSIVE, url,
                if (separate) audioUrl else null
            )
        }
        info.videoStreams.orEmpty().filterNot { it.isVideoOnly }.forEach { add(it, false) }
        info.videoOnlyStreams.orEmpty().forEach { add(it, true) }
        val fixed = candidates.sortedWith(compareByDescending<PlaybackOption> { it.height }
            .thenByDescending { it.id.contains(":mp4:") }
            .thenBy { it.kind != SourceKind.PROGRESSIVE })
            .distinctBy { it.height }
        val manifests = buildList {
            https(info.hlsUrl)?.let { add(PlaybackOption("hls", null, SourceKind.HLS, it)) }
            https(info.dashMpdUrl)?.let { add(PlaybackOption("dash", null, SourceKind.DASH, it)) }
        }
        return PlaybackPlan(video, fixed + manifests)
    }
}
