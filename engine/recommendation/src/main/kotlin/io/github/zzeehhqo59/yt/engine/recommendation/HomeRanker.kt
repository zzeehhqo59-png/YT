package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlin.math.log10
import kotlin.math.pow

internal enum class CandidateSource(val quota: Int) {
    RELATED(14), SUBSCRIPTION(10), TOPIC(8), DISCOVERY(4), EXPLORE(4)
}
internal data class Candidate(val video: VideoSummary, val source: CandidateSource)

internal object HomeRanker {
    fun rank(candidates: List<Candidate>, profile: InterestProfile, settings: RecommendationSettings, now: Long): List<VideoSummary> {
        val ranked = candidates.filter { settings.allows(it.video) }.distinctBy { it.video.id }.map { c ->
            val v = c.video
            val keys = v.channelKeys()
            fun best(map: Map<String, Double>) = keys.mapNotNull { map[it] }.maxByOrNull { kotlin.math.abs(it) } ?: 0.0
            val terms = words(v.title)
            val topic = terms.mapNotNull { profile.terms[it] }.sortedByDescending { kotlin.math.abs(it) }.take(4).sum()
            val interest = affinity(topic)
            val satisfaction = affinity(best(profile.satisfaction))
            val watch = affinity(best(profile.watchRatio) * 8)
            val channel = affinity(best(profile.channels))
            val fresh = v.publishedAtMillis?.takeIf { it in 1..now }?.let {
                100 * 2.0.pow(-(now - it) / RecommendationFormula.DAY_MS / 30)
            } ?: 50.0
            val popularity = v.viewCount?.takeIf { it >= 0 }?.let {
                (log10(it.toDouble() + 1) * 12.5).coerceIn(0.0, 100.0)
            } ?: 50.0
            val context = when (c.source) {
                CandidateSource.RELATED, CandidateSource.TOPIC -> 75.0
                CandidateSource.SUBSCRIPTION -> 65.0
                else -> 50.0
            }
            val penalty = if (v.id in profile.disliked) 40.0 else if (v.id in profile.watched) 35.0 else 0.0
            val explore = settings.exploration / 100.0
            val unfamiliar = if (keys.none { (profile.channels[it] ?: 0.0) > 0.0 }) 80.0 else 30.0
            val novelty = .55 * unfamiliar + .30 * fresh + .15 * popularity - penalty
            val relevance = RecommendationFormula.home(interest, satisfaction, watch, channel, fresh, context, popularity, penalty)
            c to (relevance * (1 - explore) + novelty * explore)
        }.sortedWith(compareByDescending<Pair<Candidate, Double>> { it.second }.thenBy { it.first.video.id }).toMutableList()
        val output = mutableListOf<Candidate>()
        val counts = mutableMapOf<String, Int>()
        fun key(c: Candidate) = channelKey(c.video.channelUrl) ?: c.video.channelName.lowercase()
        while (ranked.isNotEmpty() && output.size < 50) {
            // Give exploration a real slot where available; avoid adjacent same-channel items.
            val explore = (output.size + 1) * settings.exploration / 100 > output.size * settings.exploration / 100
            val preferred = ranked.indexOfFirst { (c, _) ->
                (!explore || c.source == CandidateSource.EXPLORE || c.source == CandidateSource.DISCOVERY) &&
                    (output.lastOrNull()?.let(::key) != key(c)) && (counts[key(c)] ?: 0) < 3
            }
            val diverse = ranked.indexOfFirst { (c, _) -> output.lastOrNull()?.let(::key) != key(c) }
            val next = ranked.removeAt(if (preferred >= 0) preferred else if (diverse >= 0) diverse else 0).first
            output.add(next)
            counts[key(next)] = (counts[key(next)] ?: 0) + 1
        }
        return output.map { it.video }
    }
}
