package io.github.zzeehhqo59.yt.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaylistMigrationTest {
    @Test fun migratesV1WithoutLosingLibrary() = migrate(false)
    @Test fun migratesV2WithExistingPlaylist() = migrate(true)

    private fun migrate(fromV2: Boolean) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = if (fromV2) "group-migration-v2-test.db" else "playlist-migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("""CREATE TABLE IF NOT EXISTS `watch_history` (`positionMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `watchedAt` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `id` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `thumbnailUrl` TEXT, `durationSeconds` INTEGER, `viewCount` INTEGER, `isShort` INTEGER NOT NULL, `publishedLabel` TEXT, `channelUrl` TEXT, `channelAvatarUrl` TEXT, PRIMARY KEY(`id`))""")
            old.execSQL("""CREATE INDEX IF NOT EXISTS `index_watch_history_watchedAt` ON `watch_history` (`watchedAt`)""")
            old.execSQL("""CREATE TABLE IF NOT EXISTS `saved_videos` (`kind` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, `id` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `thumbnailUrl` TEXT, `durationSeconds` INTEGER, `viewCount` INTEGER, `isShort` INTEGER NOT NULL, `publishedLabel` TEXT, `channelUrl` TEXT, `channelAvatarUrl` TEXT, PRIMARY KEY(`id`, `kind`))""")
            old.execSQL("""CREATE INDEX IF NOT EXISTS `index_saved_videos_kind_savedAt` ON `saved_videos` (`kind`, `savedAt`)""")
            old.execSQL("""CREATE TABLE IF NOT EXISTS `subscriptions` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `url` TEXT NOT NULL, `avatarUrl` TEXT, `subscribedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
            old.execSQL("""CREATE TABLE IF NOT EXISTS `search_history` (`query` TEXT NOT NULL, `searchedAt` INTEGER NOT NULL, PRIMARY KEY(`query`))""")
            old.execSQL("INSERT INTO watch_history(id,title,channelName,isShort,positionMs,durationMs,watchedAt,completed) VALUES ('12345678901','Video','Channel',0,30000,120000,1,0)")
            old.execSQL("INSERT INTO saved_videos(id,title,channelName,isShort,kind,savedAt) VALUES ('12345678901','Video','Channel',0,'LIKE',1)")
            old.execSQL("INSERT INTO subscriptions(id,name,url,subscribedAt) VALUES ('channel/UCtest','Channel','https://www.youtube.com/channel/UCtest',1)")
            old.execSQL("INSERT INTO search_history(query,searchedAt) VALUES ('music',1)")
            if (fromV2) {
                old.execSQL("""CREATE TABLE IF NOT EXISTS playlists (id TEXT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))""")
                old.execSQL("""CREATE TABLE IF NOT EXISTS playlist_videos (playlistId TEXT NOT NULL, position INTEGER NOT NULL, addedAt INTEGER NOT NULL, id TEXT NOT NULL, title TEXT NOT NULL, channelName TEXT NOT NULL, thumbnailUrl TEXT, durationSeconds INTEGER, viewCount INTEGER, isShort INTEGER NOT NULL, publishedLabel TEXT, channelUrl TEXT, channelAvatarUrl TEXT, PRIMARY KEY(playlistId, id), FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
                old.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_videos_playlistId_position ON playlist_videos(playlistId, position)")
                old.execSQL("INSERT INTO playlists VALUES ('existing','Existing',1,1)")
                old.execSQL("INSERT INTO playlist_videos(playlistId,position,addedAt,id,title,channelName,isShort) VALUES ('existing',0,1,'12345678901','Video','Channel',0)")
            }
            old.version = if (fromV2) 2 else 1
        }
        val db = Room.databaseBuilder(context, YtDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        try {
            assertEquals(30000L, db.library().allHistory().single().positionMs)
            assertEquals("LIKE", db.library().allSaved().single().kind)
            assertEquals("channel/UCtest", db.library().allSubscriptions().single().id)
            assertEquals("music", db.library().allSearches().single().query)
            if (fromV2) {
                assertEquals("Existing", db.playlists().all().single().playlist.name)
                assertEquals("12345678901", db.playlists().videos("existing").single().video.id)
            } else assertTrue(db.playlists().all().isEmpty())
            assertTrue(db.groups().all().isEmpty())
            SubscriptionGroupStore(db).save(null, "Migrated", setOf("channel/UCtest"))
            assertEquals(setOf("channel/UCtest"), db.groups().all().single().channelIds)
            val id = PlaylistStore(db).create("Migration success")
            assertEquals("Migration success", db.playlists().find(id)?.name)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
