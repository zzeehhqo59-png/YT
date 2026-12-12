package io.github.zzeehhqo59.yt.feature.watch

import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.model.VideoSummary

/** Only actual playing sessions enter history. Never persist unseekable stream positions as resume data. */
internal class PlaybackHistoryTracker(private val library: LocalLibrary, private val player: Player) {
    private var played = false
    private var lastPosition = Long.MIN_VALUE
    private var lastDuration = Long.MIN_VALUE
    fun reset() { played = false; lastPosition = Long.MIN_VALUE; lastDuration = Long.MIN_VALUE }
    fun playing() { played = true }
    fun save(video: VideoSummary?) {
        if (!played || video == null) return
        if (player.playbackState !in setOf(Player.STATE_READY, Player.STATE_ENDED, Player.STATE_BUFFERING)) return
        val duration = player.duration.takeIf { it > 0 && player.isCurrentMediaItemSeekable } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0)
        if (position == lastPosition && duration == lastDuration) return
        lastPosition = position
        lastDuration = duration
        library.recordPlayback(video, position, duration)
    }
}
