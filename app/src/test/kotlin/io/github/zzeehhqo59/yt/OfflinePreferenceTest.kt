package io.github.zzeehhqo59.yt

import org.junit.Assert.*
import org.junit.Test

class OfflinePreferenceTest {
    private val choices = listOf(OfflineChoice(1080), OfflineChoice(480), OfflineChoice(360), OfflineChoice(null, true))

    @Test fun selectsExactOrClosestAvailableLowerQuality() {
        assertEquals(OfflineChoice(1080), preferredOfflineChoice(choices, 1080))
        assertEquals(OfflineChoice(480), preferredOfflineChoice(choices, 720))
        assertEquals(OfflineChoice(360), preferredOfflineChoice(choices, 360))
    }

    @Test fun neverSubstitutesVideoWhenAudioWasRequested() {
        assertEquals(OfflineChoice(null, true), preferredOfflineChoice(choices, 0))
        assertNull(preferredOfflineChoice(choices.filterNot { it.audioOnly }, 0))
        assertNull(preferredOfflineChoice(listOf(OfflineChoice(null, true)), 720))
    }

    @Test fun onlyHigherResolutionIsVisibleForManualConfirmation() {
        assertEquals(OfflineChoice(1080), preferredOfflineChoice(listOf(OfflineChoice(1080)), 360))
        assertNull(preferredOfflineChoice(emptyList(), 720))
    }
}
