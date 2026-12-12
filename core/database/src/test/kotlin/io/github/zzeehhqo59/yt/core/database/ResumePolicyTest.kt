package io.github.zzeehhqo59.yt.core.database

import org.junit.Assert.*
import org.junit.Test

class ResumePolicyTest {
    @Test fun resumesIncompleteVideo() {
        assertEquals(30_000L, ResumePolicy.resume(30_000, 120_000, false))
    }
    @Test fun startsOverAfterCompletion() {
        assertTrue(ResumePolicy.completed(95_000, 100_000))
        assertEquals(0L, ResumePolicy.resume(95_000, 100_000, false))
        assertEquals(0L, ResumePolicy.resume(20_000, 100_000, true))
    }
    @Test fun ignoresUnknownDurationAndVeryEarlyPosition() {
        assertEquals(0L, ResumePolicy.resume(10_000, 0, false))
        assertEquals(0L, ResumePolicy.resume(4_999, 100_000, false))
    }
}
