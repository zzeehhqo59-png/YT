package io.github.zzeehhqo59.yt.engine.extractor_newpipe

/** Only summary/related metadata is retained; signed playback URLs are never cached here. Gate-confined. */
internal class ProviderMetadataCache<T>(private val capacity: Int = 12, private val ttlMillis: Long = 60_000,
                                        private val clock: () -> Long = { System.nanoTime() / 1_000_000L }) {
    private data class Entry<T>(val value: T, val at: Long)
    private val entries = LinkedHashMap<String, Entry<T>>(capacity, .75f, true)
    init { require(capacity > 0 && ttlMillis > 0) }
    fun get(id: String): T? {
        val entry = entries[id] ?: return null
        if (clock() - entry.at >= ttlMillis) { entries.remove(id); return null }
        return entry.value
    }
    fun put(id: String, value: T) {
        entries[id] = Entry(value, clock())
        while (entries.size > capacity) entries.remove(entries.keys.first())
    }
}
