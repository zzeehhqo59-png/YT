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
import io.github.zzeehhqo59.yt.core.diagnostics.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.URI
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit

/** Only public, direct, unprotected media from the existing extractor. No DRM or account access. */
class OfflineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val store = OfflineStore.get(context)
    private val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private val notificationId = (id.hashCode() and Int.MAX_VALUE).coerceAtLeast(1)
    private class Unsupported : Exception()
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
                var phase = Operation.DOWNLOAD_RESOLVE
                var phaseStart = android.os.SystemClock.elapsedRealtime()
                try {
                    checkWifi(row)
                    notifyForeground(row, 0, 0)
                    store.update(videoId, revision) { it.copy(status = OfflineStatus.DOWNLOADING, error = null) }
                    val resolvingAt = android.os.SystemClock.elapsedRealtime()
                    val plan = AppGraph.extractor.playback(videoId)
                    AppGraph.diagnostics.timing(Operation.DOWNLOAD_RESOLVE, android.os.SystemClock.elapsedRealtime() - resolvingAt)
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
                        option?.let { add(DownloadTrack("video", it.videoUrl, it.id)) }
                        audioUrl?.let { add(DownloadTrack("audio", it, audio?.id ?: option?.id.orEmpty() + ":audio")) }
                    }
                    if (tracks.isEmpty()) throw Unsupported()
                    var finished = 0L
                    var lastUpdate = 0L
                    var lastCheck = 0L
                    var sampleTime = 0L
                    var sampleBytes = 0L
                    var rate = 0L
                    phase = Operation.DOWNLOAD_TRANSFER
                    val transferAt = android.os.SystemClock.elapsedRealtime()
                    phaseStart = transferAt
                    withDownloadCalls { calls ->
                    for ((index, track) in tracks.withIndex()) {
                        ensureActive()
                        if (!store.active(videoId, revision)) throw CancellationException()
                        checkWifi(row)
                        val bytes = OfflineTransfer({ url, start, end, etag -> request(calls, url, start, end, etag) }).transfer(directory, track, { current, expected ->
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
                    }
                    AppGraph.diagnostics.timing(Operation.DOWNLOAD_TRANSFER, android.os.SystemClock.elapsedRealtime() - transferAt, finished)
                    checkWifi(row)
                    ensureActive()
                    if (!store.active(videoId, revision)) throw CancellationException()
                    store.progress(videoId, revision, finished, finished, finalizing = true)
                    phase = Operation.DOWNLOAD_ARCHIVE
                    val archiveAt = android.os.SystemClock.elapsedRealtime()
                    phaseStart = archiveAt
                    val completed = store.complete(row.copy(video = plan.video.copy(isShort = row.video.isShort || plan.video.isShort), status = OfflineStatus.COMPLETE, bytes = finished, total = finished,
                        actualHeight = option?.height, merged = option?.kind == SourceKind.MERGED), revision)
                    if (completed) {
                        val elapsed = android.os.SystemClock.elapsedRealtime() - archiveAt
                        val archived = store.entry(videoId)?.shared != null
                        AppGraph.diagnostics.timing(Operation.DOWNLOAD_FINALIZE, elapsed, finished)
                        if (archived) AppGraph.diagnostics.timing(Operation.DOWNLOAD_ARCHIVE, elapsed, finished)
                        else if (store.recoveryFolder.value != null) AppGraph.diagnostics.report(
                            ErrorCode.DOWNLOAD, Operation.DOWNLOAD_ARCHIVE, DiagnosticReason.ARCHIVE_UNAVAILABLE, elapsed)
                    }
                    Result.success()
                } catch (cancel: CancellationException) { throw cancel }
                catch (failure: Exception) {
                    currentCoroutineContext().ensureActive()
                    if (!store.active(videoId, revision)) return@itemLock Result.success()
                    val transient = failure is IOException || failure is ForegroundUnavailable
                    val retry = failure is WaitingForWifi || (transient && row.failures < 2)
                    val reason = when (failure) {
                        is Unsupported, is DownloadTransferUnsupported -> DiagnosticReason.UNSUPPORTED
                        is DownloadTransferNoSpace -> DiagnosticReason.NO_SPACE
                        is WaitingForWifi -> DiagnosticReason.WAITING_WIFI
                        is ForegroundUnavailable -> DiagnosticReason.FOREGROUND
                        is IOException -> DiagnosticReason.IO
                        else -> when ((failure as? io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure)?.kind) {
                            io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind.RATE_LIMITED -> DiagnosticReason.RATE_LIMITED
                            io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind.NETWORK -> DiagnosticReason.NETWORK
                            else -> DiagnosticReason.UNKNOWN
                        }
                    }
                    AppGraph.diagnostics.report(ErrorCode.DOWNLOAD, phase, reason,
                        android.os.SystemClock.elapsedRealtime() - phaseStart,
                        if (retry) DiagnosticOutcome.RETRY else DiagnosticOutcome.ERROR)
                    store.update(videoId, revision) { it.copy(status = if (retry) OfflineStatus.QUEUED else OfflineStatus.FAILED,
                        failures = if (transient) row.failures + 1 else row.failures,
                        error = when (failure) { is Unsupported, is DownloadTransferUnsupported -> "unsupported"; is DownloadTransferNoSpace -> "space"; is WaitingForWifi -> "wifi"; is ForegroundUnavailable -> "foreground"; else -> "network" }) }
                    if (retry) Result.retry() else Result.failure()
                }
            }
        } finally { serial.unlock() }
    }

    private fun request(calls: DownloadCalls, url: String, start: Long?, end: Long?, etag: String?): Response {
        val uri = URI(url)
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: throw Unsupported()
        if (uri.scheme != "https" || uri.userInfo != null || uri.port !in listOf(-1, 443) ||
            !(host == "googlevideo.com" || host.endsWith(".googlevideo.com"))) throw Unsupported()
        val builder = Request.Builder().url(url).header("Accept-Encoding", "identity")
        if (start != null && end != null) {
            builder.header("Range", "bytes=$start-$end")
            if (etag != null) builder.header("If-Range", etag)
        }
        val call = client.newCall(builder.build())
        calls.register(call)
        return call.execute()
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
        private val serial = Mutex()
        private val client = OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false).build()
    }
}
