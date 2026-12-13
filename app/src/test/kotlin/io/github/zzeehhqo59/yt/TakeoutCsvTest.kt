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
    @Test fun recognizesLocalizedAndDirectFiles() {
        assertEquals("subscriptions", TakeoutImporter.identify("Takeout/YouTube และ YouTube Music/การติดตาม/การติดตาม.csv"))
        assertEquals("watch-html", TakeoutImporter.identify("ประวัติ/ประวัติการดู.html"))
        assertEquals("search-json", TakeoutImporter.identify("search-history.json", standalone = true))
        assertNull(TakeoutImporter.identify("Takeout/archive_browser.html"))
        assertNull(TakeoutImporter.identify("../subscriptions.csv", standalone = true))
    }
    @Test fun parsesIsoTimestamp() {
        assertEquals(1704067200000L, TakeoutImporter.parseTime("2024-01-01T00:00:00Z"))
        assertNull(TakeoutImporter.parseTime("not a date"))
    }
}
