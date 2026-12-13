package io.github.zzeehhqo59.yt

import android.app.ActivityManager
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.zzeehhqo59.yt.core.cache.CacheBudget
import io.github.zzeehhqo59.yt.core.cache.FeedCache
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import kotlinx.coroutines.*
import java.io.File

/** One shared resource policy, one Coil loader, no periodic cleaning service. */
class YtApplication : Application(), ImageLoaderFactory {
    private val startupBudget by lazy { CacheBudget.current(this) }
    private val maintenance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cleanup: Job? = null
    internal val homeCache by lazy {
        FeedCache(File(cacheDir, "yt-home-v1"), budget = {
            minOf(startupBudget.home, CacheBudget.current(this).home)
        })
    }
    internal val subscriptionCache by lazy {
        FeedCache(File(cacheDir, "yt-subscriptions-v1"), budget = {
            minOf(startupBudget.subscriptions, CacheBudget.current(this).subscriptions)
        }, maxEntries = 24)
    }

    override fun onCreate() {
        super.onCreate()
        maintainCaches()
    }

    internal fun maintainCaches() {
        if (cleanup?.isActive == true) return
        cleanup = maintenance.launch {
            for (cache in listOf(homeCache, subscriptionCache)) {
                try { cache.prune() }
                catch (_: Exception) { AppGraph.diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
            }
            // No disk cache this session when the OS budget is exhausted.
            if (startupBudget.images == 0L) File(cacheDir, "image_cache").deleteRecursively()
        }
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        return ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(if (lowRam) 0.08 else 0.15).build() }
            .diskCache {
                val budget = startupBudget.images
                if (budget <= 0L) null
                else DiskCache.Builder().directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(budget).build()
            }
            .build()
    }
}
