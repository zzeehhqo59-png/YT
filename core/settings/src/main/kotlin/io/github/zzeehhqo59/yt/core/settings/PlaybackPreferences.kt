package io.github.zzeehhqo59.yt.core.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import kotlinx.coroutines.flow.first
import java.io.IOException

/** Store a resolution, not an extractor-specific stream ID. Absent means Auto. */
class PlaybackPreferences(context: Context, private val diagnostics: DiagnosticStore) {
    private val store = context.applicationContext.settingsStore
    private val quality = intPreferencesKey("preferred_video_height")
    private val seekSeconds = intPreferencesKey("double_tap_seek_seconds")

    suspend fun readSeekSeconds(): Int = try {
        store.data.first()[seekSeconds]?.takeIf { it in SEEK_INTERVALS } ?: 10
    } catch (_: IOException) {
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_PLAYBACK_SETTINGS)
        10
    }

    suspend fun setSeekSeconds(seconds: Int) {
        require(seconds in SEEK_INTERVALS)
        store.edit { it[seekSeconds] = seconds }
    }

    companion object { val SEEK_INTERVALS = listOf(5, 10, 15, 20, 30, 60) }

    suspend fun readQuality(): Int? = try {
        store.data.first()[quality]?.takeIf { it in 1..8640 }
    } catch (_: IOException) {
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_PLAYBACK_SETTINGS)
        null
    }

    suspend fun setQuality(height: Int?) {
        require(height == null || height in 1..8640)
        store.edit { prefs ->
            if (height == null) prefs.remove(quality) else prefs[quality] = height
        }
    }
}
