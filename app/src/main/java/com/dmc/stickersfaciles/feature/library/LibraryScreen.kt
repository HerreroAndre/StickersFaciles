package com.dmc.stickersfaciles.feature.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.*

@Composable
fun LibraryScreen(
    padding: PaddingValues, onCreate: () -> Unit, vm: LibraryViewModel? = null,
    onOpenDetail: (String) -> Unit = {}, columns: Int = 2, onColumnsChange: (Int) -> Unit = {},
    columnsEnabled: Boolean = true, preferenceError: Boolean = false,
    browser: LibraryBrowserState? = null, onBrowserChange: ((LibraryBrowserState) -> Unit)? = null,
) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: LibraryUiState(loading = false)
    val progress = vm?.progress?.collectAsStateWithLifecycle()?.value ?: ImportProgress()
    var localBrowser by rememberSaveable(stateSaver = LibraryBrowserSaver) { mutableStateOf(LibraryBrowserState()) }
    val current = browser ?: localBrowser
    val update = onBrowserChange ?: { value: LibraryBrowserState -> localBrowser = value }
    var filters by rememberSaveable { mutableStateOf(false) }
    var tags by rememberSaveable { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var columnMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val library = state.library
    val visible = remember(library, current.filter) { current.visible(library) }
    val grid = rememberLazyGridState()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm?.import(uris.map { it.toString() })
    }
    fun filter(value: LibraryFilter) { update(current.filtered(value, library)) }
    LaunchedEffect(library, current.filter) {
        if (!state.loading && !state.error) {
            val reconciled = current.reconcile(library)
            if (reconciled != current) update(reconciled)
        }
    }
    BackHandler(current.selection.active && !filters && !tags) {
        update(current.copy(selection = StickerSelection()))
    }
    val activeFilters = listOf(current.filter.type != null, current.filter.soundOnly,
        current.filter.tagId != null, current.filter.packId != null).count { it }
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        .padding(horizontal = AppDimensions.screenMargin)) {
        val count = libraryGridColumns(columns, maxWidth.value, LocalDensity.current.fontScale)
        LazyVerticalGrid(
            GridCells.Fixed(count), state = grid, modifier = Modifier.fillMaxSize().testTag("library_grid"),
            contentPadding = PaddingValues(bottom = AppSpacing.medium),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            item(key = "library_header", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    TextField(current.filter.query, { filter(current.filter.copy(query = it)) },
                        modifier = Modifier.fillMaxWidth().testTag("library_search"), singleLine = true,
                        label = { Text(stringResource(R.string.search_library)) },
                        leadingIcon = { Icon(AppIcons.Search, null) },
                        trailingIcon = { IconButton(onClick = { filters = true }, modifier = Modifier.testTag("library_filters")) {
                            Icon(AppIcons.Settings, stringResource(R.string.library_filters))
                        } })
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        FilterChip(!current.filter.favorites, { filter(current.filter.copy(favorites = false)) },
                            label = { Text(stringResource(R.string.filter_all)) })
                        FilterChip(current.filter.favorites, { filter(current.filter.copy(favorites = !current.filter.favorites)) },
                            label = { Text(stringResource(R.string.favorites_pending)) })
                        Box {
                            IconButton(onClick = { columnMenu = true }, enabled = columnsEnabled,
                                modifier = Modifier.testTag("library_columns")) {
                                Icon(AppIcons.Library, if (count == columns) stringResource(R.string.library_columns, columns)
                                    else stringResource(R.string.library_columns_adapted, columns, count))
                            }
                            DropdownMenu(columnMenu, { columnMenu = false }) {
                                listOf(2, 3).forEach { value ->
                                    DropdownMenuItem(
                                        text = { Text(pluralStringResource(R.plurals.library_columns_choice, value, value)) },
                                        onClick = { columnMenu = false; onColumnsChange(value) },
                                        modifier = Modifier.semantics { selected = columns == value })
                                }
                            }
                        }
                        IconButton(onClick = { update(current.copy(selection = StickerSelection(!current.selection.active))) },
                            modifier = Modifier.testTag("library_select")) {
                            Icon(if (current.selection.active) AppIcons.Close else AppIcons.Select,
                                stringResource(if (current.selection.active) R.string.library_exit_selection else R.string.library_select))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(stringResource(if (current.selection.active) R.string.selection_count else R.string.sticker_count,
                            if (current.selection.active) current.selection.ids.size else visible.size),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !progress.running, onClick = {
                            launcher.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/gif"))
                        }) { Text(stringResource(R.string.library_import_compact)) }
                        Box {
                            IconButton(onClick = { more = true }, modifier = Modifier.testTag("library_more")) {
                                Icon(AppIcons.More, stringResource(R.string.library_more))
                            }
                            DropdownMenu(more, { more = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.tags)) }, onClick = { more = false; tags = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.create_sticker)) }, onClick = { more = false; onCreate() })
                            }
                        }
                    }
                    if (activeFilters > 0) Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { filters = true }) { Text(stringResource(R.string.library_active_filters, activeFilters)) }
                        TextButton(onClick = { filter(LibraryFilter(favorites = current.filter.favorites)) }) {
                            Text(stringResource(R.string.library_clear_filters))
                        }
                    }
                    if (current.selection.active) {
                        val ids = visible.map { it.id }.toSet()
                        TextButton(onClick = { update(current.copy(selection = current.selection.toggleAll(ids))) },
                            enabled = ids.isNotEmpty(), modifier = Modifier.testTag("library_select_all")) {
                            Text(stringResource(if (ids.isNotEmpty() && current.selection.ids.containsAll(ids))
                                R.string.library_deselect_results else R.string.library_select_results, visible.size))
                        }
                        Text(stringResource(R.string.library_selection_scope), style = MaterialTheme.typography.bodySmall)
                    }
                    if (preferenceError) Text(stringResource(R.string.library_preference_error), color = MaterialTheme.colorScheme.error)
                    if (state.error) ErrorMessage(stringResource(R.string.library_operation_error), { vm?.retry() })
                    if (state.missingFiles > 0) Text(stringResource(R.string.missing_files, state.missingFiles), style = MaterialTheme.typography.bodySmall)
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    ImportStatus(progress, vm)
                    if (visible.isEmpty() && !state.loading && !state.error) {
                        EmptyState(AppIcons.Library,
                            stringResource(if (library.stickers.none { it.deletedAt == null }) R.string.library_empty_title else R.string.no_results),
                            stringResource(if (library.stickers.none { it.deletedAt == null }) R.string.library_gallery_empty_description else R.string.library_no_results_description),
                        ) {
                            if (library.stickers.any { it.deletedAt == null }) TextButton(onClick = { filter(LibraryFilter()) }) {
                                Text(stringResource(R.string.library_clear_filters))
                            } else TextButton(enabled = !progress.running, onClick = {
                                launcher.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/gif"))
                            }) { Text(stringResource(R.string.import_files)) }
                        }
                    }
                }
            }
            items(visible, key = { it.id }) { sticker ->
                StickerThumbnail(sticker, vm, sticker.id in current.selection.ids, current.selection.active,
                    onClick = {
                        if (current.selection.active) update(current.copy(selection = current.selection.toggle(sticker.id)))
                        else onOpenDetail(sticker.id)
                    },
                    onLongClick = {
                        if (!current.selection.active) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        update(current.copy(selection = current.selection.toggle(sticker.id)))
                    })
            }
        }
    }
    if (filters) LibraryFilters(current.filter, library, ::filter, { filters = false })
    if (tags) TagsDialog(library, vm) { tags = false }
}

@Composable
private fun ImportStatus(progress: ImportProgress, vm: LibraryViewModel?) {
    if (progress.total == 0) return
    Column {
        Text(stringResource(R.string.import_summary, progress.completed, progress.total, progress.imported,
            progress.duplicates, progress.errors.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (progress.errors.isNotEmpty()) Text(stringResource(R.string.import_failed_positions, progress.errors.joinToString()))
        if (progress.cancelled) Text(stringResource(R.string.import_cancelled))
        if (progress.running) {
            LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { vm?.cancelImport() }) { Text(stringResource(R.string.cancel)) }
        } else TextButton(onClick = { vm?.dismissProgress() }) { Text(stringResource(R.string.close)) }
    }
}
