package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.PlaybackPlan
import io.github.zzeehhqo59.yt.core.model.PlaybackAudioTrack
import io.github.zzeehhqo59.yt.core.model.PlaybackCaption
import io.github.zzeehhqo59.yt.core.model.VideoDescription
import org.schabi.newpipe.extractor.stream.Description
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

    private fun audio(streams: List<AudioStream>): List<AudioStream> =
        streams.filter { direct(it) != null && it.format in setOf(MediaFormat.M4A, MediaFormat.WEBMA, MediaFormat.WEBMA_OPUS) }
            .sortedWith(compareByDescending<AudioStream> { it.audioTrackType == AudioTrackType.ORIGINAL }
                .thenByDescending { it.audioTrackType == null }
                .thenByDescending { it.format == MediaFormat.M4A }
                .thenByDescending { it.averageBitrate })
            

    fun plan(info: StreamInfo, video: VideoSummary): PlaybackPlan {
        val candidates = mutableListOf<PlaybackOption>()
        val availableAudio = audio(info.audioStreams.orEmpty())
        val audioUrl = availableAudio.firstOrNull()?.let(::direct)
        val audioTracks = availableAudio.mapNotNull { stream ->
            val lang = stream.audioLocale?.toLanguageTag()?.takeIf { it != "und" }
            val key = stream.audioTrackId?.takeIf { it.isNotBlank() } ?: lang ?: return@mapNotNull null
            val label = stream.audioTrackName?.takeIf { it.isNotBlank() }
                ?: stream.audioLocale?.let { it.getDisplayName(it) } ?: key
            PlaybackAudioTrack(key, label, lang, stream.audioTrackType == AudioTrackType.ORIGINAL, direct(stream) ?: return@mapNotNull null)
        }.distinctBy { it.id }.take(32)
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
             .thenBy { if (audioTracks.any { track -> track.original } || audioTracks.size > 1) it.kind != SourceKind.MERGED else it.kind != SourceKind.PROGRESSIVE }
            .thenByDescending { it.id.contains(":mp4:") })
            .distinctBy { it.height }
        val manifests = buildList {
            https(info.hlsUrl)?.let { add(PlaybackOption("hls", null, SourceKind.HLS, it)) }
            https(info.dashMpdUrl)?.let { add(PlaybackOption("dash", null, SourceKind.DASH, it)) }
        }
        val captions = info.subtitles.orEmpty().mapNotNull { stream ->
            val url = if (stream.isUrl) https(stream.content) else null
            val mime = when (stream.format) {
                MediaFormat.TTML -> "application/ttml+xml"
                MediaFormat.VTT -> "text/vtt"
                MediaFormat.SRT -> "application/x-subrip"
                else -> null
            }
            val lang = stream.languageTag.takeIf { it.isNotBlank() }
            if (url == null || mime == null || lang == null) return@mapNotNull null
            val label = stream.name?.takeIf { it.isNotBlank() } ?: stream.displayLanguageName
            PlaybackCaption("$lang:${stream.isAutoGenerated}:$label", label, lang, stream.isAutoGenerated, mime, url)
        }.distinctBy { it.id }.take(64)
        val description = info.description?.let { value ->
            value.content().takeIf { it.isNotBlank() }?.let { VideoDescription(it.take(65_536), value.type() == Description.Type.HTML) }
        }
        return PlaybackPlan(video, fixed + manifests, audioTracks = audioTracks, captions = captions, description = description)
    }
}
