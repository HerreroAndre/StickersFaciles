package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*

@Composable
fun NameDialog(title: String, initial: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        OutlinedTextField(value = name, onValueChange = { name = it.take(120) }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
    }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name); onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
fun OrganizeDialog(ids: Set<String>, library: Library, vm: LibraryViewModel?, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.organize)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.nav_packs), style = MaterialTheme.typography.titleMedium)
                library.packs.forEach { pack ->
                    val assigned = ids.all { id -> library.memberships.any { it.stickerId == id && it.packId == pack.id } }
                    Row {
                        Checkbox(assigned, { checked -> vm?.action { membership(ids, pack.id, checked) } })
                        Text(pack.name, Modifier.padding(top = 12.dp))
                    }
                }
                Text(stringResource(R.string.tags), style = MaterialTheme.typography.titleMedium)
                library.tags.forEach { tag ->
                    val assigned = ids.all { id -> library.labels.any { it.stickerId == id && it.tagId == tag.id } }
                    Row {
                        Checkbox(assigned, { checked -> vm?.action { label(ids, tag.id, checked) } })
                        Text(tag.name, Modifier.padding(top = 12.dp))
                    }
                }
                Text(stringResource(R.string.bulk_assignment_notice))
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

@Composable
fun TagsDialog(library: Library, vm: LibraryViewModel?, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<Tag?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Tag?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.tags)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Button(onClick = { creating = true }) { Text(stringResource(R.string.create_tag)) }
            library.tags.forEach { tag ->
                Text(tag.name, style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = { editing = tag }) { Text(stringResource(R.string.rename)) }
                    TextButton(onClick = { deleting = tag }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
    if (creating || editing != null) NameDialog(stringResource(R.string.tag_name), editing?.name.orEmpty(), { creating = false; editing = null }) { name ->
        val id = editing?.id
        vm?.action { saveTag(id, name) }
    }
    deleting?.let { tag ->
        ConfirmDelete(tag.name, stringResource(R.string.delete_tag_notice), { deleting = null }) { vm?.action { deleteTag(tag.id) } }
    }
}

@Composable
fun ConfirmDelete(name: String, notice: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(name) }, text = { Text(notice) },
        confirmButton = { TextButton(onClick = { onDelete(); onDismiss() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
fun StickerDialog(sticker: Sticker, library: Library, vm: LibraryViewModel?, onExport: (() -> Unit)? = null, onEdit: (() -> Unit)? = null, onDismiss: () -> Unit) {
    var playing by remember(sticker.id) { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var organize by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(sticker.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if(sticker.hasSound && vm!=null) SoundStickerPreview(sticker,vm.repository.file(sticker.asset.path),vm.repository.file(requireNotNull(sticker.audio).path),playing,{playing=false},Modifier.fillMaxWidth().height(240.dp))
            else MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), playing, Modifier.fillMaxWidth().height(240.dp))
            if (sticker.type == StickerType.ANIMATED || sticker.hasSound) Button(onClick = { playing = !playing }) {
                Text(stringResource(if (playing) R.string.stop else R.string.play))
            }
            Text(stringResource(typeLabel(sticker.type)))
            if(sticker.hasSound) Text(stringResource(R.string.sound_badge))
            Text(stringResource(R.string.media_metadata, sticker.asset.mime, sticker.asset.width, sticker.asset.height, sticker.asset.bytes))
            sticker.asset.durationMs?.let { Text(stringResource(R.string.media_duration, it)) }
            Text(stringResource(R.string.media_dates, java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sticker.created)), java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sticker.modified))))
            TextButton(onClick = { vm?.action { favorite(setOf(sticker.id), !sticker.favorite) } }) {
                Text(stringResource(if (sticker.favorite) R.string.unfavorite else R.string.favorite))
            }
            TextButton(onClick = { playing = false; vm?.trash(setOf(sticker.id)); onDismiss() }) { Text(stringResource(R.string.trash_move)) }
            TextButton(onClick = { rename = true }) { Text(stringResource(R.string.rename)) }
            TextButton(onClick = { organize = true; playing = false }) { Text(stringResource(R.string.organize)) }
            if (onEdit != null && sticker.type in listOf(StickerType.STATIC,StickerType.ANIMATED)) TextButton(onClick = { playing = false; onDismiss(); onEdit() }) { Text(stringResource(R.string.edit_edit)) }
            if (onExport != null) TextButton(onClick = { playing = false; onDismiss(); onExport() }) { Text(stringResource(R.string.export_action)) }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
    if (rename) NameDialog(stringResource(R.string.rename), sticker.name, { rename = false }) { name -> vm?.action { renameSticker(sticker.id, name) } }
    if (organize) OrganizeDialog(setOf(sticker.id), library, vm) { organize = false }
}

fun typeLabel(type: StickerType): Int = when (type) {
    StickerType.STATIC -> R.string.filter_static
    StickerType.ANIMATED -> R.string.filter_animated
    StickerType.SOUND -> R.string.filter_sound
}
