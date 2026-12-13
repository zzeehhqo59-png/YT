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
    @Test fun parsesIsoTimestamp() {
        assertEquals(1704067200000L, TakeoutImporter.parseTime("2024-01-01T00:00:00Z"))
        assertNull(TakeoutImporter.parseTime("not a date"))
    }
}
