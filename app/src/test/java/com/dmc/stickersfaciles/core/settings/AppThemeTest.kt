package com.dmc.stickersfaciles.core.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeTest {
    @Test fun automaticFollowsTheSystem() {
        assertFalse(AppTheme.SYSTEM.isDark(false))
        assertTrue(AppTheme.SYSTEM.isDark(true))
    }

    @Test fun explicitLightOverridesDarkSystem() {
        assertFalse(AppTheme.LIGHT.isDark(true))
        assertFalse(AppTheme.LIGHT.isDark(false))
    }

    @Test fun explicitDarkOverridesLightSystem() {
        assertTrue(AppTheme.DARK.isDark(false))
        assertTrue(AppTheme.DARK.isDark(true))
    }
}
