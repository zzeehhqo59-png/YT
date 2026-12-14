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

class FreshFeedTest {
    @get:Rule val folder = TemporaryFolder()
    private val old = VideoSummary("00000000001", "Old", "Channel", null, 20)
    private val fresh = VideoSummary("00000000002", "Fresh", "Channel", null, 20)
    @Test fun ignoresOldDiskSnapshotAndDoesNotPersistNewRows() = runBlocking {
        val disk = HomeFeedCache(folder.newFolder())
        disk.write("HOME:th", listOf(old))
        val response = CompletableDeferred<VideoPage>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, disk, freshOnly = true) { _, _ -> response.await() }
        feed.open("HOME:th")
        assertTrue(feed.state.value.items.isEmpty())
        assertFalse(feed.state.value.fromDisk)
        response.complete(VideoPage(listOf(fresh), null))
        val ready = withTimeout(5_000) { feed.state.first { it.loaded } }
        assertEquals(listOf(fresh), ready.items)
        assertEquals(listOf(old), disk.read("HOME:th")?.items)
        feed.clearStored()
    }
    @Test fun failedRefreshDoesNotRestorePreviousRows() = runBlocking {
        val response = CompletableDeferred<VideoPage>()
        var calls = 0
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, freshOnly = true) { _, _ ->
            if (calls++ == 0) VideoPage(listOf(old), null) else response.await()
        }
        feed.open("HOME:th")
        withTimeout(5_000) { feed.state.first { it.loaded } }
        feed.refresh()
        assertTrue(feed.state.value.items.isEmpty())
        response.completeExceptionally(IllegalStateException("offline"))
        val failed = withTimeout(5_000) { feed.state.first { it.error != null } }
        assertTrue(failed.items.isEmpty())
        assertFalse(failed.fromDisk)
        feed.clear()
    }
    @Test fun switchingRoutesAndReenteringAlwaysFetches() = runBlocking {
        val calls = mutableListOf<String>()
        val feed = FeedController(this, DiagnosticStore(), Operation.HOME_FEED, freshOnly = true) { key, _ ->
            calls.add(key)
            VideoPage(listOf(fresh), null)
        }
        for (key in listOf("HOME:th", "DISCOVER:th", "HOME:th")) {
            feed.open(key)
            withTimeout(5_000) { feed.state.first { it.loaded && it.feedKey == key } }
        }
        feed.clear()
        feed.open("HOME:th")
        withTimeout(5_000) { feed.state.first { it.loaded } }
        assertEquals(listOf("HOME:th", "DISCOVER:th", "HOME:th", "HOME:th"), calls)
        feed.clear()
    }
}
