package io.github.zzeehhqo59.yt.engine.recommendation

import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoPage
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import kotlinx.coroutines.*
import kotlin.coroutines.coroutineContext

/** Bounded sequential requests: provider already serializes extraction. No background polling. */
class RecommendationEngine(private val extractor: VideoExtractor,
                           private val diagnostics: DiagnosticStore,
                           private val clock: () -> Long = System::currentTimeMillis) {
    private var generation = 0
    private var previousHomeIds = emptySet<String>()
    suspend fun home(query: String, explore: String, continuation: String?, library: LibrarySnapshot,
                     settings: RecommendationSettings,
                     onDiscovery: suspend (VideoPage) -> Unit = {}): VideoPage {
        val now = clock()
        val profile = withContext(Dispatchers.Default) { buildProfile(library, settings, now) }
        if (!settings.enabled || !profile.hasSignals) {
            val page = extractor.search(query, continuation)
            if (continuation == null) onDiscovery(page)
            val allowed = page.items.filter(settings::allows)
            val ordered = if (continuation == null) allowed.sortedBy { it.id in previousHomeIds } else allowed
            if (continuation == null) previousHomeIds = ordered.take(40).mapTo(hashSetOf()) { it.id }
            return VideoPage(ordered, page.continuation)
        }
        if (continuation != null) {
            val page = extractor.search(query, continuation)
            return withContext(Dispatchers.Default) {
                VideoPage(HomeRanker.rank(page.items.map { Candidate(it, CandidateSource.DISCOVERY) }, profile, settings, now),
                    page.continuation)
            }
        }
        // The stable discovery continuation always belongs to the fixed discovery query.
        val base = extractor.search(query)
        coroutineContext.ensureActive()
        onDiscovery(base)
        val pools = linkedMapOf(CandidateSource.DISCOVERY to base.items)
        val rotate = generation++
        val recentIds = previousHomeIds
        suspend fun add(source: CandidateSource, fetch: suspend () -> VideoPage): Boolean {
            return try {
                val page = fetch()
                coroutineContext.ensureActive()
                pools[source] = page.items
                true
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                val kind = (failure as? ExtractionFailure)?.kind
                diagnostics.report(when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    else -> ErrorCode.EXTRACTION
                }, Operation.RECOMMENDATION_FEED)
                kind != FailureKind.NETWORK && kind != FailureKind.RATE_LIMITED
            }
        }
        fun <T> pick(list: List<T>): T? = list.takeIf { it.isNotEmpty() }?.let { it[Math.floorMod(rotate, it.size)] }
        var proceed = true
        pick(profile.seeds)?.let { id -> proceed = add(CandidateSource.RELATED) { extractor.related(id) } }
        if (proceed) pick(profile.subscriptions)?.let { id -> proceed = add(CandidateSource.SUBSCRIPTION) { extractor.channelUploads(id) } }
        if (proceed) pick(profile.queries)?.let { term -> proceed = add(CandidateSource.TOPIC) { extractor.search(term) } }
        if (proceed && explore != query) add(CandidateSource.EXPLORE) { extractor.search(explore) }
        return withContext(Dispatchers.Default) {
            // Quotas are target pool proportions; redistribute unused slots among available sources.
            val selected = pools.flatMap { (source, items) ->
                val discovery = source == CandidateSource.DISCOVERY || source == CandidateSource.EXPLORE
                val scale = if (discovery) 1.0 + settings.exploration / 25.0 else (1.0 - settings.exploration / 125.0)
                val quota = (source.quota * scale).toInt().coerceAtLeast(1)
                items.filter(settings::allows).sortedBy { it.id in recentIds }.take(quota).map { Candidate(it, source) }
            }.distinctBy { it.video.id }.toMutableList()
            val ids = selected.mapTo(hashSetOf()) { it.video.id }
            pools.forEach { (source, items) ->
                items.asSequence().filter(settings::allows).filter { ids.add(it.id) }.take((40 - selected.size).coerceAtLeast(0))
                    .forEach { selected.add(Candidate(it, source)) }
            }
            val ranked = HomeRanker.rank(selected, profile, settings, now)
            val ordered = ranked.sortedBy { it.id in recentIds }
            previousHomeIds = ordered.mapTo(hashSetOf()) { it.id }
            VideoPage(ordered, base.continuation)
        }
    }
}
