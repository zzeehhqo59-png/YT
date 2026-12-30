package io.github.zzeehhqo59.yt.engine.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.PlaybackCaption
import io.github.zzeehhqo59.yt.core.model.VideoSummary

/** Main-thread owner of one player. A view never owns a decoder or stream URL. */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackController(context: Context) {
    private val appContext = context.applicationContext
    private val sources = MediaSourceFactory(context)
    suspend fun warmShort(option: PlaybackOption) = ShortStartupCache.warm(appContext, option)
    private val exo = ExoPlayer.Builder(appContext,
        androidx.media3.exoplayer.DefaultRenderersFactory(appContext).setEnableDecoderFallback(true)
    ).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        setHandleAudioBecomingNoisy(true)
        setWakeMode(C.WAKE_MODE_NETWORK)
    }
    val player: Player get() = exo
    val position: Long get() = exo.currentPosition.coerceAtLeast(0)
    val seekable: Boolean get() = exo.isCurrentMediaItemSeekable

    fun prepare(option: PlaybackOption, positionMs: Long, play: Boolean, speed: Float,
                preferredHeight: Int? = null, caption: PlaybackCaption? = null, preferredAudioLanguage: String? = null, preferredCaptionLanguage: String? = null,
                captionsEnabled: Boolean = caption != null || preferredCaptionLanguage != null,
                summary: VideoSummary? = null, videoEnabled: Boolean = true, shortCache: Boolean = false, adaptiveCap: Boolean = false) {
        // Reset any previous video cap before preparing the next stream.
        val height = if (QualitySelector.adaptive(option)) preferredHeight else null
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !videoEnabled)
            .setMaxVideoSize(Int.MAX_VALUE, height ?: Int.MAX_VALUE)
            .setForceHighestSupportedBitrate(height != null && !adaptiveCap)
            .setForceLowestBitrate(false)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
            .setPreferredTextLanguage(caption?.language ?: preferredCaptionLanguage)
            .build()
        exo.setMediaSource(sources.create(option, caption, summary, shortCache), if (positionMs > 0) positionMs else C.TIME_UNSET)
        exo.setPlaybackSpeed(speed)
        exo.playWhenReady = play
        exo.prepare()
    }

    fun setVideoEnabled(enabled: Boolean) {
        if ((C.TRACK_TYPE_VIDEO in exo.trackSelectionParameters.disabledTrackTypes) == !enabled) return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled).build()
    }
    fun updateAdaptiveCap(height: Int?, fixed: Boolean = false) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, height ?: Int.MAX_VALUE)
            .setForceHighestSupportedBitrate(fixed && height != null).build()
    }
    fun addAnalyticsListener(listener: androidx.media3.exoplayer.analytics.AnalyticsListener) {
        exo.addAnalyticsListener(listener)
    }
    fun removeAnalyticsListener(listener: androidx.media3.exoplayer.analytics.AnalyticsListener) {
        exo.removeAnalyticsListener(listener)
    }
    fun pause() { exo.pause() }
    fun stop() { exo.stop(); exo.clearMediaItems() }
    fun setSpeed(speed: Float) { exo.setPlaybackSpeed(speed) }
    fun release() { exo.release() }

    companion object {
        fun httpStatus(error: Throwable): Int? = generateSequence(error) { it.cause }.take(12)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
    }
}
