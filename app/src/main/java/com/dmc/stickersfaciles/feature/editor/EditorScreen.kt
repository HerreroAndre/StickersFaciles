package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Image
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
    var save by rememberSaveable(p?.id) { mutableStateOf(false) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, vm) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { vm?.pause(); vm?.persistOnStop() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); vm?.persistOnStop() }
    }
    EditorStudio(state, vm, padding,
        onClose = { vm?.close(onClose) ?: onClose() },
        onSave = { save = true })
    if (state.pendingBackgroundSelection != null) AlertDialog(
        onDismissRequest={vm?.confirmBackgroundSelection(false)},
        title={Text(stringResource(R.string.edit_background))},
        text={Text(stringResource(R.string.background_selection_notice))},
        confirmButton={TextButton(onClick={vm?.confirmBackgroundSelection(true)}) { Text(stringResource(R.string.background_selection_accept)) }},
        dismissButton={TextButton(onClick={vm?.confirmBackgroundSelection(false)}) { Text(stringResource(R.string.cancel)) }})
    if (save && p != null) {
        var name by remember(p.id) { mutableStateOf(p.name) }
        var saveOptions by remember(p.id) { mutableStateOf(false) }
        var favorite by remember { mutableStateOf(false) }
        var tags by remember { mutableStateOf(setOf<String>()) }
        var packs by remember { mutableStateOf(setOf<String>()) }
        AlertDialog(onDismissRequest = { if (!state.busy) { vm?.pause();save = false } }, title = { Text(stringResource(R.string.edit_save_title)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                state.preview?.let { Image(it.asImageBitmap(), stringResource(R.string.edit_preview), Modifier.fillMaxWidth().height(160.dp)) }
                if(p.sound!=null) Text(stringResource(R.string.sound_export_pending))
                if(p.animation!=null || p.sound!=null) TextButton(enabled=!state.busy,onClick={vm?.play()}) { Text(stringResource(if(state.playing) R.string.anim_pause else R.string.anim_play)) }
                OutlinedTextField(name, { name = it.take(120) }, label = { Text(stringResource(R.string.edit_optional_name)) })
                if(p.animation?.localCompatible==false) Text(stringResource(R.string.anim_local_limit,com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.LOCAL_MAX_DURATION_MS/1000),color=MaterialTheme.colorScheme.error)
                else if(p.animation?.whatsappCompatible==false) Text(stringResource(R.string.anim_wa_limit,com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.WHATSAPP_MAX_DURATION_MS/1000))
                if(p.animation!=null) TextButton(onClick={saveOptions=!saveOptions}) { Text(stringResource(R.string.anim_more)) }
                if(p.animation==null || saveOptions) {
                Row { Checkbox(favorite, { favorite = it }); Text(stringResource(R.string.favorite)) }
                Text(stringResource(R.string.tags))
                library.tags.forEach { tag -> Row {
                    Checkbox(tag.id in tags, { tags = if (it) tags + tag.id else tags - tag.id }); Text(tag.name)
                } }
                Text(stringResource(R.string.nav_packs))
                library.packs.forEach { pack -> Row {
                    Checkbox(pack.id in packs, { packs = if (it) packs + pack.id else packs - pack.id }); Text(pack.name)
                } }
                }
                if (state.error) Text(stringResource(state.animationIssue?.let(::animatedError) ?: R.string.edit_error))
            } },
            confirmButton = { Column {
                Button(enabled = !state.busy && p.animation?.localCompatible != false, onClick = {
                    vm?.save(name, favorite, tags, packs) { save = false; vm.close(onLibrary) }
                }) { Text(stringResource(R.string.edit_save_library)) }
                TextButton(enabled = !state.busy && p.sound == null && p.animation?.localCompatible != false, onClick = {
                    vm?.save(name, favorite, tags, packs) { id -> save = false; vm.close { onExport(listOf(id), name, null) } }
                }) { Text(stringResource(R.string.edit_save_export)) }
            } },
            dismissButton = { TextButton(enabled = !state.busy, onClick = { vm?.pause();save = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if(state.busy) {
        val p=state.progress
        com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(
            if(p==null) com.dmc.stickersfaciles.core.media.MediaProgress()
            else com.dmc.stickersfaciles.core.media.MediaProgress(p.stage,p.completed.toLong(),p.total.toLong(),p.attempt)
        ) { vm?.cancel() }
    } else if(state.soundTool?.busy==true && state.soundTool.recording==false) {
        val p=state.soundTool.progress
        com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(com.dmc.stickersfaciles.core.media.MediaProgress(
            com.dmc.stickersfaciles.core.media.MediaStage.AUDIO,p?.completedUs ?: 0,p?.totalUs ?: 0
        )) { vm?.cancelSoundTool() }
    }
}
