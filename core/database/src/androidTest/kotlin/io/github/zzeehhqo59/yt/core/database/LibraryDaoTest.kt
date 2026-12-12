package io.github.zzeehhqo59.yt.core.database

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryDaoTest {
    private lateinit var db: YtDatabase
    private lateinit var dao: LibraryDao
    private val video = StoredVideo.from(VideoSummary("12345678901", "Test", "Channel", null, 120))

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YtDatabase::class.java).build()
        dao = db.library()
    }
    @After fun close() { db.close() }

    @Test fun independentSavedKindsAndHistory() = runBlocking {
        dao.saveHistory(HistoryRow(video, 30_000, 120_000, 1, false))
        dao.saveHistory(HistoryRow(video, 50_000, 120_000, 2, false))
        assertEquals(50_000L, dao.historyFor(video.id)?.positionMs)
        dao.saveVideo(SavedRow(video, SavedKind.LIKE.name, 1))
        dao.saveVideo(SavedRow(video, SavedKind.WATCH_LATER.name, 2))
        assertEquals(2, dao.saved().first().size)
        dao.removeSaved(video.id, SavedKind.LIKE.name)
        dao.clearHistory()
        assertNull(dao.historyFor(video.id))
        assertEquals(SavedKind.WATCH_LATER.name, dao.saved().first().single().kind)
    }

    @Test fun subscriptionAndSearchUpsert() = runBlocking {
        val row = SubscriptionRow("channel/UCtest", "Channel", "https://www.youtube.com/channel/UCtest", null, 1)
        dao.saveSubscription(row)
        dao.saveSubscription(row.copy(name = "Updated"))
        assertEquals("Updated", dao.subscriptions().first().single().name)
        dao.removeSubscription(row.id)
        assertTrue(dao.subscriptions().first().isEmpty())
        dao.saveSearch(SearchRow("ภาษาไทย", 1))
        dao.saveSearch(SearchRow("ภาษาไทย", 2))
        assertEquals(2L, dao.searches().first().single().searchedAt)
        dao.clearSearches()
        assertTrue(dao.searches().first().isEmpty())
    }
}
