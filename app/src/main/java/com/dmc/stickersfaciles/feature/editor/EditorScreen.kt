package com.dmc.stickersfaciles.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.library.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(padding: PaddingValues, vm: EditorViewModel?, libraryVm: LibraryViewModel?,
    onClose: () -> Unit, onLibrary: () -> Unit, onExport: (List<String>, String, String?) -> Unit) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: EditorUiState()
    val library = libraryVm?.state?.collectAsStateWithLifecycle()?.value?.library ?: com.dmc.stickersfaciles.core.library.Library()
    val p = state.project
    var tool by rememberSaveable(p?.id) { mutableIntStateOf(-1) }
    var selected by rememberSaveable(p?.id) { mutableStateOf<String?>(null) }
    var crop by remember(p?.id) { mutableStateOf(p?.recipe?.crop ?: EditCrop()) }
    var cropRatio by remember(p?.id) { mutableStateOf<Float?>(null) }
    var viewportReset by remember { mutableIntStateOf(0) }
    fun updateCrop(next: EditCrop) {
        val project = p ?: return
        val adjusted = cropRatio?.let { EditGeometry.proportionalCrop(next, it, project.sourceWidth, project.sourceHeight) } ?: next
        if (adjusted.valid()) crop = adjusted
    }
    var brush by rememberSaveable { mutableFloatStateOf(.04f) }
    var soft by rememberSaveable { mutableFloatStateOf(.5f) }
    var restore by rememberSaveable { mutableStateOf(false) }
    var save by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (!state.busy) vm?.close(onClose) ?: onClose() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        val controlsHeight = minOf(280.dp, maxHeight * .38f)
        val showGestureHint = maxHeight >= 480.dp
        Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.edit_title)) }, navigationIcon = {
            TextButton(enabled = !state.busy, onClick = { vm?.close(onClose) ?: onClose() }) { Text(stringResource(R.string.navigate_back)) }
        }, actions = {
            TextButton(enabled = state.canUndo && !state.busy && tool != 0, onClick = { vm?.undo() }) { Text(stringResource(R.string.edit_undo)) }
            TextButton(enabled = state.canRedo && !state.busy && tool != 0, onClick = { vm?.redo() }) { Text(stringResource(R.string.edit_redo)) }
            TextButton(enabled = p != null && !state.busy && !state.rendering && tool != 0, onClick = { save = true }) { Text(stringResource(R.string.save)) }
        })
        if (state.busy || state.rendering || state.savingDraft) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(if (state.savingDraft) R.string.edit_autosaving else R.string.edit_processing))
        }
        if (state.busy) TextButton(onClick = { vm?.cancel() }) { Text(stringResource(R.string.cancel)) }
        if (state.error) {
            Text(stringResource(R.string.edit_error), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { vm?.retry() }) { Text(stringResource(R.string.retry)) }
        }
        if (state.recovered) Text(stringResource(R.string.edit_recovered))
        if (p != null) {
            EditorCanvas(state, tool, selected, brush, soft, restore, crop, viewportReset, ::updateCrop, { selected = it }, { vm?.change(it) },
                Modifier.fillMaxWidth().weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (showGestureHint) Text(stringResource(R.string.edit_canvas_hint), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = { viewportReset++ }) { Text(stringResource(R.string.edit_fit)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf(R.string.edit_crop, R.string.edit_rotate, R.string.edit_dimensions, R.string.edit_background,
                    R.string.edit_text, R.string.edit_emojis, R.string.edit_border, R.string.edit_layers).forEachIndexed { index, label ->
                    FilterChip(tool == index, {
                        if (tool == 0) return@FilterChip
                        tool = if (tool == index) -1 else index
                        if (tool == 0) { crop = p.recipe.crop; cropRatio = null }
                        vm?.showCrop(tool == 0)
                    }, enabled = !state.busy, label = { Text(stringResource(label)) })
                }
            }
            if (tool >= 0) Column(Modifier.fillMaxWidth().heightIn(max = controlsHeight).verticalScroll(rememberScrollState())) {
                EditorControls(p, tool, selected, crop, ::updateCrop, { ratio ->
                    cropRatio = ratio; updateCrop(crop)
                }, { apply ->
                    if (apply) vm?.change(rotatedSize(p, p.recipe.copy(crop = crop)))
                    tool = -1; vm?.showCrop(false)
                }, brush, soft, restore, { brush = it }, { soft = it }, { restore = it }, { selected = it }, { vm?.change(it) })
                if (tool == 3 && vm != null) EditorBackgroundExtras(vm)
            }
        } else if (!state.busy) Text(stringResource(R.string.edit_no_project))
        }
    }
    if (save && p != null) {
        var name by remember(p.id) { mutableStateOf(p.name) }
        var favorite by remember { mutableStateOf(false) }
        var tags by remember { mutableStateOf(setOf<String>()) }
        var packs by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(onDismissRequest = { if (!state.busy) save = false }, title = { Text(stringResource(R.string.edit_save_title)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                state.preview?.let { Image(it.asImageBitmap(), stringResource(R.string.edit_preview), Modifier.fillMaxWidth().height(160.dp)) }
                OutlinedTextField(name, { name = it.take(120) }, label = { Text(stringResource(R.string.edit_optional_name)) })
                Row { Checkbox(favorite, { favorite = it }); Text(stringResource(R.string.favorite)) }
                Text(stringResource(R.string.tags))
                library.tags.forEach { tag -> Row {
                    Checkbox(tag.id in tags, { tags = if (it) tags + tag.id else tags - tag.id }); Text(tag.name)
                } }
                Text(stringResource(R.string.nav_packs))
                library.packs.forEach { pack -> Row {
                    Checkbox(pack.id in packs, { packs = if (it) packs + pack.id else packs - pack.id }); Text(pack.name)
                } }
                if (state.error) Text(stringResource(R.string.edit_error))
            } },
            confirmButton = { Column {
                Button(enabled = !state.busy, onClick = {
                    vm?.save(name, favorite, tags, packs) { save = false; vm.close(onLibrary) }
                }) { Text(stringResource(R.string.edit_save_library)) }
                TextButton(enabled = !state.busy, onClick = {
                    vm?.save(name, favorite, tags, packs) { id -> save = false; vm.close { onExport(listOf(id), name, null) } }
                }) { Text(stringResource(R.string.edit_save_export)) }
            } },
            dismissButton = { TextButton(enabled = !state.busy, onClick = { save = false }) { Text(stringResource(R.string.cancel)) } })
    }
}
