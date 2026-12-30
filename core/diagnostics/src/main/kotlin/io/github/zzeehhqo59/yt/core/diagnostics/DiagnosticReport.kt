package io.github.zzeehhqo59.yt.core.diagnostics

import java.time.Instant
import java.util.UUID

/** Versioned, deliberately allowlisted serialization; no arbitrary message, URL, ID or user text field. */
object DiagnosticReport {
    private val buildPattern = Regex("[0-9A-Za-z._-]{1,40}")
    internal fun validBuild(value: String) = buildPattern.matches(value)
    fun format(events: List<DiagnosticEvent>, buildLabel: String): String = buildString {
        appendLine("YT RESEARCH REPORT v1")
        appendLine("Current build: " + buildLabel.filter { !it.isISOControl() }.take(120))
        appendLine("Recorded events: " + events.size.coerceAtMost(200))
        appendLine("Local observations only; missing records do not establish success.")
        appendLine("Duration=elapsed ms; bytes=completed track size (may include resumed bytes); counts=returned items.")
        for (e in events.take(200)) {
            append(Instant.ofEpochMilli(e.timestampMillis)); append(" | "); append(e.build)
            e.androidApi?.let { append(" | API "); append(it) }
            append(" | "); append(e.outcome.name); append(" | "); append(e.code.id); append(" | "); append(e.operation.name)
            e.incident?.let { append(" | "); append(it.summary()) }
            e.reason?.let { append(" | reason="); append(it.name) }
            e.durationMillis?.let { append(" | elapsed_ms="); append(it) }
            e.byteCount?.let { append(" | bytes="); append(it) }
            e.itemCount?.let {
                append(when (e.operation) {
                    Operation.PLAY_DROPPED_FRAMES -> " | dropped_frames="
                    Operation.PLAY_AUTO_STEP_DOWN -> " | height_px="
                    Operation.PLAY_REBUFFER -> " | stalls="
                    else -> " | items="
                })
                append(it)
            }
            append(" | trace="); appendLine(e.traceId)
        }
    }.trimEnd()

    internal fun encode(event: DiagnosticEvent): String = listOf(
        event.code.name, event.operation.name, event.traceId, event.timestampMillis,
        event.durationMillis ?: "", event.byteCount ?: "", event.outcome.name, event.reason?.name ?: "",
        event.itemCount ?: "", event.build, event.androidApi ?: ""
    ).joinToString("\t") + (event.incident?.let { "\t" + it.encode() } ?: "")

    internal fun decode(line: String): DiagnosticEvent? = runCatching {
        require(line.length <= 512)
        val p = line.split('\t')
        require(p.size in 11..12 && validBuild(p[9]))
        val trace = UUID.fromString(p[2]).toString()
        require(trace == p[2])
        fun number(i: Int): Long? = p[i].takeIf { it.isNotEmpty() }?.toLong()?.also { require(it >= 0) }
        DiagnosticEvent(ErrorCode.valueOf(p[0]), Operation.valueOf(p[1]), trace,
            requireNotNull(number(3)), number(4), number(5), DiagnosticOutcome.valueOf(p[6]),
            p[7].takeIf { it.isNotEmpty() }?.let(DiagnosticReason::valueOf),
            number(8)?.also { require(it <= Int.MAX_VALUE) }?.toInt(), p[9],
            number(10)?.also { require(it in 1..1000) }?.toInt(), p.getOrNull(11)?.let { Incident.decode(it) })
    }.getOrNull()
}
