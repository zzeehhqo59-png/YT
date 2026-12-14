package io.github.zzeehhqo59.yt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.github.zzeehhqo59.yt.core.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Only public, direct, unprotected media from the existing extractor. No DRM or account access. */
class OfflineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val store = OfflineStore.get(context)
    private val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val notificationId = (id.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
    private class Unsupported : Exception()
    private class NoSpace : Exception()
    private class WaitingForWifi : Exception()
    private class ForegroundUnavailable : Exception()
    private suspend fun notifyForeground(row: OfflineEntry, bytes: Long, total: Long) {
        try { setForeground(foreground(row, bytes, total)) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: IllegalStateException) { throw ForegroundUnavailable() }
        catch (_: SecurityException) { throw ForegroundUnavailable() }
    }
    private fun checkWifi(row: OfflineEntry) {
        if (!row.wifi) return
        val cm = requireNotNull(applicationContext.getSystemService(ConnectivityManager::class.java))
        val capabilities = cm.getNetworkCapabilities(cm.activeNetwork)
        if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true || cm.isActiveNetworkMetered) throw WaitingForWifi()
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val videoId = inputData.getString("id")?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) } ?: return@withContext Result.failure()
        val revision = inputData.getString("revision") ?: return@withContext Result.failure()
        if (!store.active(videoId, revision)) return@withContext Result.success()
        // Do not spend the ordinary Worker runtime budget waiting behind a long download.
        if (!serial.tryLock()) return@withContext Result.retry()
        try {
            store.lock(videoId).withLock itemLock@ {
                val row = store.entry(videoId) ?: return@itemLock Result.success()
                if (!store.active(videoId, revision)) return@itemLock Result.success()
                try {
                    checkWifi(row)
                    notifyForeground(row, 0, 0)
                    store.update(videoId, revision) { it.copy(status = OfflineStatus.DOWNLOADING, error = null) }
                    val plan = AppGraph.extractor.playback(videoId)
                    if (plan.video.membersOnly || row.video.membersOnly) throw Unsupported()
                    val direct = plan.options.filter { it.kind in setOf(SourceKind.PROGRESSIVE, SourceKind.MERGED) }
                    val original = plan.audioTracks.firstOrNull { it.original }
                    val audio = original ?: plan.audioTracks.firstOrNull()
                    val option = if (row.choice.audioOnly) null else direct
                        .filter { it.height?.let { h -> h <= (row.choice.height ?: 1080) } == true }
                        .sortedWith(compareByDescending<PlaybackOption> { it.height }
                            .thenByDescending { it.kind == SourceKind.MERGED && original != null }).firstOrNull() ?: throw Unsupported()
                    val audioUrl = if (row.choice.audioOnly) audio?.url ?: direct.firstNotNullOfOrNull { it.audioUrl }
                        ?: throw Unsupported() else if (option?.kind == SourceKind.MERGED) audio?.url ?: option.audioUrl else null
                    val directory = store.folder(videoId)
                    if (!directory.exists() && !directory.mkdirs()) throw IOException("directory")
                    val tracks = buildList {
                        option?.let { add(Track("video", it.videoUrl, it.id)) }
                        audioUrl?.let { add(Track("audio", it, audio?.id ?: option?.id.orEmpty() + ":audio")) }
                    }
                    if (tracks.isEmpty()) throw Unsupported()
                    var finished = 0L
                    var lastUpdate = 0L
                    var lastCheck = 0L
                    var sampleTime = 0L
                    var sampleBytes = 0L
                    var rate = 0L
                    for ((index, track) in tracks.withIndex()) {
                        ensureActive()
                        if (!store.active(videoId, revision)) throw CancellationException()
                        checkWifi(row)
                        val bytes = transfer(directory, track, { current, expected ->
                            ensureActive()
                            val now = android.os.SystemClock.elapsedRealtime()
                            val received = finished + current
                            if (now - lastCheck >= 250) {
                                lastCheck = now
                                checkWifi(row)
                                if (!store.active(videoId, revision)) throw CancellationException()
                            }
                            if (sampleTime == 0L || received < sampleBytes) {
                                sampleTime = now; sampleBytes = received; rate = 0L
                            }
                            if (now - lastUpdate >= 900) {
                                lastUpdate = now
                                val elapsed = now - sampleTime
                                if (elapsed >= 500) {
                                    val instant = ((received - sampleBytes).coerceAtLeast(0L) * 1000 / elapsed)
                                    rate = if (rate == 0L) instant else (rate * 2 + instant) / 3
                                    sampleBytes = received; sampleTime = now
                                }
                                val total = if (index == tracks.lastIndex) finished + expected else 0L
                                store.progress(videoId, revision, received, total, rate)
                                notifyForeground(row, received, total)
                            }
                        })
                        finished += bytes
                    }
                    checkWifi(row)
                    ensureActive()
                    if (!store.active(videoId, revision)) throw CancellationException()
                    store.progress(videoId, revision, finished, finished, finalizing = true)
                    store.complete(row.copy(video = plan.video.copy(isShort = row.video.isShort || plan.video.isShort), status = OfflineStatus.COMPLETE, bytes = finished, total = finished,
                        actualHeight = option?.height, merged = option?.kind == SourceKind.MERGED), revision)
                    Result.success()
                } catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) {
                    if (!store.active(videoId, revision)) return@itemLock Result.success()
                    val transient = failure is IOException || failure is ForegroundUnavailable
                    val retry = failure is WaitingForWifi || (transient && row.failures < 2)
                    store.update(videoId, revision) { it.copy(status = if (retry) OfflineStatus.QUEUED else OfflineStatus.FAILED,
                        failures = if (transient) row.failures + 1 else row.failures,
                        error = when (failure) { is Unsupported -> "unsupported"; is NoSpace -> "space"; is WaitingForWifi -> "wifi"; is ForegroundUnavailable -> "foreground"; else -> "network" }) }
                    if (retry) Result.retry() else Result.failure()
                }
            }
        } finally { serial.unlock() }
    }

    private data class Track(val name: String, val url: String, val key: String)

    private fun request(url: String, start: Long?, end: Long?, etag: String?): Response {
        val uri = URI(url)
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: throw Unsupported()
        if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
            !(host == "googlevideo.com" || host.endsWith(".googlevideo.com"))) throw Unsupported()
        val builder = Request.Builder().url(url).header("Accept-Encoding", "identity")
        if (start != null && end != null) {
            builder.header("Range", "bytes=$start-$end")
            if (etag != null) builder.header("If-Range", etag)
        }
        return client.newCall(builder.build()).execute()
    }

    /** Bounded sequential ranges on the same representation; resume across attempts requires a strong ETag. */
    private suspend fun transfer(dir: File, track: Track, progress: suspend (Long, Long) -> Unit): Long {
        val final = File(dir, track.name + ".media")
        val part = File(dir, track.name + ".part")
        val meta = File(dir, track.name + ".json")
        val previous = runCatching { JSONObject(meta.readText()) }.getOrNull()
        val previousKey = previous?.optString("key")
        val previousTotal = previous?.optLong("total") ?: 0L
        var validator = strongDownloadEtag(previous?.optString("etag"))
        if (previousKey == track.key && previousTotal in 1..MAX_TRACK_BYTES && final.isFile && final.length() == previousTotal) return previousTotal
        if (final.exists() && !final.delete()) throw IOException("old track")
        var written = if (previousKey == track.key && validator != null && previousTotal in 1..MAX_TRACK_BYTES &&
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
                            throw Unsupported()
                        if (response.header("Content-Encoding")?.lowercase(java.util.Locale.ROOT) !in setOf(null, "identity"))
                            throw IOException("unexpected encoding")
                        val tag = strongDownloadEtag(response.header("ETag"))
                        val length = body.contentLength()
                        val responseEnd: Long
                        if (code == 206 && !fullOnly) {
                            val range = checkedDownloadRange(response.header("Content-Range"), start, end, length, total, MAX_TRACK_BYTES)
                            if (range == null || (start > 0L && validator != tag)) {
                                output.setLength(0); meta.delete()
                                throw IOException("range or validator changed")
                            }
                            total = range.total
                            responseEnd = range.end + 1
                        } else if (code == 200) {
                            if (length !in 1..MAX_TRACK_BYTES) throw Unsupported()
                            if (start > 0L) {
                                if (restarted) throw IOException("range ignored repeatedly")
                                restarted = true
                                output.setLength(0); written = 0L
                            }
                            total = length
                            responseEnd = total
                            fullOnly = true
                        } else throw IOException("HTTP $code")
                        if (dir.usableSpace < total - written + 64L * 1024 * 1024) throw NoSpace()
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

    private fun foreground(row: OfflineEntry, bytes: Long, total: Long): ForegroundInfo {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "YT downloads", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(applicationContext, CHANNEL).setSmallIcon(R.drawable.ic_yt)
            .setContentTitle(row.video.title.take(100)).setContentText("YT · " + (bytes / 1_048_576) + " MB")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, if (total > 0) (bytes.toDouble() * 100 / total).toInt().coerceIn(0, 100) else 0, total <= 0)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification)
    }

    companion object {
        private const val CHANNEL = "yt-downloads"
        private const val MAX_TRACK_BYTES = 4L * 1024 * 1024 * 1024
        private val serial = Mutex()
        private val client = OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false).build()
    }
}
