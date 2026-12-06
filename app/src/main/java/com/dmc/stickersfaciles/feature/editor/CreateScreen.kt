package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.ScreenContent

@Composable
fun CreateScreen(padding: PaddingValues) {
    ScreenContent(padding) {
        Text(stringResource(R.string.create_intro), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.create_description))
        CreationOption(AppIcons.Image, stringResource(R.string.static_title), stringResource(R.string.static_description))
        CreationOption(AppIcons.Motion, stringResource(R.string.animated_title), stringResource(R.string.animated_description))
        CreationOption(AppIcons.Sound, stringResource(R.string.sound_title), stringResource(R.string.sound_description))
        Text(stringResource(R.string.sound_export_notice), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CreationOption(icon: ImageVector, title: String, description: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.large),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(description)
            Text(stringResource(R.string.editor_pending), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
