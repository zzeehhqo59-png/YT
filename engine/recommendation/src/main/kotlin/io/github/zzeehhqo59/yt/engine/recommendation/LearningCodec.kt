package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.util.Base64

/** No playback URLs, resume positions, thumbnails or credentials in learning storage. */
internal object LearningCodec {
    private fun enc(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
    private fun dec(value: String) = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    fun videos(rows: Collection<LearnedVideo>): Set<String> = rows.sortedByDescending { it.at }.take(500).map { row ->
        val v = row.video
        listOf(v.id, row.at.toString(), if (row.completed) "1" else "0", enc(v.title.take(300)),
            enc(v.channelName.take(180)), enc(v.channelUrl.orEmpty().take(512)), if (v.isShort) "1" else "0").joinToString("|")
    }.toSet()
    fun decodeVideos(rows: Set<String>): Map<String, LearnedVideo> = rows.take(500).mapNotNull { raw ->
        runCatching {
            val p = raw.split('|')
            require(p.size == 7 && p[0].matches(Regex("[A-Za-z0-9_-]{11}")))
            val at = p[1].toLong(); require(at > 0)
            val v = VideoSummary(p[0], dec(p[3]), dec(p[4]), null, null,
                isShort = p[6] == "1", channelUrl = dec(p[5]).ifBlank { null })
            v.id to LearnedVideo(v, at, p[2] == "1")
        }.getOrNull()
    }.toMap()
    fun searches(rows: Map<String, Long>): Set<String> = rows.entries.sortedByDescending { it.value }.take(100)
        .map { enc(it.key.take(300)) + "|" + it.value }.toSet()
    fun decodeSearches(rows: Set<String>): Map<String, Long> = rows.take(100).mapNotNull { raw ->
        runCatching {
            val p = raw.split('|'); require(p.size == 2)
            val q = dec(p[0]); val at = p[1].toLong()
            require(q.isNotBlank() && at > 0); q to at
        }.getOrNull()
    }.toMap()
}
