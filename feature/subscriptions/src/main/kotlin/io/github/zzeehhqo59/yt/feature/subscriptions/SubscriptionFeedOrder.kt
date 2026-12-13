package io.github.zzeehhqo59.yt.feature.subscriptions

import io.github.zzeehhqo59.yt.core.model.VideoSummary

object SubscriptionFeedOrder {
    const val MAX_ITEMS = 300
    /** Unknown dates remain at the end; never substitute retrieval time for publish time. */
    fun merge(channels: Collection<List<VideoSummary>>): List<VideoSummary> =
        channels.flatten().groupBy { it.id }.values.map { rows ->
            rows.maxByOrNull { it.publishedAtMillis ?: Long.MIN_VALUE }!!
        }.sortedWith(compareByDescending<VideoSummary> { it.publishedAtMillis ?: Long.MIN_VALUE }
            .thenBy { it.id }).take(MAX_ITEMS)
}
