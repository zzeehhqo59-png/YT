package io.github.zzeehhqo59.yt.engine.playback

import io.github.zzeehhqo59.yt.core.model.PlaybackOption

object QualitySelector {
    /** Restore a previous choice after a URL refresh. Otherwise prefer up to 720p. */
    fun choose(options: List<PlaybackOption>, requestedId: String? = null, requestedHeight: Int? = null): PlaybackOption? {
        options.firstOrNull { it.id == requestedId }?.let { return it }
        requestedHeight?.let { height -> options.firstOrNull { it.height == height }?.let { return it } }
        val fixed = options.filter { it.height != null }
        val limit = requestedHeight ?: 720
        return fixed.filter { requireNotNull(it.height) <= limit }.maxByOrNull { requireNotNull(it.height) }
            ?: fixed.minByOrNull { requireNotNull(it.height) }
            ?: options.firstOrNull()
    }
}
