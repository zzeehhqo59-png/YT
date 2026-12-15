package io.github.zzeehhqo59.yt

internal const val DOWNLOAD_RANGE_BYTES = 2L * 1024 * 1024
internal data class DownloadRange(val end: Long, val total: Long)

internal fun strongDownloadEtag(value: String?): String? =
    value?.takeIf { it.length >= 2 && it.startsWith("\"") && it.endsWith("\"") && '\r' !in it && '\n' !in it }

internal fun checkedDownloadRange(header: String?, start: Long, requestedEnd: Long, length: Long,
                                  knownTotal: Long, maxTotal: Long): DownloadRange? {
    val match = Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(header.orEmpty()) ?: return null
    val actualStart = match.groupValues[1].toLongOrNull() ?: return null
    val actualEnd = match.groupValues[2].toLongOrNull() ?: return null
    val total = match.groupValues[3].toLongOrNull() ?: return null
    if (total !in 1..maxTotal || start < 0 || start >= total || requestedEnd < start ||
        actualStart != start || actualEnd != minOf(requestedEnd, total - 1) ||
        length != actualEnd - start + 1 || (knownTotal > 0 && knownTotal != total)) return null
    return DownloadRange(actualEnd, total)
}

internal fun remainingSeconds(bytes: Long, total: Long, rate: Long): Long? =
    if (total <= 0 || rate <= 0 || bytes !in 0..total) null
    else ((total - bytes).toDouble() / rate).let { kotlin.math.ceil(it).toLong() }
