package io.github.zzeehhqo59.yt.core.diagnostics

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Single writer; replace a bounded snapshot atomically, never deserialize arbitrary objects. */
class DiagnosticDisk(private val file: File) {
    fun read(): List<DiagnosticEvent> {
        if (!file.exists()) return emptyList()
        if (!file.isFile || file.length() > LIMIT) throw IOException("Diagnostic snapshot size")
        val bytes = file.inputStream().use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n > LIMIT - output.size()) throw IOException("Diagnostic snapshot size")
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
        val lines = bytes.toString(Charsets.UTF_8).lineSequence()
        if (lines.firstOrNull() != HEADER) throw IOException("Diagnostic snapshot version")
        return lines.drop(1).take(200).mapNotNull(DiagnosticReport::decode).toList()
    }
    fun write(events: List<DiagnosticEvent>) {
        val bytes = (listOf(HEADER) + events.take(200).map(DiagnosticReport::encode)).joinToString("\n").toByteArray(Charsets.UTF_8)
        require(bytes.size <= LIMIT)
        val parent = requireNotNull(file.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Diagnostic directory")
        val temp = File(parent, file.name + ".tmp")
        try {
            FileOutputStream(temp).use { stream -> stream.write(bytes); stream.fd.sync() }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { if (temp.exists()) temp.delete() }
    }
    private companion object { const val HEADER = "YT_DIAGNOSTICS_1"; const val LIMIT = 128 * 1024 }
}
