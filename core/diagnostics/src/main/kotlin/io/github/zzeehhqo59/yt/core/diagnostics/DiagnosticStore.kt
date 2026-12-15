package io.github.zzeehhqo59.yt.core.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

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
    TIMING("YT-PERF-001")
}

// Only allow predefined operations. Never log request URLs, tokens or user content.
enum class Operation { READ_THEME, WRITE_THEME, SEARCH, SEARCH_MORE, HOME_FEED, CHANNEL_DETAILS, CHANNEL_UPLOADS, VIDEO_DETAILS, RESOLVE_STREAM, REFRESH_STREAM, PLAY, LOAD_HISTORY, LOCAL_LIBRARY, FEED_CACHE, READ_PLAYBACK_SETTINGS, WRITE_PLAYBACK_SETTINGS, SUBSCRIPTION_FEED, RECOMMENDATION_READ, RECOMMENDATION_WRITE, RECOMMENDATION_FEED, SHORTS_FEED, SHORTS_PREFETCH, COMMENTS, DOWNLOAD_RESOLVE, DOWNLOAD_TRANSFER, DOWNLOAD_ARCHIVE }

data class DiagnosticEvent(
    val code: ErrorCode,
    val operation: Operation,
    val traceId: String,
    val timestampMillis: Long,
    val durationMillis: Long? = null,
    val byteCount: Long? = null
)

class DiagnosticStore(private val capacity: Int = 100) {
    init { require(capacity > 0) }

    private val mutableEvents = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val events: StateFlow<List<DiagnosticEvent>> = mutableEvents.asStateFlow()

    fun report(code: ErrorCode, operation: Operation): DiagnosticEvent {
        val event = DiagnosticEvent(code, operation, UUID.randomUUID().toString(), System.currentTimeMillis())
        mutableEvents.update { (listOf(event) + it).take(capacity) }
        return event
    }

    /** Numeric-only local performance data: no titles, URLs, video IDs or headers. */
    fun timing(operation: Operation, durationMillis: Long, byteCount: Long? = null) {
        val event = DiagnosticEvent(ErrorCode.TIMING, operation, UUID.randomUUID().toString(),
            System.currentTimeMillis(), durationMillis.coerceAtLeast(0L), byteCount?.coerceAtLeast(0L))
        mutableEvents.update { (listOf(event) + it).take(capacity) }
    }
    fun clear() { mutableEvents.value = emptyList() }
}
