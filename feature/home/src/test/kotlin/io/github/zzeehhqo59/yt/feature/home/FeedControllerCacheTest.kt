package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FeedControllerCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val old = VideoSummary("00000000001", "Old", "Channel", null, 20)
    private val fresh = VideoSummary("00000000002", "Fresh", "Channel", null, 30)

    @Test fun freshDiskSkipsNetworkUntilExplicitRefresh() = runBlocking {
        val disk = HomeFeedCache(folder.newFolder())
        disk.write("home", listOf(old))
        var calls = 0
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk) { _, _ ->
            calls++
            VideoPage(listOf(fresh), "token")
        }
        feed.open("home")
        val saved = withTimeout(5_000) { feed.state.first { it.fromDisk && !it.loading } }
        assertEquals(listOf(old), saved.items)
        assertEquals(0, calls)
        feed.refresh()
        withTimeout(5_000) { feed.state.first { it.loaded && !it.loading && !it.fromDisk } }
        assertEquals(1, calls)
        feed.clearStored()
    }

    @Test fun diskAppearsBeforeNetworkAndSurvivesFailure() = runBlocking {
        var now = System.currentTimeMillis() - 6 * 60_000L
        val disk = HomeFeedCache(folder.newFolder()) { now }
        disk.write("home", listOf(old))
        now += 6 * 60_000L
        val response = CompletableDeferred<VideoPage>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk) { _, token ->
            assertNull(token)
            response.await()
        }
        feed.open("home")
        val cached = withTimeout(5_000) { feed.state.first { it.fromDisk && it.loading } }
        assertEquals(listOf(old), cached.items)
        assertNull(cached.next)
        response.completeExceptionally(IllegalStateException("offline"))
        val failed = withTimeout(5_000) { feed.state.first { it.error != null } }
        assertEquals(listOf(old), failed.items)
        assertTrue(failed.fromDisk)
        assertFalse(failed.loading)
        feed.clearStored()
        assertNull(disk.read("home"))
        assertTrue(feed.state.value.items.isEmpty())
    }

    @Test fun onlineRefreshReplacesDiskPresentationAndRenewsToken() = runBlocking {
        var now = System.currentTimeMillis() - 6 * 60_000L
        val disk = HomeFeedCache(folder.newFolder()) { now }
        disk.write("home", listOf(old))
        now += 6 * 60_000L
        val response = CompletableDeferred<VideoPage>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk) { _, token ->
            assertNull(token)
            response.await()
        }
        feed.open("home")
        withTimeout(5_000) { feed.state.first { it.fromDisk } }
        response.complete(VideoPage(listOf(fresh), "new-token"))
        val live = withTimeout(5_000) { feed.state.first { it.loaded && !it.loading && !it.fromDisk } }
        assertEquals(listOf(fresh), live.items)
        assertEquals("new-token", live.next)
        feed.clearStored()
        assertNull(disk.read("home"))
    }

    @Test fun personalizedFallbackShowsPublicSnapshotWithoutPersistingRankedRows() = runBlocking {
        val disk = HomeFeedCache(folder.newFolder())
        disk.write("public", listOf(old))
        val response = CompletableDeferred<VideoPage>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk,
            persist = { false }, diskReadKey = { "public" }) { _, _ -> response.await() }
        feed.open("personal")
        val cached = withTimeout(5_000) { feed.state.first { it.fromDisk && it.loading } }
        assertEquals(listOf(old), cached.items)
        response.complete(VideoPage(listOf(fresh), null))
        withTimeout(5_000) { feed.state.first { it.loaded && !it.loading && !it.fromDisk } }
        assertNull(disk.read("personal"))
        assertEquals(listOf(old), disk.read("public")?.items)
        feed.clearStored()
    }

    @Test fun clearDuringRequestDoesNotRepopulateCache() = runBlocking {
        var now = System.currentTimeMillis() - 6 * 60_000L
        val disk = HomeFeedCache(folder.newFolder()) { now }
        disk.write("home", listOf(old))
        now += 6 * 60_000L
        val response = CompletableDeferred<VideoPage>()
        val entered = CompletableDeferred<Unit>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk) { _, _ ->
            entered.complete(Unit)
            response.await()
        }
        feed.open("home")
        withTimeout(5_000) { entered.await() }
        feed.clearStored()
        response.complete(VideoPage(listOf(fresh), "token"))
        assertNull(disk.read("home"))
        assertTrue(feed.state.value.items.isEmpty())
    }
}
