package io.github.zzeehhqo59.yt

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import io.github.zzeehhqo59.yt.core.database.LibraryBackup
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile

internal data class TakeoutResult(val imported: Int, val readable: Int, val skipped: Int, val indexOnly: Boolean, val writeFailures: Int = 0, val archiveFailed: Boolean = false)

/** Offline, bounded subscription import. Archive entry names are never extracted to disk. */
internal object TakeoutImporter {
    private const val MAX_ARCHIVE = 2L * 1024 * 1024 * 1024
    private const val MAX_ENTRY = 24 * 1024 * 1024

    /** Commit each recognized data file independently. One bad entry cannot undo earlier imports. */
    suspend fun importFiles(context: Context, uris: List<Uri>, save: suspend (LibraryBackup) -> Int): TakeoutResult {
        var imported = 0
        var readable = 0
        var skipped = 0
        var indexFound = false
        var recognized = 0
        var writeFailures = 0
        var archiveFailed = false

        suspend fun consume(kind: String, input: InputStream) {
            recognized++
            try {
                val content = bounded(input).toString(Charsets.UTF_8).removePrefix("\uFEFF")
                val rows = when (kind) {
                    "csv" -> SubscriptionImportParser.csv(content, System.currentTimeMillis())
                    "json" -> SubscriptionImportParser.json(content, System.currentTimeMillis())
                    else -> emptyList()
                }
                val backup = LibraryBackup(emptyList(), emptyList(), rows, emptyList())
                if (backup.count == 0) { skipped++; return }
                // Each batch is small and atomic. If a batch fails, smaller sub-batches
                // isolate individual bad rows while preserving all successfully committed data.
                suspend fun persist(batch: LibraryBackup) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    try { imported += save(batch); readable++ }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (failure: Exception) {
                        val constraint = generateSequence<Throwable>(failure) { it.cause }.take(8)
                            .any { it is android.database.sqlite.SQLiteConstraintException || it is IllegalArgumentException }
                        val split = if (constraint) splitTakeoutBatch(batch) else emptyList()
                        if (split.size <= 1) writeFailures += batch.count.coerceAtLeast(1)
                        else for (child in split) persist(child)
                    }
                }
                for (batch in takeoutBatches(backup)) persist(batch)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { skipped++ }
        }

        for (uri in uris.distinct()) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            var temp: File? = null
            try {
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment.orEmpty()
                if (name.endsWith("archive_browser.html", true)) { indexFound = true; continue }
                val direct = identify(name, standalone = true)
                if (direct != null) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { consume(direct, it) }
                    continue
                }
                if (name.endsWith(".csv", true) || name.endsWith(".json", true) || name.endsWith(".html", true)) {
                    skipped++; continue
                }
                val archive = File.createTempFile("yt-takeout-", ".zip", context.cacheDir)
                temp = archive
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    archive.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var size = 0L
                        val budget = minOf(MAX_ARCHIVE, (context.cacheDir.usableSpace - 64L * 1024 * 1024).coerceAtLeast(0))
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            size += n
                            require(size <= budget)
                            output.write(buffer, 0, n)
                        }
                    }
                }
                ZipFile(archive).use { zip ->
                    val entries = zip.entries()
                    var examined = 0
                    while (entries.hasMoreElements() && examined++ < 20_000) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        if (entry.name.substringAfterLast('/').equals("archive_browser.html", true)) {
                            indexFound = true; continue
                        }
                        val kind = identify(entry.name)
                        if (kind == null) continue
                        if (entry.size > MAX_ENTRY) { skipped++; continue }
                        try { zip.getInputStream(entry).use { consume(kind, it) } }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { skipped++ }
                    }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { archiveFailed = true }
            finally { temp?.delete() }
        }
        return TakeoutResult(imported, readable, skipped, indexFound && recognized == 0 && readable == 0, writeFailures, archiveFailed)
    }

    internal fun identify(path: String, standalone: Boolean = false): String? {
        val parts = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.any { it == ".." || it == "." }) return null
        val file = parts.last().trim().lowercase(Locale.ROOT)
        return when {
            file.endsWith(".csv") -> "csv"
            file.endsWith(".json") -> "json"
            else -> null
        }
    }

    private fun bounded(input: InputStream): ByteArray {
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(result.size() + n <= MAX_ENTRY)
            result.write(buffer, 0, n)
        }
        return result.toByteArray()
    }

}
