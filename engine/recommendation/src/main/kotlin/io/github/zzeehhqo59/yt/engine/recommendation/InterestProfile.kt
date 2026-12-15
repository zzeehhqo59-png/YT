package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.exp

internal data class InterestProfile(
    val channels: Map<String, Double>,
    val terms: Map<String, Double>,
    val satisfaction: Map<String, Double>,
    val watchRatio: Map<String, Double>,
    val watched: Set<String>,
    val seeds: List<String>,
    val subscriptions: List<String>,
    val queries: List<String>,
    val disliked: Set<String> = emptySet()
) {
    val hasSignals get() = seeds.isNotEmpty() || subscriptions.isNotEmpty() || queries.isNotEmpty() || disliked.isNotEmpty()
}

internal fun words(text: String): Set<String> {
    val value = text.take(300).lowercase(Locale.ROOT)
    val it = BreakIterator.getWordInstance(Locale("th"))
    it.setText(value)
    val result = linkedSetOf<String>()
    var start = it.first()
    var end = it.next()
    while (end != BreakIterator.DONE && result.size < 24) {
        val word = value.substring(start, end).trim()
        if (word.length >= 2 && word.any { c -> c.isLetter() } && word !in STOP_WORDS) result.add(word)
        start = end; end = it.next()
    }
    // Preserve Thai word boundaries while offering bounded overlap for compound spellings.
    val terms = result.toList()
    for (term in terms) {
        if (term.none { it in '\u0E01'..'\u0E5B' && it.isLetter() }) continue
        for (i in 0..(term.length - 3)) {
            if (result.size >= 48) break
            val part = term.substring(i, i + 3)
            if (part.all { it in '\u0E01'..'\u0E5B' }) result.add("th:" + part)
        }
    }
    return result
}

/** Keep internal matching tokens out of outbound search queries. */
internal fun inferredTerms(terms: Map<String, Double>): String =
    terms.entries.filter { it.value > 0 && !it.key.startsWith("th:") }
        .sortedByDescending { it.value }.take(3).joinToString(" ") { it.key }

private val STOP_WORDS = setOf("the", "and", "for", "with", "video", "official", "ของ", "และ", "กับ", "ที่", "ใน", "จาก")

internal fun buildProfile(library: LibrarySnapshot, settings: RecommendationSettings, now: Long): InterestProfile {
    val channels = mutableMapOf<String, Double>()
    val terms = mutableMapOf<String, Double>()
    val satisfaction = mutableMapOf<String, Double>()
    val watch = mutableMapOf<String, Double>()
    val watched = linkedSetOf<String>()
    val watchCounts = mutableMapOf<String, Int>()
    val seeds = linkedMapOf<String, Double>()
    val disliked = linkedSetOf<String>()
    fun recent(at: Long) = at > settings.resetAt && at <= now
    fun shortTermFactor(at: Long): Double = if (at <= settings.shortTermResetAt && at > settings.shortTermResetAt - 14 * 86_400_000L) .15 else 1.0
    fun add(map: MutableMap<String, Double>, key: String, weight: Double) {
        map[key] = (map[key] ?: 0.0) + weight
    }
    fun video(v: VideoSummary, weight: Double, at: Long) {
        if (!settings.allows(v) || !recent(at)) return
        val decayed = RecommendationFormula.decay(weight, at, now)
        v.channelKeys().forEach { add(channels, it, decayed) }
        words(v.title).forEach { add(terms, it, decayed) }
        if (weight > 0) add(seeds, v.id, decayed)
    }
    if (settings.enabled && library.loaded) {
        settings.learnedVideos.values.sortedByDescending { it.at }.take(500).forEach { row ->
            val v = row.video
            if (recent(row.at) && settings.allows(v)) {
                watched.add(v.id)
                // Existing resume positions are not watch time; only new measured evidence is used.
                val evidence = settings.watch[v.id]?.takeIf { recent(it.at) }
                val ratio = evidence?.takeIf { it.duration > 0 }?.let { (it.millis.toDouble() / it.duration).coerceIn(0.0, 1.0) }
                video(v, (1.0 + 6.0 * (ratio ?: 0.0)) * shortTermFactor(row.at), row.at)
                if (ratio != null) v.channelKeys().forEach {
                    add(watch, it, ratio * shortTermFactor(row.at))
                    watchCounts[it] = (watchCounts[it] ?: 0) + 1
                }
            }
        }
        library.saved.take(250).forEach { row ->
            val v = row.video.summary()
            if (recent(row.savedAt) && settings.allows(v)) {
                val weight = when (row.kind) {
                    "LIKE" -> 8.0
                    "DISLIKE" -> -8.0
                    else -> 5.0
                }
                if (row.kind == "DISLIKE") disliked.add(v.id)
                video(v, weight, row.savedAt)
                v.channelKeys().forEach { add(satisfaction, it, RecommendationFormula.decay(weight, row.savedAt, now)) }
            }
        }
        library.playlists.take(50).flatMap { it.orderedVideos.take(100) }.distinctBy { it.video.id }.take(250)
            .forEach { video(it.video.summary(), 5.0, it.addedAt) }
        library.subscriptions.take(250).filter { recent(it.subscribedAt) }.forEach { row ->
            val v = VideoSummary("", "", row.name, null, null, channelUrl = row.url)
            if (settings.allows(v)) v.channelKeys().forEach { add(channels, it, 10.0) }
        }
        settings.learnedSearches.entries.sortedByDescending { it.value }.take(30).filter { recent(it.value) }.forEach { row ->
            words(row.key).forEach { add(terms, it, RecommendationFormula.decay(3.0 * shortTermFactor(row.value), row.value, now)) }
        }
    }
    val subscriptions = if (settings.enabled && library.loaded) library.subscriptions.filter {
        recent(it.subscribedAt) && channelKey(it.url) !in settings.blocked
    }.take(20).map { it.id } else emptyList()
    val queries = if (settings.enabled && library.loaded) settings.learnedSearches.entries.sortedByDescending { it.value }.filter { recent(it.value) && shortTermFactor(it.value) == 1.0 }
        .map { it.key.trim().take(100) }.filter { it.isNotBlank() }.distinct().take(10) else emptyList()
    val inferredQuery = inferredTerms(terms)
    val topicQueries = if (queries.isEmpty() && inferredQuery.isNotBlank()) listOf(inferredQuery) else queries
    return InterestProfile(channels, terms, satisfaction, watch.mapValues { (key, sum) -> sum / (watchCounts[key] ?: 1) }, watched,
        seeds.entries.filter { it.key !in disliked }.sortedByDescending { it.value }.take(20).map { it.key }, subscriptions, topicQueries, disliked)
}

internal fun affinity(weight: Double) = (50.0 + 50.0 * kotlin.math.sign(weight) * (1.0 - exp(-kotlin.math.abs(weight) / 12.0)))
