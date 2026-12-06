package com.dmc.stickersfaciles.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.dmc.stickersfaciles.feature.editor.CreateScreen
import com.dmc.stickersfaciles.feature.library.LibraryScreen
import com.dmc.stickersfaciles.feature.packs.PacksScreen
import com.dmc.stickersfaciles.feature.settings.SettingsScreen
import com.dmc.stickersfaciles.feature.settings.SettingsUiState
import com.dmc.stickersfaciles.feature.whatsapp.WhatsAppScreen
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme

@Preview(name = "Claro", uiMode = Configuration.UI_MODE_NIGHT_NO, locale = "es", showBackground = true, heightDp = 1000)
@Preview(name = "Oscuro", uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es", showBackground = true, heightDp = 1000)
annotation class AppearancePreviews

@Composable
private fun PreviewSurface(content: @Composable () -> Unit) {
    StickersFacilesTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}

@AppearancePreviews
@Composable
fun LibraryPreview() = PreviewSurface { LibraryScreen(PaddingValues(), {}, {}) }

@AppearancePreviews
@Composable
fun PacksPreview() = PreviewSurface { PacksScreen(PaddingValues()) }

@AppearancePreviews
@Composable
fun CreatePreview() = PreviewSurface { CreateScreen(PaddingValues()) }

@AppearancePreviews
@Composable
fun WhatsAppPreview() = PreviewSurface { WhatsAppScreen(PaddingValues()) }

@AppearancePreviews
@Composable
fun SettingsPreview() = PreviewSurface {
    SettingsScreen(PaddingValues(), SettingsUiState(isLoading = false), true, "1.0", {}, {}, {})
}

@AppearancePreviews
@Composable
fun AppPreview() = PreviewSurface {
    com.dmc.stickersfaciles.navigation.StickersFacilesApp(
        SettingsUiState(isLoading = false), false, "1.0", {}, {}, {}, {},
    )
}
