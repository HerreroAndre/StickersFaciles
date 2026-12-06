package com.dmc.stickersfaciles.feature.packs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.EmptyState
import com.dmc.stickersfaciles.core.ui.ScreenContent

@Composable
fun PacksScreen(padding: PaddingValues) {
    ScreenContent(padding) {
        EmptyState(
            icon = AppIcons.Packs,
            title = stringResource(R.string.packs_empty_title),
            description = stringResource(R.string.packs_empty_description),
        ) {
            OutlinedButton(onClick = {}, enabled = false) {
                Text(stringResource(R.string.create_pack_pending))
            }
        }
        Text(stringResource(R.string.packs_library_notice))
    }
}
