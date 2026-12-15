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
    @Test fun numericPerformanceEventsAreBoundedAndClearable() {
        val store = DiagnosticStore(1)
        store.timing(Operation.DOWNLOAD_RESOLVE, 80)
        store.timing(Operation.DOWNLOAD_TRANSFER, 1200, 8192)
        val event = store.events.value.single()
        assertEquals(ErrorCode.TIMING, event.code)
        assertEquals(1200L, requireNotNull(event.durationMillis))
        assertEquals(8192L, requireNotNull(event.byteCount))
        store.clear()
        assertTrue(store.events.value.isEmpty())
    }
}
