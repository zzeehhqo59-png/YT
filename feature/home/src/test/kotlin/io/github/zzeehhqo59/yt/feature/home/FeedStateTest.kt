package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class FeedStateTest {
    private fun video(id: String) = VideoSummary(id, id, "Channel", null, null)
    @Test fun appendDeduplicatesAndKeepsOrder() {
        val state = FeedState(items = listOf(video("a"), video("b")), next = "first")
        val next = state.append(VideoPage(listOf(video("b"), video("c")), "second"))
        assertEquals(listOf("a", "b", "c"), next.items.map { it.id })
        assertEquals("second", next.next)
    }
    @Test fun duplicateOnlyPageDisablesAutomaticLoad() {
        val next = FeedState(items = listOf(video("a")), next = "first").append(VideoPage(listOf(video("a")), "second"))
        assertFalse(next.autoLoadAllowed)
        assertEquals("second", next.next)
    }
    @Test fun repeatedTokenStopsPagination() {
        val next = FeedState(next = "same").append(VideoPage(emptyList(), "same"))
        assertNull(next.next)
    }
}
