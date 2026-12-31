package com.dmc.stickersfaciles.core.settings

import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    val preferences: Flow<AppPreferences>
    suspend fun setTheme(theme: AppTheme)
    suspend fun setDynamicColors(enabled: Boolean)
    suspend fun setLibraryColumns(columns: Int)
}
