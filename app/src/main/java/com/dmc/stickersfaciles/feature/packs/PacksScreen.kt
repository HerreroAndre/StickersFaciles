package com.dmc.stickersfaciles.feature.packs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.*

@Composable
fun PacksScreen(padding: PaddingValues, vm: LibraryViewModel? = null, onExport: (List<String>, String, String?) -> Unit = { _, _, _ -> }, initialPackId: String? = null) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: LibraryUiState(loading = false)
    val library = state.library
    var activeId by rememberSaveable(initialPackId) { mutableStateOf(initialPackId) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pack?>(null) }
    var deleting by remember { mutableStateOf<Pack?>(null) }
    var picker by remember { mutableStateOf(false) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    val active = library.packs.firstOrNull { it.id == activeId }
    androidx.activity.compose.BackHandler(active != null) { activeId = null }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.error) {
            Text(stringResource(R.string.library_error))
            TextButton(onClick = { vm?.retry() }) { Text(stringResource(R.string.retry)) }
        }
        if (active == null) {
            Button(onClick = { creating = true }) { Text(stringResource(R.string.create_pack)) }
            if (library.packs.isEmpty() && !state.loading && !state.error) Text(stringResource(R.string.packs_empty_title))
            Text(stringResource(R.string.packs_library_notice))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(library.packs, key = { it.id }) { pack ->
                    val members = library.memberships.filter { it.packId == pack.id }.sortedBy { it.position }
                    Card(onClick = { activeId = pack.id }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(pack.name, style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.sticker_count, members.size))
                            Row {
                                members.take(3).forEach { member ->
                                    library.stickers.firstOrNull { it.id == member.stickerId }?.let { sticker ->
                                        MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false, Modifier.size(64.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row {
                TextButton(onClick = { activeId = null }) { Text(stringResource(R.string.navigate_back)) }
                Text(active.name, Modifier.weight(1f).padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
            Row {
                TextButton(onClick = { editing = active }) { Text(stringResource(R.string.rename)) }
                TextButton(onClick = { picker = true }) { Text(stringResource(R.string.manage_content)) }
                TextButton(onClick = { deleting = active }) { Text(stringResource(R.string.delete)) }
            }
            val members = library.memberships.filter { it.packId == active.id }.sortedBy { it.position }
            TextButton(onClick = { onExport(members.map { it.stickerId }, active.name, active.id) }) { Text(stringResource(R.string.export_action)) }
            if (members.isEmpty()) Text(stringResource(R.string.pack_no_stickers))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(members, key = { it.stickerId }) { member ->
                    library.stickers.firstOrNull { it.id == member.stickerId }?.let { sticker ->
                        Card(onClick = { detail = sticker.id }) {
                            Column(Modifier.padding(8.dp)) {
                                Row {
                                    MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false, Modifier.size(72.dp))
                                    Text(sticker.name, Modifier.weight(1f))
                                }
                                Row {
                                    TextButton(enabled = member != members.first(), onClick = { vm?.action { move(active.id, sticker.id, -1) } }) { Text(stringResource(R.string.move_up)) }
                                    TextButton(enabled = member != members.last(), onClick = { vm?.action { move(active.id, sticker.id, 1) } }) { Text(stringResource(R.string.move_down)) }
                                    TextButton(onClick = { vm?.action { membership(setOf(sticker.id), active.id, false) } }) { Text(stringResource(R.string.remove_from_pack)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating || editing != null) NameDialog(stringResource(R.string.pack_name), editing?.name.orEmpty(), { creating = false; editing = null }) { name ->
        val id = editing?.id
        vm?.action { savePack(id, name) }
    }
    deleting?.let { pack -> ConfirmDelete(pack.name, stringResource(R.string.delete_pack_notice), { deleting = null }) {
        vm?.action { deletePack(pack.id) }; activeId = null
    } }
    if (picker && active != null) PackContentDialog(active, library, vm) { picker = false }
    library.stickers.firstOrNull { it.id == detail }?.let { StickerDialog(it, library, vm, onExport = { onExport(listOf(it.id), it.name, null) }) { detail = null } }
}

@Composable
private fun PackContentDialog(pack: Pack, library: Library, vm: LibraryViewModel?, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selection by rememberSaveable(pack.id) { mutableStateOf(library.memberships.filter { it.packId == pack.id }.map { it.stickerId }) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.manage_content)) }, text = {
        Column {
            OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_library)) }, singleLine = true)
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(LibraryFilter(query).apply(library), key = { it.id }) { sticker ->
                    Row {
                        Checkbox(sticker.id in selection, { selected -> selection = if (selected) selection + sticker.id else selection - sticker.id })
                        Text(sticker.name, Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = {
        val current = library.memberships.filter { it.packId == pack.id }.map { it.stickerId }.toSet()
        vm?.action {
            membership(current - selection.toSet(), pack.id, false)
            membership(selection.toSet() - current, pack.id, true)
        }
        onDismiss()
    }) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
