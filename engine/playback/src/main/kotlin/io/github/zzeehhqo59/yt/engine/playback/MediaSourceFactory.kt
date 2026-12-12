package io.github.zzeehhqo59.yt.engine.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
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

    fun create(option: PlaybackOption): MediaSource = when (option.kind) {
        SourceKind.PROGRESSIVE -> progressive.createMediaSource(MediaItem.fromUri(option.videoUrl))
        SourceKind.MERGED -> MergingMediaSource(
            progressive.createMediaSource(MediaItem.fromUri(option.videoUrl)),
            progressive.createMediaSource(MediaItem.fromUri(requireNotNull(option.audioUrl)))
        )
        SourceKind.HLS, SourceKind.DASH -> adaptive.createMediaSource(
            MediaItem.Builder().setUri(option.videoUrl)
                .setMimeType(if (option.kind == SourceKind.HLS) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD)
                .build()
        )
    }
}
