package io.github.zzeehhqo59.yt.feature.shorts

import org.junit.Assert.*
import org.junit.Test

class ShortsSourceTest {
    @Test fun acceptsKnownChannelPathsOnly() {
        assertEquals("channel/UCtest", channelId("https://www.youtube.com/channel/UCtest"))
        assertEquals("@creator", channelId("https://www.youtube.com/@creator"))
        assertNull(channelId("https://example.com/channel/UCtest"))
        assertNull(channelId("https://www.youtube.com/watch?v=abc"))
        assertNull(channelId(null))
    }
}
