package io.github.zzeehhqo59.yt.feature.shorts

import org.junit.Assert.*
import org.junit.Test

class ShortsFeedBudgetTest {
    @Test fun existingFeedDoesNotConsumeNewSearchBudget() {
        assertEquals(0, newCandidateCount(0, 120, 120))
        assertTrue(newCandidateCount(2, 120, 120) < 18)
    }
    @Test fun progressivePublicationCounts() {
        assertEquals(18, newCandidateCount(6, 32, 20))
    }
    @Test fun removalDoesNotCreateNegativeBudget() {
        assertEquals(3, newCandidateCount(3, 18, 20))
    }
    @Test fun emptyFeedCountsPendingAndPublished() {
        assertEquals(10, newCandidateCount(4, 6, 0))
    }
}
