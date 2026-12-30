package io.github.zzeehhqo59.yt

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.os.Build
import io.github.zzeehhqo59.yt.core.diagnostics.*
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

internal class CrashResearch(private val app: Application) {
    private val directory = File(app.noBackupFilesDir, "pending-incidents")
    private val id = UUID.randomUUID().toString()
    private val current = File(directory, "$id.log")
    private val once = AtomicBoolean()
    private val started = System.currentTimeMillis()
    private var imported = emptyList<File>()
    private var lastExit = 0L

    fun install() {
        val original = Thread.getDefaultUncaughtExceptionHandler() ?: return
        val main = Thread.currentThread()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (once.compareAndSet(false, true)) {
                    val place = if (background) ResearchScreen.BACKGROUND else screen
                    val event = DiagnosticEvent(ErrorCode.INCIDENT, Operation.APP_CRASH, id,
                        System.currentTimeMillis(), build = BuildConfig.VERSION_NAME, androidApi = Build.VERSION.SDK_INT,
                        incident = Incident.capture(place, thread === main, error))
                    // Independent of the regular writer and its locks. Never wait for a coroutine here.
                    DiagnosticDisk(current).write(listOf(event))
                }
            } catch (_: Throwable) {
                // Recording is best effort, including when storage or memory is exhausted.
            } finally {
                original.uncaughtException(thread, error)
            }
        }
    }

    fun recover(): List<DiagnosticEvent> {
        imported = directory.listFiles().orEmpty().filter { it != current && it.extension == "log" }
            .sortedByDescending { it.lastModified() }
        val events = imported.take(10).flatMap { file ->
            runCatching { DiagnosticDisk(file).read().take(1) }.getOrDefault(emptyList())
        }.filter { it.code == ErrorCode.INCIDENT }
        if (Build.VERSION.SDK_INT < 30) return events
        return events + runCatching { systemExits(events) }.getOrDefault(emptyList())
    }

    @androidx.annotation.RequiresApi(30)
    private fun systemExits(events: List<DiagnosticEvent>): List<DiagnosticEvent> {
        val since = maxOf(app.getSharedPreferences("exit_cursor", 0).getLong("seen", 0L), started - 604_800_000L)
        val manager = app.getSystemService(ActivityManager::class.java) ?: return emptyList()
        return manager.getHistoricalProcessExitReasons(app.packageName, 0, 16).mapNotNull { exit ->
            val time = exit.timestamp
            if (time <= since || time >= started || exit.processName != app.packageName) return@mapNotNull null
            lastExit = maxOf(lastExit, time)
            val operation = when (exit.reason) {
                ApplicationExitInfo.REASON_CRASH -> Operation.APP_CRASH
                ApplicationExitInfo.REASON_CRASH_NATIVE -> Operation.NATIVE_CRASH
                ApplicationExitInfo.REASON_ANR -> Operation.APP_ANR
                ApplicationExitInfo.REASON_LOW_MEMORY -> Operation.LOW_MEMORY_EXIT
                else -> return@mapNotNull null
            }
            if (operation == Operation.APP_CRASH && events.any { abs(it.timestampMillis - time) < 5000L }) return@mapNotNull null
            val trace = UUID.nameUUIDFromBytes("exit-$time-$operation".toByteArray()).toString()
            // Android's exit record does not establish which build or screen was running.
            DiagnosticEvent(ErrorCode.INCIDENT, operation, trace, time, build = "unknown",
                incident = Incident(ResearchScreen.UNKNOWN, IncidentThread.SYSTEM, Fault.SYSTEM))
        }
    }

    fun acknowledge() {
        if (lastExit > 0L) app.getSharedPreferences("exit_cursor", 0).edit().putLong("seen", lastExit).apply()
        imported.forEach { it.delete() }
    }

    companion object {
        @Volatile var screen = ResearchScreen.STARTUP
        @Volatile var background = false
    }
}
