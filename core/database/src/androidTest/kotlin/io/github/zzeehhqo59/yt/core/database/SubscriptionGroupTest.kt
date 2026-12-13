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
    @Test fun groupsMembershipAndBackup() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            YtDatabase::class.java).build()
        try {
            val row = SubscriptionRow("channel/UCtest", "Channel", "https://www.youtube.com/channel/UCtest", null, 1L)
            db.library().saveSubscription(row)
            val store = SubscriptionGroupStore(db)
            store.save(null, "เพลง", setOf(row.id, "missing"))
            store.save(null, "Other", setOf(row.id))
            val tx = BackupTransactions(db)
            val original = tx.snapshot()
            assertEquals(2, original.groups.size)
            assertTrue(original.groups.all { it.channelIds == setOf(row.id) })
            val bytes = ByteArrayOutputStream().also { BackupCodec.write(original, it) }.toByteArray()
            assertEquals(original, BackupCodec.read(ByteArrayInputStream(bytes)))
            val first = original.groups.first().group.id
            store.save(first, "Renamed", emptySet())
            tx.merge(original)
            assertEquals("Renamed", db.groups().find(first)?.name)
            store.delete(first)
            assertEquals(1, db.library().allSubscriptions().size)
            tx.merge(original)
            tx.merge(original)
            assertEquals(2, db.groups().all().size)
            db.library().removeSubscription(row.id)
            assertTrue(db.groups().all().all { it.members.isEmpty() })
        } finally { db.close() }
    }

    @Test fun legacyV2KeepsGroupsEmpty() {
        val legacy = """{"format":"yt-local-library","version":2,"history":[],"saved":[],"subscriptions":[],"searches":[],"playlists":[]}"""
        assertTrue(BackupCodec.read(ByteArrayInputStream(legacy.toByteArray())).groups.isEmpty())
    }
}
