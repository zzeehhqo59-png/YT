package io.github.zzeehhqo59.yt.feature.shorts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.engine.extractor_api.*
import io.github.zzeehhqo59.yt.engine.recommendation.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ShortsFeedState(
    val items: List<VideoSummary> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val limited: Boolean = false,
    val exhausted: Boolean = false
)

class ShortsFeedViewModel(private val extractor: VideoExtractor, private val source: ShortsProvider,
                          private val library: LocalLibrary, private val recommendations: RecommendationStore,
                          private val diagnostics: DiagnosticStore) : ViewModel() {
    private val mutable = MutableStateFlow(ShortsFeedState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var active = false
    private var thai = false
    private var rotation = 0
    private val cursors = linkedMapOf<String, String?>()
    private val seenChannels = linkedSetOf<String>()
    private val discovered = ArrayDeque<String>()
    private var cooldownUntil = 0L
    private var policy: Pair<Boolean, Long>? = null

    init {
        viewModelScope.launch {
            recommendations.state.collect { settings ->
                if (settings == null) return@collect
                val next = settings.enabled to settings.resetAt
                if (policy != null && policy != next) {
                    reset()
                    if (active) more()
                }
                policy = next
                mutable.update { it.copy(items = it.items.filter(settings::allows)) }
            }
        }
    }

    fun activate(languageThai: Boolean) {
        if (thai != languageThai) { thai = languageThai; reset() }
        active = true
        if (mutable.value.items.isEmpty() && !mutable.value.loading) more()
    }

    fun deactivate() {
        active = false
        job?.cancel()
        job = null
        mutable.update { it.copy(loading = false) }
    }

    fun refresh() { reset(); if (active) more() }
    fun trimMemory() { /* Keep the bounded feed and cursor while navigating or using a file picker. */ }

    private fun reset() {
        job?.cancel()
        job = null
        cursors.clear(); seenChannels.clear(); discovered.clear()
        rotation = 0
        mutable.value = ShortsFeedState()
    }

    fun more() {
        if (!active || job?.isActive == true || mutable.value.exhausted) return
        if (android.os.SystemClock.elapsedRealtime() < cooldownUntil) {
            mutable.update { it.copy(loading = false, limited = true, error = ErrorCode.RATE_LIMITED.id) }
            return
        }
        if (mutable.value.items.size >= MAX_ITEMS) { mutable.update { it.copy(exhausted = true) }; return }
        mutable.update { it.copy(loading = true, error = null, limited = false) }
        job = viewModelScope.launch {
            val candidates = linkedMapOf<String, VideoSummary>()
            var failure: Exception? = null
            try {
                val prefs = recommendations.state.filterNotNull().first()
                val local = library.state.first { it.loaded || it.error != null }
                val excluded = recommendations.exposedShortIds().toMutableSet().apply { if (prefs.enabled) addAll(prefs.learnedVideos.keys) }
                val fixed = if (thai) listOf("shorts ไทย", "shorts ทำอาหาร", "shorts ท่องเที่ยว", "shorts สัตว์", "shorts เกม", "shorts วิทยาศาสตร์", "shorts ตลก", "shorts ดนตรี")
                    else listOf("shorts", "shorts cooking", "shorts travel", "shorts animals", "shorts gaming", "shorts science", "shorts comedy", "shorts music")
                val personal = if (prefs.enabled && local.loaded) prefs.learnedSearches.entries.filter { it.value > prefs.resetAt }.sortedByDescending { it.value }
                    .take(3).map { it.key.take(80) + " shorts" } else emptyList()
                val queries = (fixed + personal).distinct()
                val turn = rotation++
                val query = queries[Math.floorMod(turn, queries.size)]
                fun collect(items: List<VideoSummary>) {
                    val seenIds = mutable.value.items.mapTo(hashSetOf()) { it.id }
                    val perChannel = candidates.values.groupingBy { it.channelName.trim().lowercase() }.eachCount().toMutableMap()
                    for (video in items) {
                        if (candidates.size >= 80) break
                        if (!video.isShort || !prefs.allows(video) || video.id in excluded || video.id in seenIds || video.id in candidates) continue
                        val key = video.channelName.trim().lowercase()
                        if (key.isNotBlank() && (perChannel[key] ?: 0) >= 4) continue
                        candidates[video.id] = video
                        perChannel[key] = (perChannel[key] ?: 0) + 1
                    }
                }
                fun discover(items: List<VideoSummary>) {
                    items.mapNotNull { channelId(it.channelUrl) }.distinct().forEach { id ->
                        if (id !in seenChannels && id !in discovered && discovered.size < 32) discovered.addLast(id)
                    }
                }
                suspend fun request(block: suspend () -> Unit): Boolean = try {
                    block(); currentCoroutineContext().ensureActive(); true
                } catch (cancel: CancellationException) { throw cancel }
                catch (e: Exception) {
                    failure = e
                    val kind = (e as? ExtractionFailure)?.kind
                    kind != FailureKind.NETWORK && kind != FailureKind.RATE_LIMITED
                }
                var proceed = request {
                    val page = extractor.search(query, cursors[query])
                    currentCoroutineContext().ensureActive()
                    cursors[query] = page.continuation
                    collect(page.items)
                    discover(page.items)
                }
                // If the first source only returns previously seen clips, try distinct sources before declaring an empty page.
                for (offset in 1..3) {
                    if (!proceed || candidates.size >= 12 || offset >= queries.size) break
                    val alternate = queries[Math.floorMod(turn + offset, queries.size)]
                    proceed = request {
                        val page = extractor.search(alternate, cursors[alternate])
                        currentCoroutineContext().ensureActive()
                        cursors[alternate] = page.continuation
                        collect(page.items)
                        discover(page.items)
                    }
                }
                val subscribed = if (prefs.enabled) local.subscriptions.filter { it.subscribedAt > prefs.resetAt }
                    .filter { prefs.allows(VideoSummary("", "", it.name, null, null, channelUrl = it.url)) }
                    .map { it.id }.filter { it !in seenChannels }.take(2) else emptyList()
                val channels = (subscribed + discovered.take(4)).distinct().take(if (candidates.size >= 10) 1 else 3)
                for (id in channels) {
                    if (!proceed || candidates.size >= 24) break
                    val previousFailure = failure
                    proceed = request {
                        val key = "channel:" + id
                        val page = source.channelShorts(id, cursors[key])
                        currentCoroutineContext().ensureActive()
                        collect(page.items)
                        if (page.continuation == null) { seenChannels.add(id); discovered.remove(id); cursors.remove(key) }
                        else cursors[key] = page.continuation
                    }
                    // A failed/nonexistent channel is not retried endlessly.
                    if (failure !== previousFailure && proceed) { seenChannels.add(id); discovered.remove(id) }
                }
                while (seenChannels.size > 128) seenChannels.remove(seenChannels.first())
                while (cursors.size > 48) cursors.remove(cursors.keys.first())
                val latest = recommendations.state.value ?: prefs
                val existing = mutable.value.items.filter(latest::allows)
                val ranked = withContext(Dispatchers.Default) {
                    ShortsRanker.rank(candidates.values.filterNot { it.id in excluded }, library.state.value, latest, System.currentTimeMillis(), existing)
                }
                currentCoroutineContext().ensureActive()
                val merged = (existing + ranked).distinctBy { it.id }.take(MAX_ITEMS)
                val kind = (failure as? ExtractionFailure)?.kind
                val limited = kind == FailureKind.RATE_LIMITED
                if (limited) cooldownUntil = android.os.SystemClock.elapsedRealtime() + 60_000
                val code = when (kind) {
                    FailureKind.NETWORK -> ErrorCode.NETWORK
                    FailureKind.RATE_LIMITED -> ErrorCode.RATE_LIMITED
                    FailureKind.EXPIRED_PAGE -> ErrorCode.EXPIRED_PAGE
                    else -> ErrorCode.SHORTS
                }
                if (kind == FailureKind.EXPIRED_PAGE) cursors.clear()
                val error = if (failure != null && (merged.size == existing.size || limited))
                    diagnostics.report(code, Operation.SHORTS_FEED).code.id else null
                mutable.value = ShortsFeedState(merged, error = error, limited = limited,
                    exhausted = merged.size >= MAX_ITEMS)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                mutable.update { it.copy(loading = false, error = diagnostics.report(ErrorCode.SHORTS, Operation.SHORTS_FEED).code.id) }
            }
        }
    }

    private companion object { const val MAX_ITEMS = 120 }
}

internal fun channelId(url: String?): String? = runCatching {
    val uri = java.net.URI(requireNotNull(url))
    require(uri.scheme == "https" && uri.host in setOf("youtube.com", "www.youtube.com", "m.youtube.com"))
    val id = uri.path.trimEnd('/').removePrefix("/")
    id.takeIf { it.matches(Regex("channel/UC[A-Za-z0-9_-]+")) || it.matches(Regex("@[A-Za-z0-9_.-]+")) }
}.getOrNull()
