package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlin.math.abs

/** Compare measured playback with similar-duration Shorts, not resume positions or failed loads. */
internal class ShortsWatchBaseline(settings: RecommendationSettings, now: Long) {
    private data class Sample(val id: String, val ratio: Double, val weight: Double)
    private val buckets = Array(4) { mutableListOf<Sample>() }
    init {
        settings.learnedVideos.values.asSequence().filter { it.video.isShort && settings.allows(it.video) && it.at > settings.resetAt }
            .sortedByDescending { it.at }.take(200).forEach { row ->
                val e = settings.watch[row.video.id] ?: return@forEach
                if (e.at <= settings.resetAt || e.at > now || e.duration <= 0 || e.millis <= 0) return@forEach
                val weight = RecommendationFormula.decay(1.0, e.at, now) *
                    if (e.at <= settings.shortTermResetAt && e.at > settings.shortTermResetAt - 14 * 86_400_000L) .15 else 1.0
                buckets[bucket(e.duration)].add(Sample(row.video.id, (e.millis.toDouble() / e.duration).coerceIn(0.0, 1.0), weight))
            }
    }
    fun relative(id: String, evidence: WatchEvidence): Double {
        if (evidence.duration <= 0 || evidence.millis <= 0) return 0.0
        val peers = buckets[bucket(evidence.duration)].asSequence().filter { it.id != id }.take(40).toList()
        val expected = (2.0 + peers.sumOf { it.ratio * it.weight }) / (4.0 + peers.sumOf { it.weight })
        return ((evidence.millis.toDouble() / evidence.duration).coerceIn(0.0, 1.0) - expected).coerceIn(-.5, .5)
    }
    private fun bucket(duration: Long) = when {
        duration <= 15_000 -> 0
        duration <= 30_000 -> 1
        duration <= 60_000 -> 2
        else -> 3
    }
}

internal fun titleSimilarity(a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val overlap = a.count { it in b }
    return overlap.toDouble() / (a.size + b.size - overlap)
}

/** Derived from positive local learning only; no raw video IDs or internal shingles sent to search. */
fun shortsInterestQueries(settings: RecommendationSettings, now: Long): List<String> {
    if (!settings.enabled || settings.exploration >= 70) return emptyList()
    val chosen = settings.learnedVideos.values.asSequence().filter {
        it.video.isShort && settings.allows(it.video) && it.at > settings.resetAt && it.at <= now &&
            (it.at > settings.shortTermResetAt || it.at <= settings.shortTermResetAt - 14 * 86_400_000L)
    }.mapNotNull { row ->
        val e = settings.watch[row.video.id] ?: return@mapNotNull null
        val visit = settings.shorts[row.video.id]
        if (e.duration <= 0 || e.at <= settings.resetAt || e.at > now || e.millis < 2000 ||
            (visit?.skipped ?: 0) > (visit?.chosen ?: 0)) return@mapNotNull null
        val ratio = (e.millis.toDouble() / e.duration).coerceIn(0.0, 1.0)
        if (ratio < .5) return@mapNotNull null
        row.video.title.replace(Regex("(?i)#(?:shorts?|viral|fyp|reels)\\b"), " ")
            .trim().take(72) to RecommendationFormula.decay(ratio, e.at, now)
    }.sortedByDescending { it.second }.take(20).toList()
    val used = mutableListOf<Set<String>>()
    val result = mutableListOf<String>()
    for ((title, _) in chosen) {
        val terms = words(title)
        if (title.length < 4 || terms.isEmpty() || used.any { titleSimilarity(it, terms) > .65 }) continue
        used.add(terms); result.add("$title shorts")
        if (result.size == 4) break
    }
    return result
}
