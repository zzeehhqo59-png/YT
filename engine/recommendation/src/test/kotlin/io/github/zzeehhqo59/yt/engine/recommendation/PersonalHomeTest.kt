package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PersonalHomeTest {
    private val now = 1_800_000_000_000L
    private val v = VideoSummary("00000000001", "Interest", "Channel", null, 60)
    private class Fake(private val v: VideoSummary) : VideoExtractor {
        val calls = mutableListOf<Pair<String, String?>>()
        override val providerVersion = "test"
        override suspend fun search(query: String, continuation: String?): VideoPage {
            calls += query to continuation
            return VideoPage(listOf(v), if (continuation == null) "page2" else null)
        }
        override suspend fun related(videoId: String, continuation: String?): VideoPage = error("Unexpected related request")
        override suspend fun channelUploads(channelId: String, continuation: String?): VideoPage = error("Unexpected channel request")
        override suspend fun videoSummary(videoId: String): VideoSummary = v
    }

    @Test fun noSignalsDoesNotFetchPublicDiscovery() = runBlocking {
        val extractor = Fake(v)
        val engine = RecommendationEngine(extractor, DiagnosticStore()) { now }
        val result = engine.personalizedHome(null, LibrarySnapshot(loaded = true), RecommendationSettings(exploration = 100))
        assertTrue(result.items.isEmpty())
        assertTrue(extractor.calls.isEmpty())
    }

    @Test fun interestSearchAndPaginationStayOnSameSource() = runBlocking {
        val extractor = Fake(v)
        val engine = RecommendationEngine(extractor, DiagnosticStore()) { now }
        val local = LibrarySnapshot(loaded = true)
        val settings = RecommendationSettings(learnedSearches = mapOf("gaming" to now - 1), exploration = 100)
        val page = engine.personalizedHome(null, local, settings)
        assertNotNull(page.continuation)
        engine.personalizedHome(page.continuation, local, settings)
        assertEquals(listOf("gaming" to null, "gaming" to "page2"), extractor.calls)
    }
    @Test fun multipleSourcesRetainIndependentTokens() = runBlocking {
        val calls = mutableListOf<Pair<String, String?>>()
        val provider = object : VideoExtractor {
            override val providerVersion = "test"
            override suspend fun search(query: String, continuation: String?): VideoPage {
                calls += "search" to continuation
                return VideoPage(listOf(v), if (continuation == null) "query2" else null)
            }
            override suspend fun related(videoId: String, continuation: String?) = VideoPage(emptyList(), null)
            override suspend fun channelUploads(channelId: String, continuation: String?): VideoPage {
                calls += "channel" to continuation
                return VideoPage(listOf(v), if (continuation == null) "channel2" else null)
            }
            override suspend fun videoSummary(videoId: String) = v
        }
        val local = LibrarySnapshot(loaded = true, subscriptions = listOf(
            io.github.zzeehhqo59.yt.core.database.SubscriptionRow("UCtest", "Test", "https://www.youtube.com/channel/UCtest", null, now - 1)))
        val settings = RecommendationSettings(learnedSearches = mapOf("gaming" to now - 1))
        val engine = RecommendationEngine(provider, DiagnosticStore()) { now }
        val first = engine.personalizedHome(null, local, settings)
        val second = engine.personalizedHome(requireNotNull(first.continuation), local, settings)
        val third = engine.personalizedHome(requireNotNull(second.continuation), local, settings)
        assertNull(third.continuation)
        assertEquals(listOf("channel" to null, "search" to null, "channel" to "channel2", "search" to "query2"), calls)
    }
}
