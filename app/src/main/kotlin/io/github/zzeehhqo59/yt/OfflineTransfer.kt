package io.github.zzeehhqo59.yt

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Response
import org.json.JSONObject

internal data class DownloadTrack(val name: String, val url: String, val key: String)
internal class DownloadTransferUnsupported : Exception()
internal class DownloadTransferNoSpace : Exception()

/** Pure transport/file layer, with the production host policy enforced by its injected requester. */
internal class OfflineTransfer(
    private val request: (String, Long?, Long?, String?) -> Response,
    private val maxTrackBytes: Long = 4L * 1024 * 1024 * 1024
) {
    /** Bounded sequential ranges on the same representation; resume across attempts requires a strong ETag. */
    suspend fun transfer(dir: File, track: DownloadTrack, progress: suspend (Long, Long) -> Unit): Long {
        val final = File(dir, track.name + ".media")
        val part = File(dir, track.name + ".part")
        val meta = File(dir, track.name + ".json")
        val previous = runCatching { JSONObject(meta.readText()) }.getOrNull()
        val previousKey = previous?.optString("key")
        val previousTotal = previous?.optLong("total") ?: 0L
        var validator = strongDownloadEtag(previous?.optString("etag"))
        if (previousKey == track.key && previousTotal in 1..maxTrackBytes && final.isFile && final.length() == previousTotal) return previousTotal
        if (final.exists() && !final.delete()) throw IOException("old track")
        var written = if (previousKey == track.key && validator != null && previousTotal in 1..maxTrackBytes &&
            part.length() in 1 until previousTotal) part.length() else 0L
        var total = if (written > 0L) previousTotal else 0L
        if (written == 0L) { part.delete(); meta.delete(); validator = null }
        var fullOnly = false
        var restarted = false
        val buffer = ByteArray(128 * 1024)
        java.io.RandomAccessFile(part, "rw").use { output ->
            output.setLength(written)
            while (total == 0L || written < total) {
                currentCoroutineContext().ensureActive()
                val start = written
                val end = if (total > 0L) minOf(total - 1, start + DOWNLOAD_RANGE_BYTES - 1) else start + DOWNLOAD_RANGE_BYTES - 1
                request(track.url, if (fullOnly) null else start, if (fullOnly) null else end, validator).use { response ->
                    val code = response.code
                    if (!fullOnly && start == 0L && (code == 400 || code == 416)) {
                        // Some origins do not accept range requests. Try ordinary streaming once.
                        fullOnly = true
                    } else {
                        val body = response.body ?: throw IOException("empty response")
                        val type = response.header("Content-Type").orEmpty().substringBefore(";").trim().lowercase(java.util.Locale.ROOT)
                        if (type.isNotEmpty() && !type.startsWith("video/") && !type.startsWith("audio/") && type != "application/octet-stream")
                            throw DownloadTransferUnsupported()
                        if (response.header("Content-Encoding")?.lowercase(java.util.Locale.ROOT) !in setOf(null, "identity"))
                            throw IOException("unexpected encoding")
                        val tag = strongDownloadEtag(response.header("ETag"))
                        val length = body.contentLength()
                        val responseEnd: Long
                        if (code == 206 && !fullOnly) {
                            val range = checkedDownloadRange(response.header("Content-Range"), start, end, length, total, maxTrackBytes)
                            if (range == null || (start > 0L && validator != tag)) {
                                output.setLength(0); meta.delete()
                                throw IOException("range or validator changed")
                            }
                            total = range.total
                            responseEnd = range.end + 1
                        } else if (code == 200) {
                            if (length !in 1..maxTrackBytes) throw DownloadTransferUnsupported()
                            if (start > 0L) {
                                if (restarted) throw IOException("range ignored repeatedly")
                                restarted = true
                                output.setLength(0); written = 0L
                            }
                            total = length
                            responseEnd = total
                            fullOnly = true
                        } else throw IOException("HTTP $code")
                        if (dir.usableSpace < total - written + 64L * 1024 * 1024) throw DownloadTransferNoSpace()
                        if (written == 0L) {
                            validator = tag
                            meta.writeText(JSONObject().put("key", track.key).put("total", total).put("etag", tag ?: "").toString())
                        }
                        output.seek(written)
                        body.byteStream().use { input ->
                            while (written < responseEnd) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), responseEnd - written).toInt())
                                if (n < 0) throw IOException("incomplete range")
                                if (n == 0) continue
                                output.write(buffer, 0, n)
                                written += n
                                progress(written, total)
                            }
                            if (input.read() != -1) throw IOException("range exceeds declared length")
                        }
                    }
                }
            }
            output.fd.sync()
        }
        if (written != total || part.length() != total) throw IOException("incomplete")
        Files.move(part.toPath(), final.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return total
    }
}
