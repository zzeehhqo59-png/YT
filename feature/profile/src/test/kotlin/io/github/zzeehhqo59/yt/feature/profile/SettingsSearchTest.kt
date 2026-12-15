package io.github.zzeehhqo59.yt.feature.profile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private fun matches(query: String) = matchesSettingsQuery(query, "คำแนะนำและความเป็นส่วนตัว",
        "การเรียนรู้ ฟีด การบล็อก และประวัติ", "recommendations privacy history หมวดหมู่ฟีด")

    @Test fun blankQueryShowsAll() {
        assertTrue(matches(""))
        assertTrue(matches("  "))
    }

    @Test fun thaiAndEnglishAliasesMatch() {
        assertTrue(matches("หมวดหมู่ฟีด"))
        assertTrue(matches("PRIVACY history"))
        assertTrue(matches("  privacy   ประวัติ  "))
    }

    @Test fun allTermsMustMatch() {
        assertFalse(matches("privacy download"))
        assertFalse(matches("xyz"))
    }
}
