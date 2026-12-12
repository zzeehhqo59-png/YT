package io.github.zzeehhqo59.yt.core.database

object ResumePolicy {
    fun completed(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && positionMs >= durationMs - durationMs / 20

    fun resume(positionMs: Long, durationMs: Long, wasCompleted: Boolean): Long =
        if (wasCompleted || durationMs <= 0 || positionMs < 5_000 || completed(positionMs, durationMs)) 0L
        else positionMs.coerceIn(0L, durationMs)
}
