package io.github.zzeehhqo59.yt.feature.watch

/** Only count a deliberate swipe after actual playback. Autoloops never create a visit. */
internal class ShortVisit(private val clock: () -> Long) {
    private var started: Long? = null
    private var playedMs = 0L
    private var observed = false
    private var failed = false

    fun playing(value: Boolean) {
        val now = clock()
        if (value) {
            observed = true
            if (started == null) started = now
        } else {
            started?.let { playedMs += (now - it).coerceAtLeast(0L) }
            started = null
        }
    }

    fun invalidate() { failed = true }

    fun finish(): Boolean? {
        playing(false)
        if (failed || !observed || playedMs <= 0) return null
        return playedMs >= 2_000
    }

    fun reset() { started = null; playedMs = 0L; observed = false; failed = false }
}
