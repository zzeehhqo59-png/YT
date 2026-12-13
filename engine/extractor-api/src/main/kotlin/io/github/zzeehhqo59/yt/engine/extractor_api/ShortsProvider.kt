package io.github.zzeehhqo59.yt.engine.extractor_api

import io.github.zzeehhqo59.yt.core.model.VideoPage

/** Verified channel Shorts tab, not a private YouTube recommendation endpoint. */
interface ShortsProvider {
    suspend fun channelShorts(channelId: String, continuation: String? = null): VideoPage
}
