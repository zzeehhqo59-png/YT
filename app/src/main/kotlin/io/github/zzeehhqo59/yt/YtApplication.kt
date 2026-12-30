package io.github.zzeehhqo59.yt

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.annotation.ExperimentalCoilApi
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import kotlinx.coroutines.*
import java.io.File

@OptIn(ExperimentalCoilApi::class)
class YtApplication : Application(), ImageLoaderFactory {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var loader: ImageLoader? = null

    override fun onCreate() {
        super.onCreate()
        val crash = CrashResearch(this)
        crash.install()
        AppGraph.diagnostics.attach(scope, io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticDisk(File(filesDir, "diagnostics-v1.txt")),
            crash::recover, crash::acknowledge)
        scope.launch {
            try { AppGraph.cache(this@YtApplication).maintain() }
            catch (_: Exception) { AppGraph.diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .diskCache {
                val budget = AppGraph.cache(this).refreshBudget().images
                if (budget <= 0) null else DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache")).maxSizeBytes(budget).build()
            }
            .build().also { loader = it }

    suspend fun clearImages() {
        loader?.memoryCache?.clear()
        withContext(Dispatchers.IO) { loader?.diskCache?.clear() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) loader?.memoryCache?.clear()
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) scope.launch {
            try { AppGraph.cache(this@YtApplication).maintain() }
            catch (_: Exception) { AppGraph.diagnostics.report(ErrorCode.CACHE_WRITE, Operation.FEED_CACHE) }
        }
    }
    override fun onLowMemory() { super.onLowMemory(); loader?.memoryCache?.clear() }
}
