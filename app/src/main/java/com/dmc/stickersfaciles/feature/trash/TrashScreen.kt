package com.dmc.stickersfaciles.feature.trash

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.StickerTile
import kotlinx.coroutines.delay

@Composable
fun TrashScreen(padding: PaddingValues, vm: TrashViewModel, libraryVm: com.dmc.stickersfaciles.feature.library.LibraryViewModel?) {
    val state by vm.state.collectAsStateWithLifecycle()
    val repair = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.repair(it.toString()) } }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var confirmation by rememberSaveable { mutableStateOf(listOf<String>()) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while(true) { now = System.currentTimeMillis(); delay(60_000) } }
    val ids = selected.intersect(state.stickers.map { it.id }.toSet())
    LazyVerticalGrid(GridCells.Adaptive(128.dp),Modifier.fillMaxSize().padding(padding),contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trash_notice))
                Text(stringResource(R.string.trash_retained),style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.trash_count,state.stickers.size))
                if(state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(state.busy) TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
                if(state.error) Text(stringResource(R.string.trash_error),color = MaterialTheme.colorScheme.error)
                if(state.repaired) Text(stringResource(R.string.trash_repaired))
                TextButton(enabled = !state.busy,onClick = { repair.launch(arrayOf("image/*","audio/wav","audio/x-wav")) }) { Text(stringResource(R.string.trash_repair)) }
                state.result?.let {
                    if(it.failed.isNotEmpty()) Text(stringResource(R.string.trash_restore_error),color = MaterialTheme.colorScheme.error)
                    if(it.changed.isNotEmpty()) Text(pluralStringResource(R.plurals.trash_result_count,it.changed.size,it.changed.size))
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !state.busy, onClick = { selected = state.stickers.map { it.id } }) { Text(stringResource(R.string.sync_select_all)) }
                    TextButton(enabled = !state.busy, onClick = { selected = emptyList() }) { Text(stringResource(R.string.sync_select_none)) }
                    TextButton(enabled = !state.busy, onClick = vm::review) { Text(stringResource(R.string.retry)) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Button(enabled = !state.busy && ids.isNotEmpty(),onClick = { vm.restore(ids); selected = emptyList() }) { Text(stringResource(R.string.trash_restore)) }
                    TextButton(enabled = !state.busy && ids.isNotEmpty(),onClick = { confirmation = ids.toList() }) { Text(stringResource(R.string.trash_delete_forever)) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !state.busy && state.stickers.isNotEmpty(),onClick = { vm.restore(state.stickers.map { it.id }.toSet()) }) { Text(stringResource(R.string.trash_restore_all)) }
                    TextButton(enabled = !state.busy && state.stickers.isNotEmpty(),onClick = { confirmation = state.stickers.map { it.id } }) { Text(stringResource(R.string.trash_empty_action)) }
                }
                if(state.stickers.isEmpty() && !state.loading) Text(stringResource(R.string.trash_empty))
            }
        }
        items(state.stickers,key = { it.id }) { sticker ->
            Column {
                StickerTile(sticker,libraryVm,sticker.id in ids,onClick = { if(!state.busy) {
                        if(ids.isEmpty()) detail = sticker.id
                        else selected = if(sticker.id in selected) selected - sticker.id else selected + sticker.id
                    } },
                    onLongClick = { if(!state.busy) selected = if(sticker.id in selected) selected - sticker.id else selected + sticker.id })
                val days = TrashPolicy.remainingDays(requireNotNull(sticker.deletedAt),now)
                Text(if(days == 0) stringResource(R.string.trash_expired) else pluralStringResource(R.plurals.trash_days_count,days,days))
            }
        }
    }
    state.stickers.firstOrNull { it.id == detail }?.let { sticker ->
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(sticker.name) },
            text = { Text(stringResource(R.string.trash_notice)) },
            confirmButton = { TextButton(enabled = !state.busy,onClick = { vm.restore(setOf(sticker.id)); detail = null }) { Text(stringResource(R.string.trash_restore)) } },
            dismissButton = { TextButton(enabled = !state.busy,onClick = { confirmation = listOf(sticker.id); detail = null }) { Text(stringResource(R.string.trash_delete_forever)) } })
    }
    if(confirmation.isNotEmpty()) AlertDialog(onDismissRequest = { confirmation = emptyList() },
        title = { Text(stringResource(R.string.trash_delete_forever)) },
        text = { Text(stringResource(R.string.trash_delete_notice)) },
        confirmButton = { TextButton(enabled = !state.busy,onClick = { vm.delete(confirmation.toSet()); confirmation = emptyList(); selected = emptyList() }) { Text(stringResource(R.string.trash_delete_forever)) } },
        dismissButton = { TextButton(onClick = { confirmation = emptyList() }) { Text(stringResource(R.string.cancel)) } })
}
