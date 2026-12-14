package io.github.zzeehhqo59.yt.core.database

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URI

/** Bounded, versioned JSON. Parse fully before attempting a database transaction. */
class BackupLimitException : IllegalArgumentException("Backup size limit exceeded")

object BackupCodec {
    const val MAX_BYTES = 16 * 1024 * 1024
    private const val MAX_ROWS = 20_000
    private const val FORMAT = "yt-local-library"
    private const val VERSION = 4

    private fun encodeChunk(backup: LibraryBackup): JSONObject {
        require(backup.count <= MAX_ROWS)
        val root = JSONObject()
            .put("format", FORMAT).put("version", VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("history", array(backup.history) { row -> JSONObject()
                .put("video", encodeVideo(row.video)).put("positionMs", row.positionMs)
                .put("durationMs", row.durationMs).put("watchedAt", row.watchedAt).put("completed", row.completed) })
            .put("saved", array(backup.saved) { row -> JSONObject()
                .put("video", encodeVideo(row.video)).put("kind", row.kind).put("savedAt", row.savedAt) })
            .put("subscriptions", array(backup.subscriptions) { row -> JSONObject()
                .put("id", row.id).put("name", row.name).put("url", row.url)
                .put("avatarUrl", row.avatarUrl ?: JSONObject.NULL).put("subscribedAt", row.subscribedAt) })
            .put("searches", array(backup.searches) { row -> JSONObject()
                .put("query", row.query).put("searchedAt", row.searchedAt) })
        root.put("playlists", array(backup.playlists) { bundle -> JSONObject()
            .put("id", bundle.playlist.id).put("name", bundle.playlist.name)
            .put("createdAt", bundle.playlist.createdAt).put("updatedAt", bundle.playlist.updatedAt)
            .put("videos", array(bundle.orderedVideos) { item -> JSONObject()
                .put("video", encodeVideo(item.video)).put("position", item.position).put("addedAt", item.addedAt) })
        })
        root.put("groups", array(backup.groups) { bundle -> JSONObject()
            .put("id", bundle.group.id).put("name", bundle.group.name)
            .put("createdAt", bundle.group.createdAt).put("updatedAt", bundle.group.updatedAt)
            .put("channels", JSONArray().also { ids -> bundle.channelIds.sorted().forEach { ids.put(it) } })
        })
        decode(root) // Do not report success for a backup our own reader cannot accept.
        return root
    }

    // v5 is a bounded JSON envelope of validated v4 chunks; old v1–v4 files remain readable.
    private const val STREAM_PREFIX = "{\"format\":\"yt-local-library-stream\",\"version\":5,\"chunks\":["
    private const val STREAM_MAX_BYTES = 96L * 1024 * 1024
    private const val STREAM_MAX_ROWS = 100_000
    private fun emptyBackup() = LibraryBackup(emptyList(), emptyList(), emptyList(), emptyList())

    fun write(backup: LibraryBackup, output: OutputStream) {
        if (backup.count > STREAM_MAX_ROWS) throw BackupLimitException()
        var written = 0L
        fun emit(text: String) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            written += bytes.size
            if (written > STREAM_MAX_BYTES) throw BackupLimitException()
            output.write(bytes)
        }
        emit(STREAM_PREFIX)
        var first = true
        fun chunk(value: LibraryBackup) {
            if (value.count > MAX_ROWS) throw BackupLimitException()
            val encoded = encodeChunk(value).toString()
            if (encoded.toByteArray(Charsets.UTF_8).size > MAX_BYTES) throw BackupLimitException()
            if (!first) emit(",")
            emit(encoded)
            first = false
        }
        backup.history.chunked(256).forEach { chunk(emptyBackup().copy(history = it)) }
        backup.saved.chunked(256).forEach { chunk(emptyBackup().copy(saved = it)) }
        backup.subscriptions.chunked(256).forEach { chunk(emptyBackup().copy(subscriptions = it)) }
        backup.searches.chunked(256).forEach { chunk(emptyBackup().copy(searches = it)) }
        backup.playlists.forEach { chunk(emptyBackup().copy(playlists = listOf(it))) }
        backup.groups.forEach { chunk(emptyBackup().copy(groups = listOf(it))) }
        emit("],\"count\":" + backup.count + "}")
        output.flush()
    }

