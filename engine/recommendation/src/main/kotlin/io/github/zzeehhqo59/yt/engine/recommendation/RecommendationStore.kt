package io.github.zzeehhqo59.yt.engine.recommendation

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import io.github.zzeehhqo59.yt.core.diagnostics.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.database.LibrarySnapshot
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.io.IOException

private val Context.recommendationData by preferencesDataStore("yt_recommendation_v1")

/** Independent learning preferences. Neither cache clearing nor library backup changes these. */
class RecommendationStore(context: Context, private val diagnostics: DiagnosticStore) {
    private val data = context.applicationContext.recommendationData
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requests = Channel<suspend () -> Unit>(128)
    private val enabled = booleanPreferencesKey("enabled")
    private val reset = longPreferencesKey("reset_at")
    private val hidden = stringSetPreferencesKey("hidden_videos")
    private val blocked = stringSetPreferencesKey("blocked_channels")
    private val learned = stringSetPreferencesKey("learned_videos_v2")
    private val queries = stringSetPreferencesKey("learned_queries_v2")
    private val migrated = booleanPreferencesKey("learning_migrated_v2")
    private val watch = stringSetPreferencesKey("watch_evidence")
    private val shorts = stringSetPreferencesKey("shorts_evidence")
    private val exposedShorts = stringSetPreferencesKey("shorts_exposed_v1")
    private val sessionExposed = MutableStateFlow<Set<String>>(emptySet())
    private val mutable = MutableStateFlow<RecommendationSettings?>(null)
    val state = mutable.asStateFlow()
    private val failure = MutableStateFlow(false)
    val failed = failure.asStateFlow()

