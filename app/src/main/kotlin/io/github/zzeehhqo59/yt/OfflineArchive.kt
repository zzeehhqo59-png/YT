package io.github.zzeehhqo59.yt

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

internal data class SharedOfflineFiles(val tree: String, val directory: String,
                                      val video: String?, val audio: String?)
internal data class ArchivedOffline(val metadata: JSONObject, val files: SharedOfflineFiles, val created: Long)
internal data class ArchiveScan(val records: List<ArchivedOffline>, val unverified: Set<String>, val contentsVerified: Boolean, val omitted: Set<String>)

/** Local SAF documents only. A record is published last, after both media tracks are verified. */
internal class OfflineArchive(context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private data class Doc(val uri: Uri, val name: String, val mime: String, val size: Long)

    fun granted(tree: Uri): Boolean = tree.authority == LOCAL_AUTHORITY &&
        DocumentsContract.isTreeUri(tree) && resolver.persistedUriPermissions.any {
            it.uri == tree && it.isReadPermission && it.isWritePermission
        }

    fun grant(tree: Uri) {
        require(tree.authority == LOCAL_AUTHORITY && DocumentsContract.isTreeUri(tree)) {
            "Choose a folder on local device storage or SD card"
        }
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        check(granted(tree))
    }

    private fun root(tree: Uri) = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private fun children(tree: Uri, parent: Uri): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val projection = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        return resolver.query(uri, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    if (size >= 4000) throw IOException("Too many documents in download folder")
                    add(Doc(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)),
                        cursor.getString(1).orEmpty(), cursor.getString(2).orEmpty(),
                        if (cursor.isNull(3)) -1L else cursor.getLong(3)))
                }
            }
        } ?: throw IOException("Cannot read download folder")
    }

    private fun readMetadata(uri: Uri): JSONObject {
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > 65_536) throw IllegalArgumentException("Record too large")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw IOException("Cannot read record")
        val text = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        var depth = 0
        var quoted = false
        var escaped = false
        for (ch in text) {
            require(ch != '\u0000')
            if (quoted) {
                if (escaped) escaped = false else if (ch == '\\') escaped = true else if (ch == '"') quoted = false
            } else when (ch) {
                '"' -> quoted = true
                '{', '[' -> { depth++; require(depth <= 12) }
                '}', ']' -> { depth--; require(depth >= 0) }
                '\'', '/', '#' -> error("Invalid JSON")
            }
        }
        require(depth == 0 && !quoted)
        return JSONObject(text)
    }

    private suspend fun record(tree: Uri, directory: Doc, verifyContents: Boolean = false): ArchivedOffline? {
        val match = DIRECTORY.matchEntire(directory.name) ?: return null
        val docs = children(tree, directory.uri)
        val manifest = docs.singleOrNull { it.name == "entry.json" && it.mime != Document.MIME_TYPE_DIR && it.size in 1L..65_536L } ?: return null
        val json = try { readMetadata(manifest.uri) }
        catch (_: org.json.JSONException) { return null }
        catch (_: IllegalArgumentException) { return null }
        val schema = json.optInt("schema")
        if (schema !in 1..2) return null
        val entry = json.optJSONObject("entry") ?: return null
        if (entry.optString("id") != match.groupValues[1] || entry.optString("status") != "COMPLETE") return null
        val videoSize = json.optLong("videoBytes", -1)
        val audioSize = json.optLong("audioBytes", -1)
        if (!validArchiveTracks(entry.optBoolean("audio"), entry.optBoolean("merged"), videoSize, audioSize, entry.optLong("bytes"))) return null
        val video = if (videoSize > 0) docs.singleOrNull { it.name == "video.bin" && it.mime != Document.MIME_TYPE_DIR && it.size == videoSize } ?: return null else null
        val audio = if (audioSize > 0) docs.singleOrNull { it.name == "audio.bin" && it.mime != Document.MIME_TYPE_DIR && it.size == audioSize } ?: return null else null
        if (schema == 2) {
            val videoHash = json.optString("videoSha256")
            val audioHash = json.optString("audioSha256")
            if (!validArchiveHash(videoSize, videoHash) || !validArchiveHash(audioSize, audioHash)) return null
            if (verifyContents && ((video != null && digest(video.uri, videoSize) != videoHash) ||
                        (audio != null && digest(audio.uri, audioSize) != audioHash))) return null
        }
        return ArchivedOffline(entry, SharedOfflineFiles(tree.toString(), directory.uri.toString(),
            video?.uri?.toString(), audio?.uri?.toString()), json.optLong("created"))
    }

    suspend fun scan(tree: Uri, verifyContents: Boolean = false): ArchiveScan {
        check(granted(tree))
        val output = mutableListOf<ArchivedOffline>()
        val unverified = mutableSetOf<String>()
        for (directory in children(tree, root(tree))) {
            currentCoroutineContext().ensureActive()
            if (directory.mime != Document.MIME_TYPE_DIR) continue
            val id = DIRECTORY.matchEntire(directory.name)?.groupValues?.get(1) ?: continue
            try {
                val item = record(tree, directory, verifyContents)
                if (item == null) unverified.add(id) else output.add(item)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { unverified.add(id) }
        }
        check(granted(tree))
        val unique = output.sortedByDescending { it.created }.distinctBy { it.metadata.optString("id") }
        return ArchiveScan(unique.take(500), unverified, verifyContents, unique.drop(500).mapTo(hashSetOf()) { it.metadata.optString("id") })
    }

    private suspend fun digest(uri: Uri, expected: Long): String =
        (resolver.openInputStream(uri) ?: throw IOException("Cannot read media")).use { hashStream(it, expected) }

    private suspend fun hashStream(input: java.io.InputStream, expected: Long): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            check(total <= expected)
            md.update(buffer, 0, count)
        }
        check(total == expected)
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    suspend fun matchesLocal(files: SharedOfflineFiles, local: File): Boolean {
        val tracks = listOfNotNull(files.video?.let { Uri.parse(it) to File(local, "video.media") },
            files.audio?.let { Uri.parse(it) to File(local, "audio.media") })
        return tracks.isNotEmpty() && tracks.all { (uri, file) ->
            file.isFile && file.length() in 1..MAX_TRACK_BYTES &&
                file.inputStream().use { hashStream(it, file.length()) } == digest(uri, file.length())
        }
    }

    private fun create(parent: Uri, mime: String, name: String): Uri =
        DocumentsContract.createDocument(resolver, parent, mime, name) ?: throw IOException("Cannot create " + name)

    private suspend fun copyTrack(directory: Uri, file: File, name: String): Pair<Long, String> {
        val expected = file.length()
        require(file.isFile && expected in 1..MAX_TRACK_BYTES)
        val target = create(directory, "application/octet-stream", name)
        var copied = 0L
        val md = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            (resolver.openOutputStream(target, "w") ?: throw IOException("Cannot write media")).use { output ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    md.update(buffer, 0, count)
                    copied += count
                    if (copied > expected) throw IOException("Media changed during archive")
                }
                output.flush()
            }
        }
        check(copied == expected)
        val hash = md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        check(digest(target, expected) == hash) { "Archived track checksum mismatch" }
        return copied to hash
    }

    suspend fun write(tree: Uri, entry: OfflineEntry, metadata: JSONObject, local: File): SharedOfflineFiles {
        check(granted(tree))
        require(entry.status == OfflineStatus.COMPLETE)
        val parent = root(tree)
        // A crash after publishing a valid record must not create a second copy on retry.
        val sameId = children(tree, parent).filter {
            it.mime == Document.MIME_TYPE_DIR && DIRECTORY.matchEntire(it.name)?.groupValues?.get(1) == entry.video.id
        }.mapNotNull { record(tree, it, verifyContents = true) }
        sameId.firstOrNull {
            it.metadata.optString("rev") == entry.revision && it.metadata.optLong("bytes") == entry.bytes &&
                it.metadata.optBoolean("audio") == entry.choice.audioOnly && it.metadata.optBoolean("merged") == entry.merged
        }?.let { check(matchesLocal(it.files, local)); return it.files }
        check(sameId.isEmpty()) { "A different recovered copy already exists" }
        val name = "YT_" + entry.video.id + "_" + UUID.randomUUID().toString()
        val dir = create(parent, Document.MIME_TYPE_DIR, name)
        var completed = false
        try {
            val (video, videoHash) = if (!entry.choice.audioOnly) copyTrack(dir, File(local, "video.media"), "video.bin") else (0L to "")
            val (audio, audioHash) = if (entry.choice.audioOnly || entry.merged) copyTrack(dir, File(local, "audio.media"), "audio.bin") else (0L to "")
            check(validArchiveTracks(entry.choice.audioOnly, entry.merged, video, audio, entry.bytes))
            val docs = children(tree, dir)
            if (video > 0) check(docs.count { it.name == "video.bin" && it.size == video } == 1)
            if (audio > 0) check(docs.count { it.name == "audio.bin" && it.size == audio } == 1)
            currentCoroutineContext().ensureActive()
            val json = JSONObject().put("schema", 2).put("created", System.currentTimeMillis())
                .put("entry", metadata).put("videoBytes", video).put("audioBytes", audio)
                .put("videoSha256", videoHash).put("audioSha256", audioHash)
            val manifest = create(dir, "application/json", "entry.json")
            (resolver.openOutputStream(manifest, "w") ?: throw IOException("Cannot write record")).use {
                it.write(json.toString().toByteArray(Charsets.UTF_8))
                it.flush()
            }
            val actual = children(tree, parent).singleOrNull { it.uri == dir && it.name == name && it.mime == Document.MIME_TYPE_DIR }
                ?: throw IOException("Archive directory verification failed")
            val verified = record(tree, actual) ?: throw IOException("Archive verification failed")
            completed = true
            return verified.files
        } finally {
            if (!completed) runCatching { DocumentsContract.deleteDocument(resolver, dir) }
        }
    }

    fun delete(files: SharedOfflineFiles) {
        val tree = Uri.parse(files.tree)
        check(granted(tree)) { "Download folder permission required" }
        val directory = Uri.parse(files.directory)
        // Never remove arbitrary files supplied by a record. Only a direct, YT-named child.
        val target = children(tree, root(tree)).singleOrNull { it.uri == directory } ?: return
        check(target.mime == Document.MIME_TYPE_DIR && DIRECTORY.matches(target.name))
        try {
            val contents = children(tree, directory)
            // Delete only media created by YT. Leave unrelated files untouched.
            if (contents.all { isOwnedArchiveFile(it.name, it.mime == Document.MIME_TYPE_DIR) }) {
                check(DocumentsContract.deleteDocument(resolver, directory))
            } else {
                contents.filter { isOwnedArchiveFile(it.name, it.mime == Document.MIME_TYPE_DIR) }
                    .forEach { check(DocumentsContract.deleteDocument(resolver, it.uri)) }
            }
        } catch (_: FileNotFoundException) { /* The selected directory was already removed. */ }
    }

    companion object {
        private const val LOCAL_AUTHORITY = "com.android.externalstorage.documents"
        private val DIRECTORY = Regex("YT_([A-Za-z0-9_-]{11})_[0-9a-fA-F-]{36}")
    }
}
internal fun isOwnedArchiveFile(name: String, directory: Boolean): Boolean =
    !directory && name in setOf("entry.json", "video.bin", "audio.bin")

private const val MAX_TRACK_BYTES = 4L * 1024 * 1024 * 1024

/** Pure validation is shared by writer and recovery; never accept truncated or contradictory tracks. */
internal fun validArchiveTracks(audioOnly: Boolean, merged: Boolean, video: Long, audio: Long, total: Long): Boolean {
    if (video !in 0..MAX_TRACK_BYTES || audio !in 0..MAX_TRACK_BYTES || total <= 0 || video + audio != total) return false
    return when {
        audioOnly -> !merged && video == 0L && audio > 0
        merged -> video > 0 && audio > 0
        else -> video > 0 && audio == 0L
    }
}

internal fun validArchiveHash(size: Long, hash: String): Boolean =
    if (size == 0L) hash.isEmpty() else size > 0 && hash.matches(Regex("[0-9a-f]{64}"))
