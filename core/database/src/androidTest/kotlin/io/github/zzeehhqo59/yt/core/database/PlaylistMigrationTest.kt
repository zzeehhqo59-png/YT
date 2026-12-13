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
    @Test fun migratesV1WithoutLosingLibrary() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "playlist-migration-test.db"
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
            old.version = 1
        }
        val db = Room.databaseBuilder(context, YtDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        try {
            assertEquals(30000L, db.library().allHistory().single().positionMs)
            assertEquals("LIKE", db.library().allSaved().single().kind)
            assertEquals("channel/UCtest", db.library().allSubscriptions().single().id)
            assertEquals("music", db.library().allSearches().single().query)
            assertTrue(db.playlists().all().isEmpty())
            val id = PlaylistStore(db).create("Migration success")
            assertEquals("Migration success", db.playlists().find(id)?.name)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
