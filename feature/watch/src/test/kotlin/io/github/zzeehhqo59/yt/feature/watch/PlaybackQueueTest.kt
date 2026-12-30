package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueTest {
    private fun video(id: String) = VideoSummary(id, id, "channel", null, 60)

    @Test fun enqueueNextReordersWithoutDuplicates() {
        val queue = PlaybackQueue()
        assertTrue(queue.add(video("a"), null))
        assertTrue(queue.add(video("b"), null))
        assertTrue(queue.add(video("c"), null, true))
        assertFalse(queue.add(video("a"), null))
        assertTrue(queue.add(video("b"), null, true))
        assertEquals(listOf("b", "c", "a"), queue.items.map { it.id })
        assertFalse(queue.add(video("active"), "active"))
    }

    @Test fun playAllAndEditsPreserveUserOrder() {
        val queue = PlaybackQueue()
        queue.replace(listOf(video("a"), video("b"), video("a"), video("c")))
        queue.move("c", -1)
        queue.remove("a")
        assertEquals("c", queue.pop()?.id)
        assertEquals("b", queue.take("b")?.id)
        assertNull(queue.pop())
    }

    @Test fun autoplayNeverRepeatsRecentOrChoosesRestrictedOrShortContent() {
        val queue = PlaybackQueue()
        queue.played("previous")
        val related = listOf(video("current"), video("previous"), video("members").copy(membersOnly = true),
            video("short").copy(isShort = true), video("hidden"), video("eligible"))
        assertEquals("eligible", queue.suggested(related, "current") { it.id != "hidden" }?.id)
        queue.played("eligible")
        assertNull(queue.suggested(related, "current") { it.id != "hidden" })
    }

    @Test fun previousRestoresLocalSourceAndPreservesForwardOrder() {
        val queue = PlaybackQueue()
        val local = io.github.zzeehhqo59.yt.core.model.PlaybackOption("offline", 720,
            io.github.zzeehhqo59.yt.core.model.SourceKind.PROGRESSIVE, "file:///saved.mp4")
        queue.rememberCurrent(video("a"), local)
        queue.add(video("c"), "b")
        queue.add(video("a"), "b")
        assertSame(local, queue.previous(video("b"))?.local)
        assertEquals(listOf("b", "c"), queue.items.map { it.id })
        assertFalse(queue.hasPrevious)
        queue.rememberCurrent(video("d"), null)
        queue.replace(listOf(video("new")))
        assertNull(queue.previous(video("new")))
    }

    @Test fun boundedQueueAndExplicitClear() {
        val queue = PlaybackQueue()
        queue.replace((1..600).map { video(it.toString()) })
        assertEquals(500, queue.items.size)
        assertFalse(queue.add(video("overflow"), null))
        queue.clear()
        assertTrue(queue.items.isEmpty())
    }
}
