package com.dmc.stickersfaciles.feature.storage

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.storage.*
import com.dmc.stickersfaciles.feature.library.*

@Composable
fun StorageScreen(padding: PaddingValues, vm: StorageViewModel, libraryVm: LibraryViewModel,
    onTrash: () -> Unit, onEdit: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val library by libraryVm.state.collectAsStateWithLifecycle()
    var largest by rememberSaveable { mutableStateOf(false) }
    var problems by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatFileSize(context,bytes)
    val repair = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) vm.repair(uri.toString())
    }
    LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.storage_scope),style = MaterialTheme.typography.bodySmall)
            if(state.busy) {
                if(state.total > 0) LinearProgressIndicator(progress = { (state.done.toFloat()/state.total).coerceIn(0f,1f) },modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
            }
            if(state.error) Text(stringResource(R.string.storage_error),color = MaterialTheme.colorScheme.error)
            if(state.repaired) Text(stringResource(R.string.storage_repaired))
            TextButton(enabled = !state.busy,onClick = { vm.load(false) }) { Text(stringResource(R.string.retry)) }
        }
        state.report?.let { report ->
            item {
                if(!report.usage.complete || !report.media.complete) Text(stringResource(R.string.storage_partial),color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.storage_total,size(report.usage.total)),style = MaterialTheme.typography.titleLarge)
                Text(report.available?.let { stringResource(R.string.storage_available,size(it)) } ?: stringResource(R.string.storage_unavailable))
                Text(stringResource(R.string.storage_shared),style = MaterialTheme.typography.bodySmall)
                for(kind in StorageCategory.entries) {
                    val label = when(kind) {
                        StorageCategory.LIBRARY -> R.string.storage_library
                        StorageCategory.DRAFTS -> R.string.storage_drafts
                        StorageCategory.EXPORTS -> R.string.storage_exports
                        StorageCategory.CACHE -> R.string.storage_cache
                        StorageCategory.RECOVERY -> R.string.storage_recovery
                        StorageCategory.OTHER -> R.string.storage_other
                    }
                    Text(stringResource(label,size(report.usage.bytes[kind] ?: 0)))
                }
                Text(stringResource(R.string.storage_logical,size(report.media.logicalBytes)))
                Text(stringResource(R.string.storage_pending,size(report.media.pendingBytes)))
                Text(stringResource(R.string.storage_trash_count,report.media.trashCount))
            }
        }
        item {
            Button(enabled = !state.busy,onClick = vm::plan) { Text(stringResource(R.string.storage_clean)) }
            Text(stringResource(R.string.storage_clean_scope),style = MaterialTheme.typography.bodySmall)
            state.cleaned?.let {
                Text(stringResource(R.string.storage_cleaned,size(it.deletedBytes)))
                if(!it.complete) Text(stringResource(R.string.storage_clean_partial))
            }
            TextButton(enabled = !state.busy,onClick = onTrash) { Text(stringResource(R.string.trash_title)) }
            TextButton(onClick = { largest = !largest }) { Text(stringResource(R.string.storage_largest)) }
            TextButton(onClick = { problems = !problems }) { Text(stringResource(R.string.storage_problems)) }
        }
        if(problems) {
            item {
                val report = state.report
                Text(stringResource(if(report?.deep == true && report.usage.complete && report.media.complete) R.string.storage_deep_done else if(report?.deep == true) R.string.storage_partial else R.string.storage_quick))
                val labels = listOf(MediaUse.IN_USE to R.string.storage_in_use,MediaUse.PENDING to R.string.storage_pending_count,
                    MediaUse.UNREFERENCED to R.string.storage_unreferenced,MediaUse.UNKNOWN to R.string.storage_unknown,
                    MediaUse.MISSING to R.string.storage_missing,MediaUse.DAMAGED to R.string.storage_damaged)
                for((kind,label) in labels) Text(stringResource(label,report?.media?.states?.get(kind) ?: 0))
                Text(stringResource(R.string.storage_export_problems,report?.exportProblems ?: 0))
                Text(stringResource(R.string.storage_unknown_originals,report?.unknownOriginals ?: 0))
                TextButton(enabled = !state.busy,onClick = { vm.load(true) }) { Text(stringResource(R.string.storage_deep)) }
                Text(stringResource(R.string.storage_repair_notice),style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !state.busy,onClick = { repair.launch(arrayOf("image/*","audio/*")) }) { Text(stringResource(R.string.storage_repair)) }
            }
            items(library.library.stickers.filter { it.id in state.report?.media?.problemIds.orEmpty() },key = { "problem-" + it.id }) { sticker ->
                TextButton(onClick = { selected = sticker.id }) { Text(sticker.name) }
            }
        }
        if(largest) {
            item {
                Text(stringResource(R.string.storage_largest_notice))
                if(state.report?.media?.largest.isNullOrEmpty()) Text(stringResource(R.string.storage_empty))
            }
            items(state.report?.media?.largest.orEmpty(),key = { it.id }) { sticker ->
                if(library.library.stickers.any { it.id == sticker.id }) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(140.dp)) {
                        StickerTile(sticker,libraryVm,false,{ selected = sticker.id },{ selected = sticker.id })
                    }
                    Text(stringResource(R.string.storage_size,size(stickerBytes(sticker))))
                }
            }
        }
    }
    library.library.stickers.firstOrNull { it.id == selected }?.let { sticker ->
        StickerDialog(sticker,library.library,libraryVm,onEdit = { onEdit(sticker.id) },onDismiss = { selected = null })
    }
    state.plan?.let { plan ->
        AlertDialog(onDismissRequest = vm::dismissPlan,title = { Text(stringResource(R.string.storage_clean)) },
            text = { Column {
                Text(stringResource(if(plan.entries.isEmpty()) R.string.storage_clean_empty else R.string.storage_clean_notice,size(plan.bytes)))
                if(!plan.complete) Text(stringResource(R.string.storage_partial))
            } },
            confirmButton = { TextButton(enabled = !state.busy && plan.entries.isNotEmpty(),onClick = { vm.clean(plan) }) { Text(stringResource(R.string.storage_clean)) } },
            dismissButton = { TextButton(onClick = vm::dismissPlan) { Text(stringResource(R.string.cancel)) } })
    }
}
