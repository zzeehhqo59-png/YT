package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.net.URI
import java.util.Locale
import kotlin.math.pow

data class WatchEvidence(val millis: Long, val duration: Long, val at: Long)

data class ShortEvidence(val chosen: Int, val skipped: Int, val at: Long)

data class LearnedVideo(val video: VideoSummary, val at: Long, val completed: Boolean = false)

data class RecommendationSettings(
    val enabled: Boolean = true,
    val resetAt: Long = 0,
    val hidden: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
    val watch: Map<String, WatchEvidence> = emptyMap(),
    val shorts: Map<String, ShortEvidence> = emptyMap(),
    val learnedVideos: Map<String, LearnedVideo> = emptyMap(),
    val learnedSearches: Map<String, Long> = emptyMap(),
    val learningReady: Boolean = true,
    val avoidRepeat: Boolean = true,
    val repeatDays: Int = 0,
    val exploration: Int = 35,
    val refreshAt: Long = 0,
    val shortTermResetAt: Long = 0,
    val hiddenFeedTopics: Set<String> = emptySet()
) {
    val feedPolicy get() = listOf(enabled, resetAt, avoidRepeat, repeatDays, exploration, refreshAt, shortTermResetAt)
    fun allows(video: VideoSummary) = video.id !in hidden &&
        video.channelKeys().none { it in blocked }
}

internal fun channelKey(url: String?): String? = runCatching {
    val u = URI(requireNotNull(url))
    require(u.scheme == "https" && u.host?.lowercase(Locale.ROOT) in setOf("youtube.com", "www.youtube.com", "m.youtube.com"))
    val path = u.path.trimEnd('/')
    val id = path.substringAfter("/channel/", "")
    if (id.matches(Regex("UC[A-Za-z0-9_-]+"))) "channel/" + id
    else path.takeIf { it.startsWith("/@") || it.startsWith("/user/") || it.startsWith("/c/") }?.lowercase(Locale.ROOT)
}.getOrNull()

internal fun VideoSummary.channelKeys(): Set<String> = setOfNotNull(channelKey(channelUrl),
    channelName.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { "name:" + it.take(180) })

fun canBlockChannel(video: VideoSummary): Boolean = channelKey(video.channelUrl) != null

object RecommendationFormula {
    const val DAY_MS = 86_400_000.0
    fun decay(weight: Double, at: Long, now: Long): Double {
        val days = ((now.toDouble() - at.toDouble()) / DAY_MS).coerceAtLeast(0.0)
        return weight * (0.6 * 2.0.pow(-days / 7.0) + 0.4 * 2.0.pow(-days / 90.0))
    }

    /** Home weights from the approved design; features normalized to 0..100. */
    fun home(interest: Double, satisfaction: Double, watch: Double, channel: Double,
             fresh: Double, context: Double, popularity: Double, penalty: Double = 0.0): Double =
        (listOf(interest, satisfaction, watch, channel, fresh, context, popularity)
            .zip(listOf(25, 20, 20, 15, 10, 5, 5))
            .sumOf { (feature, weight) -> feature.coerceIn(0.0, 100.0) * weight / 100 } -
            penalty.coerceIn(0.0, 40.0)).coerceIn(0.0, 100.0)
}
