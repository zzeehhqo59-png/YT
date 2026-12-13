package io.github.zzeehhqo59.yt.feature.home

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.cache.FeedCache
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeFeedCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private var now = 1_800_000_000_000L
    private fun video(id: Int) = VideoSummary(id.toString().padStart(11, '0'), "ภาษาไทย $id",
        "Channel", "https://i.ytimg.com/vi/test/hqdefault.jpg", 120, 42,
        false, "today", "https://www.youtube.com/@test", null)

    @Test fun roundTripAcrossInstancesAndTopics() {
        val dir = folder.newFolder()
        FeedCache(dir) { now }.write("ไทย", listOf(video(1), video(2), video(1)))
        val reopened = FeedCache(dir) { now }
        assertEquals(listOf(video(1), video(2)), reopened.read("ไทย")?.items)
        assertNull(reopened.read("English"))
        reopened.write("English", listOf(video(3)))
        assertEquals(listOf(video(1), video(2)), reopened.read("ไทย")?.items)
    }

    @Test fun expiredEntryNotShown() {
        val dir = folder.newFolder()
        val cache = FeedCache(dir) { now }
        cache.write("home", listOf(video(1)))
        now += FeedCache.TTL_MS + 1
        assertNull(cache.read("home"))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test fun corruptFileRejectedAndRemoved() {
        val dir = folder.newFolder()
        val cache = FeedCache(dir) { now }
        cache.write("home", listOf(video(1)))
        dir.listFiles()!!.single().writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(runCatching { cache.read("home") }.isFailure)
        assertNull(cache.read("home"))
    }

    @Test fun boundedRowsBytesAndEntryCount() {
        val dir = folder.newFolder()
        val cache = FeedCache(dir) { now }
        cache.write("home", (1..300).map(::video))
        assertEquals(FeedCache.MAX_ITEMS, cache.read("home")?.items?.size)
        for (i in 1..20) { now++; cache.write("topic$i", listOf(video(i))) }
        assertTrue(dir.listFiles()!!.size <= FeedCache.MAX_ENTRIES)
        assertTrue(dir.listFiles()!!.all { it.length() <= FeedCache.MAX_BYTES })
        assertNull(cache.read("home"))
        assertNotNull(cache.read("topic20"))
    }

    @Test fun clearOnlyOwnDirectoryAndReplaceSnapshot() {
        val dir = folder.newFolder()
        val other = folder.newFile("library.json").apply { writeText("keep") }
        val cache = FeedCache(dir) { now }
        cache.write("home", listOf(video(1)))
        cache.write("home", listOf(video(2)))
        assertEquals(listOf(video(2)), cache.read("home")?.items)
        cache.clear()
        assertNull(cache.read("home"))
        assertEquals("keep", other.readText())
    }

    @Test fun largeMetadataCannotExceedFileBudget() {
        val dir = folder.newFolder()
        val cache = FeedCache(dir) { now }
        cache.write("large", (1..120).map {
            video(it).copy(title = "ก".repeat(5000), thumbnailUrl = "x".repeat(10000),
                channelAvatarUrl = "ก".repeat(2048), channelUrl = "ก".repeat(2048))
        })
        val result = cache.read("large")!!
        assertTrue(result.items.isNotEmpty())
        assertTrue(result.items.all { it.title.length <= 1024 && it.thumbnailUrl == null })
        assertTrue(dir.listFiles()!!.single().length() <= FeedCache.MAX_BYTES)
    }
}
