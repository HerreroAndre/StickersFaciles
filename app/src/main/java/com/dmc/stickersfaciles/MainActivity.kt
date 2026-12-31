package com.dmc.stickersfaciles

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dmc.stickersfaciles.feature.settings.SettingsViewModel
import com.dmc.stickersfaciles.navigation.StickersFacilesApp
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme

class MainActivity : ComponentActivity() {
    private var trashRequest by androidx.compose.runtime.mutableIntStateOf(0)
    private var candidateRequest by androidx.compose.runtime.mutableIntStateOf(0)
    override fun onStart() {
        super.onStart()
        (application as StickersFacilesApplication).reviewSourcesOnOpen()
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if(intent.action == com.dmc.stickersfaciles.feature.trash.REVIEW_TRASH_ACTION) { trashRequest++; intent.action = null }
        if (intent.action == com.dmc.stickersfaciles.feature.whatsapp.data.SourceNotifications.REVIEW_ACTION) {
            candidateRequest++
            intent.action = null
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(intent?.action == com.dmc.stickersfaciles.feature.trash.REVIEW_TRASH_ACTION) { trashRequest++; intent.action = null }
        if (intent?.action == com.dmc.stickersfaciles.feature.whatsapp.data.SourceNotifications.REVIEW_ACTION) {
            candidateRequest++
            intent.action = null
        }
        val repository = (application as StickersFacilesApplication).preferencesRepository
        @Suppress("DEPRECATION")
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        setContent {
            val factory = remember { viewModelFactory { initializer { SettingsViewModel(repository) } } }
            val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
            val libraryFactory = remember {
                viewModelFactory { initializer {
                    com.dmc.stickersfaciles.feature.library.LibraryViewModel(
                        (application as StickersFacilesApplication).libraryRepository
                    )
                } }
            }
            val libraryViewModel: com.dmc.stickersfaciles.feature.library.LibraryViewModel = viewModel(factory = libraryFactory)
            val app = application as StickersFacilesApplication
            val integrationFactory = remember {
                viewModelFactory { initializer {
                    com.dmc.stickersfaciles.feature.whatsapp.IntegrationViewModel(app.syncRepository, com.dmc.stickersfaciles.feature.whatsapp.data.AndroidSourceLinkAccess(app, app.sourceDocuments)) { app.sourceNotifications.flush() }
                } }
            }
            val integration: com.dmc.stickersfaciles.feature.whatsapp.IntegrationViewModel = viewModel(factory = integrationFactory)
            val editorFactory = remember {
                viewModelFactory { initializer {
                    com.dmc.stickersfaciles.feature.editor.EditorViewModel(app.editorRepository, createSavedStateHandle(),
                    com.dmc.stickersfaciles.feature.editor.audio.AudioPlayback(app), com.dmc.stickersfaciles.feature.editor.audio.AudioRecorder(app))
                } }
            }
            val editorVm: com.dmc.stickersfaciles.feature.editor.EditorViewModel = viewModel(factory = editorFactory)
            val exportFactory = remember {
                viewModelFactory { initializer {
                    com.dmc.stickersfaciles.feature.whatsapp.export.ExportViewModel(app.exportRepository, app.exportClients,
                        createSavedStateHandle())
                } }
            }
            val exportVm: com.dmc.stickersfaciles.feature.whatsapp.export.ExportViewModel = viewModel(factory = exportFactory)
            val images = remember { com.dmc.stickersfaciles.feature.whatsapp.CandidateImages(app) }
            val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = state.preferences.theme.isDark(isSystemInDarkTheme())
            SideEffect {
                // El detector también sigue la selección manual, no solo el tema del dispositivo.
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                window.isNavigationBarContrastEnforced = false
            }
            StickersFacilesTheme(darkTheme = darkTheme, dynamicColor = state.preferences.dynamicColors) {
                StickersFacilesApp(
                    settings = state,
                    libraryViewModel = libraryViewModel,
                    editorViewModel = editorVm,
                    integrationViewModel = integration,
                    exportViewModel = exportVm,
                    candidateImages = images,
                    notificationsAllowed = app.sourceNotifications::allowed,
                    candidateRequest = candidateRequest,
                    trashRequest = trashRequest,
                    sharedDraft = app.sharedDraft.collectAsStateWithLifecycle().value,
                    onSharedDraftOpened = { app.sharedDraft.compareAndSet(it, null) },
                    dynamicColorsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    versionName = versionName,
                    onThemeChange = settingsViewModel::setTheme,
                    onDynamicColorsChange = settingsViewModel::setDynamicColors,
                    onLibraryColumnsChange = settingsViewModel::setLibraryColumns,
                    onRetryPreferences = settingsViewModel::retryLoading,
                    onDismissError = settingsViewModel::dismissWriteError,
                )
            }
        }
    }
}
