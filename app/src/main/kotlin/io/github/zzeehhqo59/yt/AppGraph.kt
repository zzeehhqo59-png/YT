package io.github.zzeehhqo59.yt

import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.engine.extractor_newpipe.NewPipeAdapter

/** One provider for the process. NewPipe's initialization is process-global. */
internal object AppGraph {
    val diagnostics = DiagnosticStore()
    val extractor by lazy { NewPipeAdapter(BuildConfig.EXTRACTOR_VERSION) }
}
