package io.github.zzeehhqo59.yt.core.cache

import android.content.Context
import android.os.storage.StorageManager
import java.io.File

/** One instance per process, metadata only. IO callers invoke maintenance off the main thread. */
class CacheManager(context: Context) {
    private val app = context.applicationContext
    private val root = app.cacheDir
    @Volatile private var current = CachePolicy.budget(root.usableSpace, null)
    val budget: CachePolicy.Budget get() = current
    val home = FeedDiskCache(File(root, "yt-home-v2"), maxEntries = CachePolicy.HOME_KEYS,
        budget = { current.home })
    val subscriptions = FeedDiskCache(File(root, "yt-subscriptions-v1"), maxEntries = CachePolicy.SUBSCRIPTION_KEYS,
        budget = { current.subscriptions })
    @Synchronized fun refreshBudget(): CachePolicy.Budget {
        val storage = app.getSystemService(StorageManager::class.java)
        val quota = runCatching { storage?.let { it.getCacheQuotaBytes(it.getUuidForPath(root)) } }.getOrNull()
        current = CachePolicy.budget(root.usableSpace, quota)
        return current
    }
    fun maintain() {
        refreshBudget()
        // Obsolete app-owned metadata from v0.5.3/4; not user data.
        File(root, "yt-home-v1").deleteRecursively()
        home.maintain()
        subscriptions.maintain()
    }
}
