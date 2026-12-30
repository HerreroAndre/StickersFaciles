package com.dmc.stickersfaciles.feature.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*

@Composable
fun LibraryScreen(padding: PaddingValues, onCreate: () -> Unit, vm: LibraryViewModel? = null, onExport: (List<String>, String, String?) -> Unit = { _, _, _ -> }, onEdit: ((String) -> Unit)? = null) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: LibraryUiState(loading = false)
    val progress = vm?.progress?.collectAsStateWithLifecycle()?.value ?: ImportProgress()
    var query by rememberSaveable { mutableStateOf("") }
    var typeName by rememberSaveable { mutableStateOf("") }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var tagId by rememberSaveable { mutableStateOf<String?>(null) }
    var packId by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var organize by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm?.import(uris.map { it.toString() }) }
    val snackbar = remember { SnackbarHostState() }
    val undo = vm?.trashUndo?.collectAsStateWithLifecycle()?.value
    val movedMessage = stringResource(R.string.trash_moved)
    val undoLabel = stringResource(R.string.trash_undo)
    LaunchedEffect(undo) {
        undo?.let { token ->
            if(token.generations.isNotEmpty() && snackbar.showSnackbar(movedMessage,undoLabel,withDismissAction = true) == SnackbarResult.ActionPerformed) vm?.undoTrash(token)
            vm?.dismissUndo(token)
        }
    }
    val library = state.library
    val visible = remember(library, query, typeName, favorites, tagId, packId) {
        LibraryFilter(query, StickerType.entries.firstOrNull { it.name == typeName }, favorites, tagId, packId).apply(library)
    }
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(columns = GridCells.Adaptive(128.dp), modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_library)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(typeName.isEmpty(), { typeName = "" }, label = { Text(stringResource(R.string.filter_all)) })
            StickerType.entries.forEach { type ->
                FilterChip(typeName == type.name, { typeName = type.name }, label = { Text(stringResource(typeLabel(type))) })
            }
            FilterChip(favorites, { favorites = !favorites }, label = { Text(stringResource(R.string.favorites_pending)) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { tags = true }) { Text(stringResource(R.string.tags)) }
            library.tags.forEach { tag -> FilterChip(tagId == tag.id, { tagId = if (tagId == tag.id) null else tag.id }, label = { Text(tag.name) }) }
            library.packs.forEach { pack -> FilterChip(packId == pack.id, { packId = if (packId == pack.id) null else pack.id }, label = { Text(pack.name) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Button(enabled = !progress.running, onClick = { launcher.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/gif")) }) { Text(stringResource(R.string.import_files)) }
            TextButton(onClick = onCreate) { Text(stringResource(R.string.create_sticker)) }
        }
        if (state.error) Row {
            Text(stringResource(R.string.library_error), Modifier.weight(1f))
            TextButton(onClick = { vm?.retry() }) { Text(stringResource(R.string.retry)) }
            TextButton(onClick = { vm?.dismissError() }) { Text(stringResource(R.string.close)) }
        }
        if (state.missingFiles > 0) Text(stringResource(R.string.missing_files, state.missingFiles))
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (progress.total > 0) {
            Text(stringResource(R.string.import_summary, progress.completed, progress.total, progress.imported, progress.duplicates, progress.errors.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (progress.errors.isNotEmpty()) Text(stringResource(R.string.import_failed_positions, progress.errors.joinToString()))
            if (progress.cancelled) Text(stringResource(R.string.import_cancelled))
            if (progress.running) {
                LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { vm?.cancelImport() }) { Text(stringResource(R.string.cancel)) }
            } else TextButton(onClick = { vm?.dismissProgress() }) { Text(stringResource(R.string.close)) }
        }
        if (selected.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { selected = emptyList() }) { Text(stringResource(R.string.selection_count, selected.size)) }
                TextButton(onClick = { onExport(selected, "", null) }) { Text(stringResource(R.string.export_action)) }
                TextButton(onClick = { vm?.trash(selected.toSet()); selected = emptyList() }) { Text(stringResource(R.string.trash_move)) }
                TextButton(onClick = { organize = true }) { Text(stringResource(R.string.organize)) }
                TextButton(onClick = { vm?.action { favorite(selected.toSet(), true) } }) { Text(stringResource(R.string.favorite)) }
                TextButton(onClick = { vm?.action { favorite(selected.toSet(), false) } }) { Text(stringResource(R.string.unfavorite)) }
            }
        }
        if (visible.isEmpty() && !state.loading && !state.error) Text(stringResource(if (library.stickers.isEmpty()) R.string.library_empty_title else R.string.no_results))
        }
        }
            items(visible, key = { it.id }) { sticker ->
                StickerTile(sticker, vm, sticker.id in selected, onClick = {
                    if (selected.isEmpty()) detail = sticker.id else selected = if (sticker.id in selected) selected - sticker.id else selected + sticker.id
                }, onLongClick = { selected = if (sticker.id in selected) selected - sticker.id else selected + sticker.id })
            }
    }
    SnackbarHost(snackbar,Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(padding))
    }
    if (tags) TagsDialog(library, vm) { tags = false }
    if (organize) OrganizeDialog(selected.toSet(), library, vm) { organize = false }
    library.stickers.firstOrNull { it.id == detail }?.let { StickerDialog(it, library, vm, onExport = { onExport(listOf(it.id), it.name, null) }, onEdit = onEdit?.let { edit -> { edit(it.id) } }) { detail = null } }
}

@Composable
fun StickerTile(sticker: Sticker, vm: LibraryViewModel?, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClickLabel = stringResource(R.string.select_sticker), onLongClick = onLongClick).semantics { this.selected = selected },
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false, Modifier.fillMaxWidth().height(112.dp))
        Text(sticker.name, Modifier.padding(horizontal = 8.dp), maxLines = 2)
        Text(stringResource(typeLabel(sticker.type)), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelSmall)
        if (sticker.hasSound) Text(stringResource(R.string.sound_badge),Modifier.padding(horizontal=8.dp),style=MaterialTheme.typography.labelSmall)
        if (sticker.favorite) Text(stringResource(R.string.favorite_badge), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelSmall)
    }
}