    fun read(input: InputStream): LibraryBackup {
        val prefix = STREAM_PREFIX.toByteArray(Charsets.UTF_8)
        val source = java.io.PushbackInputStream(input, prefix.size)
        val probe = ByteArray(prefix.size)
        var count = 0
        while (count < probe.size) {
            val n = source.read(probe, count, probe.size - count)
            if (n < 0) break
            if (n > 0) count += n
        }
        source.unread(probe, 0, count)
        return if (count == prefix.size && probe.contentEquals(prefix)) readStream(source) else readLegacy(source)
    }

    private fun readStream(input: InputStream): LibraryBackup {
        val bounded = object : java.io.FilterInputStream(input) {
            private var bytes = 0L
            private var chunkStart = -1L
            fun beginChunk() { chunkStart = bytes }
            fun endChunk() { chunkStart = -1L }
            private fun add(n: Int) {
                if (n <= 0) return
                bytes += n
                require(bytes <= STREAM_MAX_BYTES)
                // Allow a small reader look-ahead margin, not a giant single malicious JSON object.
                require(chunkStart < 0 || bytes - chunkStart <= MAX_BYTES + 32 * 1024L)
            }
            override fun read(): Int = super.read().also { if (it >= 0) add(1) }
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { add(it) }
        }
        val reader = JsonReader(java.io.InputStreamReader(bounded, Charsets.UTF_8.newDecoder()))
        reader.isLenient = false
        val history = mutableListOf<HistoryRow>()
        val saved = mutableListOf<SavedRow>()
        val subscriptions = mutableListOf<SubscriptionRow>()
        val searches = mutableListOf<SearchRow>()
        val playlists = mutableListOf<PlaylistBundle>()
        val groups = mutableListOf<SubscriptionGroup>()
        var total = 0
        var chunks = 0
        reader.beginObject()
        require(reader.nextName() == "format" && reader.nextString() == "yt-local-library-stream")
        require(reader.nextName() == "version" && reader.nextInt() == 5)
        require(reader.nextName() == "chunks")
        reader.beginArray()
        while (reader.hasNext()) {
            require(++chunks <= STREAM_MAX_ROWS)
            bounded.beginChunk()
            var nodes = 0
            fun value(depth: Int): Any {
                require(depth <= 12 && ++nodes <= 600_000)
                return when (reader.peek()) {
                    JsonToken.BEGIN_OBJECT -> JSONObject().also { obj ->
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val key = reader.nextName()
                            require(key.length <= 100 && !obj.has(key))
                            obj.put(key, value(depth + 1))
                        }
                        reader.endObject()
                    }
                    JsonToken.BEGIN_ARRAY -> JSONArray().also { arr ->
                        reader.beginArray()
                        while (reader.hasNext()) arr.put(value(depth + 1))
                        reader.endArray()
                    }
                    JsonToken.STRING -> reader.nextString().also { require(it.length <= 8192 && '\u0000' !in it) }
                    JsonToken.NUMBER -> reader.nextString().toLong()
                    JsonToken.BOOLEAN -> reader.nextBoolean()
                    JsonToken.NULL -> { reader.nextNull(); JSONObject.NULL }
                    else -> error("Invalid backup token")
                }
            }
            val chunk = decode(value(1) as? JSONObject ?: error("Invalid backup chunk"))
            bounded.endChunk()
            require(chunk.count > 0)
            total += chunk.count
            require(total <= STREAM_MAX_ROWS)
            history.addAll(chunk.history); saved.addAll(chunk.saved); subscriptions.addAll(chunk.subscriptions)
            searches.addAll(chunk.searches); playlists.addAll(chunk.playlists); groups.addAll(chunk.groups)
        }
        reader.endArray()
        require(reader.nextName() == "count" && reader.nextInt() == total)
        reader.endObject()
        require(reader.peek() == JsonToken.END_DOCUMENT)
        require(playlists.map { it.playlist.id }.distinct().size == playlists.size)
        require(groups.map { it.group.id }.distinct().size == groups.size)
        return LibraryBackup(history, saved, subscriptions, searches, playlists, groups)
    }

    private fun readLegacy(input: InputStream): LibraryBackup {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (n == 0) continue
            require(out.size() + n <= MAX_BYTES)
            out.write(buffer, 0, n)
        }
        // Strict UTF-8 decoding rejects malformed byte sequences.
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString()
        checkDepth(text)
        val tokener = JSONTokener(text)
        val root = tokener.nextValue() as? JSONObject ?: error("Not a backup object")
        require(tokener.nextClean() == '\u0000')
        return decode(root)
    }

    private fun decode(root: JSONObject): LibraryBackup {
        require(root.string("format", 40) == FORMAT)
        val version = root.number("version")
        require(version in 1L..VERSION.toLong())
        val history = root.getJSONArray("history")
        val saved = root.getJSONArray("saved")
        val subscriptions = root.getJSONArray("subscriptions")
        val searches = root.getJSONArray("searches")
        val playlists = if (version == 1L) JSONArray() else root.getJSONArray("playlists")
        var total = history.length().toLong() + saved.length() + subscriptions.length() + searches.length() + playlists.length()
        require(total <= MAX_ROWS)
        val decodedPlaylists = rows(playlists) { row ->
            val id = row.string("id", 36)
            require(id.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
            val name = row.string("name", 100)
            require(name.isNotBlank() && name == name.trim())
            val created = row.number("createdAt")
            val updated = row.number("updatedAt")
            require(updated >= created)
            val items = row.getJSONArray("videos")
            total += items.length()
            require(total <= MAX_ROWS)
            val videos = rows(items) { item ->
                val position = item.number("position")
                require(position < items.length())
                PlaylistVideoRow(id, decodeVideo(item.getJSONObject("video")), position.toInt(), item.number("addedAt"))
            }.sortedBy { it.position }
            require(videos.map { it.video.id }.distinct().size == videos.size)
            require(videos.withIndex().all { (index, item) -> index == item.position })
            PlaylistBundle(PlaylistRow(id, name, created, updated), videos)
        }
        require(decodedPlaylists.map { it.playlist.id }.distinct().size == decodedPlaylists.size)
        val groups = if (version >= 3L) root.getJSONArray("groups") else JSONArray()
        total += groups.length()
        require(total <= MAX_ROWS)
        val decodedGroups = rows(groups) { row ->
            val id = row.string("id", 36)
            require(id.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")))
            val name = row.string("name", 100)
            require(name.isNotBlank() && name == name.trim())
            val created = row.number("createdAt")
            val updated = row.number("updatedAt")
            require(updated >= created)
            val members = row.getJSONArray("channels")
            total += members.length()
            require(total <= MAX_ROWS)
            val ids = List(members.length()) { index ->
                (members.get(index) as? String ?: error("Invalid channel ID")).also {
                    require(it.isNotBlank() && it.length <= 200 && '\u0000' !in it)
                }
            }
            require(ids.distinct().size == ids.size)
            SubscriptionGroup(SubscriptionGroupRow(id, name, created, updated),
                ids.map { SubscriptionGroupMember(id, it) })
        }
        require(decodedGroups.map { it.group.id }.distinct().size == decodedGroups.size)
        return LibraryBackup(
            rows(history) { row ->
                val position = row.number("positionMs")
                val duration = row.number("durationMs")
                require(duration == 0L || position <= duration + 60_000L)
                HistoryRow(decodeVideo(row.getJSONObject("video")), position, duration, row.number("watchedAt"), row.boolean("completed"))
            },
            rows(saved) { row ->
                val kind = row.string("kind", 32)
                require(kind in SavedKind.entries.map { it.name } && (version >= 4L || kind != SavedKind.DISLIKE.name))
                SavedRow(decodeVideo(row.getJSONObject("video")), kind, row.number("savedAt"))
            },
            rows(subscriptions) { row ->
                val id = row.string("id", 200)
                val url = row.string("url", 2048)
                require(id.isNotBlank() && validChannelUrl(url))
                SubscriptionRow(id, row.string("name", 4096), url, row.artwork("avatarUrl"), row.number("subscribedAt"))
            },
            rows(searches) { row ->
                val query = row.string("query", 300)
                require(query.isNotBlank())
                SearchRow(query, row.number("searchedAt"))
            },
            decodedPlaylists, decodedGroups
        )
    }

    // Bound nesting before Android's recursive JSON parser sees untrusted input.
    private fun checkDepth(text: String) {
        var depth = 0
        var quoted = false
        var escaped = false
        for (ch in text) {
            require(ch != '\u0000')
            if (quoted) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '"') quoted = false
            } else when (ch) {
                '"' -> quoted = true
                '{', '[' -> { depth++; require(depth <= 12) }
                '}', ']' -> { depth--; require(depth >= 0) }
                '\'' -> error("Use JSON double quotes")
                '/' -> error("JSON comments are not accepted")
                '#' -> error("JSON comments are not accepted")
            }
        }
        require(depth == 0 && !quoted)
    }

    private fun encodeVideo(v: StoredVideo) = JSONObject()
        .put("id", v.id).put("title", v.title).put("channelName", v.channelName)
        .put("thumbnailUrl", v.thumbnailUrl ?: JSONObject.NULL)
        .put("durationSeconds", v.durationSeconds ?: JSONObject.NULL)
        .put("viewCount", v.viewCount ?: JSONObject.NULL).put("isShort", v.isShort)
        .put("publishedLabel", v.publishedLabel ?: JSONObject.NULL)
        .put("channelUrl", v.channelUrl ?: JSONObject.NULL)
        .put("channelAvatarUrl", v.channelAvatarUrl ?: JSONObject.NULL)

    private fun decodeVideo(o: JSONObject): StoredVideo {
        val id = o.string("id", 11)
        require(id.matches(Regex("[A-Za-z0-9_-]{11}")))
        val channel = o.optionalString("channelUrl", 2048)?.takeIf(::validChannelUrl)
        return StoredVideo(id, o.string("title", 8192), o.string("channelName", 4096),
            o.artwork("thumbnailUrl"), o.optionalNumber("durationSeconds"), o.optionalNumber("viewCount"),
            o.boolean("isShort"), o.optionalString("publishedLabel", 4096), channel, o.artwork("channelAvatarUrl"))
    }

    private fun validChannelUrl(value: String): Boolean = runCatching {
        val u = URI(value)
        u.scheme == "https" && u.userInfo == null && u.port in listOf(-1, 443) &&
            u.host in setOf("www.youtube.com", "youtube.com", "m.youtube.com") &&
            (u.path.startsWith("/channel/") || u.path.startsWith("/@") ||
                u.path.startsWith("/user/") || u.path.startsWith("/c/"))
    }.getOrDefault(false)

    private fun JSONObject.artwork(key: String): String? = optionalString(key, 4096)?.takeIf { value ->
        runCatching {
            val u = URI(value)
            val host = u.host.orEmpty().lowercase(java.util.Locale.ROOT)
            u.scheme == "https" && u.userInfo == null && u.port in listOf(-1, 443) &&
                (host == "ytimg.com" || host.endsWith(".ytimg.com") ||
                    host == "googleusercontent.com" || host.endsWith(".googleusercontent.com") ||
                    host == "ggpht.com" || host.endsWith(".ggpht.com"))
        }.getOrDefault(false)
    }

    private fun JSONObject.string(key: String, limit: Int): String =
        (get(key) as? String ?: error("Invalid string")).also { require(it.length <= limit && '\u0000' !in it) }
    private fun JSONObject.optionalString(key: String, limit: Int): String? =
        if (isNull(key)) null else string(key, limit)
    private fun JSONObject.number(key: String): Long {
        val n = get(key)
        require(n is Int || n is Long)
        return (n as Number).toLong().also { require(it in 0..9_000_000_000_000_000L) }
    }
    private fun JSONObject.optionalNumber(key: String): Long? = if (isNull(key)) null else number(key)
    private fun JSONObject.boolean(key: String): Boolean = get(key) as? Boolean ?: error("Invalid boolean")
    private fun <T> array(items: List<T>, encode: (T) -> JSONObject): JSONArray =
        JSONArray().also { arr -> items.forEach { arr.put(encode(it)) } }
    private fun <T> rows(array: JSONArray, decode: (JSONObject) -> T): List<T> =
        List(array.length()) { decode(array.getJSONObject(it)) }
}
