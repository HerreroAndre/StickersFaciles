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
    var advancedTools by rememberSaveable(p?.id) { mutableStateOf(false) }
    var tool by rememberSaveable(p?.id) { mutableIntStateOf(-1) }
    LaunchedEffect(p?.id,state.soundTool!=null) { if(state.soundTool!=null) tool=10 }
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
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle,vm) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) { vm?.pause();vm?.persistOnStop() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);vm?.persistOnStop() }
    }
    BackHandler { if (!state.busy) vm?.close(onClose) ?: onClose() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        val controlsHeight = minOf(280.dp, maxHeight * .38f)
        val showGestureHint = maxHeight >= 480.dp
        Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(if(p?.animation!=null) R.string.anim_title else R.string.edit_title)) }, navigationIcon = {
            TextButton(enabled = !state.busy, onClick = { vm?.close(onClose) ?: onClose() }) { Text(stringResource(R.string.navigate_back)) }
        }, actions = {
            TextButton(enabled = state.canUndo && !state.busy && tool != 0, onClick = { vm?.undo() }) { Text(stringResource(R.string.edit_undo)) }
            TextButton(enabled = state.canRedo && !state.busy && tool != 0, onClick = { vm?.redo() }) { Text(stringResource(R.string.edit_redo)) }
            TextButton(enabled = p != null && !state.busy && !state.rendering && state.soundTool==null && tool != 0, onClick = { save = true }) { Text(stringResource(R.string.save)) }
        })
        if (state.busy || state.rendering || state.savingDraft) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(if (state.savingDraft) R.string.edit_autosaving else R.string.edit_processing))
        }
        state.progress?.let { Text(stringResource(R.string.anim_progress,it.attempt,it.completed,it.total)) }
        if (state.busy) TextButton(onClick = { vm?.cancel() }) { Text(stringResource(R.string.cancel)) }
        if (state.error) {
            Text(stringResource(state.animationIssue?.let(::animatedError) ?: R.string.edit_error), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { vm?.retry() }) { Text(stringResource(R.string.retry)) }
        }
        state.audioIssue?.let { Text(stringResource(soundError(it)),color=MaterialTheme.colorScheme.error) }
        if (state.recovered) Text(stringResource(R.string.edit_recovered))
        if (p != null) {
            EditorCanvas(state, tool, selected, brush, soft, restore, crop, viewportReset, ::updateCrop, { selected = it }, { vm?.change(it) },
                Modifier.fillMaxWidth().weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (showGestureHint) Text(stringResource(R.string.edit_canvas_hint), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = { viewportReset++ }) { Text(stringResource(R.string.edit_fit)) }
            }
            if (p.animation!=null && vm!=null) Column(Modifier.heightIn(max=if(tool==8) 280.dp else 170.dp).verticalScroll(rememberScrollState())) { AnimatedTimeline(p,state,vm,tool) }
            if(p.sound!=null && vm!=null) SoundPlaybackControls(p,state,vm)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                val tools=(if(p.animation==null) (0..7).toList() else listOf(8,9,0,1,3,4,5,6)+if(advancedTools) listOf(2,7) else emptyList()) + 10
                val labels=listOf(R.string.edit_crop, R.string.edit_rotate, R.string.edit_dimensions, R.string.edit_background,
                    R.string.edit_text, R.string.edit_emojis, R.string.edit_border, R.string.edit_layers,R.string.anim_duration,R.string.anim_speed,R.string.sound_tool)
                tools.forEach { index ->
                    val label=labels[index]
                    FilterChip(tool == index, {
                        if (tool == 0) return@FilterChip
                        vm?.cancelSoundTool()
                        tool = if (tool == index) -1 else index
                        if(tool==10) vm?.openSoundTool()
                        if (tool == 0) { crop = p.recipe.crop; cropRatio = null }
                        vm?.showCrop(tool == 0)
                    }, enabled = !state.busy, label = { Text(stringResource(label)) })
                }
            }
            if(p.animation!=null) TextButton(enabled=!state.busy,onClick={advancedTools=!advancedTools}) { Text(stringResource(R.string.anim_more)) }
            if (tool >= 0) Column(Modifier.fillMaxWidth().heightIn(max = controlsHeight).verticalScroll(rememberScrollState())) {
                EditorControls(p, tool, selected, crop, ::updateCrop, { ratio ->
                    cropRatio = ratio; updateCrop(crop)
                }, { apply ->
                    if (apply) vm?.change(rotatedSize(p, p.recipe.copy(crop = crop)))
                    tool = -1; vm?.showCrop(false)
                }, brush, soft, restore, { brush = it }, { soft = it }, { restore = it }, { selected = it }, { vm?.change(it) })
                if (tool == 10 && vm != null) SoundControls(p,state,vm)
                if (tool == 3 && vm != null) EditorBackgroundExtras(vm)
            }
        } else if (!state.busy) Text(stringResource(R.string.edit_no_project))
        }
    }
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
