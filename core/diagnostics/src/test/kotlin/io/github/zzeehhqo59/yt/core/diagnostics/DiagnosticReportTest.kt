package io.github.zzeehhqo59.yt.core.diagnostics

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiagnosticReportTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun reportRoundTripAndBoundedPersistence() = runBlocking {
        val file = File(temp.newFolder(), "diag")
        val disk = DiagnosticDisk(file)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = DiagnosticStore(2, "0.9.7", 36)
            store.attach(scope, disk)
            store.report(ErrorCode.DOWNLOAD, Operation.DOWNLOAD_TRANSFER, DiagnosticReason.IO, 123)
            store.observe(Operation.SHORTS_SEARCH, 250, 0)
            withTimeout(5000) { store.storage.first { it == DiagnosticStorage.SAVED } }
            val rows = disk.read()
            assertEquals(2, rows.size)
            assertEquals(store.events.value, rows)
            val text = DiagnosticReport.format(rows, "YT 0.9.7")
            assertTrue(text.contains("YT RESEARCH REPORT v1"))
            assertTrue(text.contains("reason=IO"))
            assertTrue(text.contains("EMPTY"))
            assertTrue(text.contains("API 36"))
            assertFalse(text.contains("https://"))
            store.clear()
            withTimeout(5000) { store.storage.first { it == DiagnosticStorage.SAVED } }
            assertTrue(disk.read().isEmpty())
        } finally { scope.cancel() }
    }
    @Test fun oldEventsExpireAndEarlyClearDoesNotRestore() = runBlocking {
        val file = File(temp.newFolder(), "diag")
        val disk = DiagnosticDisk(file)
        val now = 1_800_000_000_000L
        val old = DiagnosticStore(clock = { now - 8 * 86_400_000L }).report(ErrorCode.NETWORK, Operation.PLAY)
        val recent = DiagnosticStore(clock = { now }).report(ErrorCode.PLAYBACK, Operation.PLAY)
        disk.write(listOf(old, recent))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = DiagnosticStore(clock = { now })
            store.attach(scope, disk)
            withTimeout(5000) { store.storage.first { it == DiagnosticStorage.SAVED } }
            assertEquals(listOf(recent), store.events.value)
            val cleared = DiagnosticStore(clock = { now })
            cleared.clear()
            cleared.attach(scope, disk)
            withTimeout(5000) { cleared.storage.first { it == DiagnosticStorage.SAVED } }
            assertTrue(cleared.events.value.isEmpty())
            assertTrue(disk.read().isEmpty())
        } finally { scope.cancel() }
    }
    @Test fun malformedRowsAreNotExported() {
        assertNull(DiagnosticReport.decode("https://example.invalid/private"))
        assertNull(DiagnosticReport.decode("NETWORK\tPLAY\tnot-a-trace\t123\t\t\tERROR\t\t\t0.9.7\t36"))
    }
    @Test fun unreadableSnapshotSurvivesUntilExplicitClear() = runBlocking {
        val file = File(temp.newFolder(), "diag")
        file.writeText("unknown-format")
        val disk = DiagnosticDisk(file)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = DiagnosticStore()
            store.attach(scope, disk)
            withTimeout(5000) { store.storage.first { it == DiagnosticStorage.UNAVAILABLE } }
            assertEquals("unknown-format", file.readText())
            store.clear()
            withTimeout(5000) { store.storage.first { it == DiagnosticStorage.SAVED } }
            assertTrue(disk.read().isEmpty())
        } finally { scope.cancel() }
    }
}
