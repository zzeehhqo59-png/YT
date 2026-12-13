package io.github.zzeehhqo59.yt.feature.watch

import kotlin.math.roundToLong

/** Relative distance, not absolute touch X. The fine ratio is based on Media3's 1/3 mode.
 * Cap full-width travel at ten minutes so multi-hour videos remain controllable.
 */
internal object GestureMath {
    fun scrub(anchor: Long, duration: Long, delta: Float, width: Float): Long {
        if (duration <= 0 || width <= 0 || !delta.isFinite() || !width.isFinite()) return anchor
        val span = minOf(duration / 3.0, 600_000.0)
        return (anchor.toDouble() + delta.toDouble() / width * span).coerceIn(0.0, duration.toDouble()).roundToLong()
    }

    fun skip(position: Long, duration: Long, seconds: Int, forward: Boolean): Long {
        if (duration <= 0) return position
        val offset = seconds.coerceIn(5, 60) * 1000.0 * (if (forward) 1 else -1)
        return (position.toDouble() + offset).coerceIn(0.0, duration.toDouble()).roundToLong()
    }
}
