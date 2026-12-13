package io.github.zzeehhqo59.yt.feature.search

import io.github.zzeehhqo59.yt.engine.extractor_api.VideoExtractor
import io.github.zzeehhqo59.yt.core.cache.CachePolicy
import io.github.zzeehhqo59.yt.core.model.VideoPage

/** Short-lived memory-only first-page cache. Never persists search terms. */
class SearchRepository(private val extractor: VideoExtractor) {
    private data class Cached(val page: VideoPage, val time: Long)
    private val cache = LinkedHashMap<String, Cached>(16, 0.75f, true)

    fun trimMemory() = synchronized(cache) { cache.clear() }

    suspend fun suggestions(query: String): List<String> = extractor.suggestions(query)

    suspend fun search(query: String, continuation: String? = null, refresh: Boolean = false): VideoPage {
        if (continuation != null) return extractor.search(query, continuation)
        if (!refresh) synchronized(cache) {
            val hit = cache[query]
            if (hit != null && System.nanoTime() - hit.time < CachePolicy.FRESH_MS * 1_000_000L) return hit.page
        }
        val page = extractor.search(query)
        synchronized(cache) {
            cache[query] = Cached(page, System.nanoTime())
            while (cache.size > 12) cache.remove(cache.keys.first())
        }
        return page
    }
}
