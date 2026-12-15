package io.github.zzeehhqo59.yt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsNavigationTest {
    @Test fun oldRoutesRestoreToSingleLevelCategories() {
        val groups = mapOf(
            "general" to listOf("general", "language", "content"),
            "playback" to listOf("playback", "quality", "gestures"),
            "shorts_settings" to listOf("shorts_settings"),
            "captions" to listOf("captions", "caption_style"),
            "recommendations" to listOf("recommendations", "privacy"),
            "downloads" to listOf("downloads"),
            "data" to listOf("data", "storage"),
            "diagnostics" to listOf("diagnostics")
        )
        groups.forEach { (category, routes) ->
            routes.forEach { route -> assertEquals(category, normalizedSettingsPage(route)) }
        }
        assertNull(normalizedSettingsPage(null))
        assertNull(normalizedSettingsPage("unknown"))
    }
}
