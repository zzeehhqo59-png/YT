package io.github.zzeehhqo59.yt.core.cache

import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Disposable metadata only; never store stream URLs, continuation tokens, or library data. */
class FeedCache(private val directory: File, private val budget: () -> Long = { CacheBudget.MIB },
                private val maxEntries: Int = 6, private val clock: () -> Long = System::currentTimeMillis) {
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
                target.setLastModified(clock()) // LRU, independent of savedAt used for TTL.
                return Snapshot(items, saved)
            }
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
    }

    @Synchronized
    fun write(key: String, items: List<VideoSummary>) {
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Cache directory")
        // Recover temporary files left by process death; this directory is dedicated to this cache.
        directory.listFiles()?.filter { it.isFile && it.name.endsWith(".tmp") }?.forEach {
            if (!it.delete()) throw IOException("Cache temporary cleanup")
        }
        val limit = minOf(MAX_BYTES.toLong(), budget().coerceAtLeast(0)).toInt()
        if (limit < 16) { prune(); return }
        val target = file(key)
        val rows = mutableListOf<ByteArray>()
        var size = 16
        for (video in items.distinctBy { it.id }.take(MAX_ITEMS)) {
            if (!ID.matches(video.id)) continue
            val buffer = ByteArrayOutputStream()
            DataOutputStream(buffer).use { it.video(video) }
            val bytes = buffer.toByteArray()
            if (size + bytes.size > limit) break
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
            prune()
        } finally { temp.delete() }
    }

    @Synchronized
    fun prune() {
        if (!directory.exists()) return
        val files = directory.listFiles() ?: throw IOException("Cache listing")
        val now = clock()
        files.filter { it.isFile && it.name.endsWith(".tmp") }.forEach { it.delete() }
        val valid = files.filter { it.isFile && it.name.endsWith(".feed") }.filter {
            val expired = !runCatching {
                it.length() in 16L..MAX_BYTES.toLong() && DataInputStream(BufferedInputStream(it.inputStream())).use { input ->
                    input.readInt() == MAGIC && CachePolicy.valid(input.readLong(), now) && input.readInt() in 1..MAX_ITEMS
                }
            }.getOrDefault(false)
            if (expired && !it.delete()) throw IOException("Cache expiry cleanup")
            !expired
        }
        val ordered = valid.sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
        val keep = ordered.take(maxEntries.coerceAtLeast(0))
        ordered.drop(keep.size).forEach { if (!it.delete()) throw IOException("Cache eviction") }
        val cap = minOf(CacheBudget.MIB, budget().coerceAtLeast(0))
        var used = keep.sumOf { it.length() }
        if (used > cap) for (file in keep.asReversed()) {
            if (used <= CachePolicy.trimTarget(cap)) break
            val size = file.length()
            if (!file.delete()) throw IOException("Cache eviction")
            used -= size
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
    }

    private fun DataInputStream.video(): VideoSummary {
        val id = readUTF()
        if (!ID.matches(id)) throw IOException("Invalid video ID")
        return VideoSummary(id, readUTF(), readUTF(), nullable(), number(), number(),
            readBoolean(), nullable(), nullable(), nullable(), number())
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
        private const val MAGIC = 0x59544602
        const val MAX_BYTES = 256 * 1024
        const val MAX_ITEMS = 50
        const val MAX_ENTRIES = 6
        const val TTL_MS = CachePolicy.TTL_MS
        private val ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
