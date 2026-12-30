package io.github.zzeehhqo59.yt.core.diagnostics

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.io.File

class IncidentTest {
    @Test fun retainsOnlyTechnicalFieldsAcrossRestart() {
        val cause = IllegalStateException("private video URL")
        cause.stackTrace = arrayOf(StackTraceElement("io.github.zzeehhqo59.yt.WatchPlayer", "play", "secret", 17))
        val info = Incident.capture(ResearchScreen.SHORTS, true, RuntimeException("title", cause))
        assertEquals(Fault.STATE, info.fault)
        assertEquals("yt.WatchPlayer.play:17", info.site)
        val row = DiagnosticEvent(ErrorCode.INCIDENT, Operation.APP_CRASH, UUID.randomUUID().toString(),
            100, build = "0.9.13", androidApi = 36, incident = info)
        val file = File.createTempFile("incident", ".log")
        try {
            val disk = DiagnosticDisk(file)
            disk.write(listOf(row))
            assertEquals(listOf(row), DiagnosticDisk(file).read())
            val report = DiagnosticReport.format(disk.read(), "YT")
            assertTrue(report.contains("screen=SHORTS"))
            assertFalse(report.contains("private"))
            assertFalse(report.contains("secret"))
            assertFalse(report.contains("title"))
            assertNull(DiagnosticReport.decode(DiagnosticReport.encode(row).replace(info.site, "https://invalid")))
        } finally { file.delete() }
    }

    @Test fun oldRowsStayReadableAndExternalFramesAreExcluded() {
        val error = NullPointerException()
        error.stackTrace = arrayOf(StackTraceElement("unknown.thirdparty.Class", "method", "file", 7))
        val info = Incident.capture(ResearchScreen.MINI, false, error)
        assertEquals("-", info.site)
        assertEquals(IncidentThread.WORKER, info.thread)
        val old = DiagnosticStore().report(ErrorCode.NETWORK, Operation.PLAY)
        assertEquals(old, DiagnosticReport.decode(DiagnosticReport.encode(old)))
    }
}
