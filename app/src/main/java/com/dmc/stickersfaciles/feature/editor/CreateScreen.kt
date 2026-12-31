package com.dmc.stickersfaciles.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.Library
import com.dmc.stickersfaciles.core.ui.*
import com.dmc.stickersfaciles.feature.library.*

@Composable
fun CreateScreen(padding: PaddingValues, vm: EditorViewModel? = null, libraryVm: LibraryViewModel? = null, onEditor: () -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: EditorUiState()
    val libraryState = libraryVm?.state?.collectAsStateWithLifecycle()?.value
    val library = libraryState?.library ?: Library()
    var choose by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var discard by remember { mutableStateOf<DraftEntry?>(null) }
    var rename by remember { mutableStateOf<DraftEntry?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { vm?.createFromFile(uri.toString()); onEditor() }
    }
    LaunchedEffect(vm) { vm?.refresh() }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        contentPadding = PaddingValues(AppDimensions.screenMargin),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.medium),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                Text(stringResource(R.string.create_intro), style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.create_visual_intro), style = MaterialTheme.typography.bodyMedium)
                Button(enabled = vm != null && !state.busy, onClick = { picker.launch(visualInputMimeTypes()) },
                    modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Create, null)
                    Spacer(Modifier.width(AppSpacing.small))
                    Text(stringResource(R.string.create_choose_file))
                }
                TextButton(enabled = vm != null && libraryVm != null && !state.busy && libraryState?.loading != true,
                    onClick = { choose = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.edit_from_library))
                }
                Text(stringResource(R.string.create_input_limits), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { details = !details }) {
                    Text(stringResource(if (details) R.string.create_hide_formats else R.string.create_more_formats))
                }
                if (details) AnimatedGuide()
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.error) ErrorMessage(stringResource(R.string.edit_error), { vm?.retry() })
                if (libraryState?.error == true) ErrorMessage(stringResource(R.string.library_error), { libraryVm.retry() })
            }
        }
        item {
            Text(stringResource(R.string.create_recent_drafts), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() })
        }
        if (state.drafts.isEmpty()) item {
            EmptyState(AppIcons.Image, stringResource(R.string.edit_empty_drafts),
                stringResource(R.string.create_drafts_notice))
        }
        items(recentDrafts(state.drafts), key = { it.id }) { draft ->
            DraftRow(draft, enabled = vm != null && !state.busy,
                onOpen = { vm?.open(draft.id); onEditor() },
                onRename = { rename = draft }, onDiscard = { discard = draft })
        }
        item { AnimationLabEntry(); AudioLabEntry() }
    }
    if (choose) StickerPickerDialog(library, libraryVm, StickerPickerMode.SINGLE,
        allowedIds = library.stickers.filter(::canEditOrExport).map { it.id }.toSet(),
        onDismiss = { choose = false }, onConfirm = { ids ->
            ids.singleOrNull()?.let { id ->
                choose = false
                vm?.create(sticker = id)
                onEditor()
            }
        })
    discard?.let { draft -> ConfirmDelete(draft.name ?: stringResource(R.string.edit_unnamed),
        stringResource(R.string.edit_discard_notice), { discard = null }) { vm?.discard(draft.id) } }
    rename?.let { draft -> NameDialog(stringResource(R.string.rename), draft.name.orEmpty(),
        { rename = null }) { vm?.renameDraft(draft.id, it) } }
}

@Composable
private fun DraftRow(draft: DraftEntry, enabled: Boolean, onOpen: () -> Unit, onRename: () -> Unit, onDiscard: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val name = draft.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.edit_unnamed)
    Card(onClick = onOpen, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(AppSpacing.compact), horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (draft.animated) AppIcons.Motion else AppIcons.Image, null,
                Modifier.size(AppDimensions.minimumTouchTarget), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (!draft.damaged) Text(stringResource(if (draft.animated) R.string.filter_animated else R.string.filter_static),
                    style = MaterialTheme.typography.labelMedium)
                Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(draft.modified)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (draft.damaged) Text(stringResource(R.string.edit_damaged), color = MaterialTheme.colorScheme.error)
                if (draft.recovered) Text(stringResource(R.string.edit_recovered))
            }
            Box {
                IconButton(enabled = enabled, onClick = { menu = true }) {
                    Icon(AppIcons.More, stringResource(R.string.create_draft_actions, name))
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_open)) }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, enabled = !draft.damaged,
                        onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_discard), color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDiscard() })
                }
            }
        }
    }
}
