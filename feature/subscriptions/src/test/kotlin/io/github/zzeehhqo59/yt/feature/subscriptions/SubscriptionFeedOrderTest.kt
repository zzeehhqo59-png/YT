package io.github.zzeehhqo59.yt.feature.subscriptions

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Test

class SubscriptionFeedOrderTest {
    private fun v(id: String, time: Long?) = VideoSummary(id, id, "Channel", null, 1, publishedAtMillis = time)
    @Test fun newestFirstAcrossChannelsAndNoDuplicates() {
        assertEquals(listOf("c", "b", "a", "unknown"), SubscriptionFeedOrder.merge(listOf(
            listOf(v("a", 10), v("b", 20)), listOf(v("c", 30), v("b", null), v("unknown", null))
        )).map { it.id })
    }
    @Test fun boundedFeed() {
        assertEquals(300, SubscriptionFeedOrder.merge(listOf((1..400).map { v(it.toString(), it.toLong()) })).size)
    }
}
