package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.library.LibraryViewModel

@Composable
fun EditorScreen(padding: PaddingValues, vm: EditorViewModel?, libraryVm: LibraryViewModel?,
    onClose: () -> Unit, onLibrary: () -> Unit, onExport: (List<String>, String, String?) -> Unit,
    exportAvailable: Boolean = true, exportReady: () -> Boolean = { exportAvailable }) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: EditorUiState()
    val library = libraryVm?.state?.collectAsStateWithLifecycle()?.value?.library ?: com.dmc.stickersfaciles.core.library.Library()
    val currentExportReady by rememberUpdatedState(exportReady)
    val p = state.project
    var save by rememberSaveable(p?.id) { mutableStateOf(false) }
    var form by rememberSaveable(p?.id, stateSaver = EditorSaveFormSaver) {
        mutableStateOf(EditorSaveForm(name = p?.name.orEmpty()))
    }
    LaunchedEffect(state.saveReceipt) { if (state.saveReceipt != null) save = true }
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
        onSave = { vm?.pause(); save = true })
    if (state.pendingBackgroundSelection != null) AlertDialog(
        onDismissRequest={vm?.confirmBackgroundSelection(false)},
        title={Text(stringResource(R.string.edit_background))},
        text={Text(stringResource(R.string.background_selection_notice))},
        confirmButton={TextButton(onClick={vm?.confirmBackgroundSelection(true)}) { Text(stringResource(R.string.background_selection_accept)) }},
        dismissButton={TextButton(onClick={vm?.confirmBackgroundSelection(false)}) { Text(stringResource(R.string.cancel)) }})
    // Form state is owned here, so removing the form during processing cannot reset selections.
    if (save && p != null && !state.busy) EditorSaveSurface(state, library, libraryVm, form,
        onForm = { form = it },
        onDismiss = { vm?.pause(); save = false },
        onPlay = { vm?.play() },
        onSave = { destination ->
            vm?.saveAndLeave(form, destination, canContinue = { currentExportReady() }) { receipt ->
                save = false
                when (receipt.destination) {
                    EditorSaveDestination.LIBRARY -> onLibrary()
                    EditorSaveDestination.EXPORT -> onExport(listOf(receipt.stickerId), receipt.name, null)
                }
            }
        }, exportAvailable = exportAvailable)
    if(state.busy) {
        val progress=state.progress
        com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(
            if(progress==null) com.dmc.stickersfaciles.core.media.MediaProgress()
            else com.dmc.stickersfaciles.core.media.MediaProgress(progress.stage,progress.completed.toLong(),progress.total.toLong(),progress.attempt)
        ) { vm?.cancel() }
    } else if(state.soundTool?.busy==true && state.soundTool.recording==false) {
        val progress=state.soundTool.progress
        com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(com.dmc.stickersfaciles.core.media.MediaProgress(
            com.dmc.stickersfaciles.core.media.MediaStage.AUDIO,progress?.completedUs ?: 0,progress?.totalUs ?: 0
        )) { vm?.cancelSoundTool() }
    }
}
