package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.PlaybackOption

/** Explicit queue is independent of recommendations. Only user actions reorder it. */
internal class PlaybackQueue {
    private val rows = mutableListOf<VideoSummary>()
    private val recent = LinkedHashSet<String>()
    val items: List<VideoSummary> get() = rows.toList()

    // Session-only navigation. Keep local playback local; never retain network media URLs here.
    class Previous(val video: VideoSummary, val local: PlaybackOption?)
    private val history = ArrayDeque<Previous>()
    val hasPrevious get() = history.isNotEmpty()

    fun rememberCurrent(video: VideoSummary, local: PlaybackOption?) {
        history.addLast(Previous(video, local))
        if (history.size > 50) history.removeFirst()
    }

    fun previous(current: VideoSummary): Previous? {
        val prior = history.lastOrNull() ?: return null
        // Preserve the entire upcoming queue including the item we are leaving.
        if (rows.size >= 500 && rows.none { it.id == current.id || it.id == prior.video.id }) return null
        remove(prior.video.id)
        remove(current.id)
        rows.add(0, current)
        return history.removeLast()
    }

    fun clear() { rows.clear(); recent.clear(); history.clear() }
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
