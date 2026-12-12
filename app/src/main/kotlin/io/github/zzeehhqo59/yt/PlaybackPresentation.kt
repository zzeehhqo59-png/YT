package io.github.zzeehhqo59.yt

/** UI state only. Changing this never prepares or releases a stream. */
internal enum class PlaybackPresentation {
    MINI, WATCH, FULLSCREEN;

    fun back(): PlaybackPresentation = when (this) {
        FULLSCREEN -> WATCH
        WATCH -> MINI
        MINI -> MINI
    }

    fun effective(activeId: String?): PlaybackPresentation = if (activeId == null) MINI else this
}
