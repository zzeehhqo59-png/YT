package io.github.zzeehhqo59.yt.core.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

enum class ErrorCode(val id: String) {
    SETTINGS_READ("YT-APP-001"),
    SETTINGS_WRITE("YT-APP-002"),
    NETWORK("YT-NET-001"),
    EXTRACTION("YT-EXT-001"),
    RATE_LIMITED("YT-NET-002"),
    EXPIRED_PAGE("YT-EXT-002"),
    PLAYBACK("YT-PLY-001"),
    NO_PLAYABLE_STREAM("YT-PLY-002"),
    STREAM_REFRESH("YT-PLY-003"),
    DATABASE("YT-DB-001"),
    CACHE_READ("YT-CCH-001"),
    CACHE_WRITE("YT-CCH-002"),
    RECOMMENDATION("YT-REC-001"),
    SHORTS("YT-SHT-001"),
    PREFETCH("YT-PRE-001"),
    TIMING("YT-PERF-001"),
    DOWNLOAD("YT-DL-001"),
    INCIDENT("YT-CRASH-001"),
    OBSERVATION("YT-OBS-001")
}

// Only allow predefined operations. Never log request URLs, tokens or user content.
enum class Operation { READ_THEME, WRITE_THEME, SEARCH, SEARCH_MORE, HOME_FEED, CHANNEL_DETAILS, CHANNEL_UPLOADS, VIDEO_DETAILS, RESOLVE_STREAM, REFRESH_STREAM, PLAY, LOAD_HISTORY, LOCAL_LIBRARY, FEED_CACHE, READ_PLAYBACK_SETTINGS, WRITE_PLAYBACK_SETTINGS, SUBSCRIPTION_FEED, RECOMMENDATION_READ, RECOMMENDATION_WRITE, RECOMMENDATION_FEED, SHORTS_FEED, SHORTS_PREFETCH, COMMENTS, DOWNLOAD_RESOLVE, DOWNLOAD_TRANSFER, DOWNLOAD_ARCHIVE, DOWNLOAD_FINALIZE, PLAY_READY, SHORTS_SEARCH, SHORTS_CHANNEL, HOME_RELATED, HOME_SUBSCRIPTION, HOME_TOPIC, PLAY_REBUFFER, PLAY_DROPPED_FRAMES, PLAY_AUTO_STEP_DOWN, APP_CRASH, NATIVE_CRASH, APP_ANR, LOW_MEMORY_EXIT }

enum class DiagnosticOutcome { ERROR, SUCCESS, EMPTY, RETRY, CANCELLED, OBSERVED }
enum class DiagnosticReason { NETWORK, RATE_LIMITED, EXPIRED_PAGE, PROVIDER, UNSUPPORTED, NO_SPACE, WAITING_WIFI, FOREGROUND, IO, ARCHIVE_UNAVAILABLE, UNKNOWN }
enum class DiagnosticStorage { MEMORY_ONLY, LOADING, PENDING, SAVED, UNAVAILABLE }

data class DiagnosticEvent(
    val code: ErrorCode,
    val operation: Operation,
    val traceId: String,
    val timestampMillis: Long,
    val durationMillis: Long? = null,
    val byteCount: Long? = null,
    val outcome: DiagnosticOutcome = if (code == ErrorCode.TIMING || code == ErrorCode.OBSERVATION) DiagnosticOutcome.SUCCESS else DiagnosticOutcome.ERROR,
    val reason: DiagnosticReason? = null,
    val itemCount: Int? = null,
    val build: String = "unknown",
    val androidApi: Int? = null,
    val incident: Incident? = null
)

