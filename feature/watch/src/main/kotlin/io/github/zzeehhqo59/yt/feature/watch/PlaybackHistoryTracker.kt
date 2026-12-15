package io.github.zzeehhqo59.yt.feature.watch

import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore

/** Resume checkpoints are not evidence of actual watched time. */
internal class PlaybackHistoryTracker(private val library: LocalLibrary, private val player: Player,
                                      private val recommendations: RecommendationStore) {
    private var played = false
    private var lastPosition = Long.MIN_VALUE
    private var lastDuration = Long.MIN_VALUE
    private var sampleId: String? = null
    private var sampleTime = 0L
    private var samplePosition = 0L
    private var samplePlaying = false
    private var lastVisitAt = 0L
    private var visitCompleted = false

    fun reset() {
        played = false; lastPosition = Long.MIN_VALUE; lastDuration = Long.MIN_VALUE
        sampleId = null; sampleTime = 0L; samplePosition = 0L; samplePlaying = false
        lastVisitAt = 0L; visitCompleted = false
    }

    fun discontinuity() {
        // Seek/auto transition: discard the unmeasured interval, never count the jump.
        sampleTime = System.nanoTime()
        samplePosition = player.currentPosition.coerceAtLeast(0)
    }

    fun playingChanged(playing: Boolean, video: VideoSummary?) {
        if (playing) played = true
        sample(video, playing)
    }

    private fun sample(video: VideoSummary?, playing: Boolean) {
        val now = System.nanoTime()
        val position = player.currentPosition.coerceAtLeast(0)
        if (video != null && sampleId == video.id && samplePlaying && sampleTime > 0 &&
            player.isCurrentMediaItemSeekable && player.duration > 0) {
            val elapsed = (now - sampleTime) / 1_000_000
            val advanced = position - samplePosition
            // Count continuous media progression only. Pauses, stalls and seeks add no evidence.
            val limit = (elapsed * player.playbackParameters.speed).toLong()
            if (elapsed in 1..10_000 && advanced in 1..(limit + 500)) {
                recommendations.recordWatch(video.id, minOf(advanced, limit, 10_000), player.duration, System.currentTimeMillis())
            }
        }
        sampleId = video?.id; sampleTime = now; samplePosition = position; samplePlaying = playing
    }

    fun save(video: VideoSummary?) {
        sample(video, player.isPlaying)
        if (!played || video == null) return
        if (player.playbackState !in setOf(Player.STATE_READY, Player.STATE_ENDED, Player.STATE_BUFFERING)) return
        val duration = player.duration.takeIf { it > 0 && player.isCurrentMediaItemSeekable } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0)
        if (position == lastPosition && duration == lastDuration) return
        lastPosition = position
        lastDuration = duration
        val completed = duration > 0 && position.toDouble() / duration >= 0.95
        val now = System.nanoTime() / 1_000_000L
        // Keep resume/history exact; reduce only repeated recommendation metadata writes.
        if (lastVisitAt == 0L || now - lastVisitAt >= 15_000L || (completed && !visitCompleted)) {
            recommendations.recordVisit(video, completed)
            lastVisitAt = now
            visitCompleted = visitCompleted || completed
        }
        library.recordPlayback(video, position, duration)
    }
}
