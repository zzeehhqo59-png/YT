package io.github.zzeehhqo59.yt.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS playlists (
            id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL,
            createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS playlist_videos (
            playlistId TEXT NOT NULL, position INTEGER NOT NULL, addedAt INTEGER NOT NULL,
            id TEXT NOT NULL, title TEXT NOT NULL, channelName TEXT NOT NULL,
            thumbnailUrl TEXT, durationSeconds INTEGER, viewCount INTEGER, isShort INTEGER NOT NULL,
            publishedLabel TEXT, channelUrl TEXT, channelAvatarUrl TEXT,
            PRIMARY KEY(playlistId, id),
            FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_videos_playlistId_position ON playlist_videos(playlistId, position)")
    }
}
