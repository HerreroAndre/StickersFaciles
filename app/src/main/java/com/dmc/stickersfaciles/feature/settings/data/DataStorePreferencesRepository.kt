package com.dmc.stickersfaciles.feature.settings.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.dmc.stickersfaciles.core.settings.validLibraryColumns
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dmc.stickersfaciles.core.settings.AppPreferences
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class DataStorePreferencesRepository(
    private val store: DataStore<Preferences>,
) : PreferencesRepository {
    override val preferences: Flow<AppPreferences> = store.data.map { values ->
        AppPreferences(
            theme = AppTheme.entries.firstOrNull { it.name == values[THEME] } ?: AppTheme.SYSTEM,
            // Solo la ausencia de una elección usa Jade; true/false guardados se conservan.
            dynamicColors = values[DYNAMIC_COLORS] ?: AppPreferences().dynamicColors,
            libraryColumns = validLibraryColumns(values[LIBRARY_COLUMNS] ?: 2),
        )
    }.distinctUntilChanged()

    override suspend fun setTheme(theme: AppTheme) {
        store.edit { it[THEME] = theme.name }
    }

    override suspend fun setDynamicColors(enabled: Boolean) {
        store.edit { it[DYNAMIC_COLORS] = enabled }
    }

    override suspend fun setLibraryColumns(columns: Int) {
        store.edit { it[LIBRARY_COLUMNS] = validLibraryColumns(columns) }
    }

    private companion object {
        val LIBRARY_COLUMNS = intPreferencesKey("library_columns")
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
    }
}
