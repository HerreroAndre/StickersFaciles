package com.dmc.stickersfaciles.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.*
import com.dmc.stickersfaciles.feature.library.*

@Composable
fun CreateScreen(padding: PaddingValues, vm: EditorViewModel? = null, libraryVm: LibraryViewModel? = null, onEditor: () -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: EditorUiState()
    val library = libraryVm?.state?.collectAsStateWithLifecycle()?.value?.library
    var animatedInput by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf<DraftEntry?>(null) }
    var rename by remember { mutableStateOf<DraftEntry?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { vm?.create(uri = uri.toString(), animated = animatedInput); onEditor() }
    }
    ScreenContent(padding) {
        Text(stringResource(R.string.create_intro), style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(AppSpacing.large)) {
                Text(stringResource(R.string.static_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.edit_static_ready))
                Button(enabled = vm != null && !state.busy, onClick = { animatedInput = false; picker.launch(arrayOf("image/png", "image/jpeg", "image/webp")) }) { Text(stringResource(R.string.edit_new)) }
                TextButton(enabled = vm != null && !state.busy, onClick = { animatedInput = false; choose = true }) { Text(stringResource(R.string.edit_from_library)) }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(AppSpacing.large)) {
                Text(stringResource(R.string.animated_title),style=MaterialTheme.typography.titleLarge)
                AnimatedGuide()
                Button(enabled=vm!=null && !state.busy,onClick={animatedInput=true;picker.launch(arrayOf("video/mp4"))}) { Text(stringResource(R.string.anim_choose_video)) }
                TextButton(enabled=vm!=null && !state.busy,onClick={animatedInput=true;picker.launch(arrayOf("image/gif","image/webp"))}) { Text(stringResource(R.string.anim_choose_image)) }
                TextButton(enabled=vm!=null && !state.busy,onClick={animatedInput=true;choose=true}) { Text(stringResource(R.string.edit_from_library)) }
            }
        }
        AnimationLabEntry()
        AudioLabEntry()
        CreationOption(AppIcons.Sound, stringResource(R.string.sound_title), stringResource(R.string.sound_description))
        Text(stringResource(R.string.edit_drafts), style = MaterialTheme.typography.titleLarge)
        if (state.drafts.isEmpty()) Text(stringResource(R.string.edit_empty_drafts))
        state.drafts.forEach { draft ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(AppSpacing.medium)) {
                    if(!draft.damaged) Text(stringResource(if(draft.animated) R.string.filter_animated else R.string.filter_static))
                    Text(draft.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.edit_unnamed))
                    if (draft.damaged) Text(stringResource(R.string.edit_damaged))
                    if (draft.recovered) Text(stringResource(R.string.edit_recovered))
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(draft.modified)))
                    TextButton(enabled = !state.busy, onClick = { vm?.open(draft.id); onEditor() }) { Text(stringResource(R.string.edit_open)) }
                    TextButton(enabled = !state.busy && !draft.damaged, onClick = { rename = draft }) { Text(stringResource(R.string.rename)) }
                    TextButton(enabled = !state.busy, onClick = { discard = draft }) { Text(stringResource(R.string.edit_discard)) }
                }
            }
        }
        if (state.error) Text(stringResource(R.string.edit_error))
    }
    if (choose) AlertDialog(onDismissRequest = { choose = false }, title = { Text(stringResource(R.string.edit_from_library)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            library?.stickers?.filter { it.type == if(animatedInput) com.dmc.stickersfaciles.core.library.StickerType.ANIMATED else com.dmc.stickersfaciles.core.library.StickerType.STATIC }?.forEach { sticker ->
                TextButton(onClick = { choose = false; vm?.create(sticker = sticker.id); onEditor() }) { Text(sticker.name) }
            }
        }
    }, confirmButton = { TextButton(onClick = { choose = false }) { Text(stringResource(R.string.close)) } })
    discard?.let { draft -> ConfirmDelete(draft.name ?: stringResource(R.string.edit_unnamed),
        stringResource(R.string.edit_discard_notice), { discard = null }) { vm?.discard(draft.id) } }
    rename?.let { draft -> NameDialog(stringResource(R.string.rename), draft.name.orEmpty(), { rename = null }) { vm?.renameDraft(draft.id, it) } }
}

@Composable
private fun CreationOption(icon: ImageVector, title: String, description: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(AppSpacing.large), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(description)
            Text(stringResource(R.string.editor_pending), style = MaterialTheme.typography.labelLarge)
        }
    }
}
