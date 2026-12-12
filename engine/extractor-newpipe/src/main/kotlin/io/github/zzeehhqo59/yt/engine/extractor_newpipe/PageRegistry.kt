package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import java.util.UUID
import org.schabi.newpipe.extractor.Page
import io.github.zzeehhqo59.yt.engine.extractor_api.ExtractionFailure
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

/** Holds complete provider Page objects, not just the URL or a serialized secret. */
internal class PageRegistry(
    private val capacity: Int = 40,
    private val lifetimeMillis: Long = 15 * 60_000L,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private data class Entry(val scope: String, val page: Page, val expires: Long)
    private val entries = LinkedHashMap<String, Entry>()
    init { require(capacity > 0 && lifetimeMillis > 0) }

    @Synchronized fun issue(scope: String, page: Page?): String? {
        if (page == null || !Page.isValid(page)) return null
        entries.entries.removeAll { it.value.expires <= now() }
        while (entries.size >= capacity) entries.remove(entries.keys.first())
        return UUID.randomUUID().toString().also { entries[it] = Entry(scope, page, now() + lifetimeMillis) }
    }

    @Synchronized fun resolve(scope: String, token: String): Page {
        val entry = entries[token]
        if (entry == null || entry.scope != scope || entry.expires <= now()) {
            throw ExtractionFailure(FailureKind.EXPIRED_PAGE)
        }
        return entry.page
    }
}
