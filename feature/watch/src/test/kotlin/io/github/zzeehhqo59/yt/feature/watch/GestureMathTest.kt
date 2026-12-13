package io.github.zzeehhqo59.yt.feature.watch

import org.junit.Assert.*
import org.junit.Test

class GestureMathTest {
    @Test fun relativeDragKeepsAnchorAndReducesSensitivity() {
        assertEquals(120_000L, GestureMath.scrub(120_000, 300_000, 0f, 300f))
        assertEquals(130_000L, GestureMath.scrub(120_000, 300_000, 30f, 300f))
        assertEquals(110_000L, GestureMath.scrub(120_000, 300_000, -30f, 300f))
    }
    @Test fun longVideoCapAndBounds() {
        assertEquals(660_000L, GestureMath.scrub(600_000, 28_800_000, 36f, 360f))
        assertEquals(0L, GestureMath.scrub(10, 300_000, -100f, 100f))
        assertEquals(300_000L, GestureMath.scrub(299_999, 300_000, 100f, 100f))
        assertEquals(10L, GestureMath.scrub(10, 0, 1f, 0f))
    }
    @Test fun doubleTapClampsAndRespectsInterval() {
        assertEquals(15_000L, GestureMath.skip(10_000, 60_000, 5, true))
        assertEquals(0L, GestureMath.skip(10_000, 60_000, 30, false))
        assertEquals(60_000L, GestureMath.skip(50_000, 60_000, 60, true))
    }
}
