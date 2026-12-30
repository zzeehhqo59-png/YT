package io.github.zzeehhqo59.yt.engine.playback

import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind

object QualitySelector {
    fun adaptive(option: PlaybackOption) = option.kind == SourceKind.DASH || option.kind == SourceKind.HLS

    /** An auto-selected original can use the matching native track on a manifest.
     * A specific external track needs a separate audio URL. Never silently swap it for muxed audio. */
    fun forAudio(options: List<PlaybackOption>, separate: Boolean, manual: Boolean): List<PlaybackOption> {
        if (!separate) return options
        return options.filter { it.kind == SourceKind.MERGED || (!manual && adaptive(it)) }.ifEmpty { options }
    }

    /**
     * Auto uses Media3 adaptive selection for a real DASH/HLS manifest. If no manifest
     * is available (or it failed), use a conservative fixed source, normally <=720p.
     * Manual preference is independent of temporary fallbacks and stream IDs.
     */
    fun choose(options: List<PlaybackOption>, requestedHeight: Int? = null,
               allowAdaptive: Boolean = true, preferAdaptive: Boolean = false): PlaybackOption? {
        val manifest = if (allowAdaptive) options.firstOrNull { it.kind == SourceKind.DASH }
            ?: options.firstOrNull { it.kind == SourceKind.HLS } else null
        if ((requestedHeight == null || preferAdaptive) && manifest != null) return manifest
        val fixed = options.filter { !adaptive(it) && it.height != null }
        if (requestedHeight != null) {
            fixed.firstOrNull { it.height == requestedHeight }?.let { return it }
            // Manifest tracks may provide the requested resolution even when direct streams do not.
            if (manifest != null) return manifest
        }
        val limit = requestedHeight ?: 720
        return fixed.filter { requireNotNull(it.height) <= limit }.maxByOrNull { requireNotNull(it.height) }
            ?: fixed.minByOrNull { requireNotNull(it.height) }
            ?: manifest
    }
}
