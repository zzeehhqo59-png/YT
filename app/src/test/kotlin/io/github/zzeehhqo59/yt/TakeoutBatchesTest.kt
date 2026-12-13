package io.github.zzeehhqo59.yt

import io.github.zzeehhqo59.yt.core.database.*
import org.junit.Assert.*
import org.junit.Test

class TakeoutBatchesTest {
    @Test fun chunksAreIndependentAndKeepEveryRecord() {
        val rows = (1..1001).map { SearchRow("query$it", it.toLong()) }
        val backup = LibraryBackup(emptyList(), emptyList(), emptyList(), rows)
        val batches = takeoutBatches(backup)
        assertEquals(listOf(500, 500, 1), batches.map { it.searches.size })
        assertEquals(rows, batches.flatMap { it.searches })
        val split = splitTakeoutBatch(batches.first())
        assertEquals(listOf(250,250), split.map { it.searches.size })
        assertTrue(splitTakeoutBatch(batches.last()).isEmpty())
    }
}
