package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.navigation.AppNavigationBar
import com.dmc.stickersfaciles.navigation.MainDestination
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import org.junit.Rule
import org.junit.Test

// Solo compilar: ejecución real y TalkBack pendientes del usuario.
class JadeNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun narrowLargeTextKeepsFourTargetsAndSelectedDestination() {
        var route by mutableStateOf("library")
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                StickersFacilesTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(320.dp)) {
                        AppNavigationBar(route) { route = it.route }
                    }
                }
            }
        }
        MainDestination.entries.forEach {
            compose.onNodeWithTag("nav_" + it.route).assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithTag("nav_library").assertIsSelected()
        compose.onNodeWithTag("nav_whatsapp").performClick().assertIsSelected()
        compose.onNodeWithTag("nav_create").performClick().assertIsSelected()
    }
}
