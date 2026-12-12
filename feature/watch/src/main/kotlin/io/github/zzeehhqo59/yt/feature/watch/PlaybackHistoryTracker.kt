package io.github.zzeehhqo59.yt.feature.watch

import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.model.VideoSummary

/** Only actual playing sessions enter history. Never persist unseekable stream positions as resume data. */
internal class PlaybackHistoryTracker(private val library: LocalLibrary, private val player: Player) {
    private var played = false
    fun reset() { played = false }
    fun playing() { played = true }
    fun save(video: VideoSummary?) {
        if (!played || video == null) return
        if (player.playbackState !in setOf(Player.STATE_READY, Player.STATE_ENDED, Player.STATE_BUFFERING)) return
        val duration = player.duration.takeIf { it > 0 && player.isCurrentMediaItemSeekable } ?: 0L
        library.recordPlayback(video, player.currentPosition, duration)
    }
}
