package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.database.HistoryRow
import io.github.zzeehhqo59.yt.core.database.SavedRow
import io.github.zzeehhqo59.yt.core.database.StoredVideo
import io.github.zzeehhqo59.yt.core.database.SubscriptionRow
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class SubscriptionRankerTest {
    private val now = 1_800_000_000_000L
    private val a = "UC" + "a".repeat(22)
    private val b = "UC" + "b".repeat(22)
    private fun video(id: String, channel: String, age: Long = 0) =
        VideoSummary(id, "Video", channel, null, 90L, channelUrl = "https://www.youtube.com/channel/$channel",
            publishedAtMillis = now - age)

    @Test fun coldStartPreservesChronologicalCandidates() {
        val rows = listOf(video("aaaaaaaaaaa", a), video("bbbbbbbbbbb", b, 3_600_000))
        assertEquals(rows, rankSubscriptionShelf(rows, LibrarySnapshot(loaded = true),
            RecommendationSettings(enabled = true), now))
        assertEquals(rows, rankSubscriptionShelf(rows, LibrarySnapshot(loaded = true),
            RecommendationSettings(enabled = false), now))
    }

    @Test fun engagementOutranksSlightlyNewerVideoFromAnotherChannel() {
        val recent = video("aaaaaaaaaaa", a)
        val relevant = video("bbbbbbbbbbb", b, 7_200_000)
        val liked = video("ccccccccccc", b)
        val library = LibrarySnapshot(loaded = true,
            saved = listOf(SavedRow(StoredVideo.from(liked), "LIKE", now - 1000)),
            subscriptions = listOf(SubscriptionRow(a, "A", recent.channelUrl!!, null, now - 100000),
                SubscriptionRow(b, "B", relevant.channelUrl!!, null, now - 100000)))
        val settings = RecommendationSettings(enabled = true)
        assertEquals(relevant.id, rankSubscriptionShelf(listOf(recent, relevant), library, settings, now).first().id)
        assertEquals(b, prioritizeSubscribedChannels(library, settings, now).first())
    }

    @Test fun completedClipsAreDeprioritizedAndDuplicatesRemoved() {
        val done = video("aaaaaaaaaaa", a)
        val unseen = video("bbbbbbbbbbb", a)
        val library = LibrarySnapshot(loaded = true,
            history = listOf(HistoryRow(StoredVideo.from(done), 90000, 90000, now - 1000, true)))
        val ranked = rankSubscriptionShelf(listOf(done, unseen, unseen), library,
            RecommendationSettings(enabled = true, learnedVideos = mapOf(done.id to LearnedVideo(done, now - 1000, true))), now)
        assertEquals(listOf(unseen.id, done.id), ranked.map { it.id })
    }
}
