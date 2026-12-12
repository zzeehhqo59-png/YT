package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import org.junit.Assert.*
import org.junit.Test
import org.schabi.newpipe.extractor.Page
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

class PageRegistryTest {
    @Test fun tokenIsScopedAndExpires() {
        var now = 0L
        val registry = PageRegistry(2, 10) { now }
        val page = Page("https://example.com/next", "cursor", byteArrayOf(1, 2))
        val token = requireNotNull(registry.issue("search:one", page))
        assertSame(page, registry.resolve("search:one", token))
        assertExpired { registry.resolve("search:two", token) }
        now = 10
        assertExpired { registry.resolve("search:one", token) }
    }
    @Test fun boundedRegistry() {
        val registry = PageRegistry(1)
        val old = requireNotNull(registry.issue("a", Page("https://example.com/old")))
        registry.issue("a", Page("https://example.com/new"))
        assertExpired { registry.resolve("a", old) }
    }
    private fun assertExpired(block: () -> Unit) {
        try { block(); fail("expected expired token") }
        catch (e: ExtractionFailure) { assertEquals(FailureKind.EXPIRED_PAGE, e.kind) }
    }
}
