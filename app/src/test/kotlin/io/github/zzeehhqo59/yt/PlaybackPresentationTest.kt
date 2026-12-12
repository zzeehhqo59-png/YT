package io.github.zzeehhqo59.yt

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackPresentationTest {
    @Test fun backFromFullscreenReturnsToWatchThenMini() {
        assertEquals(PlaybackPresentation.WATCH, PlaybackPresentation.FULLSCREEN.back())
        assertEquals(PlaybackPresentation.MINI, PlaybackPresentation.WATCH.back())
        assertEquals(PlaybackPresentation.MINI, PlaybackPresentation.MINI.back())
    }
    @Test fun withoutSessionNeverRestoresEmptyWatchScreen() {
        PlaybackPresentation.entries.forEach {
            assertEquals(PlaybackPresentation.MINI, it.effective(null))
            assertEquals(it, it.effective("12345678901"))
        }
    }
}
