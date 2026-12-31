package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.*

val LibraryBrowserSaver = listSaver<LibraryBrowserState, String>(
    save = { it.saved() }, restore = { LibraryBrowserState.restore(it) },
)

enum class StickerPickerMode { SINGLE, MULTIPLE }

/** Solo presentación: recibe la Biblioteca y usa su misma caché/VM, nunca crea otro repositorio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPickerDialog(
    library: Library, vm: LibraryViewModel?, mode: StickerPickerMode,
    initialIds: Set<String> = emptySet(), allowedIds: Set<String>? = null,
    allowEmpty: Boolean = false, columns: Int = 2,
    title: String? = null, explanation: String? = null,
    onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf(initialIds.toList()) }
    val eligible = library.stickers.filter { it.deletedAt == null && (allowedIds == null || it.id in allowedIds) }
    val eligibleIds = eligible.map { it.id }.toSet()
    val selection = chosen.toSet().intersect(eligibleIds).let {
        if (mode == StickerPickerMode.SINGLE) it.take(1).toSet() else it
    }
    val visible = LibraryFilter(query).apply(library).filter { it.id in eligibleIds }
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = { TopAppBar(title = { Text(title ?: stringResource(R.string.library_picker_title)) },
                    navigationIcon = { IconButton(onClick = onDismiss) {
                        Icon(AppIcons.Back, stringResource(R.string.navigate_back))
                    } }) },
                bottomBar = {
                    Surface {
                        Button(
                            onClick = { onConfirm(selection) },
                            enabled = allowEmpty || selection.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(AppSpacing.medium)
                                .testTag("picker_confirm"),
                        ) { Text(stringResource(R.string.library_picker_confirm, selection.size)) }
                    }
                },
            ) { padding ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    .padding(horizontal = AppDimensions.screenMargin)) {
                    val count = libraryGridColumns(columns, maxWidth.value, LocalDensity.current.fontScale)
                    LazyVerticalGrid(GridCells.Fixed(count), state = rememberLazyGridState(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                explanation?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                                TextField(query, { query = it }, modifier = Modifier.fillMaxWidth().testTag("picker_search"),
                                    label = { Text(stringResource(R.string.search_library)) }, singleLine = true)
                                Text(stringResource(if (mode == StickerPickerMode.SINGLE)
                                    R.string.library_picker_single else R.string.library_picker_multiple),
                                    style = MaterialTheme.typography.bodySmall)
                                if (eligible.isEmpty()) Text(stringResource(R.string.library_empty_title))
                                else if (visible.isEmpty()) Text(stringResource(R.string.no_results))
                            }
                        }
                        items(visible, key = { it.id }) { sticker ->
                            StickerThumbnail(sticker, vm, sticker.id in selection, true, onClick = {
                                chosen = StickerSelection(true, selection)
                                    .toggle(sticker.id, mode == StickerPickerMode.MULTIPLE).ids.toList()
                            })
                        }
                    }
                }
            }
        }
    }
}
