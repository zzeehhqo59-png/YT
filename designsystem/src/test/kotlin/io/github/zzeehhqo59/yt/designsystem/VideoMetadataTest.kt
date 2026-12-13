package io.github.zzeehhqo59.yt.designsystem
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
class VideoMetadataTest {
    @Test fun compactThaiAndEnglish() {
        assertEquals("4.5 หมื่น", compactViews(45000, Locale("th", "TH")))
        assertEquals("45K", compactViews(45000, Locale.US))
        assertEquals("999.9K", compactViews(999999, Locale.US))
        assertEquals("1M", compactViews(1000000, Locale.US))
        assertEquals("950", compactViews(950, Locale.US))
    }
    @Test fun invalidDateIsNotFabricated() {
        assertNull(relativeAgeMillis(null, 1000))
        assertNull(relativeAgeMillis(1001, 1000))
        assertEquals(500L, relativeAgeMillis(500, 1000))
    }
}
