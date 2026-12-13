package io.github.zzeehhqo59.yt.core.cache

/** Pure policy; units are bytes and milliseconds. Quota includes other Android-owned caches. */
object CachePolicy {
    const val MIB = 1024L * 1024
    const val MAX_TOTAL = 64 * MIB
    const val MAX_FEED = MIB
    const val MAX_IMAGES = 48 * MIB
    const val FRESH_MS = 5 * 60_000L
    const val TTL_MS = 24 * 60 * 60_000L
    const val MAX_ITEMS = 50
    const val HOME_KEYS = 6
    const val SUBSCRIPTION_KEYS = 64
    data class Budget(val total: Long, val home: Long, val subscriptions: Long, val images: Long)
    fun budget(freeBytes: Long, quotaBytes: Long?): Budget {
        val total = minOf(MAX_TOTAL, freeBytes.coerceAtLeast(0) / 1000,
            quotaBytes?.coerceAtLeast(0) ?: MAX_TOTAL)
        val metadata = minOf(MAX_FEED, total / 8)
        // Leave room for code cache and temporary files; this is an owned-cache budget.
        val images = minOf(MAX_IMAGES, (total - 2 * metadata - minOf(MIB, total / 8)).coerceAtLeast(0))
        return Budget(total, metadata, metadata, images)
    }
    fun trimTarget(budget: Long) = budget.coerceAtLeast(0) * 4 / 5
    fun fresh(savedAt: Long, now: Long) = savedAt in 1..now && now - savedAt <= FRESH_MS
    fun valid(savedAt: Long, now: Long) = savedAt in 1..now && now - savedAt <= TTL_MS
}
