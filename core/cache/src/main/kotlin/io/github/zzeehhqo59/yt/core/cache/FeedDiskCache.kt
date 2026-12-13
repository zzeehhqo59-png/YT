package io.github.zzeehhqo59.yt.core.cache

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Disposable metadata only; never store stream URLs, continuation tokens, or library data. */
class FeedDiskCache(private val directory: File, private val maxEntries: Int = CachePolicy.HOME_KEYS,
                    private val budget: () -> Long = { CachePolicy.MAX_FEED },
                    private val clock: () -> Long = System::currentTimeMillis) {
    data class Snapshot(val items: List<VideoSummary>, val savedAt: Long)

    private fun file(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(directory, "$hash.feed")
    }

    @Synchronized
    fun read(key: String): Snapshot? {
        val target = file(key)
        if (!target.exists()) return null
        try {
            if (target.length() !in 16L..MAX_BYTES.toLong()) throw IOException("Invalid cache length")
            DataInputStream(BufferedInputStream(target.inputStream())).use { input ->
                if (input.readInt() != MAGIC) throw IOException("Invalid cache version")
                val saved = input.readLong()
                if (!CachePolicy.valid(saved, clock())) {
                    target.delete()
                    return null
                }
                val count = input.readInt()
                if (count !in 1..MAX_ITEMS) throw IOException("Invalid row count")
                val items = List(count) { input.video() }
                if (input.read() != -1 || items.distinctBy { it.id }.size != count)
                    throw IOException("Invalid cache contents")
                target.setLastModified(clock()) // LRU access; savedAt remains immutable in the header.
                return Snapshot(items, saved)
            }
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
    }

    @Synchronized
    fun write(key: String, items: List<VideoSummary>) {
        if (budget() <= 0) { clear(); return }
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Cache directory")
        // Recover temporary files left by process death; this directory is dedicated to this cache.
        directory.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp") }?.forEach {
            if (!it.delete()) throw IOException("Cache temporary cleanup")
        }
        val target = file(key)
        val rows = mutableListOf<ByteArray>()
        var size = 16
        for (video in items.distinctBy { it.id }.take(MAX_ITEMS)) {
            if (!ID.matches(video.id)) continue
            val buffer = ByteArrayOutputStream()
            DataOutputStream(buffer).use { it.video(video) }
            val bytes = buffer.toByteArray()
            if (size + bytes.size > minOf(MAX_BYTES.toLong(), budget())) break
            rows += bytes
            size += bytes.size
        }
        if (rows.isEmpty()) {
            if (target.exists() && !target.delete()) throw IOException("Cache delete")
            return
        }
        val temp = File.createTempFile("feed-", ".tmp", directory)
        try {
            FileOutputStream(temp).use { stream ->
                val output = DataOutputStream(BufferedOutputStream(stream))
                output.writeInt(MAGIC)
                output.writeLong(clock())
                output.writeInt(rows.size)
                rows.forEach { output.write(it) }
                output.flush()
                stream.fd.sync()
            }
            // Same directory and file system; keep old snapshot if atomic replacement fails.
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            target.setLastModified(clock())
            maintain()
        } finally { temp.delete() }
    }

    @Synchronized
    fun maintain() {
        if (!directory.exists()) return
        val files = directory.listFiles() ?: throw IOException("Cache listing")
        val now = clock()
        val valid = files.filter { it.isFile && it.name.endsWith(".feed") }.filter { entry ->
            val saved = runCatching {
                if (entry.length() !in 16L..MAX_BYTES.toLong()) throw IOException("Cache length")
                DataInputStream(entry.inputStream().buffered()).use {
                    require(it.readInt() == MAGIC)
                    it.readLong()
                }
            }.getOrNull()
            val keep = saved != null && CachePolicy.valid(saved, now)
            if (!keep && !entry.delete()) throw IOException("Cache expiry cleanup")
            keep
        }.sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
        files.filter { it.isFile && it.name.endsWith(".tmp") }.forEach { it.delete() }
        val limit = budget().coerceIn(0, CachePolicy.MAX_FEED)
        var bytes = valid.sumOf { it.length() }
        val target = if (bytes > limit) CachePolicy.trimTarget(limit) else limit
        var count = valid.size
        for (entry in valid.asReversed()) {
            if (bytes <= target && count <= maxEntries) break
            val size = entry.length()
            if (!entry.delete()) throw IOException("Cache eviction")
            bytes -= size
            count--
        }
    }

    @Synchronized
    fun clear() {
        if (!directory.exists()) return
        val files = directory.listFiles() ?: throw IOException("Cache listing")
        var failed = false
        files.filter { it.isFile && (it.name.endsWith(".feed") || it.name.endsWith(".tmp")) }
            .forEach { if (!it.delete()) failed = true }
        if (failed) throw IOException("Cache clear")
    }

    private fun DataOutputStream.video(v: VideoSummary) {
        writeUTF(v.id)
        writeUTF(v.title.take(1024))
        writeUTF(v.channelName.take(256))
        nullable(v.thumbnailUrl, 2048)
        number(v.durationSeconds)
        number(v.viewCount)
        writeBoolean(v.isShort)
        nullable(v.publishedLabel, 256)
        nullable(v.channelUrl, 2048)
        nullable(v.channelAvatarUrl, 2048)
        number(v.publishedAtMillis)
        writeBoolean(v.membersOnly)
    }

    private fun DataInputStream.video(): VideoSummary {
        val id = readUTF()
        if (!ID.matches(id)) throw IOException("Invalid video ID")
        return VideoSummary(id, readUTF(), readUTF(), nullable(), number(), number(),
            readBoolean(), nullable(), nullable(), nullable(), number(), readBoolean())
    }

    private fun DataOutputStream.nullable(value: String?, limit: Int) {
        val safe = value?.takeIf { it.length <= limit }
        writeBoolean(safe != null)
        if (safe != null) writeUTF(safe)
    }
    private fun DataInputStream.nullable(): String? = if (readBoolean()) readUTF() else null
    private fun DataOutputStream.number(value: Long?) = writeLong(value?.takeIf { it >= 0 } ?: -1L)
    private fun DataInputStream.number(): Long? = readLong().takeIf { it >= 0L }

    companion object {
        private const val MAGIC = 0x59544604
        const val MAX_BYTES = 192 * 1024
        const val MAX_ITEMS = CachePolicy.MAX_ITEMS
        const val MAX_ENTRIES = CachePolicy.HOME_KEYS
        const val TTL_MS = CachePolicy.TTL_MS
        private val ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
