package io.github.zzeehhqo59.yt.core.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** A content preference; unknown availability remains visible. */
class ContentPreferences(context: Context) {
    private val store = context.applicationContext.settingsStore
    private val key = booleanPreferencesKey("show_members_only")
    val showMembers = store.data.map { it[key] ?: false }.catch { error ->
        if (error is IOException) emit(false) else throw error
    }
    suspend fun setShowMembers(value: Boolean) { store.edit { it[key] = value } }
}
