package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.AppSpacing

@Composable
fun LibrarySelectionBar(
    ids: Set<String>, vm: LibraryViewModel?, onExit: () -> Unit,
    onOrganize: () -> Unit, onExport: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.testTag("library_selection_bar")) {
        Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).horizontalScroll(rememberScrollState()).padding(horizontal = AppSpacing.small),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onExit) { Icon(AppIcons.Close, stringResource(R.string.library_exit_selection)) }
            TextButton(enabled = ids.isNotEmpty(), onClick = onOrganize) { Text(stringResource(R.string.organize)) }
            TextButton(enabled = ids.isNotEmpty(), onClick = onExport) { Text(stringResource(R.string.export_action)) }
            Box {
                IconButton(onClick = { more = true }, enabled = ids.isNotEmpty()) {
                    Icon(AppIcons.More, stringResource(R.string.library_more))
                }
                DropdownMenu(more, { more = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.favorite)) }, onClick = {
                        val snapshot = ids.toSet(); more = false; vm?.action { favorite(snapshot, true) }
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.unfavorite)) }, onClick = {
                        val snapshot = ids.toSet(); more = false; vm?.action { favorite(snapshot, false) }
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.trash_move), color = MaterialTheme.colorScheme.error) }, onClick = {
                        val snapshot = ids.toSet(); more = false; vm?.trash(snapshot); onExit()
                    })
                }
            }
        }
    }
}
