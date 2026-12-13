package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class RecommendationTest {
    private val now = 1_800_000_000_000L
    private fun v(id: String, channel: String, title: String = "gaming review") =
        VideoSummary(id, title, channel, null, 60, channelUrl = "https://www.youtube.com/channel/UC" + channel)

    @Test fun dislikeIsNegativeAndNotASeed() {
        val video = v("a", "one")
        val row = SavedRow(StoredVideo.from(video), SavedKind.DISLIKE.name, now)
        val profile = buildProfile(LibrarySnapshot(loaded = true, saved = listOf(row)), RecommendationSettings(), now)
        assertTrue(profile.hasSignals)
        assertTrue(profile.seeds.isEmpty())
        assertEquals(setOf("a"), profile.disliked)
        assertTrue(profile.channels.values.all { it < 0 })
        assertTrue(affinity(-8.0) < affinity(0.0))
        assertFalse(buildProfile(LibrarySnapshot(loaded = true, saved = listOf(row)), RecommendationSettings(enabled = false), now).hasSignals)
    }

    @Test fun independentSearchLearningSurvivesHistoryDeletionAndResetExcludesIt() {
        val settings = RecommendationSettings(learnedSearches = mapOf("เกม มังงะ" to now - 1))
        val library = LibrarySnapshot(loaded = true, searches = listOf(SearchRow("เกม มังงะ", now - 1)))
        val profile = buildProfile(library, settings, now)
        assertEquals(listOf("เกม มังงะ"), profile.queries)
        assertEquals(profile, buildProfile(library.copy(searches = emptyList()), settings, now))
        assertTrue(buildProfile(library, settings.copy(resetAt = now), now).queries.isEmpty())
    }

    @Test fun learningCodecPreservesUnicodeWithoutStoringResumePositions() {
        val video = v("aaaaaaaaaaa", "one", "เกม | มังงะ")
        val data = LearningCodec.decodeVideos(LearningCodec.videos(listOf(LearnedVideo(video, now, true))))
        assertEquals(video.title, data[video.id]?.video?.title)
        assertEquals(video.channelUrl, data[video.id]?.video?.channelUrl)
        assertTrue(data[video.id]?.completed == true)
        assertEquals(mapOf("เกม | มังงะ" to now), LearningCodec.decodeSearches(LearningCodec.searches(mapOf("เกม | มังงะ" to now))))
    }

    @Test fun weightedFormulaAndDecay() {
        assertEquals(80.0, RecommendationFormula.home(90.0,85.0,80.0,70.0,65.0,90.0,60.0), 0.00001)
        assertEquals(10.0, RecommendationFormula.decay(10.0, now, now), 0.001)
        assertTrue(RecommendationFormula.decay(10.0, now - 7 * 86_400_000L, now) < 8)
        assertTrue(RecommendationFormula.decay(10.0, now - 90 * 86_400_000L, now) < 3)
    }

    @Test fun hardFiltersDiversityAndDeduplication() {
        val settings = RecommendationSettings(hidden = setOf("b"), blocked = setOf("channel/UCblocked"))
        val p = buildProfile(LibrarySnapshot(loaded = true), settings, now)
        val candidates = listOf(v("a","one"), v("b","one"), v("c","blocked"), v("a","one"), v("d","two"), v("e","one"))
        val result = HomeRanker.rank(candidates.map { Candidate(it, CandidateSource.DISCOVERY) },p,settings,now)
        assertEquals(setOf("a","d","e"), result.map { it.id }.toSet())
        assertEquals(3, result.size)
        assertEquals("two", result[1].channelName)
    }

    @Test fun resetAndPauseExcludeOldSignalsWithoutErasingLibrary() {
        val row = HistoryRow(StoredVideo.from(v("a","one")), 59_000,60_000,now-1,true)
        val library = LibrarySnapshot(loaded=true,history=listOf(row))
        val learned = mapOf("a" to LearnedVideo(row.video.summary(), row.watchedAt, row.completed))
        val old = buildProfile(library,RecommendationSettings(learnedVideos = learned),now)
        assertEquals(old, buildProfile(library.copy(history = emptyList()), RecommendationSettings(learnedVideos = learned), now))
        assertEquals(listOf("a"), old.seeds)
        assertTrue(old.watchRatio.isEmpty()) // resume position does not count as true viewing.
        val reset = buildProfile(library,RecommendationSettings(resetAt=now, learnedVideos=learned),now)
        assertFalse(reset.hasSignals)
        assertFalse(buildProfile(library,RecommendationSettings(enabled=false),now).hasSignals)
        assertEquals(1,library.history.size)
    }
}
