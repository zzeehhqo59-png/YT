package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.VideoSummary

/** Explicit queue is independent of recommendations. Only user actions reorder it. */
internal class PlaybackQueue {
    private val rows = mutableListOf<VideoSummary>()
    private val recent = LinkedHashSet<String>()
    val items: List<VideoSummary> get() = rows.toList()

    fun clear() { rows.clear(); recent.clear() }
    fun played(id: String) {
        recent.remove(id)
        recent.add(id)
        while (recent.size > 200) recent.remove(recent.first())
    }
    fun add(video: VideoSummary, activeId: String?, next: Boolean = false): Boolean {
        if (video.id == activeId) return false
        val existing = rows.indexOfFirst { it.id == video.id }
        if (existing >= 0) {
            if (!next || existing == 0) return false
            rows.add(0, rows.removeAt(existing))
            return true
        }
        if (rows.size >= 500) return false
        if (next) rows.add(0, video) else rows.add(video)
        return true
    }
    fun replace(videos: List<VideoSummary>) {
        clear()
        rows.addAll(videos.distinctBy { it.id }.take(500))
    }
    fun remove(id: String) { rows.removeAll { it.id == id } }
    fun move(id: String, delta: Int) {
        val index = rows.indexOfFirst { it.id == id }
        val target = index + delta
        if (index >= 0 && target in rows.indices) rows.add(target, rows.removeAt(index))
    }
    fun pop(): VideoSummary? = if (rows.isEmpty()) null else rows.removeAt(0)
    fun take(id: String): VideoSummary? {
        val index = rows.indexOfFirst { it.id == id }
        return if (index < 0) null else rows.removeAt(index)
    }
    fun suggested(related: List<VideoSummary>, activeId: String?, allowed: (VideoSummary) -> Boolean): VideoSummary? =
        related.firstOrNull { it.id != activeId && it.id !in recent && !it.membersOnly && !it.isShort && allowed(it) }
}
