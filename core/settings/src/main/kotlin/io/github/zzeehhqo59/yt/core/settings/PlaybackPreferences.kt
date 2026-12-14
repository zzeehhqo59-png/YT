package io.github.zzeehhqo59.yt.core.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import kotlinx.coroutines.flow.first
import java.io.IOException

data class AdvancedPlaybackPreferences(
    val background: Boolean = true,
    val autoPip: Boolean = false,
    val autoplay: Boolean = false,
    val defaultSpeed: Float = 1f,
    val resumePlayback: Boolean = true,
    val prefetch: Boolean = true,
    val keepScreenOn: Boolean = true,
    val controlsTimeoutSeconds: Int = 4,
    val videoWifi: Int = 0,
    val videoMobile: Int = -2,
    val shortsWifi: Int = 0,
    val shortsMobile: Int = 0,
    val shortsWifiPreload: Int = 1,
    val shortsMobilePreload: Int = 1
) {
    fun quality(shorts: Boolean, wifi: Boolean): Int = if (shorts) {
        if (wifi) shortsWifi else shortsMobile
    } else if (wifi) videoWifi else videoMobile
    fun preload(wifi: Boolean) = if (!prefetch) -1 else if (wifi) shortsWifiPreload else shortsMobilePreload
}

data class CaptionAppearance(val size: Int = 100, val color: Int = -1, val background: Int = 75, val opacity: Int = 100)
data class CaptionDefaults(val enabled: Boolean = false, val language: String? = null)

 /** Store a resolution, not an extractor-specific stream ID. Absent means Auto. */
