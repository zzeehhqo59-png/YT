package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlin.math.pow

/** Only candidates already loaded from subscribed channels. No discovery or extra requests. */
fun rankSubscriptionShelf(items: List<VideoSummary>, library: LibrarySnapshot,
                          settings: RecommendationSettings?, now: Long = System.currentTimeMillis()): List<VideoSummary> {
    val candidates = items.distinctBy { it.id }.filter { settings?.allows(it) != false }
    if (settings == null || !settings.enabled) return candidates.take(8)
    if (settings.learnedVideos.values.none { it.at > settings.resetAt } && library.saved.none { it.savedAt > settings.resetAt } &&
        library.playlists.none { p -> p.orderedVideos.any { it.addedAt > settings.resetAt } }) return candidates.take(8)
    val profile = buildProfile(library, settings, now)
    val completed = settings.learnedVideos.values.filter { it.completed && it.at > settings.resetAt }.mapTo(hashSetOf()) { it.video.id }
    val ranked = candidates.map { video ->
        val keys = video.channelKeys()
        fun best(values: Map<String, Double>) = keys.mapNotNull { values[it] }.maxOrNull() ?: 0.0
        val freshness = video.publishedAtMillis?.takeIf { it in 1..now }?.let {
            100.0 * 2.0.pow(-(now - it) / 86_400_000.0 / 7.0)
        } ?: 40.0
        val score = .35 * affinity(best(profile.channels)) +
            .30 * affinity(best(profile.satisfaction)) +
            .20 * (best(profile.watchRatio).coerceIn(0.0, 1.0) * 100) +
            .15 * freshness - (if (video.id in completed) 45 else if (video.id in profile.watched) 12 else 0) -
            (if (video.id in profile.disliked) 60 else 0)
        video to score
    }.sortedWith(compareByDescending<Pair<VideoSummary, Double>> { it.second }
        .thenByDescending { it.first.publishedAtMillis ?: Long.MIN_VALUE }.thenBy { it.first.id }).toMutableList()
    val output = mutableListOf<VideoSummary>()
    val counts = mutableMapOf<String, Int>()
    fun key(video: VideoSummary) = channelKey(video.channelUrl) ?: video.channelName
    while (ranked.isNotEmpty() && output.size < 8) {
        val next = ranked.indexOfFirst { (video, _) ->
            (counts[key(video)] ?: 0) < 2 && output.lastOrNull()?.let(::key) != key(video)
        }
        val video = ranked.removeAt(if (next >= 0) next else 0).first
        output += video
        counts[key(video)] = (counts[key(video)] ?: 0) + 1
    }
    return output
}

/** Visit engaged channels first within the feed's existing bounded request budget. */
fun prioritizeSubscribedChannels(library: LibrarySnapshot, settings: RecommendationSettings?,
                               now: Long = System.currentTimeMillis()): List<String> {
    val rows = library.subscriptions
    if (settings == null || !settings.enabled) return rows.map { it.id }
    val profile = buildProfile(library, settings, now)
    return rows.sortedWith(compareByDescending<io.github.zzeehhqo59.yt.core.database.SubscriptionRow> { row ->
        val video = VideoSummary("", "", row.name, null, null, channelUrl = row.url)
        val keys = video.channelKeys()
        (keys.mapNotNull { profile.channels[it] }.maxOrNull() ?: 0.0) +
            (keys.mapNotNull { profile.satisfaction[it] }.maxOrNull() ?: 0.0) * .5
    }.thenByDescending { it.subscribedAt }).map { it.id }
}
