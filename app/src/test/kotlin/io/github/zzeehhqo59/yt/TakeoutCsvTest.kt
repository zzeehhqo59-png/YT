package io.github.zzeehhqo59.yt

import org.junit.Assert.*
import org.junit.Test

class TakeoutCsvTest {
    @Test fun quotedFieldsAndNewlines() {
        val rows = TakeoutCsv.read("id,title\r\nabc,\"first, second\"\r\ndef,\"a\"\"b\nnext\"")
        assertEquals(listOf("abc", "first, second"), rows[1])
        assertEquals(listOf("def", "a\"b\nnext"), rows[2])
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnclosedQuote() { TakeoutCsv.read("abc,\"incomplete") }
    @Test fun recognizesDataExtensionsWithoutTrustingFilename() {
        assertEquals("csv", TakeoutImporter.identify("Takeout/YouTube และ YouTube Music/การติดตาม/การติดตาม.csv"))
        assertEquals("csv", TakeoutImporter.identify("renamed.csv", standalone = true))
        assertEquals("json", TakeoutImporter.identify("renamed.json"))
        assertNull(TakeoutImporter.identify("Takeout/archive_browser.html"))
        assertNull(TakeoutImporter.identify("../subscriptions.csv", standalone = true))
    }
    @Test fun validRowsSurviveAnIncompleteTail() {
        assertEquals(listOf(listOf("id","title"), listOf("abc","ok")),
            TakeoutCsv.read("id,title\nabc,ok\ndef,\"bad", tolerant = true))
    }
    @Test fun malformedRowDoesNotBlockLaterRows() {
        assertEquals(listOf(listOf("id","title"), listOf("abc","ok"), listOf("xyz","next")),
            TakeoutCsv.read("id,title\nabc,ok\nbad,broken\"quote\nxyz,next", tolerant = true))
    }
    private val id = "UC" + "a".repeat(22)
    private val url = "https://www.youtube.com/channel/$id"

    @Test fun reorderedColumnsAndLocalizedHeader() {
        val rows = SubscriptionImportParser.csv("Channel Title,Channel URL,Channel ID\n\"A, B\",$url,$id", 5)
        assertEquals(1, rows.size)
        assertEquals(id, rows.single().id)
        assertEquals("A, B", rows.single().name)
        assertEquals(5L, rows.single().subscribedAt)
        assertEquals(id, SubscriptionImportParser.csv("รหัสช่อง,URL ของช่อง,ชื่อช่อง\n$id,$url,ช่องทดสอบ", 5).single().id)
    }
    @Test fun localizedUnknownHeaderRequiresMatchingIdAndUrl() {
        val rows = SubscriptionImportParser.csv("หัวข้อ1,หัวข้อ2,หัวข้อ3\n$id,$url,ช่อง\n$id,$url,ซ้ำ\n$id,https://example.com/channel/$id,wrong", 0)
        assertEquals(listOf(id), rows.map { it.id })
    }
    @Test fun rejectsUnrelatedCsvAndMismatchedChannelIds() {
        assertTrue(SubscriptionImportParser.csv("Video ID,Title\nabcdefghijk,$id", 0).isEmpty())
        val other = "UC" + "b".repeat(22)
        assertTrue(SubscriptionImportParser.csv("Channel ID,Channel URL,Channel Title\n$id,https://www.youtube.com/channel/$other,wrong", 0).isEmpty())
    }
    @Test fun ignoresArchiveIndexAndUnsupportedJsonServices() {
        assertTrue(SubscriptionImportParser.json("""{"files":["subscriptions.csv"]}""", 0).isEmpty())
        val data = """{"subscriptions":[{"service_id":0,"url":"$url","name":"A"},{"service_id":1,"url":"$url","name":"B"}]}"""
        assertEquals(listOf(id), SubscriptionImportParser.json(data, 0).map { it.id })
        assertTrue(SubscriptionImportParser.json("""{"format":"yt-local-library","subscriptions":[]}""", 0).isEmpty())
    }
}
