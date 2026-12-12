package io.github.zzeehhqo59.yt.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class PlaylistTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val first = VideoSummary("12345678901", "First", "Channel", null, 120)
    private val second = VideoSummary("12345678902", "Second", "Channel", null, 120)

    @Test fun CRUDOrderDuplicateCascadeAndBackup() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, YtDatabase::class.java).build()
        try {
            val store = PlaylistStore(db)
            val a = store.create("เพลง", first)
            val b = store.create("Other", first)
            store.setVideo(a, first, true)
            store.setVideo(a, second, true)
            store.move(a, second.id, -1)
            store.rename(a, "New")
            val tx = BackupTransactions(db)
            val backup = tx.snapshot()
            val item = backup.playlists.first { it.playlist.id == a }
            assertEquals("New", item.playlist.name)
            assertEquals(listOf(second.id, first.id), item.orderedVideos.map { it.video.id })
            val output = ByteArrayOutputStream()
            BackupCodec.write(backup, output)
            assertEquals(backup, BackupCodec.read(ByteArrayInputStream(output.toByteArray())))
            store.setVideo(a, first, false)
            tx.merge(backup)
            assertEquals(listOf(second.id), db.playlists().videos(a).map { it.video.id })
            store.delete(a)
            assertTrue(db.playlists().videos(a).isEmpty())
            assertEquals(first.id, db.playlists().videos(b).single().video.id)
            tx.merge(backup)
            tx.merge(backup)
            assertEquals(2, db.playlists().all().size)
            assertEquals(2, db.playlists().videos(a).size)
        } finally { db.close() }
    }

    @Test fun legacyBackupAccepted() {
        val legacy = """{"format":"yt-local-library","version":1,"history":[],"saved":[],"subscriptions":[],"searches":[]}"""
        assertTrue(BackupCodec.read(ByteArrayInputStream(legacy.toByteArray())).playlists.isEmpty())
    }

    @Test fun rejectsMalformedPlaylist() {
        val bad = """{"format":"yt-local-library","version":2,"history":[],"saved":[],"subscriptions":[],"searches":[],"playlists":[{"id":"bad","name":"x","createdAt":1,"updatedAt":1,"videos":[]}]}"""
        assertTrue(runCatching { BackupCodec.read(ByteArrayInputStream(bad.toByteArray())) }.isFailure)
    }
}
