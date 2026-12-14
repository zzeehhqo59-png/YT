package io.github.zzeehhqo59.yt

import org.junit.Assert.*
import org.junit.Test

class OfflineArchiveTest {
    @Test fun acceptsCompleteProgressiveMergedAndAudio() {
        assertTrue(validArchiveTracks(false, false, 100, 0, 100))
        assertTrue(validArchiveTracks(false, true, 100, 50, 150))
        assertTrue(validArchiveTracks(true, false, 0, 50, 50))
    }
    @Test fun rejectsMissingTracks() {
        assertFalse(validArchiveTracks(false, true, 100, 0, 100))
        assertFalse(validArchiveTracks(true, false, 0, 0, 0))
        assertFalse(validArchiveTracks(false, false, 0, 50, 50))
    }
    @Test fun rejectsSizeAndModeContradictions() {
        assertFalse(validArchiveTracks(false, false, 100, 50, 150))
        assertFalse(validArchiveTracks(false, true, 100, 50, 149))
        assertFalse(validArchiveTracks(true, true, 0, 50, 50))
    }
    @Test fun rejectsOversizeAndNegativeValues() {
        assertFalse(validArchiveTracks(false, false, 5L * 1024 * 1024 * 1024, 0, 5L * 1024 * 1024 * 1024))
        assertFalse(validArchiveTracks(false, true, -100, 200, 100))
    }
}
