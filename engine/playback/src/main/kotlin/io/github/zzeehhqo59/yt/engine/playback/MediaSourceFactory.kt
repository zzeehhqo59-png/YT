package io.github.zzeehhqo59.yt.engine.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.PlaybackCaption
import android.net.Uri
import io.github.zzeehhqo59.yt.core.model.SourceKind

@androidx.annotation.OptIn(UnstableApi::class)
internal class MediaSourceFactory(context: Context) {
    private val http = DefaultHttpDataSource.Factory()
        .setUserAgent("YT/0.3 Android")
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setAllowCrossProtocolRedirects(false)
    private val data = DefaultDataSource.Factory(context.applicationContext, http)
    private val progressive = ProgressiveMediaSource.Factory(data)
    private val adaptive = DefaultMediaSourceFactory(data)

    fun create(option: PlaybackOption, caption: PlaybackCaption? = null, summary: VideoSummary? = null, shortCache: Boolean = false): MediaSource {
        fun item(url: String, mime: String? = null): MediaItem =
            MediaItem.Builder().setUri(url).apply {
                summary?.let { video ->
                    setMediaId(video.id)
                    setMediaMetadata(MediaMetadata.Builder().setTitle(video.title).setArtist(video.channelName)
                        .setArtworkUri(video.thumbnailUrl?.let(Uri::parse)).build())
                }
                if (mime != null) setMimeType(mime)
                if (caption != null) setSubtitleConfigurations(listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(caption.url))
                        .setMimeType(caption.mimeType).setLanguage(caption.language).setLabel(caption.label)
                        .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT).build()
                ))
            }.build()
        val warmed = if (shortCache && option.kind in setOf(SourceKind.PROGRESSIVE, SourceKind.MERGED))
            ShortStartupCache.reader(data) else null
        val direct = warmed?.let { ProgressiveMediaSource.Factory(it) } ?: progressive
        val withSubtitles = warmed?.let { DefaultMediaSourceFactory(it) } ?: adaptive
        fun video(url: String): MediaSource = if (caption == null)
            direct.createMediaSource(item(url)) else withSubtitles.createMediaSource(item(url))
        return when (option.kind) {
            SourceKind.PROGRESSIVE -> video(option.videoUrl)
            SourceKind.MERGED -> MergingMediaSource(
                video(option.videoUrl),
                direct.createMediaSource(MediaItem.fromUri(requireNotNull(option.audioUrl)))
            )
            SourceKind.HLS, SourceKind.DASH -> adaptive.createMediaSource(item(option.videoUrl,
                if (option.kind == SourceKind.HLS) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD))
        }
    }
}
