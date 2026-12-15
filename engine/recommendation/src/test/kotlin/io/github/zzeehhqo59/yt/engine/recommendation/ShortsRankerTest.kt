package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class ShortsRankerTest {
    @Test fun confirmedShortsOnlyAndNoDuplicates() {
        val a = VideoSummary("a", "A", "channel", null, 120, isShort = true)
        val b = a.copy(id = "b", isShort = false, durationSeconds = 10)
        val c = a.copy(id = "c")
        assertEquals(listOf(a), ShortsRanker.rank(listOf(a,b,a,c), LibrarySnapshot(),
            RecommendationSettings(enabled = false, hidden = setOf("c")), 1000))
    }
    @Test fun observedSkipReducesRankAndResetIgnoresIt() {
        val a = VideoSummary("a", "A", "one", null, 60, isShort = true)
        val b = a.copy(id = "b", channelName = "two")
        val settings = RecommendationSettings(shorts = mapOf("a" to ShortEvidence(0,5,1000)))
        assertEquals("b", ShortsRanker.rank(listOf(a,b), LibrarySnapshot(),settings,1000).first().id)
        assertEquals("a", ShortsRanker.rank(listOf(a,b), LibrarySnapshot(),settings.copy(resetAt=1000),1000).first().id)
    }
    @Test fun diversityAppliesWithoutLearningAndAcrossBatches() {
        val a = VideoSummary("a", "A", "one", null, 60, isShort = true)
        val b = a.copy(id = "b")
        val c = a.copy(id = "c", channelName = "two")
        val d = a.copy(id = "d", channelName = "three")
        val ranked = ShortsRanker.rank(listOf(a,b,c,d), LibrarySnapshot(),
            RecommendationSettings(enabled = false), 1000, listOf(a))
        assertEquals(setOf("b","c","d"), ranked.map { it.id }.toSet())
        assertNotEquals("one", ranked.first().channelName)
        assertTrue((listOf(a) + ranked).zipWithNext().none { (x,y) -> x.channelName == y.channelName })
    }
    @Test fun independentExposureIdsStayExcludedWhenVisibleHistoryIsDeleted() {
        val watched = VideoSummary("aaaaaaaaaaa", "Watched", "one", null, 60, isShort = true)
        val fresh = watched.copy(id = "bbbbbbbbbbb", channelName = "two")
        val row = io.github.zzeehhqo59.yt.core.database.HistoryRow(
            io.github.zzeehhqo59.yt.core.database.StoredVideo.from(watched), 2000L, 60000L, 1000L, false)
        val library = LibrarySnapshot(loaded = true, history = listOf(row))
        val settings = RecommendationSettings(learnedVideos = mapOf(watched.id to LearnedVideo(watched, 1000L)))
        assertEquals(listOf(fresh), ShortsRanker.rank(listOf(watched, fresh), library, settings, 3000L, excluded = setOf(watched.id)))
        assertEquals(listOf(fresh), ShortsRanker.rank(listOf(watched, fresh), library.copy(history = emptyList()), settings, 3000L, excluded = setOf(watched.id)))
    }
    @Test fun clearingExposureAllowsPreviouslyLearnedClipAgain() {
        val a = VideoSummary("aaaaaaaaaaa", "Old", "one", null, 60, isShort = true)
        val settings = RecommendationSettings(learnedVideos = mapOf(a.id to LearnedVideo(a, 1000L)))
        assertEquals(listOf(a), ShortsRanker.rank(listOf(a), LibrarySnapshot(), settings, 3000L))
        assertTrue(ShortsRanker.rank(listOf(a), LibrarySnapshot(), settings, 3000L, excluded = setOf(a.id)).isEmpty())
    }
    @Test fun singleChannelInventoryDoesNotRepeatPreviousChannel() {
        val a = VideoSummary("a", "A", "one", null, 60, isShort = true)
        assertTrue(ShortsRanker.rank(listOf(a), LibrarySnapshot(),
            RecommendationSettings(enabled = false), 1000, listOf(a.copy(id = "old"))).isEmpty())
    }
    @Test fun aliasesWithSameChannelNameDoNotRepeat() {
        val a = VideoSummary("a", "A", "Same Channel", null, 60, isShort = true, channelUrl = "https://www.youtube.com/channel/UC123")
        val b = a.copy(id = "b", channelUrl = "https://www.youtube.com/@same")
        val c = a.copy(id = "c", channelName = "Other", channelUrl = null)
        val result = ShortsRanker.rank(listOf(b,c), LibrarySnapshot(), RecommendationSettings(enabled = false), 1000, listOf(a))
        assertEquals(listOf(c,b), result)
        assertEquals(0, ShortsRanker.diverseCount(listOf(b), listOf(a)))
    }
    @Test fun imbalancedInventoryStopsInsteadOfCreatingConsecutiveRun() {
        val one = VideoSummary("a", "A", "one", null, 60, isShort = true)
        val many = (1..12).map { one.copy(id = "a$it") }
        val other = one.copy(id = "b", channelName = "two")
        val ranked = ShortsRanker.rank(many + other, LibrarySnapshot(), RecommendationSettings(enabled = false), 1000)
        assertEquals(3, ranked.size)
        assertTrue(ranked.zipWithNext().none { (x,y) -> x.channelName == y.channelName })
    }
}