/** Bounded local research records. Persisted snapshots contain only typed fields, never raw exception text. */
class DiagnosticStore(private val capacity: Int = 100, private val build: String = "unknown",
                      private val androidApi: Int? = null, private val clock: () -> Long = System::currentTimeMillis) {
    init { require(capacity in 1..200); require(DiagnosticReport.validBuild(build)) }
    private val lock = Any()
    private val mutableEvents = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = mutableEvents.asStateFlow()
    private val mutableStorage = MutableStateFlow(DiagnosticStorage.MEMORY_ONLY)
    val storage: StateFlow<DiagnosticStorage> = mutableStorage.asStateFlow()
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private var attached = false
    private var generation = 0L
    private var clearGeneration = 0L

    private fun retained(rows: List<DiagnosticEvent>): List<DiagnosticEvent> {
        val now = clock()
        val recent = rows.filter { it.timestampMillis in (now - 7L * 86_400_000L)..now }
            .distinctBy { it.traceId }.sortedByDescending { it.timestampMillis }
        // A busy Shorts session must not evict the last crash before the user opens Research.
        val reserved = recent.filter { it.code == ErrorCode.INCIDENT }.take(minOf(5, capacity / 10))
        return (reserved + recent).distinctBy { it.traceId }.take(capacity).sortedByDescending { it.timestampMillis }
    }

    /** Call once per process. Loading, coalescing and atomic writes run off the UI thread. */
    fun attach(scope: CoroutineScope, disk: DiagnosticDisk,
               recover: () -> List<DiagnosticEvent> = { emptyList() },
               acknowledge: () -> Unit = {}) {
        synchronized(lock) {
            if (attached) return
            attached = true
            mutableStorage.value = DiagnosticStorage.LOADING
        }
        scope.launch(Dispatchers.IO) {
            val startingClear = synchronized(lock) { clearGeneration }
            val pending = runCatching { recover() }.getOrDefault(emptyList())
            var needsAck = true
            val restored = try { disk.read() } catch (_: Exception) { null }
            // Preserve an unreadable snapshot until the user explicitly clears it.
            // Reports remain copyable in memory and storage status is visible.
            val unreadable = restored == null
            synchronized(lock) {
                if (startingClear == 0L && clearGeneration == startingClear)
                    mutableEvents.value = retained(mutableEvents.value + pending + restored.orEmpty())
                generation++
                mutableStorage.value = DiagnosticStorage.PENDING
                changes.trySend(Unit)
            }
            for (signal in changes) {
                val (version, snapshot, canWrite) = synchronized(lock) {
                    val rows = retained(mutableEvents.value)
                    mutableEvents.value = rows
                    Triple(generation, rows, !unreadable || clearGeneration > 0)
                }
                val saved = canWrite && try { disk.write(snapshot); true } catch (_: Exception) { false }
                if (saved && needsAck) {
                    needsAck = false
                    runCatching { acknowledge() }
                }
                synchronized(lock) {
                    if (generation == version) mutableStorage.value = if (saved) DiagnosticStorage.SAVED else DiagnosticStorage.UNAVAILABLE
                }
            }
        }
    }

    fun report(code: ErrorCode, operation: Operation, reason: DiagnosticReason? = null,
               durationMillis: Long? = null, outcome: DiagnosticOutcome = DiagnosticOutcome.ERROR): DiagnosticEvent =
        record(code, operation, durationMillis, null, outcome, reason, null)

    fun timing(operation: Operation, durationMillis: Long, byteCount: Long? = null) {
        record(ErrorCode.TIMING, operation, durationMillis, byteCount, DiagnosticOutcome.SUCCESS, null, null)
    }

    fun observe(operation: Operation, durationMillis: Long, itemCount: Int,
                outcome: DiagnosticOutcome = if (itemCount == 0) DiagnosticOutcome.EMPTY else DiagnosticOutcome.SUCCESS) {
        record(ErrorCode.OBSERVATION, operation, durationMillis, null, outcome, null, itemCount)
    }

    private fun record(code: ErrorCode, operation: Operation, elapsed: Long?, bytes: Long?,
                       outcome: DiagnosticOutcome, reason: DiagnosticReason?, count: Int?): DiagnosticEvent {
        val event = DiagnosticEvent(code, operation, UUID.randomUUID().toString(), clock(),
            elapsed?.coerceAtLeast(0L), bytes?.coerceAtLeast(0L), outcome, reason,
            count?.coerceAtLeast(0), build, androidApi)
        synchronized(lock) {
            mutableEvents.value = retained(listOf(event) + mutableEvents.value)
            changed()
        }
        return event
    }
    private fun changed() {
        generation++
        if (attached) {
            mutableStorage.value = DiagnosticStorage.PENDING
            changes.trySend(Unit)
        }
    }
    fun clear() = synchronized(lock) {
        clearGeneration++
        mutableEvents.value = emptyList()
        changed()
    }
}
