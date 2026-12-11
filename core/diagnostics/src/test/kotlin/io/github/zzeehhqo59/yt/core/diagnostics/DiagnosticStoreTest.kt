package io.github.zzeehhqo59.yt.core.diagnostics

import org.junit.Assert.*
import org.junit.Test

class DiagnosticStoreTest {
    @Test fun boundedNewestFirst() {
        val store = DiagnosticStore(2)
        store.report(ErrorCode.SETTINGS_READ, Operation.READ_THEME)
        store.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_THEME)
        store.report(ErrorCode.EXTRACTION, Operation.SEARCH)
        assertEquals(listOf(ErrorCode.EXTRACTION, ErrorCode.SETTINGS_WRITE), store.events.value.map { it.code })
        assertNotEquals(store.events.value[0].traceId, store.events.value[1].traceId)
        store.clear()
        assertTrue(store.events.value.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCapacity() { DiagnosticStore(0) }
}
