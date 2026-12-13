package io.github.zzeehhqo59.yt.core.cache
import org.junit.Assert.*
import org.junit.Test
class CachePolicyTest {
    @Test fun capsAtFreeQuotaAndMaximum() {
        assertEquals(CachePolicy.MAX_TOTAL, CachePolicy.budget(Long.MAX_VALUE, null).total)
        assertEquals(1000L, CachePolicy.budget(1_000_000, null).total)
        assertEquals(8000L, CachePolicy.budget(100_000_000, 8000).total)
        assertEquals(0L, CachePolicy.budget(0, 0).images)
    }
    @Test fun allocationsDoNotExceedTotal() {
        for (space in listOf(0L, 1_000_000L, 5_000_000_000L, Long.MAX_VALUE)) {
            val b = CachePolicy.budget(space, null)
            assertTrue(b.home + b.subscriptions + b.images <= b.total)
            assertTrue(b.home <= CachePolicy.MAX_FEED && b.images <= CachePolicy.MAX_IMAGES)
        }
        assertEquals(80L, CachePolicy.trimTarget(100))
    }
    @Test fun freshnessAndExpiryUseSaveTime() {
        val now = 100_000_000L
        assertTrue(CachePolicy.fresh(now - CachePolicy.FRESH_MS, now))
        assertFalse(CachePolicy.fresh(now - CachePolicy.FRESH_MS - 1, now))
        assertTrue(CachePolicy.valid(now - CachePolicy.TTL_MS, now))
        assertFalse(CachePolicy.valid(now - CachePolicy.TTL_MS - 1, now))
        assertFalse(CachePolicy.valid(now + 1, now))
    }
}
