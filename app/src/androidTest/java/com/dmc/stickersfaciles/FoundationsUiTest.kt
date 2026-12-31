package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dmc.stickersfaciles.feature.settings.PreferencesError
import com.dmc.stickersfaciles.feature.settings.SettingsUiState
import com.dmc.stickersfaciles.navigation.StickersFacilesApp
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

// Suite manual con dispositivo. La persistencia real se verifica aparte con DataStore en JVM.
class FoundationsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var settings by mutableStateOf(SettingsUiState(isLoading = false))
    private var retryRequested = false

    private fun text(id: Int) = compose.activity.getString(id)

    @Composable
    private fun App() {
        StickersFacilesTheme(dynamicColor = false) {
            StickersFacilesApp(
                settings, false, "1.0",
                onThemeChange = { settings = settings.copy(preferences = settings.preferences.copy(theme = it)) },
                onDynamicColorsChange = { settings = settings.copy(preferences = settings.preferences.copy(dynamicColors = it)) },
                onRetryPreferences = { retryRequested = true },
                onDismissError = {},
            )
        }
    }

    @Test fun tabsAvoidDuplicatesAndBackReturnsToLibrary() {
        compose.setContent { App() }
        compose.onNodeWithTag("nav_library").assertIsSelected()
        compose.onNodeWithTag("library_filters").performClick()
        compose.onNodeWithText(text(R.string.filter_animated)).performClick()
        compose.onNodeWithText(text(R.string.close)).performClick()
        compose.onNodeWithTag("nav_packs").performClick()
        compose.onNodeWithText(text(R.string.packs_empty_title)).assertIsDisplayed()
        compose.onNodeWithTag("nav_packs").performClick()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("nav_library").assertIsSelected()
        compose.onNodeWithTag("library_filters").performClick()
        compose.onNodeWithText(text(R.string.filter_animated)).assertIsSelected()
        compose.onNodeWithText(text(R.string.close)).performClick()
        compose.onNodeWithTag("nav_create").performClick()
        compose.onNodeWithText(text(R.string.create_intro)).assertIsDisplayed()
        compose.onNodeWithTag("nav_whatsapp").performClick()
        compose.onNodeWithText(text(R.string.no_linked_folders)).assertIsDisplayed()
    }

    @Test fun libraryKeepsCreateNavigationAndExposesManualImport() {
        compose.setContent { App() }
        compose.onNodeWithTag("library_more").performClick()
        compose.onNodeWithText(text(R.string.create_sticker)).performClick()
        compose.onNodeWithTag("nav_create").assertIsSelected()
        compose.onNodeWithTag("nav_library").performClick()
        compose.onNodeWithText(text(R.string.library_import_compact)).assertIsDisplayed()
        // El selector SAF y sus proveedores se comprobarán manualmente en Fase 6.
    }

    @Test fun destinationAndFilterSurviveSavedStateRestoration() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { App() }
        compose.onNodeWithTag("library_filters").performClick()
        compose.onNodeWithText(text(R.string.library_audio_only)).performClick()
        compose.onNodeWithText(text(R.string.close)).performClick()
        compose.onNodeWithTag("nav_packs").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("nav_packs").assertIsSelected()
        compose.onNodeWithTag("nav_library").performClick()
        compose.onNodeWithTag("library_filters").performClick()
        compose.onNodeWithText(text(R.string.library_audio_only)).assertIsOn()
        compose.onNodeWithText(text(R.string.close)).performClick()
    }

    @Test fun settingsSelectionAndToolbarBackWork() {
        compose.setContent { App() }
        compose.onNodeWithContentDescription(text(R.string.open_settings)).performClick()
        compose.onNodeWithTag("nav_library").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.theme_dark)).performClick()
        compose.onNodeWithText(text(R.string.theme_dark)).assertIsSelected()
        compose.onNodeWithText(text(R.string.dynamic_colors_title)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        compose.onNodeWithTag("nav_library").assertIsSelected()
    }

    @Test fun loadingAndReadFailureAreDistinctAndRetryIsAvailable() {
        settings = SettingsUiState()
        compose.setContent { App() }
        compose.onNodeWithText(text(R.string.loading_preferences)).assertIsDisplayed()
        compose.onNodeWithTag("nav_library").assertDoesNotExist()
        compose.runOnIdle {
            settings = SettingsUiState(isLoading = false, error = PreferencesError.READ)
        }
        compose.onNodeWithText(text(R.string.preferences_read_error)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.retry)).performClick()
        compose.runOnIdle { assertTrue(retryRequested) }
    }
}
