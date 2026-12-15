package io.github.zzeehhqo59.yt

import org.junit.Assert.*
import org.junit.Test

class OfflineArchiveTest {
    @Test fun checksumFieldsAreStrict() {
        assertTrue(validArchiveHash(0, ""))
        assertTrue(validArchiveHash(100, "a".repeat(64)))
        assertFalse(validArchiveHash(0, "a".repeat(64)))
        assertFalse(validArchiveHash(1, "g".repeat(64)))
        assertFalse(validArchiveHash(1, ""))
        assertFalse(validArchiveHash(-1, ""))
    }
    @Test fun recoveredArtworkAndChannelUrlsAreConstrained() {
        assertTrue(safeOfflineUrl("https://i.ytimg.com/vi/12345678901/hqdefault.jpg", false))
        assertTrue(safeOfflineUrl("https://www.youtube.com/@example", true))
        assertFalse(safeOfflineUrl("https://ytimg.com.example.org/a", false))
        assertFalse(safeOfflineUrl("https://example.org/track", false))
        assertFalse(safeOfflineUrl("file:///data/local/tmp/x", false))
        assertFalse(safeOfflineUrl("https://www.youtube.com@evil.example/@name", true))
    }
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
    @Test fun neverTreatsDirectoriesOrUnrelatedFilesAsOwnedMedia() {
        assertTrue(isOwnedArchiveFile("video.bin", false))
        assertFalse(isOwnedArchiveFile("video.bin", true))
        assertFalse(isOwnedArchiveFile("unrelated.txt", false))
    }
}
