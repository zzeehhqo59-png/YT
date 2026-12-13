package io.github.zzeehhqo59.yt.core.cache

import org.junit.Assert.*
import org.junit.Test

class CacheBudgetTest {
    @Test fun capsByFreeSpaceAndQuota() {
        val b = CacheBudget.calculate(32L * 1024 * CacheBudget.MIB, null)
        assertEquals(34_359_738L, b.total)
        assertTrue(b.home + b.subscriptions + b.images <= b.total)
        val limited = CacheBudget.calculate(Long.MAX_VALUE, 2 * CacheBudget.MIB)
        assertEquals(2 * CacheBudget.MIB, limited.total)
        assertTrue(limited.home + limited.subscriptions + limited.images <= limited.total)
        assertEquals(0L, CacheBudget.calculate(0, null).images)
    }
    @Test fun ttlAndWatermark() {
        assertTrue(CachePolicy.fresh(100, 100 + CachePolicy.FRESH_MS))
        assertFalse(CachePolicy.valid(100, 100 + CachePolicy.TTL_MS + 1))
        assertFalse(CachePolicy.valid(100, 99))
        assertEquals(800L, CachePolicy.trimTarget(1000))
    }
}
