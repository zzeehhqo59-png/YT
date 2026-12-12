package io.github.zzeehhqo59.yt.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "playlists")
data class PlaylistRow(@PrimaryKey val id: String, val name: String, val createdAt: Long, val updatedAt: Long)

@Entity(tableName = "playlist_videos", primaryKeys = ["playlistId", "id"],
    foreignKeys = [ForeignKey(entity = PlaylistRow::class, parentColumns = ["id"],
        childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["playlistId", "position"])])
data class PlaylistVideoRow(val playlistId: String, @Embedded val video: StoredVideo,
                            val position: Int, val addedAt: Long)

data class PlaylistBundle(
    @Embedded val playlist: PlaylistRow,
    @Relation(parentColumn = "id", entityColumn = "playlistId")
    val videos: List<PlaylistVideoRow>
) {
    val orderedVideos get() = videos.sortedWith(compareBy<PlaylistVideoRow> { it.position }.thenBy { it.video.id })
}
