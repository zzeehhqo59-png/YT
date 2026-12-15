package io.github.zzeehhqo59.yt

import android.content.Context
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore
import io.github.zzeehhqo59.yt.core.cache.CacheManager
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.engine.extractor_newpipe.NewPipeAdapter

/** One provider for the process. NewPipe's initialization is process-global. */
internal object AppGraph {
    val diagnostics = DiagnosticStore(capacity = 200, build = BuildConfig.VERSION_NAME, androidApi = android.os.Build.VERSION.SDK_INT)
    @Volatile private var local: LocalLibrary? = null
    fun library(context: Context): LocalLibrary = local ?: synchronized(this) {
        local ?: LocalLibrary(context.applicationContext, diagnostics).also { local = it }
    }
    @Volatile private var caches: CacheManager? = null
    fun cache(context: Context): CacheManager = caches ?: synchronized(this) {
        caches ?: CacheManager(context).also { caches = it }
    }
    @Volatile private var rec: RecommendationStore? = null
    fun recommendations(context: Context): RecommendationStore = rec ?: synchronized(this) {
        rec ?: RecommendationStore(context.applicationContext, diagnostics).also { rec = it }
    }
    val extractor by lazy { NewPipeAdapter(BuildConfig.EXTRACTOR_VERSION) }
}
