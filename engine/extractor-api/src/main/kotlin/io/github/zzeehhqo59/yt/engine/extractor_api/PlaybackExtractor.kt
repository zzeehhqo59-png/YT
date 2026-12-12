package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.PlaybackPlan

/** Separate contract from search and discovery; implementations return fresh stream URLs. */
interface PlaybackExtractor {
    suspend fun playback(videoId: String): PlaybackPlan
}
