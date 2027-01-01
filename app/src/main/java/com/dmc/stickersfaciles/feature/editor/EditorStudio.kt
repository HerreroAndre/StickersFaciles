package com.dmc.stickersfaciles.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.*

private val WorkspaceSaver = listSaver<EditorWorkspaceState, Int>(
    save = { listOf(it.tool, if (it.expanded) 1 else 0) },
    restore = { EditorWorkspaceState(it[0], it[1] != 0) },
)
private val CropSaver = listSaver<EditCrop, Float>(
    save = { listOf(it.left, it.top, it.right, it.bottom) },
    restore = { EditCrop(it[0], it[1], it[2], it[3]) },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditorStudio(state: EditorUiState, vm: EditorViewModel?, padding: PaddingValues,
    onClose: () -> Unit, onSave: () -> Unit) {
    val p = state.project
    var workspace by rememberSaveable(p?.id, stateSaver = WorkspaceSaver) { mutableStateOf(EditorWorkspaceState()) }
    var selected by rememberSaveable(p?.id) { mutableStateOf<String?>(null) }
    var crop by rememberSaveable(p?.id, stateSaver = CropSaver) { mutableStateOf(p?.recipe?.crop ?: EditCrop()) }
    var ratio by rememberSaveable(p?.id) { mutableStateOf<Float?>(null) }
    var brush by rememberSaveable(p?.id) { mutableFloatStateOf(.04f) }
    var soft by rememberSaveable(p?.id) { mutableFloatStateOf(.5f) }
    var restore by rememberSaveable(p?.id) { mutableStateOf(false) }
    var manual by rememberSaveable(p?.id) { mutableStateOf(false) }
    var viewportReset by remember { mutableIntStateOf(0) }
    var gestureHelp by rememberSaveable { mutableStateOf(false) }
    val controlsState = key(p?.id) { rememberSaveableStateHolder() }
    val soundPending = state.soundTool != null
    val animation = p?.animation != null
    LaunchedEffect(p?.id, soundPending) {
        if (soundPending) workspace = EditorWorkspaceState(10, true)
    }
    LaunchedEffect(p?.id, workspace.cropping) { if (p != null) vm?.showCrop(workspace.cropping) }
    fun back() {
        if (workspace.cropping || soundPending) workspace = workspace.reveal()
        else if (!state.busy) onClose()
    }
    BackHandler { back() }
    fun select(next: Int) {
        val updated = workspace.select(next, animation, state.busy, soundPending)
        if (updated == workspace) return
        if (next == 0 && !workspace.cropping) { crop = p?.recipe?.crop ?: EditCrop(); ratio = null }
        if (next != workspace.tool && next !in 8..9) vm?.pause()
        workspace = updated
        if (next == 10 && !soundPending) vm?.openSoundTool()
    }
    fun updateCrop(next: EditCrop) {
        val project = p ?: return
        val adjusted = ratio?.let { EditGeometry.proportionalCrop(next, it, project.sourceWidth, project.sourceHeight) } ?: next
        if (adjusted.valid()) crop = adjusted
    }
    fun finishCrop(apply: Boolean) {
        if (apply && p != null) vm?.change(rotatedSize(p, p.recipe.copy(crop = crop)))
        workspace = workspace.finishCrop()
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
        val panelLimit = minOf(280.dp, maxHeight * if (maxWidth > maxHeight) .22f else .32f)
        val mediaLimit = minOf(170.dp, maxHeight * .22f)
        val statusLimit = maxHeight * .18f
        val panelMaximum = maxHeight * .52f
        Column(Modifier.fillMaxSize()) {
            TopAppBar(windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text(stringResource(R.string.studio_title), style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(enabled = !state.busy, onClick = ::back, modifier = Modifier.testTag("editor_back")) {
                    Icon(AppIcons.Back, stringResource(R.string.navigate_back))
                } },
                actions = {
                    IconButton(enabled = state.canUndo && !state.busy && !workspace.cropping && !soundPending,
                        onClick = { vm?.undo() }, modifier = Modifier.testTag("editor_undo")) {
                        Icon(EditorStudioIcons.Undo, stringResource(R.string.edit_undo))
                    }
                    IconButton(enabled = state.canRedo && !state.busy && !workspace.cropping && !soundPending,
                        onClick = { vm?.redo() }, modifier = Modifier.testTag("editor_redo")) {
                        Icon(EditorStudioIcons.Redo, stringResource(R.string.edit_redo))
                    }
                    TextButton(enabled = p != null && !state.busy && !state.rendering && !soundPending && !workspace.cropping,
                        onClick = onSave, modifier = Modifier.testTag("editor_save")) { Text(stringResource(R.string.save)) }
                })
            Column(Modifier.fillMaxWidth().heightIn(max = statusLimit).verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.medium)) {
                if (!state.busy && (state.rendering || state.savingDraft)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(if (state.savingDraft) R.string.edit_autosaving else R.string.edit_processing),
                        style = MaterialTheme.typography.labelSmall)
                }
                if (!state.busy && !state.savingDraft && !state.error && state.draftSaved?.matches(p) == true)
                    Text(stringResource(R.string.save_draft_confirmed), style = MaterialTheme.typography.labelSmall)
                if (state.error) ErrorMessage(stringResource(if (state.draftError) R.string.save_draft_error else state.animationIssue?.let(::animatedError) ?: R.string.edit_error),
                    { vm?.retry() })
                state.audioIssue?.let { Text(stringResource(soundError(it)), color = MaterialTheme.colorScheme.error) }
                if (state.recovered) Text(stringResource(R.string.edit_recovered), style = MaterialTheme.typography.labelSmall)
            }
            if (p == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (!state.busy) Text(stringResource(R.string.edit_no_project))
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().testTag("editor_canvas_area")) {
                    EditorCanvas(state, if (workspace.tool == 3 && !manual) -1 else workspace.tool,
                        selected, brush, soft, restore, crop, viewportReset, ::updateCrop, { selected = it },
                        { vm?.change(it) }, Modifier.fillMaxSize())
                    TextButton(onClick = { viewportReset++ }, modifier = Modifier.align(Alignment.BottomEnd)) {
                        Text(stringResource(R.string.edit_fit))
                    }
                    IconButton(onClick = { gestureHelp = !gestureHelp }, modifier = Modifier.align(Alignment.BottomStart)) {
                        Icon(AppIcons.Select, stringResource(R.string.studio_canvas_help))
                    }
                }
                if (gestureHelp) Text(stringResource(R.string.edit_canvas_hint), style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = AppSpacing.medium))
                if (animation || p.sound != null) Column(
                    Modifier.fillMaxWidth().heightIn(max = mediaLimit).verticalScroll(rememberScrollState())) {
                    EditorPlaybackControls(p,state,!state.busy && !workspace.cropping && state.soundTool?.busy!=true,
                        workspace.tool in 8..9 && workspace.expanded,
                        onPlay={vm?.play()},
                        onSeek={if(p.sound!=null) vm?.seekSound(it) else vm?.seek(editorVisualSeekUs(p,it))},
                        onRepeat={if(p.sound!=null) vm?.repeatSound(it) else vm?.temporalLoop(if(it) 0 else 1)},
                        onTimeline={
                            if(workspace.tool in 8..9 && workspace.expanded) workspace=workspace.togglePanel()
                            else select(8)
                        })
                }
                EditorToolBar(workspace, animation, state.busy, soundPending) { group ->
                    val next = if (editorToolGroup(workspace.tool) == group) workspace.tool else editorDefaultTool(group)
                    select(next)
                }
                run {
                    Surface(modifier = Modifier.heightIn(max = if(workspace.tool>=0) panelMaximum else 0.dp)
                        .clipToBounds().then(if(workspace.tool<0) Modifier.clearAndSetSemantics {} else Modifier),
                        color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column {
                            val panelDescription = stringResource(if (workspace.expanded) R.string.studio_panel_expanded else R.string.studio_panel_collapsed)
                            Row(Modifier.fillMaxWidth().padding(horizontal = AppSpacing.medium),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(editorToolLabel(workspace.tool)), style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f).semantics { heading() })
                                TextButton(enabled = state.soundTool?.recording != true,
                                    onClick = { workspace = workspace.togglePanel() },
                                    modifier = Modifier.testTag("editor_panel_toggle").semantics { stateDescription = panelDescription }) {
                                    Text(stringResource(if (workspace.expanded) R.string.studio_collapse else R.string.studio_expand))
                                }
                            }
                            // Sigue compuesto al plegar: no dispara onDispose ni pierde borradores de controles.
                            Column(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = if (workspace.expanded) panelLimit else 0.dp)
                                .clipToBounds().then(if (!workspace.expanded) Modifier.clearAndSetSemantics {} else Modifier)
                                .verticalScroll(rememberScrollState())) {
                                if (workspace.tool in 0..2) StudioSubtools(listOf(0, 1, 2), workspace, animation, state.busy, soundPending, ::select)
                                if (workspace.tool in 6..9) StudioSubtools(if (animation) listOf(6, 7, 8, 9) else listOf(6, 7),
                                    workspace, animation, state.busy, soundPending, ::select)
                                controlsState.SaveableStateProvider("tool-" + workspace.tool) {
                                    if (workspace.tool == 3) {
                                        if (vm != null) EditorBackgroundExtras(vm)
                                        TextButton(onClick = { manual = !manual }, modifier = Modifier.testTag("editor_manual_background")) {
                                            Text(stringResource(if (manual) R.string.studio_manual_hide else R.string.studio_manual_background))
                                        }
                                        Column(Modifier.heightIn(max = if (manual) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
                                            .clipToBounds().then(if (!manual) Modifier.clearAndSetSemantics {} else Modifier)) {
                                            EditorControls(p, 3, selected, crop, ::updateCrop, { ratio = it; updateCrop(crop) },
                                                ::finishCrop, brush, soft, restore, { brush = it }, { soft = it }, { restore = it },
                                                { selected = it }, { vm?.change(it) })
                                        }
                                    } else {
                                        EditorControls(p, workspace.tool, selected, crop, ::updateCrop, { ratio = it; updateCrop(crop) },
                                            ::finishCrop, brush, soft, restore, { brush = it }, { soft = it }, { restore = it },
                                            { selected = it }, { vm?.change(it) }, cropActions = false)
                                    }
                                    if (workspace.tool == 10 && vm != null) SoundControls(p, state, vm,showActions=false)
                                }
                                if (animation) controlsState.SaveableStateProvider("timeline") {
                                    val visible=workspace.tool in 8..9
                                    Column(Modifier.heightIn(max=if(visible) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
                                        .clipToBounds().then(if(!visible) Modifier.clearAndSetSemantics {} else Modifier)) {
                                        AnimatedTimeline(p,state,vm,workspace.tool,visible && workspace.expanded)
                                    }
                                }
                            }
                            if (workspace.cropping) {
                                Text(stringResource(R.string.studio_crop_pending), style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = AppSpacing.medium))
                                FlowRow(Modifier.padding(horizontal = AppSpacing.medium), horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                                    Button(enabled = !state.busy, onClick = { finishCrop(true) }, modifier = Modifier.testTag("editor_crop_apply")) { Text(stringResource(R.string.edit_apply)) }
                                    TextButton(enabled = !state.busy, onClick = { finishCrop(false) }, modifier = Modifier.testTag("editor_crop_cancel")) { Text(stringResource(R.string.cancel)) }
                                }
                            } else if (soundPending) {
                                Text(stringResource(if(state.soundTool.recording) R.string.studio_recording_panel else R.string.studio_sound_pending),
                                    style=MaterialTheme.typography.labelSmall,modifier=Modifier.padding(horizontal=AppSpacing.medium))
                                SoundDecisionControls(state,{vm?.applySound()},{vm?.cancelSoundTool()},{vm?.stopRecording()})
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun editorToolLabel(tool: Int): Int = when (tool) {
    0 -> R.string.edit_crop; 1 -> R.string.edit_rotate; 2 -> R.string.edit_dimensions
    3 -> R.string.edit_background; 4 -> R.string.edit_text; 5 -> R.string.edit_emojis
    6 -> R.string.edit_border; 7 -> R.string.edit_layers; 8 -> R.string.anim_duration
    9 -> R.string.anim_speed; else -> R.string.sound_tool
}

@Composable
private fun EditorToolBar(workspace: EditorWorkspaceState, animated: Boolean, busy: Boolean,
    soundPending: Boolean, onSelect: (EditorToolGroup) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = AppSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        EditorToolGroup.entries.forEach { group ->
            val selected = editorToolGroup(workspace.tool) == group
            val target = if (selected) workspace.tool else editorDefaultTool(group)
            val label = when (group) {
                EditorToolGroup.ADJUST -> R.string.studio_adjust
                EditorToolGroup.MORE -> R.string.studio_more
                else -> editorToolLabel(target)
            }
            val icon = when (group) {
                EditorToolGroup.ADJUST -> AppIcons.Settings
                EditorToolGroup.BACKGROUND -> AppIcons.Image
                EditorToolGroup.TEXT -> EditorStudioIcons.Text
                EditorToolGroup.EMOJI -> EditorStudioIcons.Emoji
                EditorToolGroup.SOUND -> AppIcons.Sound
                EditorToolGroup.MORE -> AppIcons.More
            }
            FilterChip(selected, { onSelect(group) }, enabled = workspace.canSelect(target, animated, busy, soundPending),
                label = { Text(stringResource(label)) }, leadingIcon = { Icon(icon, null, Modifier.size(AppDimensions.icon)) },
                modifier = Modifier.heightIn(min = AppDimensions.minimumTouchTarget).testTag("editor_tool_" + group.name))
        }
    }
}

@Composable
private fun StudioSubtools(tools: List<Int>, workspace: EditorWorkspaceState, animated: Boolean, busy: Boolean,
    soundPending: Boolean, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = AppSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        tools.forEach { tool ->
            FilterChip(workspace.tool == tool, { onSelect(tool) },
                enabled = workspace.canSelect(tool, animated, busy, soundPending),
                label = { Text(stringResource(editorToolLabel(tool))) },
                modifier = Modifier.heightIn(min = AppDimensions.minimumTouchTarget).testTag("editor_subtool_" + tool))
        }
    }
}
