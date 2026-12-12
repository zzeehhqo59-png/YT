package io.github.zzeehhqo59.yt.engine.playback

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import org.junit.Assert.*
import org.junit.Test

class QualitySelectorTest {
    private fun p(h: Int) = PlaybackOption("p:$h", h, SourceKind.PROGRESSIVE, "https://example.com/$h")
    private val options = listOf(p(1080), p(360), p(720), p(480))
    @Test fun defaultsTo720() { assertEquals(720, QualitySelector.choose(options)?.height) }
    @Test fun retainsChoice() { assertEquals("p:1080", QualitySelector.choose(options, "p:1080")?.id) }
    @Test fun nearestLowerAfterRefresh() { assertEquals(480, QualitySelector.choose(listOf(p(480), p(1080)), "old", 720)?.height) }
    @Test fun fallbackToManifestOrNothing() {
        val hls = PlaybackOption("hls", null, SourceKind.HLS, "https://example.com/master")
        assertSame(hls, QualitySelector.choose(listOf(hls)))
        assertNull(QualitySelector.choose(emptyList()))
    }
}
