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
    private data class PersonalSource(val source: CandidateSource, val key: String)
    private data class PersonalCursor(val source: PersonalSource, val token: String)
    private val personalCursors = ArrayDeque<PersonalCursor>()
    private var personalNext: String? = null
    private var personalGeneration = 0L
    private var personalRotation = 0

    /** Home has only interest-derived sources; public discovery is a separate route. */
    suspend fun personalizedHome(continuation: String?, library: LibrarySnapshot,
                                 settings: RecommendationSettings): VideoPage {
        val now = clock()
        val profile = withContext(Dispatchers.Default) { buildProfile(library, settings, now) }
        if (!settings.enabled || !profile.hasSignals) {
            personalCursors.clear(); personalNext = null
            return VideoPage(emptyList(), null)
        }
        val personalSettings = settings.copy(exploration = 0)
        suspend fun fetch(source: PersonalSource, token: String? = null): VideoPage {
            val operation = when (source.source) {
                CandidateSource.RELATED -> Operation.HOME_RELATED
                CandidateSource.SUBSCRIPTION -> Operation.HOME_SUBSCRIPTION
                CandidateSource.TOPIC -> Operation.HOME_TOPIC
                else -> error("Non-personalized source in Home")
            }
            val startedAt = System.nanoTime()
            val page = when (source.source) {
                CandidateSource.RELATED -> extractor.related(source.key, token)
                CandidateSource.SUBSCRIPTION -> extractor.channelUploads(source.key, token)
                CandidateSource.TOPIC -> extractor.search(source.key, token)
                else -> error("Non-personalized source in Home")
            }
            coroutineContext.ensureActive()
            diagnostics.observe(operation, (System.nanoTime() - startedAt) / 1_000_000L, page.items.size)
            return page
        }
        if (continuation != null) {
            if (continuation != personalNext || personalCursors.isEmpty()) return VideoPage(emptyList(), null)
            val cursor = personalCursors.first()
            // Do not consume a cursor until its request completes successfully.
            val page = fetch(cursor.source, cursor.token)
            val ranked = withContext(Dispatchers.Default) {
                HomeRanker.rank(page.items.map { Candidate(it, cursor.source.source) }, profile, personalSettings, now)
            }
            coroutineContext.ensureActive()
            personalCursors.removeFirst()
            page.continuation?.takeIf { it != cursor.token }?.let { personalCursors.addLast(PersonalCursor(cursor.source, it)) }
            personalNext = personalCursors.takeIf { it.isNotEmpty() }?.let { "home:" + (++personalGeneration) }
            return VideoPage(ranked, personalNext)
        }
        personalCursors.clear(); personalNext = null
        val rotation = personalRotation++
        fun pick(items: List<String>, type: CandidateSource): PersonalSource? =
            items.takeIf { it.isNotEmpty() }?.let { PersonalSource(type, it[Math.floorMod(rotation, it.size)]) }
        val sources = listOfNotNull(pick(profile.seeds, CandidateSource.RELATED),
            pick(profile.subscriptions, CandidateSource.SUBSCRIPTION), pick(profile.queries, CandidateSource.TOPIC))
        val candidates = mutableListOf<Candidate>()
        val nextCursors = ArrayDeque<PersonalCursor>()
        var lastFailure: Exception? = null
        for (source in sources) {
            try {
                val page = fetch(source)
                coroutineContext.ensureActive()
                candidates += page.items.filter(settings::allows).take(source.source.quota).map { Candidate(it, source.source) }
                page.continuation?.let { nextCursors.addLast(PersonalCursor(source, it)) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) {
                coroutineContext.ensureActive()
                lastFailure = failure
                val kind = (failure as? ExtractionFailure)?.kind
                diagnostics.report(when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    else -> ErrorCode.EXTRACTION
                }, Operation.RECOMMENDATION_FEED)
                if (kind == FailureKind.NETWORK || kind == FailureKind.RATE_LIMITED) break
            }
        }
        if (candidates.isEmpty() && lastFailure != null) throw lastFailure
        val ranked = withContext(Dispatchers.Default) { HomeRanker.rank(candidates, profile, personalSettings, now) }
        coroutineContext.ensureActive()
        personalCursors.addAll(nextCursors)
        personalNext = personalCursors.takeIf { it.isNotEmpty() }?.let { "home:" + (++personalGeneration) }
        return VideoPage(ranked, personalNext)
    }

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
