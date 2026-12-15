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
    val actualHeight: Int? = null, val merged: Boolean = false, val error: String? = null,
    val shared: SharedOfflineFiles? = null, val failures: Int = 0,
    val bytesPerSecond: Long = 0L, val finalizing: Boolean = false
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
    private val archive = OfflineArchive(app)
    private val archiveLock = Mutex()
    private var folderChanging = false
    private val folderSetting = MutableStateFlow(prefs.getString("recovery_tree", null))
    val recoveryFolder = folderSetting.asStateFlow()
    private val mutableRecoveryIssues = MutableStateFlow(0)
    val recoveryIssues = mutableRecoveryIssues.asStateFlow()
    fun hasRecoveryFolder(): Boolean = folderSetting.value?.let { archive.granted(Uri.parse(it)) } == true
    suspend fun selectRecoveryFolder(tree: Uri): Int = withContext(Dispatchers.IO) {
        synchronized(this@OfflineStore) {
            val old = folderSetting.value
            require(!folderChanging && (old == null || old == tree.toString() || rows.value.none { it.shared != null })) {
                "Select the existing folder while it contains downloads, or detach its records"
            }
            require(rows.value.none { it.status in setOf(OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING, OfflineStatus.DELETING) }) {
                "Pause active downloads before changing the folder"
            }
            folderChanging = true
        }
        try {
            archive.grant(tree)
            archiveLock.withLock {
                val recovered = archive.scan(tree, verifyContents = true)
                check(prefs.edit().putString("recovery_tree", tree.toString()).commit())
                folderSetting.value = tree.toString()
                mergeArchive(recovered, tree)
            }
            migrateLocalDownloads()
        } finally { synchronized(this@OfflineStore) { folderChanging = false } }
    }
    suspend fun recoverDownloads(): Int = withContext(Dispatchers.IO) {
        val tree = folderSetting.value?.let(Uri::parse) ?: return@withContext 0
        check(archive.granted(tree))
        archiveLock.withLock { check(folderSetting.value == tree.toString()); mergeArchive(archive.scan(tree, verifyContents = true), tree) }
        migrateLocalDownloads()
    }
    @Synchronized private fun mergeArchive(scan: ArchiveScan, tree: Uri) {
        val recovered = scan.records.mapNotNull { record ->
            runCatching { decode(record.metadata).copy(shared = record.files, error = null) }.getOrNull()
                ?.takeIf { validId(it.video.id) && it.status == OfflineStatus.COMPLETE }
        }
        val ids = recovered.mapTo(hashSetOf()) { it.video.id }
        mutableRecoveryIssues.value = scan.unverified.size + scan.omitted.size + (scan.records.size - recovered.size)
        for (row in recovered) {
            val old = entry(row.video.id)
            if (old == null && rows.value.size >= 500) continue
            if (old?.error == "unverified" && !scan.contentsVerified) continue
            if (old == null || (old.shared != null && old.status in setOf(OfflineStatus.COMPLETE, OfflineStatus.FAILED)) ||
                (old.status == OfflineStatus.COMPLETE && old.shared == null && old.revision == row.revision && old.bytes == row.bytes)) {
                // Keep any prior private media until the verified shared record is committed.
                if (old != row) put(row)
            }
        }
        rows.value.toList().filter {
            it.shared?.tree == tree.toString() && it.status == OfflineStatus.COMPLETE && it.video.id !in ids && it.video.id !in scan.omitted
        }.forEach { row ->
            val local = row.copy(shared = null)
            if (localOption(local) != null) put(local.copy(error = "not_archived"))
            else put(row.copy(status = OfflineStatus.FAILED, error = if (row.video.id in scan.unverified) "unverified" else "missing"))
        }
    }
    private suspend fun migrateLocalDownloads(): Int {
        var count = 0
        for (snapshot in rows.value.filter { it.status == OfflineStatus.COMPLETE && it.shared == null }) {
            lock(snapshot.video.id).withLock {
                val row = entry(snapshot.video.id) ?: return@withLock
                if (row.status != OfflineStatus.COMPLETE || row.shared != null || localOption(row) == null) return@withLock
                val tree = folderSetting.value?.let(Uri::parse) ?: return@withLock
                val files = try { archiveLock.withLock { archive.write(tree, row, encode(row), folder(row.video.id)) } }
                catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                catch (_: Exception) { mutableRecoveryIssues.value += 1; return@withLock }
                val saved = synchronized(this) {
                    val current = entry(row.video.id)
                    when {
                        current?.revision == row.revision && current.status == OfflineStatus.COMPLETE && current.shared == null -> {
                            put(row.copy(shared = files, error = null)); true
                        }
                        current?.revision == row.revision && current.status == OfflineStatus.DELETING -> {
                            put(current.copy(shared = files)); false
                        }
                        else -> false
                    }
                }
                if (saved) {
                    // An old private file may still be in use by the player. Clean it only
                    // after a later process start has verified the shared record again.
                    count++
                } // Retain a verified archive if its index commit lost a race.
            }
        }
        return count
    }

    /** Worker already holds the per-video lock. A failed shared copy preserves the completed private media. */
    internal suspend fun complete(row: OfflineEntry, revision: String): Boolean {
        val tree = folderSetting.value?.let(Uri::parse)
        val files = if (tree != null && archive.granted(tree)) {
            try { archiveLock.withLock { archive.write(tree, row, encode(row), folder(row.video.id)) } }
            catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { null }
        } else null
        val saved = synchronized(this) {
            val current = entry(row.video.id)
            when {
                current == null -> false
                current.status == OfflineStatus.DELETING && current.choice == row.choice && files != null -> {
                    // The remover holds this revision and will read this reference under the item lock.
                    put(current.copy(shared = files)); false
                }
                current.revision == revision && active(row.video.id, revision) -> {
                    put(row.copy(shared = files, error = if (files == null) "not_archived" else null)); true
                }
                files != null && current.choice == row.choice &&
                    current.status in setOf(OfflineStatus.PAUSED, OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING) -> {
                    // Already verified and published while pause/resume was racing the final commit.
                    put(row.copy(shared = files, error = null)); true
                }
                else -> false
            }
        }
        if (files != null && saved) folder(row.video.id).deleteRecursively()
        return saved
    }
    internal fun lock(id: String) = locks.getOrPut(id) { Mutex() }
    private val rows = MutableStateFlow(read())
    private val startupArchived = rows.value.filter { it.shared != null && it.status == OfflineStatus.COMPLETE }.map { it.video.id }.toMutableSet()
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
        put(change(old).copy(bytesPerSecond = 0L, finalizing = false))
        return true
    }

    @Synchronized internal fun progress(id: String, revision: String, bytes: Long, total: Long, bytesPerSecond: Long = 0L, finalizing: Boolean = false) {
        val old = entry(id) ?: return
        if (!active(id, revision)) return
        rows.value = rows.value.map { if (it.video.id == id) old.copy(bytes = bytes, total = total, bytesPerSecond = bytesPerSecond, finalizing = finalizing) else it }
    }

    suspend fun setWifi(value: Boolean) = withContext(Dispatchers.IO) {
        check(prefs.edit().putBoolean("wifi", value).commit())
        wifiSetting.value = value
    }

    suspend fun enqueue(videos: List<VideoSummary>, choice: OfflineChoice, wifi: Boolean): Int = withContext(Dispatchers.IO) {
        check(hasRecoveryFolder()) { "Select a local recovery folder in settings first" }
        var added = 0
        for (video in videos.distinctBy { it.id }) {
            if (!validId(video.id) || video.membersOnly) continue
            val accepted = synchronized(this@OfflineStore) {
                val old = entry(video.id)
                if (folderChanging || old != null || rows.value.size >= 500) false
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
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, java.util.concurrent.TimeUnit.SECONDS)
            .addTag("yt-offline").build()
        work.enqueueUniqueWork(workName(row), ExistingWorkPolicy.KEEP, request)
    }

    suspend fun pause(id: String) = withContext(Dispatchers.IO) {
        synchronized(this@OfflineStore) {
            val old = entry(id) ?: return@synchronized
            if (old.status in setOf(OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING)) {
                put(old.copy(status = OfflineStatus.PAUSED, bytesPerSecond = 0L, finalizing = false))
                work.cancelUniqueWork(workName(old))
            }
        }
    }

    suspend fun resume(id: String) = withContext(Dispatchers.IO) {
        synchronized(this@OfflineStore) {
            val old = entry(id) ?: return@synchronized
            if (!folderChanging && hasRecoveryFolder() && old.shared == null && old.status in setOf(OfflineStatus.PAUSED, OfflineStatus.FAILED)) {
                val row = old.copy(revision = UUID.randomUUID().toString(), status = OfflineStatus.QUEUED, error = null, wifi = wifiSetting.value, failures = 0)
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
            val target = entry(id)?.takeIf { it.revision == old.revision && it.status == OfflineStatus.DELETING } ?: return@withLock
            try {
                target.shared?.let { files -> archiveLock.withLock { archive.delete(files) } }
                check(folder(id).deleteRecursively()) { "Could not remove offline files" }
            } catch (failure: Exception) {
                synchronized(this@OfflineStore) {
                    if (entry(id)?.revision == old.revision) {
                        val previous = old.copy(shared = target.shared)
                        put(if (previous.status in setOf(OfflineStatus.DELETING, OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING))
                            previous.copy(status = OfflineStatus.FAILED, error = "delete_failed") else previous)
                    }
                }
                throw failure
            }
            synchronized(this@OfflineStore) {
                if (entry(id)?.revision == old.revision) {
                    check(prefs.edit().remove(key(id)).commit())
                    rows.value = rows.value.filterNot { it.video.id == id }
                }
            }
        }
    }

    /** Explicitly forget only an archive reference; never delete files we cannot verify. */
    suspend fun detach(id: String) = withContext(Dispatchers.IO) {
        lock(id).withLock {
            synchronized(this@OfflineStore) {
                val old = entry(id) ?: return@synchronized
                if (old.shared == null || old.status !in setOf(OfflineStatus.COMPLETE, OfflineStatus.FAILED)) return@synchronized
                val local = old.copy(shared = null, status = OfflineStatus.COMPLETE, error = "not_archived")
                if (localOption(local) != null) put(local)
                else {
                    check(prefs.edit().remove(key(id)).commit())
                    rows.value = rows.value.filterNot { it.video.id == id }
                }
            }
        }
    }

    /** Repair a crash between persisting an entry and scheduling WorkManager. */
    suspend fun reconcile() = withContext(Dispatchers.IO) {
        folderSetting.value?.let(Uri::parse)?.takeIf(archive::granted)?.let { tree ->
            try {
                archiveLock.withLock { if (folderSetting.value == tree.toString()) mergeArchive(archive.scan(tree), tree) }
                val cleanup = synchronized(this@OfflineStore) { startupArchived.toList().also { startupArchived.clear() } }
                for (id in cleanup) lock(id).withLock {
                    val verified = entry(id)
                    val shared = verified?.shared
                    if (shared != null && verified.status == OfflineStatus.COMPLETE && folder(id).exists()) {
                        val matched = try { archiveLock.withLock { archive.matchesLocal(shared, folder(id)) } }
                        catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (_: Exception) { false }
                        if (matched) folder(id).deleteRecursively()
                    }
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { mutableRecoveryIssues.value = maxOf(1, mutableRecoveryIssues.value) }
        }
        for (row in state.value) {
            when (row.status) {
                OfflineStatus.DELETING -> try { remove(row.video.id) }
                    catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (_: Exception) { mutableRecoveryIssues.value += 1 }
                OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING -> {
                    val info = work.getWorkInfosForUniqueWork(workName(row)).get()
                    if (info.isEmpty()) schedule(row)
                    else if (info.all { it.state.isFinished }) update(row.video.id, row.revision) {
                        it.copy(status = OfflineStatus.FAILED, error = "interrupted")
                    }
                }
                OfflineStatus.COMPLETE -> if (row.shared == null && localOption(row) == null) synchronized(this@OfflineStore) {
                    if (entry(row.video.id)?.status == OfflineStatus.COMPLETE) put(row.copy(status = OfflineStatus.FAILED, error = "missing"))
                }
                else -> Unit
            }
        }
    }

    fun option(row: OfflineEntry): PlaybackOption? {
        if (row.status != OfflineStatus.COMPLETE) return null
        val files = row.shared ?: return localOption(row)
        if (!archive.granted(Uri.parse(files.tree))) return null
        if (row.choice.audioOnly) return files.audio?.let { PlaybackOption("offline-audio", null, SourceKind.PROGRESSIVE, it) }
        val video = files.video ?: return null
        if (row.merged && files.audio == null) return null
        return PlaybackOption("offline", row.actualHeight, if (row.merged) SourceKind.MERGED else SourceKind.PROGRESSIVE,
            video, if (row.merged) files.audio else null)
    }

    private fun localOption(row: OfflineEntry): PlaybackOption? {
        if (row.status != OfflineStatus.COMPLETE) return null
        val dir = folder(row.video.id)
        val video = File(dir, "video.media")
        val audio = File(dir, "audio.media")
        if (row.choice.audioOnly) {
            if (!audio.isFile || !validArchiveTracks(true, false, 0, audio.length(), row.bytes)) return null
            return PlaybackOption("offline-audio", null, SourceKind.PROGRESSIVE, Uri.fromFile(audio).toString())
        }
        if (!video.isFile || (row.merged && !audio.isFile) || !validArchiveTracks(false, row.merged, video.length(), if (row.merged) audio.length() else 0L, row.bytes)) return null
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
        put("merged", row.merged); put("error", row.error); put("failures", row.failures)
        row.shared?.let { files ->
            put("shared", JSONObject().put("tree", files.tree).put("directory", files.directory)
                .put("video", files.video).put("audio", files.audio))
        }
    }
    private fun decode(j: JSONObject): OfflineEntry {
        fun optional(key: String): String? = if (j.isNull(key)) null else j.getString(key)
        val v = VideoSummary(j.getString("id"), j.getString("title"), j.getString("channel"), optional("thumb")?.takeIf { safeOfflineUrl(it, false) },
            if (j.isNull("duration")) null else j.getLong("duration"), isShort = j.optBoolean("short"), channelUrl = optional("channelUrl")?.takeIf { safeOfflineUrl(it, true) })
        return OfflineEntry(v, OfflineChoice(if (j.isNull("height")) null else j.getInt("height"), j.optBoolean("audio")),
            j.optBoolean("wifi", true), j.getString("rev"), OfflineStatus.valueOf(j.getString("status")),
            j.optLong("bytes"), j.optLong("total"), if (j.isNull("actual")) null else j.getInt("actual"),
            j.optBoolean("merged"), optional("error"), j.optJSONObject("shared")?.let { shared ->
                SharedOfflineFiles(shared.getString("tree"), shared.getString("directory"),
                    shared.optString("video").takeIf { it.isNotBlank() }, shared.optString("audio").takeIf { it.isNotBlank() })
            }, j.optInt("failures").coerceAtLeast(0))
    }

    companion object {
        val DOWNLOAD_QUALITIES = listOf(360, 480, 720, 1080, 0)
        @Volatile private var instance: OfflineStore? = null
        fun get(context: Context): OfflineStore = instance ?: synchronized(this) {
            instance ?: OfflineStore(context).also { instance = it }
        }
    }
}

internal fun safeOfflineUrl(value: String, channel: Boolean): Boolean = runCatching {
    val uri = java.net.URI(value)
    val host = uri.host.orEmpty().lowercase(java.util.Locale.ROOT)
    uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) &&
        (if (channel) host in setOf("youtube.com", "www.youtube.com", "m.youtube.com") &&
            listOf("/channel/", "/@", "/user/", "/c/").any { uri.path.orEmpty().startsWith(it) }
        else listOf("ytimg.com", "googleusercontent.com", "ggpht.com").any { host == it || host.endsWith(".$it") })
}.getOrDefault(false)
