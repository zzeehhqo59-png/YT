package io.github.zzeehhqo59.yt.designsystem

import java.text.NumberFormat
import java.util.Locale

/** Compact counts without rounding across a suffix boundary. */
internal fun compactViews(count: Long, locale: Locale): String {
    val n = count.coerceAtLeast(0)
    val units = if (locale.language == "th") listOf(
        1_000_000_000L to " พันล้าน", 1_000_000L to " ล้าน", 100_000L to " แสน",
        10_000L to " หมื่น", 1_000L to " พัน"
    ) else listOf(1_000_000_000L to "B", 1_000_000L to "M", 1_000L to "K")
    val unit = units.firstOrNull { n >= it.first }
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 1
        minimumFractionDigits = 0
        isGroupingUsed = unit == null
        roundingMode = java.math.RoundingMode.DOWN
    }
    return if (unit == null) formatter.format(n) else formatter.format(n.toDouble() / unit.first) + unit.second
}

internal fun relativeAgeMillis(published: Long?, now: Long): Long? =
    published?.takeIf { it > 0 && it <= now }?.let { now - it }
