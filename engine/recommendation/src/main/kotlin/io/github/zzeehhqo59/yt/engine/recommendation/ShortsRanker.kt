package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/** Local ranking, never claims to reproduce the service's private ranking. */
object ShortsRanker {
    fun rank(candidates: List<VideoSummary>, library: LibrarySnapshot,
             settings: RecommendationSettings, now: Long): List<VideoSummary> {
        val valid = candidates.filter { it.isShort && settings.allows(it) }.distinctBy { it.id }
        if (!settings.enabled) return valid
        val profile = buildProfile(library, settings, now)
        val shortChannels = mutableMapOf<String, Pair<Double, Double>>()
        library.history.asSequence().take(500).forEach { row ->
            val evidence = settings.shorts[row.video.id]?.takeIf { it.at > settings.resetAt && it.at <= now }
                ?: return@forEach
            val weight = RecommendationFormula.decay(1.0, evidence.at, now)
            row.video.summary().channelKeys().forEach { key ->
                val previous = shortChannels[key] ?: (0.0 to 0.0)
                shortChannels[key] = previous.first + evidence.chosen * weight to previous.second + evidence.skipped * weight
            }
        }
        val scored = valid.map { v ->
            val keys = v.channelKeys()
            fun best(map: Map<String, Double>) = keys.mapNotNull { map[it] }.maxByOrNull { abs(it) } ?: 0.0
            val topic = words(v.title).mapNotNull { profile.terms[it] }.sortedByDescending { abs(it) }.take(4).sum()
            val counts = keys.mapNotNull { shortChannels[it] }.maxByOrNull { it.first + it.second } ?: (0.0 to 0.0)
            val choice = 100 * (counts.first + 1) / (counts.first + counts.second + 2)
            val freshness = v.publishedAtMillis?.takeIf { it in 1..now }?.let {
                100 * 2.0.pow(-(now - it) / RecommendationFormula.DAY_MS / 14)
            } ?: 50.0
            val popularity = v.viewCount?.takeIf { it >= 0 }?.let { (log10(it.toDouble() + 1) * 12.5).coerceIn(0.0, 100.0) } ?: 50.0
            val direct = settings.shorts[v.id]?.takeIf { it.at > settings.resetAt && it.at <= now }
            val skipPenalty = direct?.let { RecommendationFormula.decay(2.0 * it.skipped.coerceAtMost(5), it.at, now) } ?: 0.0
            val penalty = if (v.id in profile.disliked) 40.0 else if (v.id in profile.watched) 12.0 else 0.0
            val score = .20 * affinity(topic) + .15 * affinity(best(profile.satisfaction)) +
                .30 * affinity(best(profile.watchRatio) * 8) + .05 * affinity(best(profile.channels)) +
                .05 * freshness + .05 * 50 + .05 * popularity + .15 * choice - penalty - skipPenalty
            v to score
        }.sortedWith(compareByDescending<Pair<VideoSummary, Double>> { it.second }.thenBy { it.first.id }).toMutableList()
        val result = mutableListOf<VideoSummary>()
        fun key(v: VideoSummary) = channelKey(v.channelUrl) ?: v.channelName.lowercase()
        while (scored.isNotEmpty()) {
            val next = scored.indexOfFirst { result.lastOrNull()?.let(::key) != key(it.first) }
            result.add(scored.removeAt(next.coerceAtLeast(0)).first)
        }
        return result
    }
}
