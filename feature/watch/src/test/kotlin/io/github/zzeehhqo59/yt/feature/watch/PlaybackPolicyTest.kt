package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.PlaybackAudioTrack
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import org.junit.Assert.*
import org.junit.Test

class PlaybackPolicyTest {
    @Test fun backgroundAndPipNeverResumeShortsOutsideForeground() {
        assertTrue(PlaybackPolicy.mayPlay(true, false, false, true))
        assertTrue(PlaybackPolicy.mayPlay(false, false, true, false))
        assertTrue(PlaybackPolicy.mayPlay(false, true, false, false))
        assertFalse(PlaybackPolicy.mayPlay(false, false, false, false))
        assertFalse(PlaybackPolicy.mayPlay(false, true, true, true))
    }
    @Test fun videoTrackOnlyNeededForVisibleNonAudioPlayback() {
        assertTrue(PlaybackPolicy.videoEnabled(true, false, false))
        assertTrue(PlaybackPolicy.videoEnabled(false, true, false))
        assertFalse(PlaybackPolicy.videoEnabled(false, false, false))
        assertFalse(PlaybackPolicy.videoEnabled(true, true, true))
    }
    @Test fun audioOnlyUsesOriginalOrExplicitTrackAndNeverMuxedVideo() {
        val source = PlaybackOption("video", 720, SourceKind.PROGRESSIVE, "https://example.test/video")
        val dubbed = PlaybackAudioTrack("dub", "Dub", "en", false, "https://example.test/dub")
        val original = PlaybackAudioTrack("orig", "Original", "th", true, "https://example.test/orig")
        val tracks = listOf(dubbed, original)
        assertEquals(original.url, PlaybackPolicy.audioSource(source, listOf(source), tracks, null)?.videoUrl)
        assertEquals(dubbed.url, PlaybackPolicy.audioSource(source, listOf(source), tracks, "dub")?.videoUrl)
        assertNull(PlaybackPolicy.audioSource(source, listOf(source), emptyList(), null))
        val merged = PlaybackOption("merged", 1080, SourceKind.MERGED, source.videoUrl, original.url)
        assertEquals(original.url, PlaybackPolicy.audioSource(source, listOf(merged, source), emptyList(), null)?.videoUrl)
        val offline = PlaybackOption("offline-audio", null, SourceKind.PROGRESSIVE, "file:///audio.media")
        assertSame(offline, PlaybackPolicy.audioSource(offline, listOf(offline), emptyList(), null))
    }
}
