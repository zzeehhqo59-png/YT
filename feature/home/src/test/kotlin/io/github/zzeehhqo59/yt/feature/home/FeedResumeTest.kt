package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FeedResumeTest {
    @Test fun returningKeepsRowsAndCursorButRefreshAndLanguageReload() {
        val calls = mutableListOf<String?>()
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        val feed = FeedController(scope, DiagnosticStore(), Operation.HOME_FEED, freshOnly = true) { _, cursor ->
            calls.add(cursor)
            VideoPage(listOf(VideoSummary(calls.size.toString(), "title", "channel", null, 30)), "page2")
        }
        try {
            feed.open("HOME:th")
            assertTrue(feed.suspendVisiblePage())
            feed.open("HOME:th")
            assertEquals(1, calls.size)
            feed.more()
            assertEquals("page2", calls.last())
            assertEquals(2, feed.state.value.items.size)
            feed.refresh()
            assertEquals(3, calls.size)
            assertEquals(1, feed.state.value.items.size)
            feed.open("HOME:en")
            assertEquals(4, calls.size)
            assertEquals("HOME:en", feed.state.value.feedKey)
        } finally { scope.cancel() }
    }

    @Test fun interruptedFirstLoadCanRestartAndInterruptedPaginationKeepsItsCursor() {
        val scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())
        var calls = 0
        val feed = FeedController(scope, DiagnosticStore(), Operation.HOME_FEED, freshOnly = true) { _, _ ->
            calls++
            if (calls == 1 || calls == 3) awaitCancellation()
            VideoPage(listOf(VideoSummary(calls.toString(), "title", "channel", null, 30)), "page2")
        }
        try {
            feed.open("HOME:th")
            assertFalse(feed.suspendVisiblePage())
            feed.open("HOME:th")
            feed.more()
            assertTrue(feed.state.value.loadingMore)
            assertTrue(feed.suspendVisiblePage())
            feed.open("HOME:th")
            assertFalse(feed.state.value.loadingMore)
            feed.more()
            assertEquals(4, calls)
            assertEquals(2, feed.state.value.items.size)
        } finally { scope.cancel() }
    }
}
