package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.PlaybackAudioTrack
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind

internal object PlaybackPolicy {
    fun mayPlay(foreground: Boolean, pip: Boolean, background: Boolean, shorts: Boolean): Boolean =
        foreground || (!shorts && (pip || background))

    fun videoEnabled(foreground: Boolean, pip: Boolean, audioOnly: Boolean): Boolean =
        !audioOnly && (foreground || pip)

    fun audioAvailable(options: List<PlaybackOption>, tracks: List<PlaybackAudioTrack>): Boolean =
        tracks.isNotEmpty() || options.any { it.kind == SourceKind.MERGED }

    fun audioSource(option: PlaybackOption, options: List<PlaybackOption>, tracks: List<PlaybackAudioTrack>,
                    selectedId: String?): PlaybackOption? {
        if (option.id == "offline-audio" && option.kind == SourceKind.PROGRESSIVE && option.videoUrl.startsWith("file:"))
            return option
        val url = tracks.firstOrNull { it.id == selectedId }?.url
            ?: tracks.firstOrNull { it.original }?.url
            ?: tracks.firstOrNull()?.url
            ?: option.audioUrl ?: options.firstNotNullOfOrNull { it.audioUrl } ?: return null
        return PlaybackOption(option.id, null, SourceKind.PROGRESSIVE, url)
    }
}
