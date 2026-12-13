package io.github.zzeehhqo59.yt

import io.github.zzeehhqo59.yt.core.database.SubscriptionRow
import java.net.URI
import java.util.Locale
import org.json.JSONObject

/** Pure format recognition. A channel must have a canonical YouTube ID.
 * Never infer a subscription from a video link, archive index, or arbitrary text. */
internal object SubscriptionImportParser {
    private val channelId = Regex("UC[A-Za-z0-9_-]{22}")
    private val hosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")

    private fun idFromUrl(raw: String): String? = runCatching {
        val u = URI(raw.trim())
        if (u.scheme !in setOf("http", "https") || u.host?.lowercase(Locale.ROOT) !in hosts ||
            u.userInfo != null || u.port !in listOf(-1, 80, 443)) return null
        u.path.trimEnd('/').removePrefix("/channel/").takeIf {
            u.path.startsWith("/channel/") && channelId.matches(it)
        }
    }.getOrNull()

    private fun normalize(value: String) = value.trim().lowercase(Locale.ROOT)
        .replace(Regex("[\\s_\\-]+"), "")

    private fun row(id: String?, name: String, at: Long): SubscriptionRow? {
        if (id == null || !channelId.matches(id)) return null
        return SubscriptionRow(id, name.replace("\u0000", "").trim().take(4096).ifBlank { id },
            "https://www.youtube.com/channel/$id", null, at)
    }

    fun csv(text: String, at: Long): List<SubscriptionRow> {
        val rows = TakeoutCsv.read(text.removePrefix("\uFEFF"), tolerant = true)
        val header = rows.firstOrNull()?.map(::normalize) ?: return emptyList()
        val idCol = header.indexOfFirst { it in setOf("channelid", "รหัสช่อง", "รหัสแชนเนล", "idช่อง") }
        val urlCol = header.indexOfFirst { it in setOf("channelurl", "urlของช่อง", "urlช่อง", "ลิงก์ช่อง", "urlของแชนเนล") }
        val titleCol = header.indexOfFirst { it in setOf("channeltitle", "channelname", "ชื่อช่อง", "ชื่อแชนเนล") }
        // The standard export has three columns. For localized headers, accept the exact
        // ID + matching channel URL pair in those positions, not an arbitrary ID cell.
        val standard = idCol >= 0 || urlCol >= 0
        val result = linkedMapOf<String, SubscriptionRow>()
        for (fields in if (standard) rows.drop(1) else rows) {
            val explicit = fields.getOrNull(if (standard) idCol else 0)?.trim()?.takeIf(channelId::matches)
            val fromUrl = fields.getOrNull(if (standard) urlCol else 1)?.let(::idFromUrl)
            if (!standard && (explicit == null || explicit != fromUrl)) continue
            if (explicit != null && fromUrl != null && explicit != fromUrl) continue
            if (standard && idCol >= 0 && fields.getOrNull(idCol)?.isNotBlank() == true && explicit == null) continue
            if (standard && urlCol >= 0 && fields.getOrNull(urlCol)?.isNotBlank() == true && fromUrl == null) continue
            row(explicit ?: fromUrl, fields.getOrNull(if (standard) titleCol else 2).orEmpty(), at)
                ?.let { result.putIfAbsent(it.id, it) }
        }
        return result.values.toList()
    }

    fun json(text: String, at: Long): List<SubscriptionRow> {
        // Bound parser nesting before invoking org.json.
        var depth = 0
        var quoted = false
        var escaped = false
        for (ch in text) {
            if (quoted) {
                if (escaped) escaped = false else if (ch == '\\') escaped = true else if (ch == '"') quoted = false
            } else when (ch) {
                '"' -> quoted = true
                '{', '[' -> { depth++; require(depth <= 16) }
                '}', ']' -> { depth--; require(depth >= 0) }
                '\'', '/', '#' -> return emptyList()
            }
        }
        require(depth == 0 && !quoted)
        val root = JSONObject(text.removePrefix("\uFEFF"))
        if (root.has("format")) return emptyList() // Native backups are handled by BackupCodec.
        val entries = root.optJSONArray("subscriptions") ?: return emptyList()
        require(entries.length() <= 100_000)
        val result = linkedMapOf<String, SubscriptionRow>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            if (item.optInt("service_id", -1) != 0) continue
            row(idFromUrl(item.optString("url")), item.optString("name"), at)
                ?.let { result.putIfAbsent(it.id, it) }
        }
        return result.values.toList()
    }
}

/** RFC-4180 style quoting, including quoted commas, escaped quotes and multiline values. */
internal object TakeoutCsv {
    fun read(text: String, tolerant: Boolean = false): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun discardRow() {
            while (i < text.length && text[i] != '\n' && text[i] != '\r') i++
            if (i < text.length) { if (text[i++] == '\r' && i < text.length && text[i] == '\n') i++ }
            row.clear(); field.setLength(0); quoted = false
        }
        fun finishField() { row.add(field.toString()); field.setLength(0); require(row.size <= 256) }
        fun finishRow() {
            finishField()
            if (row.any { it.isNotBlank() }) rows.add(row.toList())
            row.clear()
            require(rows.size <= 100_000)
        }
        while (i < text.length) {
            val ch = text[i++]
            if (quoted) {
                if (ch == '"') {
                    if (i < text.length && text[i] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> {
                    if (field.isNotEmpty() && tolerant) { discardRow(); continue }
                    require(field.isEmpty()); quoted = true
                }
                ',' -> finishField()
                '\r', '\n' -> { if (ch == '\r' && i < text.length && text[i] == '\n') i++; finishRow() }
                else -> field.append(ch)
            }
            if (tolerant && (field.length > 65_536 || row.size >= 256)) { discardRow(); continue }
            require(field.length <= 65_536)
            if (tolerant && rows.size >= 100_000) return rows
        }
        if (quoted) {
            if (tolerant) return rows
            require(!quoted)
        }
        if (field.isNotEmpty() || row.isNotEmpty()) finishRow()
        return rows
    }
}
