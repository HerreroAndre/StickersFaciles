package com.dmc.stickersfaciles.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.core.settings.AppPreferences
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PreferencesError { READ, WRITE }

data class SettingsUiState(
    val preferences: AppPreferences = AppPreferences(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: PreferencesError? = null,
) {
    val controlsEnabled: Boolean
        get() = !isLoading && !isSaving && error != PreferencesError.READ
}

class SettingsViewModel(
    private val repository: PreferencesRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val uiState = mutableState.asStateFlow()
    private var observation: Job? = null

    init {
        loadPreferences()
    }

    fun retryLoading() {
        if (!uiState.value.isLoading) loadPreferences()
    }

    private fun loadPreferences() {
        observation?.cancel()
        mutableState.update { it.copy(isLoading = true, error = null) }
        observation = viewModelScope.launch {
            repository.preferences.catch { cause ->
                if (cause !is IOException) throw cause
                mutableState.update { it.copy(isLoading = false, error = PreferencesError.READ) }
            }.collect { preferences ->
                mutableState.update { it.copy(preferences = preferences, isLoading = false) }
            }
        }
    }

    fun setTheme(theme: AppTheme) = save { repository.setTheme(theme) }

    fun setDynamicColors(enabled: Boolean) = save { repository.setDynamicColors(enabled) }

    fun setLibraryColumns(columns: Int) = save { repository.setLibraryColumns(columns) }

    fun dismissWriteError() {
        if (uiState.value.error == PreferencesError.WRITE) {
            mutableState.update { it.copy(error = null) }
        }
    }

    private fun save(operation: suspend () -> Unit) {
        if (!uiState.value.controlsEnabled) return
        mutableState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (_: IOException) {
                mutableState.update { it.copy(error = PreferencesError.WRITE) }
            } finally {
                mutableState.update { it.copy(isSaving = false) }
            }
        }
    }
}
