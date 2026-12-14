package io.github.zzeehhqo59.yt

import org.junit.Assert.*
import org.junit.Test

class DownloadTransferPolicyTest {
    @Test fun acceptsExactRangesIncludingTail() {
        assertEquals(DownloadRange(2097151, 3000000), checkedDownloadRange("bytes 0-2097151/3000000", 0, 2097151, 2097152, 0, Long.MAX_VALUE))
        assertEquals(DownloadRange(2999999, 3000000), checkedDownloadRange("bytes 2097152-2999999/3000000", 2097152, 4194303, 902848, 3000000, Long.MAX_VALUE))
    }
    @Test fun rejectsWrongStartLengthTotalAndOverflow() {
        assertNull(checkedDownloadRange("bytes 1-9/10", 0, 9, 9, 0, 100))
        assertNull(checkedDownloadRange("bytes 0-9/10", 0, 9, 8, 0, 100))
        assertNull(checkedDownloadRange("bytes 0-9/11", 0, 9, 10, 10, 100))
        assertNull(checkedDownloadRange("bytes 0-9/999999999999999999999", 0, 9, 10, 0, 100))
    }
    @Test fun resumeRequiresStrongValidator() {
        assertNull(strongDownloadEtag("W/\"abc\""))
        assertNull(strongDownloadEtag(null))
        assertEquals("\"abc\"", strongDownloadEtag("\"abc\""))
    }
    @Test fun estimatesOnlyKnownRemainingBytes() {
        assertEquals(3L, requireNotNull(remainingSeconds(10, 35, 10)))
        assertNull(remainingSeconds(10, 0, 10))
        assertNull(remainingSeconds(10, 35, 0))
    }
}
