package io.github.zzeehhqo59.yt

import android.content.Context
import android.net.Uri
import androidx.work.*
import io.github.zzeehhqo59.yt.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal enum class OfflineStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETE, FAILED, DELETING }
internal data class OfflineChoice(val height: Int?, val audioOnly: Boolean = false)
internal data class OfflineEntry(
    val video: VideoSummary, val choice: OfflineChoice, val wifi: Boolean, val revision: String,
    val status: OfflineStatus = OfflineStatus.QUEUED, val bytes: Long = 0L, val total: Long = 0L,
    val actualHeight: Int? = null, val merged: Boolean = false, val error: String? = null
)

internal fun offlineChoices(plan: PlaybackPlan): List<OfflineChoice> {
    if (plan.video.membersOnly) return emptyList()
    val direct = plan.options.filter { it.kind in setOf(SourceKind.PROGRESSIVE, SourceKind.MERGED) }
    return direct.mapNotNull { it.height }.distinct().sortedDescending().map { OfflineChoice(it) } +
        if (plan.audioTracks.isNotEmpty() || direct.any { it.audioUrl != null }) listOf(OfflineChoice(null, true)) else emptyList()
}

internal class OfflineStore private constructor(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("offline_library_v1", Context.MODE_PRIVATE)
    private val work get() = WorkManager.getInstance(app)
    private val root = File(app.filesDir, "offline-v1")
    private val locks = ConcurrentHashMap<String, Mutex>()
    internal fun lock(id: String) = locks.getOrPut(id) { Mutex() }
    private val rows = MutableStateFlow(read())
    val state = rows.asStateFlow()
    private val wifiSetting = MutableStateFlow(prefs.getBoolean("wifi", true))
    val wifiOnly = wifiSetting.asStateFlow()
    private val qualitySetting = MutableStateFlow(prefs.getInt("default_quality", 720).takeIf { it in DOWNLOAD_QUALITIES } ?: 720)
    val defaultQuality = qualitySetting.asStateFlow()
    suspend fun setDefaultQuality(value: Int) = withContext(Dispatchers.IO) {
        require(value in DOWNLOAD_QUALITIES)
        check(prefs.edit().putInt("default_quality", value).commit())
        qualitySetting.value = value
    }
    private fun validId(id: String) = id.matches(Regex("[A-Za-z0-9_-]{11}"))
    internal fun folder(id: String): File {
        require(validId(id))
        return File(root, id)
    }
    private fun key(id: String) = "item:" + id
    private fun workName(row: OfflineEntry) = "yt-offline-" + row.video.id + "-" + row.revision
    private fun read(): List<OfflineEntry> = prefs.all.entries.asSequence().filter { it.key.startsWith("item:") }
        .mapNotNull { (_, raw) -> runCatching { decode(JSONObject(raw as String)) }.getOrNull() }
        .filter { validId(it.video.id) }.take(500).toList()

    @Synchronized private fun put(row: OfflineEntry) {
        check(prefs.edit().putString(key(row.video.id), encode(row).toString()).commit()) { "Offline metadata write failed" }
        rows.value = (listOf(row) + rows.value.filterNot { it.video.id == row.video.id })
    }

    @Synchronized fun entry(id: String): OfflineEntry? = rows.value.firstOrNull { it.video.id == id }

    @Synchronized internal fun active(id: String, revision: String): Boolean =
        entry(id)?.let { it.revision == revision && it.status in setOf(OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING) } == true

    @Synchronized internal fun update(id: String, revision: String, change: (OfflineEntry) -> OfflineEntry): Boolean {
        val old = entry(id) ?: return false
        if (!active(id, revision)) return false
        put(change(old))
        return true
    }

    suspend fun setWifi(value: Boolean) = withContext(Dispatchers.IO) {
        check(prefs.edit().putBoolean("wifi", value).commit())
        wifiSetting.value = value
    }

    suspend fun enqueue(videos: List<VideoSummary>, choice: OfflineChoice, wifi: Boolean): Int = withContext(Dispatchers.IO) {
        var added = 0
        for (video in videos.distinctBy { it.id }) {
            if (!validId(video.id) || video.membersOnly) continue
            val accepted = synchronized(this@OfflineStore) {
                val old = entry(video.id)
                if (old != null || rows.value.size >= 500) false
                else {
                    val row = OfflineEntry(video, choice, wifi, UUID.randomUUID().toString())
                    put(row)
                    schedule(row)
                    true
                }
            }
            if (accepted) added++
        }
        added
    }

    private fun schedule(row: OfflineEntry) {
        val request = OneTimeWorkRequestBuilder<OfflineWorker>()
            .setInputData(workDataOf("id" to row.video.id, "revision" to row.revision))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (row.wifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true).build())
            .addTag("yt-offline").build()
        work.enqueueUniqueWork(workName(row), ExistingWorkPolicy.KEEP, request)
    }

    suspend fun pause(id: String) = withContext(Dispatchers.IO) {
        synchronized(this@OfflineStore) {
            val old = entry(id) ?: return@synchronized
            if (old.status in setOf(OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING)) {
                put(old.copy(status = OfflineStatus.PAUSED))
                work.cancelUniqueWork(workName(old))
            }
        }
    }

    suspend fun resume(id: String) = withContext(Dispatchers.IO) {
        synchronized(this@OfflineStore) {
            val old = entry(id) ?: return@synchronized
            if (old.status in setOf(OfflineStatus.PAUSED, OfflineStatus.FAILED)) {
                val row = old.copy(revision = UUID.randomUUID().toString(), status = OfflineStatus.QUEUED, error = null, wifi = wifiSetting.value)
                put(row)
                schedule(row)
            }
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        val old = synchronized(this@OfflineStore) {
            val existing = entry(id) ?: return@withContext
            put(existing.copy(status = OfflineStatus.DELETING))
            work.cancelUniqueWork(workName(existing))
            existing
        }
        lock(id).withLock {
            check(folder(id).deleteRecursively()) { "Could not remove offline files" }
            synchronized(this@OfflineStore) {
                if (entry(id)?.revision == old.revision) {
                    check(prefs.edit().remove(key(id)).commit())
                    rows.value = rows.value.filterNot { it.video.id == id }
                }
            }
        }
    }

    /** Repair a crash between persisting an entry and scheduling WorkManager. */
    suspend fun reconcile() = withContext(Dispatchers.IO) {
        for (row in state.value) {
            when (row.status) {
                OfflineStatus.DELETING -> remove(row.video.id)
                OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING -> {
                    val info = work.getWorkInfosForUniqueWork(workName(row)).get()
                    if (info.isEmpty()) schedule(row)
                    else if (info.all { it.state.isFinished }) update(row.video.id, row.revision) {
                        it.copy(status = OfflineStatus.FAILED, error = "interrupted")
                    }
                }
                OfflineStatus.COMPLETE -> if (option(row) == null) synchronized(this@OfflineStore) {
                    if (entry(row.video.id)?.status == OfflineStatus.COMPLETE) put(row.copy(status = OfflineStatus.FAILED, error = "missing"))
                }
                else -> Unit
            }
        }
    }

    fun option(row: OfflineEntry): PlaybackOption? {
        if (row.status != OfflineStatus.COMPLETE) return null
        val dir = folder(row.video.id)
        val video = File(dir, "video.media")
        val audio = File(dir, "audio.media")
        if (row.choice.audioOnly) {
            if (!audio.isFile || audio.length() <= 0L) return null
            return PlaybackOption("offline-audio", null, SourceKind.PROGRESSIVE, Uri.fromFile(audio).toString())
        }
        if (!video.isFile || video.length() <= 0L || (row.merged && (!audio.isFile || audio.length() <= 0L))) return null
        return PlaybackOption("offline", row.actualHeight, if (row.merged) SourceKind.MERGED else SourceKind.PROGRESSIVE,
            Uri.fromFile(video).toString(), if (row.merged) Uri.fromFile(audio).toString() else null)
    }

    private fun encode(row: OfflineEntry): JSONObject = JSONObject().apply {
        val v = row.video
        put("id", v.id); put("title", v.title.take(1024)); put("channel", v.channelName.take(256))
        put("thumb", v.thumbnailUrl); put("duration", v.durationSeconds); put("short", v.isShort)
        put("channelUrl", v.channelUrl); put("height", row.choice.height); put("audio", row.choice.audioOnly)
        put("wifi", row.wifi); put("rev", row.revision); put("status", row.status.name)
        put("bytes", row.bytes); put("total", row.total); put("actual", row.actualHeight)
        put("merged", row.merged); put("error", row.error)
    }
    private fun decode(j: JSONObject): OfflineEntry {
        fun optional(key: String): String? = if (j.isNull(key)) null else j.getString(key)
        val v = VideoSummary(j.getString("id"), j.getString("title"), j.getString("channel"), optional("thumb"),
            if (j.isNull("duration")) null else j.getLong("duration"), isShort = j.optBoolean("short"), channelUrl = optional("channelUrl"))
        return OfflineEntry(v, OfflineChoice(if (j.isNull("height")) null else j.getInt("height"), j.optBoolean("audio")),
            j.optBoolean("wifi", true), j.getString("rev"), OfflineStatus.valueOf(j.getString("status")),
            j.optLong("bytes"), j.optLong("total"), if (j.isNull("actual")) null else j.getInt("actual"),
            j.optBoolean("merged"), optional("error"))
    }

    companion object {
        val DOWNLOAD_QUALITIES = listOf(360, 480, 720, 1080, 0)
        @Volatile private var instance: OfflineStore? = null
        fun get(context: Context): OfflineStore = instance ?: synchronized(this) {
            instance ?: OfflineStore(context).also { instance = it }
        }
    }
}
