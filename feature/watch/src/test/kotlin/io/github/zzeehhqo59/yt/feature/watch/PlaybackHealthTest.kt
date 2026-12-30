package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.engine.playback.QualitySelector
import org.junit.Assert.*
import org.junit.Test

class PlaybackHealthTest {
    private val dash = PlaybackOption("dash", null, SourceKind.DASH, "dash")
    private val muxed = PlaybackOption("both", 720, SourceKind.PROGRESSIVE, "both")
    private fun fixed(h: Int) = PlaybackOption(h.toString(), h, SourceKind.MERGED, "v", "a")
    private val sources = listOf(muxed, fixed(720), fixed(480), fixed(360), fixed(240), dash)

    @Test fun originalAudioKeepsManifestButExplicitTrackStaysSeparate() {
        val auto = QualitySelector.forAudio(sources, separate = true, manual = false)
        assertSame(dash, QualitySelector.choose(auto))
        assertFalse(muxed in auto)
        val manual = QualitySelector.forAudio(sources, separate = true, manual = true)
        assertTrue(manual.all { it.kind == SourceKind.MERGED })
        assertEquals(720, QualitySelector.choose(manual)?.height)
        assertEquals(480, QualitySelector.choose(auto, 480)?.height)
        assertEquals(sources, QualitySelector.forAudio(sources, separate = false, manual = false))
    }

    @Test fun startupSeekAndDuplicateCallbacksAreNotStalls() {
        val state = PlaybackHealth()
        assertNull(state.beginWait(0))
        state.playing()
        assertEquals(4_000L, state.beginWait(1_000))
        assertNull(state.beginWait(1_100))
        assertEquals(800L, state.finishWait(1_800))
        assertNull(state.finishWait(2_000))
        assertEquals(1_500L, state.beginWait(2_100))
        state.resetSource()
        assertNull(state.beginWait(3_000))
        state.playing()
        assertEquals(4_000L, state.beginWait(3_500))
    }

    @Test fun briefOrOldStallsDoNotLowerTheNextWaitThreshold() {
        val state = PlaybackHealth()
        state.playing()
        state.beginWait(0)
        state.finishWait(100)
        assertEquals(4_000L, state.beginWait(300))
        state.finishWait(2_000)
        assertEquals(4_000L, state.beginWait(48_000))
    }

    @Test fun onlyLowerStarvingAutoWithinSameSourceKindAndNeverLoop() {
        val state = PlaybackHealth()
        state.playing()
        assertNull(state.lower(2_000, true, fixed(720), sources))
        state.beginWait(2_000)
        assertNull(state.lower(6_000, true, dash, sources))
        assertNull(state.lower(6_000, false, fixed(720), sources))
        assertNull(state.lower(6_000, true, fixed(240), sources))
        assertNull(state.lower(6_000, true, muxed, sources))
        assertEquals(480, state.lower(6_000, true, fixed(720), sources)?.height)
        state.switched(6_000)
        state.playing()
        state.beginWait(10_000)
        assertNull(state.lower(14_000, true, fixed(480), sources))
        assertEquals(360, state.lower(26_000, true, fixed(480), sources)?.height)
        state.switched(26_000)
        state.playing()
        state.beginWait(60_000)
        assertNull(state.lower(64_000, true, fixed(360), sources))
    }

    @Test fun prefetchReservesPlaybackTimeAtCurrentSpeedOrWaitsForTheEnd() {
        assertFalse(PlaybackHealth.canPrefetch(3_999, 15_000, 1f, true))
        assertTrue(PlaybackHealth.canPrefetch(4_000, 15_000, 1f, true))
        assertFalse(PlaybackHealth.canPrefetch(10_000, 30_000, 2f, false))
        assertTrue(PlaybackHealth.canPrefetch(20_000, 30_000, 2f, false))
        assertTrue(PlaybackHealth.canPrefetch(1_500, 1_500, 2f, false))
        assertFalse(PlaybackHealth.canPrefetch(0, -1L, 1f, false))
    }
}
