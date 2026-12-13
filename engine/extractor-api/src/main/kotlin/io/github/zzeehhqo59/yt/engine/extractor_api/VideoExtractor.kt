package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.core.model.VideoSummary

/**
 * Initial contract. Implementations must keep upstream types and pagination tokens opaque.
 * Continuations are opaque, provider-owned and valid only within the current session.
 */
interface VideoExtractor {
    val providerVersion: String
    suspend fun suggestions(query: String): List<String> = emptyList()
    suspend fun search(query: String, continuation: String? = null): VideoPage
    suspend fun related(videoId: String, continuation: String? = null): VideoPage
    suspend fun channelUploads(channelId: String, continuation: String? = null): VideoPage
    suspend fun videoSummary(videoId: String): VideoSummary
}
