package io.github.zzeehhqo59.yt.core.cache
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FeedDiskCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private var time = 1_800_000_000_000L
    private val video = VideoSummary("12345678901", "Title", "Channel", null, 30, publishedAtMillis = 100L)

    @Test fun accessChangesEvictionButNotTtl() {
        val cache = FeedDiskCache(folder.newFolder(), maxEntries = 2, clock = { time })
        cache.write("old", listOf(video))
        time += 1000
        cache.write("new", listOf(video))
        time += 1000
        assertEquals(100L, cache.read("old")?.items?.single()?.publishedAtMillis)
        time += 1000
        cache.write("third", listOf(video))
        assertNotNull(cache.read("old"))
        assertNull(cache.read("new"))
        time += CachePolicy.TTL_MS + 1
        cache.maintain()
        assertNull(cache.read("old"))
        assertNull(cache.read("third"))
    }

    @Test fun bytePressureTrimsToEightyPercent() {
        val dir = folder.newFolder()
        var budget = CachePolicy.MAX_FEED
        val cache = FeedDiskCache(dir, maxEntries = 64, budget = { budget }, clock = { time })
        repeat(8) { n ->
            time += 1000
            cache.write("key$n", listOf(video.copy(title = "x".repeat(1000))))
        }
        val used = dir.listFiles()!!.sumOf { it.length() }
        budget = used / 2
        cache.maintain()
        assertTrue(dir.listFiles()!!.sumOf { it.length() } <= CachePolicy.trimTarget(budget))
        assertNotNull(cache.read("key7"))
        assertNull(cache.read("key0"))
    }
}
