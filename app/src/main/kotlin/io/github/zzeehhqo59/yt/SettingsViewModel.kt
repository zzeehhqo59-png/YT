package io.github.zzeehhqo59.yt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticStore
import io.github.zzeehhqo59.yt.core.diagnostics.ErrorCode
import io.github.zzeehhqo59.yt.core.diagnostics.Operation
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.core.settings.ThemePreferences
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val saving: Boolean = false,
    val saveFailed: Boolean = false
)

class SettingsViewModel(
    private val preferences: ThemePreferences,
    val diagnostics: DiagnosticStore
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.theme.collect { value -> mutableState.update { it.copy(theme = value) } }
        }
    }

    fun changeTheme(value: ThemePreference) {
        if (mutableState.value.saving) return
        mutableState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                preferences.setTheme(value)
            } catch (_: IOException) {
                diagnostics.report(ErrorCode.SETTINGS_WRITE, Operation.WRITE_THEME)
                mutableState.update { it.copy(saveFailed = true) }
            } finally {
                mutableState.update { it.copy(saving = false) }
            }
        }
    }
}
