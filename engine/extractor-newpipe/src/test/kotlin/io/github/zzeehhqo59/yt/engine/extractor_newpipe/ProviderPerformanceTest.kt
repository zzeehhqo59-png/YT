package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import java.io.ByteArrayInputStream
import java.io.IOException
import kotlinx.coroutines.*
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class ProviderPerformanceTest {
    @Test fun metadataLimitIsExact() {
        assertEquals("abc", readProviderText(ByteArrayInputStream("abc".toByteArray()), 3))
        try {
            readProviderText(ByteArrayInputStream("abcd".toByteArray()), 3)
            fail("oversize accepted")
        } catch (_: IOException) {}
    }
    @Test fun metadataCacheUsesLruAndMonotonicExpiry() {
        var now = 0L
        val cache = ProviderMetadataCache<String>(2, 100) { now }
        cache.put("a", "A"); cache.put("b", "B")
        assertEquals("A", cache.get("a"))
        cache.put("c", "C")
        assertNull(cache.get("b"))
        now = 100L
        assertNull(cache.get("a")); assertNull(cache.get("c"))
    }
    @Test fun cancelledProviderCancelsItsRegisteredCall() = runBlocking {
        val entered = CompletableDeferred<Call>()
        val job = launch {
            ProviderCancellation.run {
                val call = OkHttpClient().newCall(Request.Builder().url("https://example.invalid/").build())
                ProviderCancellation.register(call)
                entered.complete(call)
                val deadline = System.nanoTime() + 2_000_000_000L
                while (!call.isCanceled() && System.nanoTime() < deadline) Thread.sleep(5)
            }
        }
        val call = withTimeout(5_000) { entered.await() }
        job.cancelAndJoin()
        assertTrue(call.isCanceled())
    }
}
