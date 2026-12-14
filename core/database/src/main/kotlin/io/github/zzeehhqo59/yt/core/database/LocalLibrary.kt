package io.github.zzeehhqo59.yt.core.database

import android.content.Context
import androidx.room.withTransaction
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HistoryRecording(val watch: Boolean = true, val search: Boolean = true)

/** Process-scoped, serialized writes outlive activity recreation/exit. Reads are asynchronous. */
class LocalLibrary(context: Context, private val diagnostics: DiagnosticStore) {
    private val historyPrefs = context.applicationContext.getSharedPreferences("yt_history_preferences_v1", Context.MODE_PRIVATE)
    private val mutableRecording = MutableStateFlow(HistoryRecording(historyPrefs.getBoolean("watch", true), historyPrefs.getBoolean("search", true)))
    val recording = mutableRecording.asStateFlow()
    suspend fun setHistoryRecording(value: HistoryRecording) = queued {
        check(historyPrefs.edit().putBoolean("watch", value.watch).putBoolean("search", value.search).commit())
        mutableRecording.value = value
    }

    private val database = YtDatabase.open(context)
    private val dao = database.library()
    private val playlistStore = PlaylistStore(database)
    private val groupStore = SubscriptionGroupStore(database)
    private val backups = BackupTransactions(database)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requests = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val enqueueLock = Any()
    private data class Checkpoint(var row: HistoryRow)
    private var lastCheckpoint: Checkpoint? = null
    private val errors = MutableStateFlow<String?>(null)
    private val reloads = MutableStateFlow(0)
    private val raw = MutableStateFlow(LibrarySnapshot())

    val state = combine(raw, errors) { data, error -> data.copy(error = error ?: data.error) }
        .stateIn(scope, SharingStarted.Eagerly, LibrarySnapshot())

    init {
        scope.launch {
            for (write in requests) {
                try { write() }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { errors.value = report() }
            }
        }
        scope.launch {
            reloads.collectLatest {
                try {
                    combine(dao.history(), dao.saved(), dao.subscriptions(), dao.searches(), database.playlists().observe()) { h, s, c, q, p ->
                        LibrarySnapshot(true, h, s, c, q, playlists = p)
                    }.combine(database.groups().observe()) { snapshot, groups -> snapshot.copy(groups = groups) }
                        .collect { raw.value = it }
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { raw.value = raw.value.copy(loaded = false, error = report()) }
            }
        }
    }

    private fun report(): String = diagnostics.report(ErrorCode.DATABASE, Operation.LOCAL_LIBRARY)
        .let { it.code.id + " · " + it.traceId.take(8) }

    private fun write(action: suspend () -> Unit) {
        synchronized(enqueueLock) {
            lastCheckpoint = null
            check(requests.trySend(action).isSuccess) { "Library writer closed" }
        }
    }

    private suspend fun <T> queued(action: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        write {
            try { result.complete(action()) }
            catch (cancel: CancellationException) { result.cancel(cancel); throw cancel }
            catch (failure: Exception) { errors.value = report(); result.completeExceptionally(failure) }
        }
        return result.await()
    }

    suspend fun exportLibrary(): LibraryBackup = queued { backups.snapshot() }
    suspend fun importLibrary(backup: LibraryBackup) = queued { backups.merge(backup) }
    suspend fun importTakeout(backup: LibraryBackup) = queued { backups.mergeTakeout(backup) }

    fun retry() { errors.value = null; reloads.update { it + 1 } }

    suspend fun resumePosition(id: String): Long {
        // Read after previously queued checkpoints, even when a video is reopened immediately.
        val result = CompletableDeferred<Long>()
        write {
            try {
                result.complete(dao.historyFor(id)?.let {
                    ResumePolicy.resume(it.positionMs, it.durationMs, it.completed)
                } ?: 0L)
            } catch (cancel: CancellationException) {
                result.cancel(cancel)
                throw cancel
            } catch (_: Exception) {
                errors.value = report()
                result.complete(0L)
            }
        }
        return result.await()
    }

    fun recordPlayback(video: VideoSummary, positionMs: Long, durationMs: Long) {
        if (!recording.value.watch) return
        val position = positionMs.coerceAtLeast(0)
        val duration = durationMs.coerceAtLeast(0)
        val row = HistoryRow(StoredVideo.from(video), position, duration,
            System.currentTimeMillis(), ResumePolicy.completed(position, duration))
        synchronized(enqueueLock) {
            val pending = lastCheckpoint
            if (pending != null && pending.row.video.id == row.video.id) {
                pending.row = row
            } else {
                val slot = Checkpoint(row)
                lastCheckpoint = slot
                check(requests.trySend {
                    val latest = synchronized(enqueueLock) {
                        if (lastCheckpoint === slot) lastCheckpoint = null
                        slot.row
                    }
                    if (recording.value.watch) dao.saveHistory(latest)
                }.isSuccess) { "Library writer closed" }
            }
        }
    }
    fun removeHistory(id: String) = write { dao.removeHistory(id) }
    fun clearHistory() = write { dao.clearHistory() }

    fun setSaved(video: VideoSummary, kind: SavedKind, enabled: Boolean) = write {
        database.withTransaction {
            if (enabled) {
                val opposite = when (kind) {
                    SavedKind.LIKE -> SavedKind.DISLIKE
                    SavedKind.DISLIKE -> SavedKind.LIKE
                    SavedKind.WATCH_LATER -> null
                }
                opposite?.let { dao.removeSaved(video.id, it.name) }
                dao.saveVideo(SavedRow(StoredVideo.from(video), kind.name, System.currentTimeMillis()))
            } else dao.removeSaved(video.id, kind.name)
        }
    }
    fun removeSaved(id: String, kind: SavedKind) = write { dao.removeSaved(id, kind.name) }

    fun setSubscription(channel: ChannelSummary, url: String, enabled: Boolean) = write {
        if (enabled) dao.saveSubscription(SubscriptionRow.from(channel, url, System.currentTimeMillis()))
        else removeSubscription(channel.id)
    }
    fun fillSubscriptionAvatar(id: String, avatar: String) = write { dao.fillSubscriptionAvatar(id, avatar) }
    fun unsubscribe(id: String) = write { removeSubscription(id) }
    private suspend fun removeSubscription(id: String) = database.withTransaction {
        database.groups().touchGroupsForChannel(id, System.currentTimeMillis())
        dao.removeSubscription(id)
    }
    fun saveGroup(id: String?, name: String, channels: Set<String>) = write { groupStore.save(id, name, channels) }
    fun deleteGroup(id: String) = write { groupStore.delete(id) }

    fun recordSearch(input: String) {
        if (!recording.value.search) return
        val query = input.trim().take(300)
        if (query.isNotEmpty()) write {
            if (!recording.value.search) return@write
            database.withTransaction {
                dao.saveSearch(SearchRow(query, System.currentTimeMillis()))
                dao.trimSearches()
            }
        }
    }
    fun createPlaylist(name: String, video: VideoSummary? = null) = write { playlistStore.create(name, video) }
    fun renamePlaylist(id: String, name: String) = write { playlistStore.rename(id, name) }
    fun deletePlaylist(id: String) = write { playlistStore.delete(id) }
    fun setPlaylistVideo(id: String, video: VideoSummary, enabled: Boolean) = write { playlistStore.setVideo(id, video, enabled) }
    fun movePlaylistVideo(id: String, videoId: String, direction: Int) = write { playlistStore.move(id, videoId, direction) }

    fun removeSearch(query: String) = write { dao.removeSearch(query) }
    fun clearSearches() = write { dao.clearSearches() }
}
