package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/** Local ranking, never claims to reproduce the service's private ranking. */
object ShortsRanker {
    fun rank(candidates: List<VideoSummary>, library: LibrarySnapshot,
             settings: RecommendationSettings, now: Long, previous: List<VideoSummary> = emptyList(), excluded: Set<String> = emptySet()): List<VideoSummary> {
        val seen = previous.mapTo(hashSetOf()) { it.id }.apply { addAll(excluded) }
        val valid = candidates.filter { it.isShort && settings.allows(it) && it.id !in seen }.distinctBy { it.id }
        if (!settings.enabled) return diversify(valid, previous)
        val profile = buildProfile(library, settings, now)
        val shortChannels = mutableMapOf<String, Pair<Double, Double>>()
        val relativeWatch = mutableMapOf<String, Pair<Double, Double>>()
        val baseline = ShortsWatchBaseline(settings, now)
        settings.learnedVideos.values.asSequence().take(500).forEach { row ->
            val evidence = settings.shorts[row.video.id]?.takeIf { it.at > settings.resetAt && it.at <= now }
                ?: return@forEach
            val recentFactor = if (evidence.at <= settings.shortTermResetAt && evidence.at > settings.shortTermResetAt - 14 * 86_400_000L) .15 else 1.0
            val weight = RecommendationFormula.decay(recentFactor, evidence.at, now)
            val measured = settings.watch[row.video.id]?.takeIf { row.video.isShort && it.at > settings.resetAt && it.at <= now }
            row.video.channelKeys().forEach { key ->
                if (measured != null) {
                    val prior = relativeWatch[key] ?: (0.0 to 0.0)
                    relativeWatch[key] = prior.first + baseline.relative(row.video.id, measured) * weight to prior.second + weight
                }
                val previous = shortChannels[key] ?: (0.0 to 0.0)
                shortChannels[key] = previous.first + evidence.chosen * weight to previous.second + evidence.skipped * weight
            }
        }
        val explore = settings.exploration / 100.0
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
            val relative = keys.mapNotNull { relativeWatch[it] }.maxByOrNull { it.second }
                ?.let { 10.0 * it.first / (2.0 + it.second) } ?: 0.0
            val score = relative + .20 * affinity(topic) + .15 * affinity(best(profile.satisfaction)) +
                .30 * affinity(best(profile.watchRatio) * 8) + .05 * affinity(best(profile.channels)) +
                .05 * freshness + .05 * 50 + .05 * popularity + .15 * choice - penalty - skipPenalty
            val unfamiliar = if (keys.none { (profile.channels[it] ?: 0.0) > 0.0 }) 80.0 else 30.0
            val novelty = .55 * unfamiliar + .30 * freshness + .15 * popularity
            v to (score * (1 - explore) + novelty * explore - penalty * explore)
        }.sortedWith(compareByDescending<Pair<VideoSummary, Double>> { it.second }.thenBy { it.first.id }).toMutableList()
        return diversify(scored.map { it.first }, previous)
    }

    /** Estimate usable inventory, not just candidate count, before deciding to fetch more sources. */
    fun diverseCount(candidates: List<VideoSummary>, previous: List<VideoSummary>): Int =
        diversify(candidates, previous).size

    /** Never append a known same-channel neighbor. Scarce inventory is deferred, not force-published. */
    private fun diversify(ordered: List<VideoSummary>, previous: List<VideoSummary>): List<VideoSummary> {
        val pool = ordered.toMutableList()
        val result = mutableListOf<VideoSummary>()
        val recent = ArrayDeque(previous.takeLast(9))
        val keys = (ordered + recent).associate { it.id to it.channelKeys() }
        val terms = (ordered + recent).associate { it.id to words(it.title) }
        fun matches(a: VideoSummary, b: VideoSummary): Boolean = keys.getValue(a.id).any { it in keys.getValue(b.id) }
        while (pool.isNotEmpty()) {
            fun eligible(v: VideoSummary, gap: Int, cap: Boolean): Boolean =
                recent.takeLast(gap).none { matches(v, it) } &&
                    (!cap || recent.count { matches(v, it) } < 2)
            val next = pool.indexOfFirst { v -> eligible(v, 3, true) && recent.takeLast(4).none {
                titleSimilarity(terms.getValue(v.id), terms.getValue(it.id)) >= .85
            } }.takeIf { it >= 0 }
                ?: pool.indexOfFirst { eligible(it, 3, true) }.takeIf { it >= 0 }
                ?: pool.indexOfFirst { eligible(it, 2, true) }.takeIf { it >= 0 }
                ?: pool.indexOfFirst { eligible(it, 1, true) }.takeIf { it >= 0 }
                ?: pool.indexOfFirst { eligible(it, 1, false) }.takeIf { it >= 0 }
                ?: break
            val video = pool.removeAt(next)
            result.add(video)
            recent.addLast(video)
            if (recent.size > 9) recent.removeFirst()
        }
        return result
    }
}
