package com.dmc.stickersfaciles.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R

@Composable
fun EditorBackgroundExtras(vm: EditorViewModel) {
    com.dmc.stickersfaciles.feature.editor.segmentation.BackgroundRemovalControls(vm)
}
