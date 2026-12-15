package io.github.zzeehhqo59.yt

import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineTransferTest {
    @get:Rule val temp = TemporaryFolder()
    private val track = DownloadTrack("video", "https://example.invalid/media", "test")
    private val data = ByteArray((DOWNLOAD_RANGE_BYTES + 79).toInt()) { (it % 251).toByte() }
    private fun response(bytes: ByteArray, code: Int, range: String? = null, etag: String? = "\"same\""): Response =
        Response.Builder().request(Request.Builder().url(track.url).build()).protocol(Protocol.HTTP_1_1)
            .code(code).message("test").header("Content-Type", "video/mp4")
            .apply { range?.let { header("Content-Range", it) }; etag?.let { header("ETag", it) } }
            .body(bytes.toResponseBody("video/mp4".toMediaType())).build()

    private fun ranged(start: Long, end: Long, tag: String? = "\"same\""): Response {
        val last = minOf(end, data.lastIndex.toLong())
        return response(data.copyOfRange(start.toInt(), (last + 1).toInt()), 206, "bytes $start-$last/" + data.size, tag)
    }

    @Test fun transfersExactRangesAndPublishesByteIdenticalFile() = runBlocking {
        val dir = temp.newFolder()
        val starts = mutableListOf<Long>()
        val engine = OfflineTransfer({ _, start, end, _ ->
            val offset = requireNotNull(start); starts.add(offset); ranged(offset, requireNotNull(end))
        })
        val progress = mutableListOf<Long>()
        assertEquals(data.size.toLong(), engine.transfer(dir, track) { bytes, total -> assertEquals(data.size.toLong(), total); progress.add(bytes) })
        assertEquals(listOf(0L, DOWNLOAD_RANGE_BYTES), starts)
        assertEquals(data.size.toLong(), progress.last().toLong())
        assertArrayEquals(data, File(dir, "video.media").readBytes())
        assertFalse(File(dir, "video.part").exists())
    }

    @Test fun streamsWholeFileIfRangeIgnored() = runBlocking {
        val dir = temp.newFolder()
        var calls = 0
        val engine = OfflineTransfer({ _, _, _, _ -> calls++; response(data, 200) })
        assertEquals(data.size.toLong(), engine.transfer(dir, track) { _, _ -> })
        assertEquals(1, calls)
        assertArrayEquals(data, File(dir, "video.media").readBytes())
    }

    @Test fun resumesOnlyStrongMatchingValidator() = runBlocking {
        val dir = temp.newFolder()
        File(dir, "video.part").writeBytes(data.copyOfRange(0, 17))
        File(dir, "video.json").writeText(JSONObject().put("key", track.key).put("total", data.size).put("etag", "\"same\"").toString())
        val starts = mutableListOf<Long>()
        val engine = OfflineTransfer({ _, start, end, tag ->
            assertEquals("\"same\"", tag); val offset = requireNotNull(start); starts.add(offset); ranged(offset, requireNotNull(end))
        })
        engine.transfer(dir, track) { _, _ -> }
        assertEquals(17L, starts.first().toLong())
        assertArrayEquals(data, File(dir, "video.media").readBytes())
    }

    @Test fun missingValidatorRestartsAnInterruptedAttempt() = runBlocking {
        val dir = temp.newFolder()
        File(dir, "video.part").writeBytes(byteArrayOf(9, 9, 9))
        File(dir, "video.json").writeText(JSONObject().put("key", track.key).put("total", data.size).put("etag", "").toString())
        val starts = mutableListOf<Long>()
        val engine = OfflineTransfer({ _, start, end, tag ->
            assertNull(tag); val offset = requireNotNull(start); starts.add(offset); ranged(offset, requireNotNull(end), null)
        })
        engine.transfer(dir, track) { _, _ -> }
        assertEquals(0L, starts.first().toLong())
        assertArrayEquals(data, File(dir, "video.media").readBytes())
    }

    @Test fun rejectsWrongRangeAndNeverPublishes() = runBlocking {
        val dir = temp.newFolder()
        val engine = OfflineTransfer({ _, _, _, _ -> response(byteArrayOf(1), 206, "bytes 1-1/2") })
        try {
            engine.transfer(dir, track) { _, _ -> }
            fail("invalid range accepted")
        } catch (_: IOException) { }
        assertFalse(File(dir, "video.media").exists())
    }
}
