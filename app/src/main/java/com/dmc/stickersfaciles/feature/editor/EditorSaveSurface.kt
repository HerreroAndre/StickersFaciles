package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.library.AssignmentState
import com.dmc.stickersfaciles.core.library.Library
import com.dmc.stickersfaciles.core.ui.*
import com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities
import com.dmc.stickersfaciles.feature.library.AssignmentRow
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import java.util.UUID

internal val EditorSaveFormSaver = listSaver<EditorSaveForm, Any>(
    save = { listOf(it.name, it.favorite, ArrayList(it.tags), ArrayList(it.packs),
        it.organizationExpanded, it.advancedExpanded) },
    restore = {
        EditorSaveForm(it[0] as String, it[1] as Boolean,
            (it[2] as List<*>).filterIsInstance<String>().toSet(),
            (it[3] as List<*>).filterIsInstance<String>().toSet(), it[4] as Boolean, it[5] as Boolean)
    },
)

/** One surface; organization stays provisional until the new sticker identity is committed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorSaveSurface(
    state: EditorUiState, library: Library, libraryVm: LibraryViewModel?,
    form: EditorSaveForm, onForm: (EditorSaveForm) -> Unit,
    onDismiss: () -> Unit, onPlay: () -> Unit, onSave: (EditorSaveDestination) -> Unit,
    exportAvailable: Boolean = true,
) {
    val project = state.project ?: return
    val entityBusy = libraryVm?.packBusy?.collectAsStateWithLifecycle()?.value == true
    val confirmed = state.saveReceipt
    val editable = !state.busy && confirmed == null && !entityBusy
    val currentForm by rememberUpdatedState(form)
    var createKind by rememberSaveable(project.id) { mutableStateOf<String?>(null) }
    var entityName by rememberSaveable(project.id) { mutableStateOf("") }
    var entityError by rememberSaveable(project.id) { mutableStateOf(false) }
    val dismiss = { if (editable) onDismiss() }
    Dialog(onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
            dismissOnBackPress = editable, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize().imePadding()) {
            BoxWithConstraints {
            val actionHeight = maxHeight * .5f
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(title = { Text(stringResource(R.string.edit_save_title), style = MaterialTheme.typography.titleLarge) },
                        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        navigationIcon = { IconButton(onClick = dismiss, enabled = editable,
                            modifier = Modifier.testTag("save_back")) {
                            Icon(AppIcons.Back, stringResource(R.string.navigate_back))
                        } })
                },
                bottomBar = {
                    Surface(tonalElevation = 2.dp) {
                        Column(Modifier.fillMaxWidth().windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            .heightIn(max = actionHeight).verticalScroll(rememberScrollState()).padding(AppSpacing.medium),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                            if (confirmed != null) {
                                Text(stringResource(R.string.save_confirmed_exit), style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { onSave(confirmed.destination) }, enabled = !state.busy &&
                                    (confirmed.destination != EditorSaveDestination.EXPORT || exportAvailable),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget).testTag("save_continue")) {
                                    Text(stringResource(R.string.save_continue))
                                }
                            } else {
                                Button(onClick = { onSave(EditorSaveDestination.LIBRARY) },
                                    enabled = editable && editorCanSave(state),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget).testTag("save_library")) {
                                    Text(stringResource(R.string.edit_save_library))
                                }
                                OutlinedButton(onClick = { onSave(EditorSaveDestination.EXPORT) },
                                    enabled = editable && editorCanSaveAndExport(state, exportAvailable),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget).testTag("save_export")) {
                                    Text(stringResource(R.string.edit_save_export))
                                }
                            }
                        }
                    }
                },
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    .verticalScroll(rememberScrollState()).padding(horizontal = AppDimensions.screenMargin),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
                    state.preview?.let {
                        Image(it.asImageBitmap(), stringResource(R.string.edit_preview),
                            Modifier.fillMaxWidth().heightIn(max = 180.dp).aspectRatio(1f))
                    }
                    if (project.animation != null || project.sound != null) {
                        TextButton(onClick = onPlay, enabled = editable, modifier = Modifier.heightIn(min = AppDimensions.minimumTouchTarget)) {
                            Text(stringResource(if (state.playing) R.string.anim_pause else R.string.anim_play))
                        }
                    }
                    OutlinedTextField(form.name, { onForm(form.copy(name = it.take(120))) },
                        enabled = editable, label = { Text(stringResource(R.string.edit_optional_name)) },
                        modifier = Modifier.fillMaxWidth().testTag("save_name"), singleLine = true)
                    if (project.animation?.localCompatible == false) Text(
                        stringResource(R.string.anim_local_limit, AnimationCapabilities.LOCAL_MAX_DURATION_MS / 1000),
                        color = MaterialTheme.colorScheme.error)
                    else if (project.animation?.whatsappCompatible == false) Text(
                        stringResource(R.string.anim_wa_limit, AnimationCapabilities.WHATSAPP_MAX_DURATION_MS / 1000),
                        style = MaterialTheme.typography.bodySmall)
                    if (project.sound != null) {
                        Text(stringResource(R.string.save_sound_review), style = MaterialTheme.typography.bodySmall)
                        if (project.sound.durationUs > com.dmc.stickersfaciles.feature.editor.audio.AudioCapabilities.WHATSAPP_MAX_US)
                            Text(stringResource(R.string.save_sound_duration_warning), style = MaterialTheme.typography.bodySmall)
                    }
                    SaveDisclosure(stringResource(R.string.save_organization), form.organizationExpanded, editable, "save_organization") {
                        onForm(form.copy(organizationExpanded = !form.organizationExpanded))
                    }
                    if (form.organizationExpanded) {
                        Text(stringResource(R.string.save_organization_notice), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.nav_packs), style = MaterialTheme.typography.titleMedium)
                        if (library.packs.isEmpty()) Text(stringResource(R.string.library_no_assignments))
                        library.packs.forEach { pack ->
                            AssignmentRow(pack.name, if (pack.id in form.packs) AssignmentState.ALL else AssignmentState.NONE, editable) {
                                onForm(form.copy(packs = if (it) form.packs + pack.id else form.packs - pack.id))
                            }
                        }
                        TextButton(enabled = editable && libraryVm != null, onClick = { createKind = "pack"; entityName = ""; entityError = false }) {
                            Text(stringResource(R.string.create_pack))
                        }
                        Text(stringResource(R.string.tags), style = MaterialTheme.typography.titleMedium)
                        if (library.tags.isEmpty()) Text(stringResource(R.string.library_no_assignments))
                        library.tags.forEach { tag ->
                            AssignmentRow(tag.name, if (tag.id in form.tags) AssignmentState.ALL else AssignmentState.NONE, editable) {
                                onForm(form.copy(tags = if (it) form.tags + tag.id else form.tags - tag.id))
                            }
                        }
                        TextButton(enabled = editable && libraryVm != null, onClick = { createKind = "tag"; entityName = ""; entityError = false }) {
                            Text(stringResource(R.string.create_tag))
                        }
                        if (createKind != null) {
                            Text(stringResource(R.string.save_entity_notice), style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(entityName, { entityName = it.take(120) }, enabled = editable,
                                label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            TextButton(enabled = editable && entityName.isNotBlank(), onClick = {
                                val kind = createKind
                                val name = entityName
                                val id = UUID.randomUUID().toString()
                                libraryVm?.packAction(onComplete = { success ->
                                    entityError = !success
                                    if (success) {
                                        val latest = currentForm
                                        onForm(if (kind == "pack") latest.copy(packs = latest.packs + id) else latest.copy(tags = latest.tags + id))
                                        createKind = null
                                    }
                                }) { if (kind == "pack") savePack(id, name) else saveTag(id, name) }
                            }) { Text(stringResource(R.string.save_create_select)) }
                            TextButton(enabled = editable, onClick = { createKind = null }) { Text(stringResource(R.string.cancel)) }
                            if (entityError) Text(stringResource(R.string.save_entity_error), color = MaterialTheme.colorScheme.error)
                        }
                        if (entityBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    SaveDisclosure(stringResource(R.string.save_advanced), form.advancedExpanded, editable, "save_advanced") {
                        onForm(form.copy(advancedExpanded = !form.advancedExpanded))
                    }
                    if (form.advancedExpanded) {
                        AssignmentRow(stringResource(R.string.favorite), if (form.favorite) AssignmentState.ALL else AssignmentState.NONE, editable) {
                            onForm(form.copy(favorite = it))
                        }
                        Text(stringResource(if (project.animation == null) R.string.save_static_format else R.string.save_animated_format),
                            style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.save_dimensions, project.recipe.width, project.recipe.height),
                            style = MaterialTheme.typography.bodySmall)
                        if (project.animation != null) Text(stringResource(R.string.save_animation_duration,
                            project.animation.resultMs / 1000.0), style = MaterialTheme.typography.bodySmall)
                        if (project.sound != null) Text(stringResource(R.string.save_audio_format), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!exportAvailable) Text(stringResource(R.string.save_export_busy), style = MaterialTheme.typography.bodySmall)
                    if (state.saveCancelled) Text(stringResource(R.string.save_cancelled), style = MaterialTheme.typography.bodySmall)
                    if (state.error) Text(stringResource(
                        state.audioIssue?.let(::soundError) ?: state.animationIssue?.let(::animatedError)
                            ?: if (state.draftError) R.string.save_draft_error else R.string.save_error),
                        color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("save_error"))
                    Spacer(Modifier.height(AppSpacing.small))
                }
            }
            }
        }
    }
}

@Composable
private fun SaveDisclosure(title: String, expanded: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val description = stringResource(if (expanded) R.string.save_expanded else R.string.save_collapsed)
    TextButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
            .testTag(tag).semantics { stateDescription = description }) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(if (expanded) R.string.save_hide else R.string.save_show))
    }
}
