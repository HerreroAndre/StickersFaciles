package com.dmc.stickersfaciles.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerDetailScreen(
    id: String, library: Library, vm: LibraryViewModel?, padding: PaddingValues,
    onBack: () -> Unit, onEdit: (String) -> Unit, onExport: (List<String>, String, String?) -> Unit,
    loading: Boolean = false, error: Boolean = false,
) {
    val sticker = activeDetailSticker(library, id)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // Reproducción es transitoria y nunca se restaura arrancada.
    var playing by remember(id) { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) playing = false
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    var rename by rememberSaveable(id) { mutableStateOf(false) }
    var name by rememberSaveable(id) { mutableStateOf(sticker?.name.orEmpty()) }
    var technical by rememberSaveable(id) { mutableStateOf(false) }
    var organize by rememberSaveable(id) { mutableStateOf(false) }
    var manageTags by rememberSaveable(id) { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    fun closePanel() {
        if (manageTags) manageTags = false else { organize = false; rename = false }
        playing = false
    }
    BackHandler(organize || rename) { closePanel() }
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
        TopAppBar(
            title = { Text(stringResource(R.string.library_detail_title), modifier = Modifier.semantics { heading() }) },
            navigationIcon = { IconButton(onClick = {
                if (organize || rename) closePanel() else onBack()
            }) { Icon(AppIcons.Back, stringResource(R.string.navigate_back)) } },
            actions = {
                if (sticker != null) {
                    IconButton(onClick = { vm?.action { favorite(setOf(id), !sticker.favorite) } }) {
                        Icon(AppIcons.Favorite, stringResource(if (sticker.favorite) R.string.unfavorite else R.string.favorite))
                    }
                    Box {
                        IconButton(onClick = { more = true }) { Icon(AppIcons.More, stringResource(R.string.library_more)) }
                        DropdownMenu(more, { more = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = {
                                more = false; organize = false; manageTags = false; name = sticker.name; rename = true; playing = false
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.trash_move), color = MaterialTheme.colorScheme.error) },
                                onClick = { more = false; playing = false; vm?.trash(setOf(id)); onBack() })
                        }
                    }
                }
            })
        if (error) ErrorMessage(stringResource(R.string.library_operation_error), { vm?.retry() }, Modifier.padding(AppSpacing.medium))
        if (sticker == null) {
            if (loading) CircularProgressIndicator(Modifier.padding(AppSpacing.medium))
            else Text(stringResource(R.string.library_detail_unavailable), Modifier.padding(AppSpacing.medium))
        } else if (organize) {
            Box(Modifier.weight(1f).padding(AppSpacing.medium)) {
                if (manageTags) TagManagementContent(library, vm) { manageTags = false }
                else OrganizationContent(setOf(id), library, vm) { manageTags = true }
            }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(AppDimensions.screenMargin),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
            if (sticker.hasSound && vm != null) SoundStickerPreview(sticker,
                vm.repository.file(sticker.asset.path), vm.repository.file(requireNotNull(sticker.audio).path),
                playing, { playing = false }, Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 360.dp))
            else MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), playing,
                Modifier.fillMaxWidth().height(280.dp))
            if (sticker.type == StickerType.ANIMATED || sticker.hasSound) {
                FilledTonalButton(onClick = { playing = !playing }) {
                    Text(stringResource(if (playing) {
                        if (sticker.hasSound) R.string.library_stop_sticker else R.string.stop
                    } else if (sticker.hasSound) R.string.library_play_sticker else R.string.play))
                }
            }
            if (rename) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text(stringResource(R.string.name)) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    Button(enabled = name.isNotBlank(), onClick = {
                        val value = name
                        vm?.action { renameSticker(id, value) }; rename = false
                    }) { Text(stringResource(R.string.library_rename_save)) }
                    TextButton(onClick = { rename = false }) { Text(stringResource(R.string.cancel)) }
                }
            } else TextButton(onClick = { name = sticker.name; rename = true; playing = false }) {
                Text(sticker.name, style = MaterialTheme.typography.titleMedium)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                Text(stringResource(typeLabel(sticker.type)), style = MaterialTheme.typography.bodySmall)
                if (sticker.hasSound) Text(stringResource(R.string.sound_badge), style = MaterialTheme.typography.bodySmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                if (canEditOrExport(sticker)) {
                    Button(onClick = { playing = false; onEdit(id) }, modifier = Modifier.testTag("detail_edit")) {
                        Text(stringResource(R.string.edit_edit))
                    }
                    FilledTonalButton(onClick = { playing = false; onExport(listOf(id), sticker.name, null) },
                        modifier = Modifier.testTag("detail_export")) { Text(stringResource(R.string.export_action)) }
                }
                TextButton(onClick = { playing = false; organize = true }) { Text(stringResource(R.string.organize)) }
            }
            Text(library.packs.filter { pack -> library.memberships.any { it.packId == pack.id && it.stickerId == id } }
                .joinToString { it.name }, style = MaterialTheme.typography.bodyMedium)
            Text(library.tags.filter { tag -> library.labels.any { it.tagId == tag.id && it.stickerId == id } }
                .joinToString { it.name }, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { technical = !technical }) { Text(stringResource(R.string.library_technical_info)) }
            if (technical) {
                Text(stringResource(R.string.media_metadata, sticker.asset.mime, sticker.asset.width, sticker.asset.height, sticker.asset.bytes))
                sticker.asset.durationMs?.let { Text(stringResource(R.string.media_duration, it)) }
                Text(stringResource(R.string.media_dates,
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sticker.created)),
                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sticker.modified))))
            }
        }
    }
}
