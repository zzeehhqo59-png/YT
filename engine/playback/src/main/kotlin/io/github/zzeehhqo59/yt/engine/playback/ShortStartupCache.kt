package io.github.zzeehhqo59.yt.engine.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import io.github.zzeehhqo59.yt.core.model.PlaybackOption
import io.github.zzeehhqo59.yt.core.model.SourceKind
import kotlinx.coroutines.*
import java.io.File

/** Process-scoped temporary LRU. Playback only reads the warmed ranges; it never caches whole videos. */
@androidx.annotation.OptIn(UnstableApi::class)
internal object ShortStartupCache {
    private const val CAPACITY = 24L * 1024 * 1024
    @Volatile private var cache: SimpleCache? = null
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val keyFactory = androidx.media3.datasource.cache.CacheKeyFactory { spec ->
        java.security.MessageDigest.getInstance("SHA-256").digest(spec.uri.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
    private fun upstream() = DefaultHttpDataSource.Factory().setConnectTimeoutMs(4_000).setReadTimeoutMs(5_000)
        .setAllowCrossProtocolRedirects(false).setUserAgent("YT/0.3 Android")

    private fun initialize(context: Context): SimpleCache = synchronized(this) {
        cache ?: SimpleCache(File(context.applicationContext.cacheDir, "short-startup-v1"),
            LeastRecentlyUsedCacheEvictor(CAPACITY), StandaloneDatabaseProvider(context.applicationContext))
            .also { cache = it }
    }
    fun reader(upstream: DataSource.Factory): DataSource.Factory? = cache?.let {
        CacheDataSource.Factory().setCache(it).setCacheKeyFactory(keyFactory).setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(null).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
    private fun allowed(url: String): Boolean {
        val uri = Uri.parse(url)
        val host = uri.host ?: return false
        return uri.scheme == "https" && uri.userInfo == null && (host == "googlevideo.com" || host.endsWith(".googlevideo.com"))
    }
    suspend fun warm(context: Context, option: PlaybackOption) = withContext(worker) {
        if (option.kind !in setOf(SourceKind.PROGRESSIVE, SourceKind.MERGED)) return@withContext
        val urls = listOfNotNull(option.videoUrl to 512L * 1024,
            option.audioUrl?.let { it to 96L * 1024 })
        try {
            val store = initialize(context)
            for ((url, bytes) in urls) {
                ensureActive()
                if (!allowed(url)) continue
                val source = CacheDataSource.Factory().setCache(store).setCacheKeyFactory(keyFactory).setUpstreamDataSourceFactory(upstream())
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()
                val writer = CacheWriter(source, DataSpec.Builder().setUri(url).setLength(bytes).build(), null, null)
                // Interrupt bounded IO when promoted, swiped away or sent to background.
                runInterruptible { writer.cache() }
            }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { /* Cache is opportunistic; direct playback remains available. */ }
    }
}