class PlaybackPreferences(context: Context, private val diagnostics: DiagnosticStore) {
    private val store = context.applicationContext.settingsStore
    private val background = booleanPreferencesKey("background_playback")
    private val autoPip = booleanPreferencesKey("auto_pip")
    private val autoplay = booleanPreferencesKey("autoplay_related")
    private val defaultSpeed = intPreferencesKey("default_speed_percent")
    private val resumePlayback = booleanPreferencesKey("resume_playback")
    private val prefetch = booleanPreferencesKey("prefetch_next")
    private val keepScreenOn = booleanPreferencesKey("keep_screen_on")
    private val controlsTimeout = intPreferencesKey("controls_timeout_seconds")
    private val videoWifi = intPreferencesKey("video_wifi_quality")
    private val videoMobile = intPreferencesKey("video_mobile_quality")
    private val shortsWifi = intPreferencesKey("shorts_wifi_quality")
    private val shortsMobile = intPreferencesKey("shorts_mobile_quality")
    private val shortsWifiPreload = intPreferencesKey("shorts_wifi_preload")
    private val shortsMobilePreload = intPreferencesKey("shorts_mobile_preload")
    suspend fun readAdvanced(): AdvancedPlaybackPreferences = try {
        val p = store.data.first()
        AdvancedPlaybackPreferences(p[background] ?: true, p[autoPip] ?: false, p[autoplay] ?: false,
            p[defaultSpeed]?.let { it / 100f }?.takeIf { it in PLAYBACK_SPEEDS } ?: 1f,
            p[resumePlayback] ?: true, p[prefetch] ?: true, p[keepScreenOn] ?: true,
            p[controlsTimeout]?.takeIf { it in CONTROL_TIMEOUTS } ?: 4,
            p[videoWifi]?.takeIf(::validQuality) ?: p[quality]?.takeIf(::validQuality) ?: 0,
            p[videoMobile]?.takeIf(::validQuality) ?: p[quality]?.takeIf(::validQuality) ?: -2,
            p[shortsWifi]?.takeIf(::validQuality) ?: p[quality]?.takeIf(::validQuality) ?: 0,
            p[shortsMobile]?.takeIf(::validQuality) ?: p[quality]?.takeIf(::validQuality) ?: 0,
            p[shortsWifiPreload]?.takeIf { it in 0..2 } ?: 1,
            p[shortsMobilePreload]?.takeIf { it in 0..2 } ?: 1)
    } catch (_: IOException) {
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_PLAYBACK_SETTINGS)
        AdvancedPlaybackPreferences()
    }
    suspend fun setAdvanced(value: AdvancedPlaybackPreferences) {
        require(value.defaultSpeed in PLAYBACK_SPEEDS && value.controlsTimeoutSeconds in CONTROL_TIMEOUTS)
        require(listOf(value.videoWifi, value.videoMobile, value.shortsWifi, value.shortsMobile).all(::validQuality))
        require(value.shortsWifiPreload in 0..2 && value.shortsMobilePreload in 0..2)
        store.edit { p ->
            p[videoWifi] = value.videoWifi; p[videoMobile] = value.videoMobile
            p[shortsWifi] = value.shortsWifi; p[shortsMobile] = value.shortsMobile
            p[shortsWifiPreload] = value.shortsWifiPreload; p[shortsMobilePreload] = value.shortsMobilePreload
            p[background] = value.background; p[autoPip] = value.autoPip; p[autoplay] = value.autoplay
            p[defaultSpeed] = (value.defaultSpeed * 100).toInt()
            p[resumePlayback] = value.resumePlayback; p[prefetch] = value.prefetch
            p[keepScreenOn] = value.keepScreenOn; p[controlsTimeout] = value.controlsTimeoutSeconds
        }
    }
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

    private val captionDefaultEnabled = booleanPreferencesKey("caption_default_enabled")
    private val captionDefaultLanguage = stringPreferencesKey("caption_default_language")

    suspend fun readCaptionDefaults(): CaptionDefaults = try {
        // Migrate the old preferred language once; future per-video changes are independent.
        val values = store.edit { p ->
            if (p[captionDefaultEnabled] == null) {
                val legacy = p[captionLanguage]?.takeIf { it.isNotBlank() && it.length <= 35 }
                p[captionDefaultEnabled] = legacy != null
                if (legacy != null) p[captionDefaultLanguage] = legacy
            }
        }
        CaptionDefaults(values[captionDefaultEnabled] ?: false, values[captionDefaultLanguage])
    } catch (_: IOException) {
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_PLAYBACK_SETTINGS)
        CaptionDefaults()
    }

    suspend fun setCaptionDefaults(value: CaptionDefaults) {
        require(value.language == null || value.language.matches(Regex("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*")))
        store.edit { p ->
            p[captionDefaultEnabled] = value.enabled
            if (value.language == null) p.remove(captionDefaultLanguage) else p[captionDefaultLanguage] = value.language
        }
    }

    private val captionOpacity = intPreferencesKey("caption_opacity")
    private val captionSize = intPreferencesKey("caption_size")
    private val captionColor = intPreferencesKey("caption_color")
    private val captionBackground = intPreferencesKey("caption_background")
    suspend fun readCaptionAppearance(): CaptionAppearance = try {
        val p = store.data.first()
        CaptionAppearance(p[captionSize]?.takeIf { it in 75..175 } ?: 100,
            p[captionColor]?.takeIf { it in listOf(-1, -256, -16711681) } ?: -1,
            p[captionBackground]?.takeIf { it in 0..100 } ?: 75,
            p[captionOpacity]?.takeIf { it in 0..100 } ?: 100)
    } catch (_: IOException) { CaptionAppearance() }

    suspend fun setCaptionAppearance(value: CaptionAppearance) {
        require(value.size in 75..175 && value.color in listOf(-1, -256, -16711681) && value.background in 0..100 && value.opacity in 0..100)
        store.edit { p ->
            p[captionSize] = value.size
            p[captionColor] = value.color
            p[captionBackground] = value.background
            p[captionOpacity] = value.opacity
        }
    }

    companion object {
        val SEEK_INTERVALS = listOf(5, 10, 15, 20, 30, 60)
        val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val CONTROL_TIMEOUTS = listOf(3, 4, 5, 8, 10, 0)
        fun validQuality(value: Int) = value in -2..8640
        /** Auto cap for Shorts; ordinary Auto is uncapped. Negative presets remain adaptive caps. */
        fun qualityHeight(value: Int, shorts: Boolean, wifi: Boolean): Int? = when (value) {
            0 -> if (shorts) if (wifi) 720 else 480 else null
            -1 -> if (shorts) 1080 else 2160
            -2 -> if (shorts) 360 else 480
            else -> value.takeIf { it > 0 }
        }
        val DEFAULT_QUALITIES = listOf(144, 240, 360, 480, 720, 1080, 1440, 2160)
    }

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
