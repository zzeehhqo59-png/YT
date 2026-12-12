package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in real-network check. A skipped test is not a successful extraction. */
class LiveSearchTest {
    @Test fun publicSearchReturnsRealVideoIds() {
        assumeTrue(System.getenv("YT_LIVE_SMOKE") == "1")
        runBlocking {
            val result = NewPipeAdapter("live-smoke").search("Android developers")
            assertTrue("No public video results", result.items.isNotEmpty())
            assertTrue(result.items.all { it.id.matches(Regex("[A-Za-z0-9_-]{11}")) && it.title.isNotBlank() })
        }
    }
}
