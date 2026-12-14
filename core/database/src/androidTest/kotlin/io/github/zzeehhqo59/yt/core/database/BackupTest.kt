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
class BackupTest {
    private val video = StoredVideo.from(VideoSummary("12345678901", "ภาษาไทย", "Channel", null, 120))
    private val backup = LibraryBackup(
        listOf(HistoryRow(video, 30_000, 120_000, 2, false)),
        listOf(SavedRow(video, SavedKind.LIKE.name, 2)),
        listOf(SubscriptionRow("channel/UCtest", "Test", "https://www.youtube.com/channel/UCtest", null, 2)),
        listOf(SearchRow("เพลง", 2))
    )
    @Test fun roundTrip() {
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(backup, it) }.toByteArray()
        assertEquals(backup, BackupCodec.read(ByteArrayInputStream(bytes)))
    }
    @Test fun dislikeRoundTripAndNewerReactionWins() = runBlocking {
        val dislike = backup.copy(saved = listOf(SavedRow(video, SavedKind.DISLIKE.name, 3)))
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(dislike, it) }.toByteArray()
        assertEquals(dislike, BackupCodec.read(ByteArrayInputStream(bytes)))
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YtDatabase::class.java).build()
        try {
            val transactions = BackupTransactions(db)
            transactions.merge(backup)
            transactions.merge(dislike)
            transactions.merge(backup)
            assertEquals(SavedKind.DISLIKE.name, transactions.snapshot().saved.single().kind)
        } finally { db.close() }
    }

    @Test fun largeHistoryRoundTripAndTruncatedBackupRejected() {
        val many = backup.copy(history = List(20_001) { index ->
            HistoryRow(video.copy(id = index.toString().padStart(11, '0')), 1, 120_000, 2, false)
        })
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(many, it) }.toByteArray()
        assertEquals(many, BackupCodec.read(ByteArrayInputStream(bytes)))
        assertTrue(runCatching { BackupCodec.read(ByteArrayInputStream(bytes.copyOf(bytes.size - 1))) }.isFailure)
    }

    @Test fun legacyV4StillReadable() {
        val old = """{"format":"yt-local-library","version":4,"history":[],"saved":[],"subscriptions":[],"searches":[],"playlists":[],"groups":[]}"""
        assertEquals(LibraryBackup(emptyList(), emptyList(), emptyList(), emptyList()), BackupCodec.read(ByteArrayInputStream(old.toByteArray())))
    }

    @Test fun invalidFormatRejected() {
        val error = runCatching { BackupCodec.read(ByteArrayInputStream("""{"format":"other","version":1}""".toByteArray())) }
        assertTrue(error.isFailure)
    }
    @Test fun deeplyNestedFileRejected() {
        val bytes = ("[".repeat(50) + "0" + "]".repeat(50)).toByteArray()
        assertTrue(runCatching { BackupCodec.read(ByteArrayInputStream(bytes)) }.isFailure)
    }

    @Test fun mergePreservesNewerAndIndependentKinds() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YtDatabase::class.java).build()
        try {
            val dao = db.library()
            dao.saveHistory(HistoryRow(video, 90_000, 120_000, 3, false))
            dao.saveVideo(SavedRow(video, SavedKind.WATCH_LATER.name, 1))
            val transactions = BackupTransactions(db)
            transactions.merge(backup)
            transactions.merge(backup)
            val result = transactions.snapshot()
            assertEquals(90_000L, result.history.single().positionMs)
            assertEquals(2, result.saved.size)
            assertEquals(1, result.subscriptions.size)
            assertEquals(1, result.searches.size)
        } finally { db.close() }
    }
}
