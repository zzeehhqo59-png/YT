package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind

/** Monotonic, main-thread tracker. A wait only counts after actual playback, never on startup or seek. */
internal class PlaybackHealth {
    private var played = false
    var waitingSince: Long? = null
        private set
    private var previousWait: Long? = null
    private var lastSwitch: Long? = null
    private var switches = 0

    fun resetSource() {
        played = false
        waitingSince = null
        previousWait = null
    }

    fun playing() { played = true }

    fun beginWait(now: Long): Long? {
        if (!played || waitingSince != null) return null
        waitingSince = now
        val recent = previousWait?.let { now - it in 0..45_000L } == true
        return if (recent) 1_500L else 4_000L
    }

    fun finishWait(now: Long): Long? {
        val start = waitingSince ?: return null
        waitingSince = null
        val duration = (now - start).coerceAtLeast(0)
        if (duration >= 500L) previousWait = now
        return duration
    }

    /** Only switch a starving, seekable, fixed Auto source. Never replace the chosen audio. */
    fun lower(now: Long, automatic: Boolean, current: PlaybackOption, options: List<PlaybackOption>): PlaybackOption? {
        if (!automatic || waitingSince == null || switches >= 2 ||
            lastSwitch?.let { now - it < 20_000L } == true) return null
        if (current.kind != SourceKind.MERGED && current.kind != SourceKind.PROGRESSIVE) return null
        val height = current.height ?: return null
        return options.filter { it.kind == current.kind && (it.height ?: 0) in 1 until height }
            .maxByOrNull { requireNotNull(it.height) }
    }

    fun switched(now: Long) {
        lastSwitch = now
        switches++
        resetSource()
    }

    companion object {
        fun canPrefetch(bufferMs: Long, remainingMs: Long, speed: Float, shorts: Boolean): Boolean {
            val reserve = ((if (shorts) 4_000 else 10_000) * speed.coerceAtLeast(1f)).toLong()
            return bufferMs >= reserve || (remainingMs > 0 && bufferMs >= remainingMs - 100 && bufferMs > 0)
        }
    }
}
