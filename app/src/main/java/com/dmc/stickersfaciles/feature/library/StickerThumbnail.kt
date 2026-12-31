package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.core.library.StickerType
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.AppDimensions

/** Miniatura silenciosa; el nombre vive en semántica/búsqueda y no bajo la imagen. */
@Composable
fun StickerThumbnail(
    sticker: Sticker, vm: LibraryViewModel?, selected: Boolean,
    selectionMode: Boolean, onClick: () -> Unit, onLongClick: () -> Unit = {},
) {
    val indicators = buildList {
        if (sticker.favorite) add(stringResource(R.string.favorite_badge))
        if (sticker.type == StickerType.ANIMATED) add(stringResource(R.string.filter_animated))
        if (sticker.hasSound) add(stringResource(R.string.sound_badge))
    }.joinToString(", ")
    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            .sizeIn(minWidth = AppDimensions.minimumTouchTarget, minHeight = AppDimensions.minimumTouchTarget)
            .testTag("sticker_" + sticker.id)
            .combinedClickable(
                role = if (selectionMode) Role.Checkbox else Role.Button,
                onClick = onClick, onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.select_sticker),
            ).semantics(mergeDescendants = true) {
                contentDescription = sticker.name
                stateDescription = indicators
                this.selected = selected
                if (selectionMode) toggleableState = if (selected)
                    androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off
            },
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Box(Modifier.fillMaxSize().padding(AppSpacing.small)) {
            MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false,
                Modifier.fillMaxSize().clearAndSetSemantics {})
            if (selectionMode) Checkbox(selected, onCheckedChange = null,
                modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics {})
            if (indicators.isNotEmpty()) Surface(
                modifier = Modifier.align(Alignment.BottomStart).clearAndSetSemantics {},
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (sticker.favorite) Icon(AppIcons.Favorite, null, Modifier.size(16.dp))
                    if (sticker.type == StickerType.ANIMATED) Icon(AppIcons.Motion, null, Modifier.size(16.dp))
                    if (sticker.hasSound) Icon(AppIcons.Sound, null, Modifier.size(16.dp))
                }
            }
        }
    }
}

// Compatibilidad visual de Papelera/Almacenamiento: no rediseñar sus tarjetas en8D.1.
@Composable
fun StickerTile(sticker: Sticker, vm: LibraryViewModel?, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().combinedClickable(onClick = onClick,
        onLongClickLabel = stringResource(R.string.select_sticker), onLongClick = onLongClick)
        .semantics { this.selected = selected },
        colors = CardDefaults.cardColors(containerColor = if (selected)
            MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false, Modifier.fillMaxWidth().height(112.dp))
        Text(sticker.name, Modifier.padding(horizontal = AppSpacing.small), maxLines = 2)
        Text(stringResource(typeLabel(sticker.type)), Modifier.padding(horizontal = AppSpacing.small), style = MaterialTheme.typography.labelSmall)
        if (sticker.hasSound) Text(stringResource(R.string.sound_badge), Modifier.padding(horizontal = AppSpacing.small), style = MaterialTheme.typography.labelSmall)
        if (sticker.favorite) Text(stringResource(R.string.favorite_badge), Modifier.padding(horizontal = AppSpacing.small), style = MaterialTheme.typography.labelSmall)
    }
}
