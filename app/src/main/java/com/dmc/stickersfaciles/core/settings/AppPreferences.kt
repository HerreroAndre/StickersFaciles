package com.dmc.stickersfaciles.core.settings

enum class AppTheme {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }
}

data class AppPreferences(
    val theme: AppTheme = AppTheme.SYSTEM,
    val dynamicColors: Boolean = false,
)
