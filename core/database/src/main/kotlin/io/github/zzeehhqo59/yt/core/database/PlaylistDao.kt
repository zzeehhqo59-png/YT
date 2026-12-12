package io.github.zzeehhqo59.yt.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface PlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC, id")
    fun observe(): Flow<List<PlaylistBundle>>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC, id")
    suspend fun all(): List<PlaylistBundle>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun find(id: String): PlaylistRow?

    @Query("SELECT * FROM playlist_videos WHERE playlistId = :id ORDER BY position, id")
    suspend fun videos(id: String): List<PlaylistVideoRow>

    @Upsert suspend fun save(row: PlaylistRow)
    @Upsert suspend fun saveVideo(row: PlaylistVideoRow)
    @Query("DELETE FROM playlists WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM playlist_videos WHERE playlistId = :id") suspend fun clearVideos(id: String)
    @Query("DELETE FROM playlist_videos WHERE playlistId = :id AND id = :videoId")
    suspend fun removeVideo(id: String, videoId: String)
    @Query("UPDATE playlist_videos SET position = :position WHERE playlistId = :id AND id = :videoId")
    suspend fun position(id: String, videoId: String, position: Int)
}
