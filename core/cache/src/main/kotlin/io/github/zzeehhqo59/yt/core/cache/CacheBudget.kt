package io.github.zzeehhqo59.yt.core.cache

import android.content.Context
import android.os.storage.StorageManager
import java.io.File

data class CacheBudget(val total: Long, val home: Long, val subscriptions: Long, val images: Long) {
    companion object {
        const val MIB = 1024L * 1024
        /** 0.1% of available storage, capped by Android quota and 64 MiB. */
        fun calculate(freeBytes: Long, quotaBytes: Long?): CacheBudget {
            val total = minOf(64 * MIB, freeBytes.coerceAtLeast(0) / 1000,
                quotaBytes?.coerceAtLeast(0) ?: Long.MAX_VALUE)
            val feed = minOf(MIB, total / 8)
            return CacheBudget(total, feed, feed, minOf(48 * MIB, total - feed * 2))
        }

        fun current(context: Context): CacheBudget {
            val dir = context.cacheDir
            val quota = runCatching {
                val storage = requireNotNull(context.getSystemService(StorageManager::class.java))
                storage.getCacheQuotaBytes(storage.getUuidForPath(dir))
            }.getOrNull()
            return calculate(dir.usableSpace, quota)
        }
    }
}

object CachePolicy {
    const val FRESH_MS = 5 * 60 * 1000L
    const val TTL_MS = 24 * 60 * 60 * 1000L
    fun fresh(savedAt: Long, now: Long) = savedAt > 0 && now >= savedAt && now - savedAt <= FRESH_MS
    fun valid(savedAt: Long, now: Long) = savedAt > 0 && now >= savedAt && now - savedAt <= TTL_MS
    fun trimTarget(budget: Long) = budget.coerceAtLeast(0) * 4 / 5
}
