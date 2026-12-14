package io.github.zzeehhqo59.yt.core.settings

import org.junit.Assert.*
import org.junit.Test

class NetworkQualityTest {
    @Test fun independentNetworkAndVideoPolicies() {
        val p = AdvancedPlaybackPreferences(videoWifi = 1080, videoMobile = 360, shortsWifi = 720, shortsMobile = 240)
        assertEquals(1080, p.quality(false, true))
        assertEquals(360, p.quality(false, false))
        assertEquals(720, p.quality(true, true))
        assertEquals(240, p.quality(true, false))
        assertEquals(720, PlaybackPreferences.qualityHeight(0, true, true))
        assertEquals(480, PlaybackPreferences.qualityHeight(0, true, false))
        assertNull(PlaybackPreferences.qualityHeight(0, false, true))
    }
    @Test fun masterSwitchStopsAllPreloadModes() {
        val p = AdvancedPlaybackPreferences(shortsWifiPreload = 2, shortsMobilePreload = 0)
        assertEquals(2, p.preload(true))
        assertEquals(0, p.preload(false))
        assertEquals(-1, p.copy(prefetch = false).preload(true))
    }
}
