package io.github.zzeehhqo59.yt.core.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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

    private val audioLanguage = stringPreferencesKey("preferred_audio_language")
    private val captionLanguage = stringPreferencesKey("preferred_caption_language")

    suspend fun readLanguages(): Pair<String?, String?> = try {
        val values = store.data.first()
        values[audioLanguage] to values[captionLanguage]
    } catch (_: IOException) {
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_PLAYBACK_SETTINGS)
        null to null
    }

    suspend fun setLanguages(audio: String?, caption: String?) {
        store.edit { values ->
            if (audio == null) values.remove(audioLanguage) else values[audioLanguage] = audio
            if (caption == null) values.remove(captionLanguage) else values[captionLanguage] = caption
        }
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