    init {
        scope.launch {
            data.data.retryWhen { error, _ ->
                if (error !is IOException) false else {
                    failure.value = true
                    mutable.value = RecommendationSettings(enabled = false)
                    diagnostics.report(ErrorCode.RECOMMENDATION, Operation.RECOMMENDATION_READ)
                    delay(2_000)
                    true
                }
            }.catch {
                failure.value = true
                mutable.value = RecommendationSettings(enabled = false)
                diagnostics.report(ErrorCode.RECOMMENDATION, Operation.RECOMMENDATION_READ)
            }.collect { p ->
                mutable.value = RecommendationSettings(p[enabled] ?: true, p[reset] ?: 0,
                    p[hidden].orEmpty(), p[blocked].orEmpty(), decode(p[watch].orEmpty()), decodeShorts(p[shorts].orEmpty()),
                    LearningCodec.decodeVideos(p[learned].orEmpty()), LearningCodec.decodeSearches(p[queries].orEmpty()), p[migrated] == true)
            }
        }
        scope.launch {
            for (request in requests) {
                try { request(); failure.value = false }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    failure.value = true
                    diagnostics.report(ErrorCode.RECOMMENDATION, Operation.RECOMMENDATION_WRITE)
                }
            }
        }
    }

    private fun submit(action: suspend () -> Unit) {
        if (requests.trySend(action).isFailure) {
            failure.value = true
            diagnostics.report(ErrorCode.RECOMMENDATION, Operation.RECOMMENDATION_WRITE)
        }
    }
    fun setEnabled(value: Boolean) = submit {
        data.edit { p ->
            if ((p[enabled] ?: true) != value) {
                p[enabled] = value
                // Keep prior learning; events while disabled are not recorded.
            }
        }
    }
    fun clearHiddenVideos() = submit { data.edit { it.remove(hidden) } }
    fun clearBlockedChannels() = submit { data.edit { it.remove(blocked) } }
    fun resetLearning() = submit {
        data.edit { p ->
            p[reset] = System.currentTimeMillis()
            p.remove(watch); p.remove(shorts); p.remove(hidden); p.remove(blocked)
            p.remove(learned); p.remove(queries); p[migrated] = true
        }
    }
    /** One-time migration before exposing history deletion. Never re-import erased history after reset. */
    suspend fun initializeLearning(snapshot: LibrarySnapshot) {
        if (!snapshot.loaded) return
        data.edit { p ->
            if (p[migrated] == true) return@edit
            val cutoff = p[reset] ?: 0L
            if (p[enabled] != false) {
                val old = snapshot.history.filter { it.watchedAt > cutoff }.take(500)
                    .map { LearnedVideo(it.video.summary(), it.watchedAt, it.completed) }
                p[learned] = LearningCodec.videos(old)
                p[queries] = LearningCodec.searches(snapshot.searches.filter { it.searchedAt > cutoff }.associate { it.query to it.searchedAt })
            }
            p[migrated] = true
        }
    }

    fun recordVisit(video: VideoSummary, completed: Boolean, at: Long = System.currentTimeMillis()) {
        if (state.value?.enabled != true || !video.id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        submit {
            data.edit { p ->
                if (p[enabled] == false || at <= (p[reset] ?: 0)) return@edit
                val rows = LearningCodec.decodeVideos(p[learned].orEmpty()).toMutableMap()
                val prior = rows[video.id]
                rows[video.id] = LearnedVideo(video, at, completed || prior?.completed == true)
                p[learned] = LearningCodec.videos(rows.values)
            }
        }
    }
    fun recordSearch(query: String, at: Long = System.currentTimeMillis()) {
        val clean = query.trim().take(300)
        if (state.value?.enabled != true || clean.isBlank()) return
        submit {
            data.edit { p ->
                if (p[enabled] == false || at <= (p[reset] ?: 0)) return@edit
                val rows = LearningCodec.decodeSearches(p[queries].orEmpty()).toMutableMap()
                rows[clean] = at
                p[queries] = LearningCodec.searches(rows)
            }
        }
    }
    fun hide(video: VideoSummary) = submit {
        if (!video.id.matches(Regex("[A-Za-z0-9_-]{11}"))) return@submit
        data.edit { p ->
            val previous = p[hidden].orEmpty()
            require(previous.size < 2000 || video.id in previous)
            p[hidden] = previous + video.id
        }
    }
    fun block(video: VideoSummary) {
        val key = channelKey(video.channelUrl) ?: return
        submit {
            data.edit { p ->
                val previous = p[blocked].orEmpty()
                require(previous.size < 1000 || key in previous)
                p[blocked] = previous + key
            }
        }
    }

    /** Exposure tracking is independent of personalization. Persist recent settled clips. */
    fun markShortExposed(id: String) {
        if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        sessionExposed.update { (it + id).takeLastIds(4000) }
        val at = System.currentTimeMillis()
        submit {
            data.edit { p ->
                val rows = p[exposedShorts].orEmpty().mapNotNull { row ->
                    val key = row.substringBefore('|')
                    val time = row.substringAfter('|', "").toLongOrNull()
                    if (key.matches(Regex("[A-Za-z0-9_-]{11}")) && time != null) key to time else null
                }.toMap().toMutableMap()
                rows[id] = at
                p[exposedShorts] = rows.entries.sortedByDescending { it.value }.take(4000)
                    .map { "${it.key}|${it.value}" }.toSet()
            }
        }
    }

    suspend fun exposedShortIds(): Set<String> {
        val persisted = try { data.data.first()[exposedShorts].orEmpty() }
            catch (_: IOException) { emptySet() }
        return persisted.mapTo(hashSetOf()) { it.substringBefore('|') } + sessionExposed.value
    }
    private fun Set<String>.takeLastIds(limit: Int) = toList().takeLast(limit).toSet()

    /** Small bounded per-video evidence; no stream URLs, no upload. */
    fun recordWatch(id: String, deltaMs: Long, durationMs: Long, at: Long) {
        if (state.value?.enabled != true || !id.matches(Regex("[A-Za-z0-9_-]{11}")) ||
            deltaMs !in 1..10_000 || durationMs <= 0) return
        submit {
            data.edit { p ->
                if (p[enabled] == false || at <= (p[reset] ?: 0)) return@edit
                val rows = decode(p[watch].orEmpty()).toMutableMap()
                val old = rows[id]
                val total = ((old?.millis ?: 0) + deltaMs).coerceAtMost(durationMs.coerceAtMost(86_400_000L))
                rows[id] = WatchEvidence(total, durationMs, at)
                p[watch] = rows.entries.sortedByDescending { it.value.at }.take(500).map { (key, item) ->
                    "$key|${item.millis}|${item.duration}|${item.at}"
                }.toSet()
            }
        }
    }

    /** Only deliberate swipes after actual playback; one observation per visit, bounded. */
    fun recordShortVisit(id: String, chosen: Boolean, at: Long) {
        if (state.value?.enabled != true || !id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        submit {
            data.edit { p ->
                if (p[enabled] == false || at <= (p[reset] ?: 0)) return@edit
                val rows = decodeShorts(p[shorts].orEmpty()).toMutableMap()
                val old = rows[id]
                rows[id] = ShortEvidence(((old?.chosen ?: 0) + if (chosen) 1 else 0).coerceAtMost(50),
                    ((old?.skipped ?: 0) + if (chosen) 0 else 1).coerceAtMost(50), at)
                p[shorts] = rows.entries.sortedByDescending { it.value.at }.take(500).map { (key, item) ->
                    "$key|${item.chosen}|${item.skipped}|${item.at}"
                }.toSet()
            }
        }
    }

    private fun decodeShorts(values: Set<String>): Map<String, ShortEvidence> = values.asSequence().take(500).mapNotNull { value ->
        val parts = value.split('|')
        if (parts.size != 4 || !parts[0].matches(Regex("[A-Za-z0-9_-]{11}"))) return@mapNotNull null
        val chosen = parts[1].toIntOrNull() ?: return@mapNotNull null
        val skipped = parts[2].toIntOrNull() ?: return@mapNotNull null
        val at = parts[3].toLongOrNull() ?: return@mapNotNull null
        if (chosen !in 0..50 || skipped !in 0..50 || chosen + skipped == 0 || at <= 0) null
        else parts[0] to ShortEvidence(chosen, skipped, at)
    }.toMap()

    private fun decode(values: Set<String>): Map<String, WatchEvidence> = values.asSequence().take(500).mapNotNull { value ->
        val parts = value.split('|')
        if (parts.size != 4 || !parts[0].matches(Regex("[A-Za-z0-9_-]{11}"))) return@mapNotNull null
        val ms = parts[1].toLongOrNull() ?: return@mapNotNull null
        val duration = parts[2].toLongOrNull() ?: return@mapNotNull null
        val at = parts[3].toLongOrNull() ?: return@mapNotNull null
        if (ms <= 0 || duration <= 0 || ms > duration || at <= 0) null else parts[0] to WatchEvidence(ms, duration, at)
    }.toMap()
}
