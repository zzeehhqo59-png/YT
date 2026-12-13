package io.github.zzeehhqo59.yt.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class SubscriptionGroupTest {
    @Test fun groupsPersistMergeAndCascadeWithoutRemovingSubscriptions() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YtDatabase::class.java).build()
        try {
            val channel = SubscriptionRow("channel/UCtest", "Channel", "https://www.youtube.com/channel/UCtest", null, 1)
            db.library().saveSubscription(channel)
            val store = SubscriptionGroupStore(db)
            store.save(null, "ข่าว", setOf(channel.id, "missing"))
            val first = db.groups().all().single()
            assertEquals(listOf(channel.id), first.channelIds)
            val backup = BackupTransactions(db).snapshot()
            val output = ByteArrayOutputStream()
            BackupCodec.write(backup, output)
            assertEquals(backup, BackupCodec.read(ByteArrayInputStream(output.toByteArray())))
            store.save(first.group.id, "New", emptySet())
            BackupTransactions(db).merge(backup)
            assertTrue(db.groups().all().single().channelIds.isEmpty())
            store.delete(first.group.id)
            assertEquals(1, db.library().allSubscriptions().size)
            BackupTransactions(db).merge(backup)
            BackupTransactions(db).merge(backup)
            assertEquals(1, db.groups().all().size)
            store.unsubscribe(channel.id)
            assertTrue(db.groups().all().single().channelIds.isEmpty())
        } finally { db.close() }
    }

    @Test fun v2BackupHasNoGroups() {
        val old = """{"format":"yt-local-library","version":2,"history":[],"saved":[],"subscriptions":[],"searches":[],"playlists":[]}"""
        assertTrue(BackupCodec.read(ByteArrayInputStream(old.toByteArray())).groups.isEmpty())
    }
}
