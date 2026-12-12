package io.github.zzeehhqo59.yt.core.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal val Context.settingsStore by preferencesDataStore(name = "yt_settings")

class ThemePreferences(context: Context, private val diagnostics: DiagnosticStore) {
    private val store = context.applicationContext.settingsStore
    private val themeKey = stringPreferencesKey("theme")

    val theme = store.data.catch { error ->
        if (error !is IOException) throw error
        diagnostics.report(ErrorCode.SETTINGS_READ, Operation.READ_THEME)
        emit(emptyPreferences())
    }.map { prefs ->
        ThemePreference.entries.firstOrNull { it.name == prefs[themeKey] } ?: ThemePreference.SYSTEM
    }

    suspend fun setTheme(value: ThemePreference) {
        store.edit { it[themeKey] = value.name }
    }
}
