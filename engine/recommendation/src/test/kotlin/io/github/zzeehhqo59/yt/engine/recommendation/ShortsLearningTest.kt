package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class ShortsLearningTest {
    private val now = 1_800_000_000_000L
    private val clip = VideoSummary("aaaaaaaaaaa", "เกมผจญภัย #shorts", "one", null, 30, isShort = true)
    @Test fun thaiOverlapDoesNotLeakInternalTokensIntoSearch() {
        val terms = words("การผจญภัย")
        assertTrue(terms.any { it.startsWith("th:") })
        assertTrue(terms.size <= 48)
        assertEquals("ผจญภัย", inferredTerms(mapOf("th:ผจญ" to 100.0, "ผจญภัย" to 1.0)))
    }
    @Test fun baselineExcludesSelfAndOtherLengthBuckets() {
        val e = WatchEvidence(24000, 30000, now - 1)
        val settings = RecommendationSettings(learnedVideos = mapOf(clip.id to LearnedVideo(clip, now - 1)), watch = mapOf(clip.id to e))
        assertEquals(.3, ShortsWatchBaseline(settings, now).relative(clip.id, e), .00001)
    }
    @Test fun positiveWatchCanSupplyInterestButResetAndDisabledCannot() {
        val settings = RecommendationSettings(learnedVideos = mapOf(clip.id to LearnedVideo(clip, now - 1)),
            watch = mapOf(clip.id to WatchEvidence(24000, 30000, now - 1)))
        assertEquals(1, shortsInterestQueries(settings, now).size)
        assertTrue(shortsInterestQueries(settings.copy(resetAt = now), now).isEmpty())
        assertTrue(shortsInterestQueries(settings.copy(enabled = false), now).isEmpty())
        assertTrue(shortsInterestQueries(settings.copy(exploration = 85), now).isEmpty())
    }
}
