package io.github.zzeehhqo59.yt.core.database

import androidx.room.withTransaction
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.util.UUID

/** All mutations are atomic; LocalLibrary serializes these with backup and other library writes. */
internal class PlaylistStore(private val database: YtDatabase) {
    private val dao = database.playlists()

    private fun name(input: String) = input.trim().also { require(it.isNotEmpty() && it.length <= 100) }
    private fun nextTime(row: PlaylistRow) = maxOf(System.currentTimeMillis(), row.updatedAt + 1)

    suspend fun create(input: String, video: VideoSummary? = null): String = database.withTransaction {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.save(PlaylistRow(id, name(input), now, now))
        if (video != null) dao.saveVideo(PlaylistVideoRow(id, StoredVideo.from(video), 0, now))
        id
    }

    suspend fun rename(id: String, input: String) = database.withTransaction {
        val row = dao.find(id) ?: return@withTransaction
        val title = name(input)
        if (row.name != title) dao.save(row.copy(name = title, updatedAt = nextTime(row)))
    }

    suspend fun delete(id: String) = database.withTransaction { dao.delete(id) }

    suspend fun setVideo(id: String, video: VideoSummary, enabled: Boolean) = database.withTransaction {
        val row = dao.find(id) ?: return@withTransaction
        val videos = dao.videos(id)
        val exists = videos.any { it.video.id == video.id }
        if (enabled == exists) return@withTransaction
        if (enabled) dao.saveVideo(PlaylistVideoRow(id, StoredVideo.from(video), videos.size, System.currentTimeMillis()))
        else {
            dao.removeVideo(id, video.id)
            videos.filterNot { it.video.id == video.id }.forEachIndexed { index, item ->
                if (item.position != index) dao.position(id, item.video.id, index)
            }
        }
        dao.save(row.copy(updatedAt = nextTime(row)))
    }

    suspend fun move(id: String, videoId: String, direction: Int) = database.withTransaction {
        require(direction == -1 || direction == 1)
        val row = dao.find(id) ?: return@withTransaction
        val videos = dao.videos(id)
        val from = videos.indexOfFirst { it.video.id == videoId }
        val to = from + direction
        if (from !in videos.indices || to !in videos.indices) return@withTransaction
        dao.position(id, videos[from].video.id, to)
        dao.position(id, videos[to].video.id, from)
        dao.save(row.copy(updatedAt = nextTime(row)))
    }
}
