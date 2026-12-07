package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dmc.stickersfaciles.StickersFacilesApplication
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import com.dmc.stickersfaciles.feature.settings.SettingsViewModel
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme

class WhatsAppLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as StickersFacilesApplication
        setContent {
            val factory = remember {
                viewModelFactory {
                    initializer { LabViewModel(PocPackStore(app), WhatsAppClientAccess(app), TreeSourceAccess(app), TreeScanner(app), app.libraryRepository) }
                    initializer { LibraryViewModel(app.libraryRepository) }
                    initializer { SettingsViewModel(app.preferencesRepository) }
                }
            }
            val vm: LabViewModel = viewModel(factory = factory)
            val library: LibraryViewModel = viewModel(factory = factory)
            val settings: SettingsViewModel = viewModel(factory = factory)
            val appearance by settings.uiState.collectAsStateWithLifecycle()
            val dark = appearance.preferences.theme.isDark(isSystemInDarkTheme())
            SideEffect {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            StickersFacilesTheme(darkTheme = dark, dynamicColor = appearance.preferences.dynamicColors) {
                LabScreen(vm, library, onBack = { finish() })
            }
        }
    }
}
