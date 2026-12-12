package io.github.zzeehhqo59.yt.engine.playback

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import org.junit.Assert.*
import org.junit.Test

class QualitySelectorTest {
    private fun p(h: Int, id: String = "p:$h") = PlaybackOption(id, h, SourceKind.PROGRESSIVE, "https://example.com/$h")
    private val options = listOf(p(1080), p(360), p(720), p(480))
    private val hls = PlaybackOption("hls", null, SourceKind.HLS, "https://example.com/master")
    private val dash = PlaybackOption("dash", null, SourceKind.DASH, "https://example.com/manifest")
    @Test fun autoPrefersAdaptive() { assertSame(dash, QualitySelector.choose(options + hls + dash)) }
    @Test fun autoUsesHlsIfNoDash() { assertSame(hls, QualitySelector.choose(options + hls)) }
    @Test fun autoFixedFallback() {
        assertEquals(720, QualitySelector.choose(options)?.height)
        assertEquals(720, QualitySelector.choose(options + dash, allowAdaptive = false)?.height)
    }
    @Test fun manualHeightAcrossDifferentStreams() {
        assertEquals("other", QualitySelector.choose(listOf(p(480, "other"), p(720), hls), 480)?.id)
    }
    @Test fun unavailableHeightFallsBackWithoutChangingPreference() {
        val preferred = 480
        assertEquals(360, QualitySelector.choose(listOf(p(360), p(720)), preferred)?.height)
        assertEquals(720, QualitySelector.choose(listOf(p(720), p(1080)), preferred)?.height)
        assertEquals(480, QualitySelector.choose(options, preferred)?.height)
    }
    @Test fun manifestCanSupplyMissingManualHeight() {
        assertSame(dash, QualitySelector.choose(listOf(p(360), p(720), dash), 480))
        assertEquals(360, QualitySelector.choose(listOf(p(360), p(720), dash), 480, allowAdaptive = false)?.height)
    }
    @Test fun manifestOnlyAndEmpty() {
        assertSame(hls, QualitySelector.choose(listOf(hls), 480))
        assertNull(QualitySelector.choose(listOf(hls), allowAdaptive = false))
        assertNull(QualitySelector.choose(emptyList()))
    }
}
