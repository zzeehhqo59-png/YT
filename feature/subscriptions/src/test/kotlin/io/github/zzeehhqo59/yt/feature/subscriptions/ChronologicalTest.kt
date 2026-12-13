package io.github.zzeehhqo59.yt.feature.subscriptions
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test
class ChronologicalTest {
    private fun video(id: String, date: Long?) = VideoSummary(id, id, "Channel", null, 30, publishedAtMillis = date)
    @Test fun latestFirstDeduplicateAndUnknownLast() {
        val old = video("a", 10); val fresh = video("b", 20); val unknown = video("c", null)
        assertEquals(listOf(fresh, old, unknown), chronological(listOf(unknown, old, fresh, old)))
    }
    @Test fun bounded() { assertEquals(300, chronological((1..400).map { video(it.toString(), it.toLong()) }).size) }
}
