package io.github.zzeehhqo59.yt.feature.watch

import org.junit.Assert.*
import org.junit.Test

class ShortVisitTest {
    @Test fun onlyRealPlaybackCounts() {
        var now = 0L
        val visit = ShortVisit { now }
        assertNull(visit.finish())
        visit.playing(true); now += 800; visit.playing(false)
        now += 5000
        assertEquals(false, visit.finish())
        visit.reset(); visit.playing(true); now += 2500
        assertEquals(true, visit.finish())
    }
    @Test fun failedVisitDoesNotPenalize() {
        var now = 0L
        val visit = ShortVisit { now }
        visit.playing(true); now += 100; visit.invalidate()
        assertNull(visit.finish())
    }
}
