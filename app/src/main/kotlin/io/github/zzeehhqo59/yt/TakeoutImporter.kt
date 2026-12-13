package io.github.zzeehhqo59.yt

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import android.text.Html
import android.text.style.URLSpan
import io.github.zzeehhqo59.yt.core.database.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject

internal data class TakeoutResult(val imported: Int, val readable: Int, val skipped: Int, val indexOnly: Boolean)


/** Read only recognized YouTube exports. No archive paths are extracted or interpreted as code. */
internal object TakeoutImporter {
    private const val MAX_ARCHIVE = 2L * 1024 * 1024 * 1024
    private const val MAX_ENTRY = 24 * 1024 * 1024
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private val channelId = Regex("UC[A-Za-z0-9_-]{22}")
    private val hosts = setOf("www.youtube.com", "youtube.com", "m.youtube.com", "music.youtube.com")
    private val cell = Regex("""<div\b[^>]*\bclass\s*=\s*["'][^"']*\bcontent-cell\b[^"']*["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val endCell = Regex("</div\\s*>", RegexOption.IGNORE_CASE)

    /** Commit each recognized data file independently. One bad entry cannot undo earlier imports. */
    suspend fun importFiles(context: Context, uris: List<Uri>, save: suspend (LibraryBackup) -> Int): TakeoutResult {
        var imported = 0
        var readable = 0
        var skipped = 0
        var indexFound = false
        var recognized = 0

        suspend fun consume(kind: String, input: InputStream) {
            recognized++
            try {
                val content = bounded(input).toString(Charsets.UTF_8).removePrefix("\uFEFF")
                val part = Accumulator()
                when (kind) {
                    "watch-json" -> jsonHistory(content, false, part)
                    "search-json" -> jsonHistory(content, true, part)
                    "watch-html" -> htmlHistory(content, false, part)
                    "search-html" -> htmlHistory(content, true, part)
                    "subscriptions" -> subscriptions(content, part)
                    "music" -> playlist(content, "YouTube Music", true, part)
                    else -> playlist(content, kind.removePrefix("playlist:"), false, part)
                }
                val backup = part.backup()
                skipped += part.skippedRows + (part.searches.size - 100).coerceAtLeast(0)
                if (backup.count == 0) { skipped++; return }
                // Each batch is small and atomic. If a batch fails, smaller sub-batches
                // isolate individual bad rows while preserving all successfully committed data.
                suspend fun persist(batch: LibraryBackup) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    try { imported += save(batch); readable++ }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) {
                        val split = splitTakeoutBatch(batch)
                        if (split.size <= 1) skipped += batch.count.coerceAtLeast(1)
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
                        if (kind == null || entry.size > MAX_ENTRY) { skipped++; continue }
                        try { zip.getInputStream(entry).use { consume(kind, it) } }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { skipped++ }
                    }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { skipped++ }
            finally { temp?.delete() }
        }
        return TakeoutResult(imported, readable, skipped, indexFound && recognized == 0 && readable == 0 && skipped == 0)
    }

    internal fun identify(path: String, standalone: Boolean = false): String? {
        val parts = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.any { it == ".." || it == "." }) return null
        val file = parts.last().trim().lowercase(Locale.ROOT)
        val youtubePath = parts.any { it.contains("youtube", ignoreCase = true) }
        if (!standalone && !youtubePath && parts.none { it.equals("history", true) || it.equals("subscriptions", true) || it == "ประวัติ" || it == "การติดตาม" }) return null
        return when (file) {
            "subscriptions.csv", "การติดตาม.csv" -> "subscriptions"
            "watch-history.json", "ประวัติการดู.json", "ประวัติการรับชม.json" -> "watch-json"
            "search-history.json", "ประวัติการค้นหา.json" -> "search-json"
            "watch-history.html", "ประวัติการดู.html", "ประวัติการรับชม.html" -> "watch-html"
            "search-history.html", "ประวัติการค้นหา.html" -> "search-html"
            "music library songs.csv", "เพลงในคลังเพลง.csv" -> "music"
            else -> {
                if (!file.endsWith(".csv") || (!standalone && parts.none { it.equals("playlists", true) || it == "เพลย์ลิสต์" || it == "รายการเล่น" })) return null
                if (file in setOf("playlists.csv", "เพลย์ลิสต์.csv")) return null
                if (standalone && !file.contains("videos") && !file.contains("วิดีโอ") && file !in setOf("watch later.csv", "ดูภายหลัง.csv", "likes.csv", "dislikes.csv")) return null
                val name = parts.last().dropLast(4).replace(Regex("-(?:videos|วิดีโอ)$", RegexOption.IGNORE_CASE), "").trim()
                name.takeIf { it.isNotBlank() }?.let { "playlist:" + it.take(100) }
            }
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

    private fun youtubeUrl(value: String?): URI? = runCatching {
        URI(value ?: return null).takeIf {
            it.scheme in setOf("https", "http") && it.host?.lowercase(Locale.ROOT) in hosts &&
                it.userInfo == null && it.port in listOf(-1, 443, 80)
        }
    }.getOrNull()

    private fun videoFromUrl(value: String?): String? {
        val url = youtubeUrl(value) ?: return null
        val path = url.path.orEmpty()
        val id = when {
            path == "/watch" -> Uri.parse(url.toString()).getQueryParameter("v")
            path.startsWith("/shorts/") -> path.substringAfter("/shorts/").substringBefore('/')
            else -> null
        }
        return id?.takeIf(videoId::matches)
    }

    private fun channelUrl(value: String?): String? {
        val uri = youtubeUrl(value) ?: return null
        val path = uri.path.orEmpty()
        if (!(path.startsWith("/channel/") || path.startsWith("/@") || path.startsWith("/user/") || path.startsWith("/c/"))) return null
        return "https://www.youtube.com" + path.trimEnd('/')
    }

    private fun queryFromUrl(value: String?): String? {
        val uri = youtubeUrl(value) ?: return null
        return if (uri.path == "/results") Uri.parse(uri.toString()).getQueryParameter("search_query")?.trim()?.takeIf { it.isNotBlank() } else null
    }

    private fun cleaned(value: String, limit: Int): String = value.replace("\u0000", "").trim().take(limit)
    private fun watchTitle(value: String) = value.removePrefix("Watched ").removePrefix("ดู ").removePrefix("รับชม ").trim()
    private fun searchTitle(value: String): String? = listOf("Searched for ", "ค้นหา ", "ค้นหาคำว่า ").sortedByDescending { it.length }
        .firstOrNull { value.startsWith(it, ignoreCase = true) }?.let { value.substring(it.length).trim() }

    internal fun parseTime(value: String): Long? {
        val text = value.trim().replace('\u00a0', ' ').replace(" ICT", " GMT+07:00").replace(" GMT+7", " GMT+07:00").replace(" น.", "")
        runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()?.takeIf { it >= 0 }?.let { return it }
        runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()?.takeIf { it >= 0 }?.let { return it }
        for (locale in listOf(Locale.US, Locale("th", "TH"))) {
            for (pattern in listOf("d MMM yyyy HH:mm:ss z", "d MMM yyyy, HH:mm:ss z", "d MMM yyyy HH:mm:ss", "yyyy-MM-dd HH:mm:ss z", "MMM d, yyyy, h:mm:ss a z", "MMM d, yyyy, h:mm:ss a", "d MMM yyyy HH:mm:ss z",
                "d MMM yyyy, HH:mm:ss z", "d MMM yyyy HH:mm:ss", "d MMM yyyy, HH:mm:ss",
                "d MMM yyyy, h:mm:ss a z", "d MMM yyyy h:mm:ss a z")) {
                val pos = ParsePosition(0)
                val date = SimpleDateFormat(pattern, locale).apply { isLenient = false }.parse(text, pos)
                if (date != null && pos.index == text.length && date.time >= 0 && date.time <= System.currentTimeMillis() + 86_400_000L) return date.time
            }
        }
        return null
    }

    private fun stored(id: String, title: String = id, channel: String = "", url: String? = null, short: Boolean = false) =
        StoredVideo(id, cleaned(title, 8192).ifBlank { id }, cleaned(channel, 4096),
            "https://i.ytimg.com/vi/$id/hqdefault.jpg", null, null, short, null, channelUrl(url), null)

    private fun jsonHistory(text: String, search: Boolean, acc: Accumulator) {
        // Bound JSON nesting before the Android parser receives user-controlled input.
        var depth = 0
        var quoted = false
        var escaped = false
        for (ch in text) {
            if (quoted) {
                if (escaped) escaped = false else if (ch == '\\') escaped = true else if (ch == '"') quoted = false
            } else when (ch) {
                '"' -> quoted = true
                '[', '{' -> { depth++; require(depth <= 32) }
                ']', '}' -> { depth--; require(depth >= 0) }
            }
        }
        require(depth == 0 && !quoted)
        val rows = JSONArray(text)
        require(rows.length() <= 100_000)
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i)
            val at = row?.optString("time")?.let(::parseTime)
            if (row == null || at == null) { acc.skippedRows++; continue }
            val title = row.optString("title")
            val url = row.optString("titleUrl")
            if (search) {
                val query = queryFromUrl(url) ?: searchTitle(title)
                if (query.isNullOrBlank()) acc.skippedRows++ else acc.search(query, at)
            } else {
                val id = videoFromUrl(url)
                if (id == null) { acc.skippedRows++; continue }
                val details = row.optJSONArray("details")
                if (details != null && (0 until details.length()).any { details.optJSONObject(it)?.optString("name") == "From Google Ads" }) {
                    acc.skippedRows++; continue
                }
                val channel = row.optJSONArray("subtitles")?.optJSONObject(0)
                acc.watch(stored(id, watchTitle(title), channel?.optString("name").orEmpty(), channel?.optString("url"),
                    youtubeUrl(url)?.path?.startsWith("/shorts/") == true), at)
            }
        }
    }

    private fun htmlHistory(text: String, search: Boolean, acc: Accumulator) {
        var recognized = 0
        for (match in cell.findAll(text)) {
            val start = match.range.last + 1
            val end = endCell.find(text, start)?.range?.first ?: continue
            if (end - start > 65_536) { acc.skippedRows++; continue }
            val html = text.substring(start, end)
            val span = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
            val value = span.toString()
            val links = span.getSpans(0, span.length, URLSpan::class.java).sortedBy { span.getSpanStart(it) }
            val primary = if (search) links.firstOrNull { queryFromUrl(it.url) != null }
                else links.firstOrNull { videoFromUrl(it.url) != null }
            if (primary == null) continue
            recognized++
            val at = value.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList().asReversed()
                .firstNotNullOfOrNull(::parseTime)
            if (at == null) { acc.skippedRows++; continue }
            val title = value.substring(span.getSpanStart(primary), span.getSpanEnd(primary))
            if (search) {
                val query = queryFromUrl(primary.url) ?: title
                acc.search(query, at)
            } else {
                val id = videoFromUrl(primary.url) ?: continue
                val owner = links.firstOrNull { channelUrl(it.url) != null }
                val name = owner?.let { value.substring(span.getSpanStart(it), span.getSpanEnd(it)) }.orEmpty()
                acc.watch(stored(id, title, name, owner?.url, youtubeUrl(primary.url)?.path?.startsWith("/shorts/") == true), at)
            }
        }
        if (recognized == 0 && text.isNotBlank()) acc.skippedRows++
    }

    private fun subscriptions(text: String, acc: Accumulator) {
        val rows = TakeoutCsv.read(text, tolerant = true)
        for (row in rows.drop(1)) {
            val id = row.getOrNull(0)?.trim()
            val title = row.getOrNull(2)?.let { cleaned(it, 4096) }?.takeIf { it.isNotBlank() } ?: id
            if (id == null || !channelId.matches(id) || title.isNullOrBlank()) { acc.skippedRows++; continue }
            acc.channels.putIfAbsent(id, SubscriptionRow(id, title, "https://www.youtube.com/channel/$id", null, System.currentTimeMillis()))
        }
    }

    private fun playlist(text: String, name: String, music: Boolean, acc: Accumulator) {
        val rows = TakeoutCsv.read(text, tolerant = true)
        val normalized = name.lowercase(Locale.ROOT)
        val kind = when (normalized) {
            "liked videos", "liked", "likes", "วิดีโอที่ชอบ", "วิดีโอที่กดชอบ", "วิดีโอที่ชอบแล้ว" -> SavedKind.LIKE
            "disliked videos", "disliked", "dislikes", "วิดีโอที่ไม่ชอบ", "วิดีโอที่กดไม่ชอบ" -> SavedKind.DISLIKE
            "watch later", "ดูภายหลัง" -> SavedKind.WATCH_LATER
            else -> null
        }
        val header = rows.firstOrNull().orEmpty()
        // The standard playlist CSV has Video ID first; validate each row rather than treating
        // every CSV cell containing an eleven-character value as a video.
        if (header.isEmpty()) return
        for (row in rows.drop(1)) {
            val id = row.getOrNull(0)?.trim()?.let { raw -> raw.takeIf(videoId::matches) ?: videoFromUrl(raw) }
            if (id == null || !videoId.matches(id)) { acc.skippedRows++; continue }
            val at = if (music) 0L else row.getOrNull(1)?.let(::parseTime) ?: 0L
            val video = if (music) stored(id, row.getOrNull(1).orEmpty(), row.getOrNull(3).orEmpty()) else stored(id)
            if (kind != null) {
                val key = id to kind.name
                val old = acc.saved[key]
                if (old == null || at > old.savedAt) acc.saved[key] = SavedRow(video, kind.name, at)
            } else acc.playlists.getOrPut(name) { linkedMapOf() }.putIfAbsent(id, video to at)
        }
    }

    private class Accumulator {
        val history = linkedMapOf<String, HistoryRow>()
        val saved = linkedMapOf<Pair<String, String>, SavedRow>()
        val channels = linkedMapOf<String, SubscriptionRow>()
        val searches = linkedMapOf<String, SearchRow>()
        val playlists = linkedMapOf<String, LinkedHashMap<String, Pair<StoredVideo, Long>>>()
        var files = 0
        var skippedFiles = 0
        var skippedRows = 0
        val count get() = history.size + saved.size + channels.size + searches.size + playlists.size + playlists.values.sumOf { it.size }

        fun merge(part: Accumulator) {
            part.history.values.forEach { watch(it.video, it.watchedAt) }
            part.saved.forEach { (key, row) -> if (saved[key]?.savedAt?.let { it >= row.savedAt } != true) saved[key] = row }
            part.channels.forEach { (key, row) -> channels.putIfAbsent(key, row) }
            part.searches.values.forEach { search(it.query, it.searchedAt) }
            part.playlists.forEach { (name, rows) ->
                val dest = playlists.getOrPut(name) { linkedMapOf() }
                rows.forEach { (id, row) -> dest.putIfAbsent(id, row) }
            }
            skippedRows += part.skippedRows
        }

        fun watch(video: StoredVideo, at: Long) {
            if (history[video.id]?.watchedAt?.let { it >= at } == true) return
            // Takeout says a clip was opened, not how long it played or whether it completed.
            history[video.id] = HistoryRow(video, 0L, 0L, at, false)
        }
        fun search(query: String, at: Long) {
            val value = cleaned(query, 300)
            if (value.isBlank()) { skippedRows++; return }
            if (searches[value]?.searchedAt?.let { it >= at } != true) searches[value] = SearchRow(value, at)
        }

        fun backup(): LibraryBackup {
            fun enrich(video: StoredVideo): StoredVideo =
                history[video.id]?.video?.takeIf { video.title == video.id } ?: video
            val groups = playlists.map { (name, items) ->
                val id = UUID.nameUUIDFromBytes(("yt-takeout:" + name).toByteArray(Charsets.UTF_8)).toString()
                val times = items.values.map { it.second }.filter { it > 0 }
                val created = times.minOrNull() ?: 0L
                val updated = times.maxOrNull() ?: 0L
                PlaylistBundle(PlaylistRow(id, name, created, updated),
                    items.values.mapIndexed { index, (video, at) -> PlaylistVideoRow(id, enrich(video), index, at) })
            }
            return LibraryBackup(history.values.toList(), saved.values.map { it.copy(video = enrich(it.video)) },
                channels.values.toList(), searches.values.sortedByDescending { it.searchedAt }.take(100), groups)
        }
    }
}

/** RFC-4180 style quoting, including quoted commas, escaped quotes and multiline values. */
internal object TakeoutCsv {
    fun read(text: String, tolerant: Boolean = false): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun finishField() { row.add(field.toString()); field.setLength(0); require(row.size <= 256) }
        fun finishRow() {
            finishField()
            if (row.any { it.isNotBlank() }) rows.add(row.toList())
            row.clear()
            require(rows.size <= 100_000)
        }
        while (i < text.length) {
            val ch = text[i++]
            if (quoted) {
                if (ch == '"') {
                    if (i < text.length && text[i] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> { require(field.isEmpty()); quoted = true }
                ',' -> finishField()
                '\r', '\n' -> { if (ch == '\r' && i < text.length && text[i] == '\n') i++; finishRow() }
                else -> field.append(ch)
            }
            require(field.length <= 65_536)
        }
        if (quoted) {
            if (tolerant) return rows
            require(!quoted)
        }
        if (field.isNotEmpty() || row.isNotEmpty()) finishRow()
        return rows
    }
}
