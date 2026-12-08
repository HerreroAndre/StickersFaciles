package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabScreen(vm: LabViewModel, library: LibraryViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val importing by library.progress.collectAsStateWithLifecycle()
    var clientName by rememberSaveable { mutableStateOf(LabClient.CONSUMER.name) }
    var folderRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var pickerError by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun trace(client: LabClient, stage: com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage, flags: Int? = null) {
        com.dmc.stickersfaciles.feature.whatsapp.data.SourceDiagnostics.record(context, stage,
            com.dmc.stickersfaciles.feature.whatsapp.domain.SourceClient.valueOf(client.name), flags, experimental = true)
    }
    val client = LabClient.valueOf(clientName)
    val folder = state.folders[client] ?: FolderAccess()
    val report = state.reports[client] ?: ScanReport()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val rejected = runCatching { !it.data?.getStringExtra("validation_error").isNullOrBlank() }.getOrDefault(true)
        vm.returned(it.resultCode, rejected)
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val requested = folderRequest?.let(LabClient::valueOf)
        folderRequest = null
        if (requested != null) {
            trace(requested, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.RESULT_RECEIVED)
            trace(requested, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.FLAGS_RECEIVED, result.data?.flags ?: 0)
            trace(requested, when {
                result.resultCode != Activity.RESULT_OK -> com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.CANCELLED
                result.data?.data != null -> com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.URI_RECEIVED
                else -> com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.ERROR
            })
        }
        if (result.resultCode == Activity.RESULT_OK && requested != null) {
            val uri = result.data?.data
            if (uri == null) pickerError = true
            else { vm.link(requested, uri, result.data?.flags ?: 0); selected = emptyList() }
        }
    }
    val enabled = !state.busy && !importing.running && folderRequest == null && state.pendingExport == null
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.lab_title)) },
            navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.navigate_back)) } })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(stringResource(R.string.lab_warning))
                if (state.error || pickerError) Text(stringResource(R.string.lab_error), color = MaterialTheme.colorScheme.error)
                if (state.cancelled) Text(stringResource(R.string.lab_cancelled))
                if (state.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.lab_scan_progress, state.scanned))
                    TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
                }
            }
            item {
                Text(stringResource(R.string.lab_export_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.lab_pack_info, PocContract.ID, state.version))
                if (state.version > 0) Row {
                    PocContract.names(state.version).forEach { name ->
                        FixturePreview(vm, name, Modifier.weight(1f).height(110.dp))
                    }
                }
                Button(enabled = enabled && state.version == 0, onClick = { vm.publish(1) }) { Text(stringResource(R.string.lab_prepare)) }
                OutlinedButton(enabled = enabled && state.version == 1, onClick = { vm.publish(2) }) { Text(stringResource(R.string.lab_publish_two)) }
                Text(stringResource(R.string.lab_update_notice))
            }
            items(LabClient.entries, key = { "export_" + it.name }) { target ->
                val status = state.statuses[target] ?: ClientStatus()
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(clientLabel(target)), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.lab_client_version, status.version ?: stringResource(R.string.lab_unknown)))
                        Text(stringResource(stateLabel(status.state)))
                        if (status.queryError) Text(stringResource(R.string.lab_query_error))
                        Button(enabled = enabled && state.version > 0 && status.state != PackState.UNAVAILABLE,
                            onClick = { vm.beginExport(target, export::launch) }) { Text(stringResource(if (target == LabClient.CONSUMER) R.string.lab_add_consumer else R.string.lab_add_business)) }
                        TextButton(enabled = enabled, onClick = { vm.query(target) }) { Text(stringResource(R.string.lab_query)) }
                        state.exportResults[target]?.let { Text(stringResource(exportLabel(it))) }
                    }
                }
            }
            if (state.pendingExport != null) item {
                Text(stringResource(R.string.lab_pending_export))
                TextButton(onClick = vm::abandonPending) { Text(stringResource(R.string.lab_clear_pending)) }
            }
            item {
                Text(stringResource(R.string.lab_import_title), style = MaterialTheme.typography.headlineSmall)
                Row {
                    LabClient.entries.forEach { target ->
                        FilterChip(selected = client == target, enabled = enabled, onClick = { clientName = target.name; selected = emptyList() },
                            label = { Text(stringResource(clientLabel(target))) })
                    }
                }
                Text(stringResource(R.string.lab_folder, folder.name ?: stringResource(R.string.lab_no_folder)))
                Text(stringResource(when {
                    folder.uri == null -> R.string.lab_no_folder
                    !folder.readable -> R.string.lab_revoked
                    folder.persisted -> R.string.lab_persisted
                    else -> R.string.lab_temporary
                }))
                OutlinedButton(enabled = enabled, onClick = {
                    folderRequest = client.name
                    trace(client, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.SELECTOR_OPEN)
                    pickerError = false
                    try { tree.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)) }
                    catch (_: Exception) { folderRequest = null; pickerError = true }
                }) { Text(stringResource(R.string.lab_select_folder)) }
                Row {
                    TextButton(enabled = enabled, onClick = vm::refresh) { Text(stringResource(R.string.lab_check_access)) }
                    TextButton(enabled = enabled && folder.uri != null, onClick = { selected = emptyList(); vm.unlink(client) }) { Text(stringResource(R.string.lab_unlink)) }
                }
                Button(enabled = enabled && folder.uri != null, onClick = { selected = emptyList(); vm.scan(client) }) { Text(stringResource(R.string.lab_scan)) }
                Text(stringResource(R.string.lab_scan_limits))
                Text(stringResource(R.string.lab_scan_summary, report.files.size, report.count(ScanKind.COMPATIBLE), report.count(ScanKind.UNSUPPORTED),
                    report.count(ScanKind.INACCESSIBLE), report.count(ScanKind.DUPLICATE)))
                Text(stringResource(R.string.lab_scan_other, report.count(ScanKind.CHANGING), report.count(ScanKind.TOO_LARGE),
                    report.files.count { it.kind == ScanKind.COMPATIBLE && it.change in listOf(ScanChange.NEW, ScanChange.CHANGED) }))
                if (report.truncated) Text(stringResource(R.string.lab_truncated))
                Button(enabled = enabled && selected.isNotEmpty(), onClick = { library.import(selected); selected = emptyList() }) {
                    Text(stringResource(R.string.lab_import_selected, selected.size))
                }
                if (importing.total > 0) {
                    Text(stringResource(R.string.import_summary, importing.completed, importing.total, importing.imported, importing.duplicates, importing.errors.size))
                    if (importing.errors.isNotEmpty()) Text(stringResource(R.string.import_failed_positions, importing.errors.joinToString()))
                    if (importing.cancelled) Text(stringResource(R.string.import_cancelled))
                    if (importing.running) TextButton(onClick = library::cancelImport) { Text(stringResource(R.string.cancel)) }
                }
            }
            items(report.files, key = { it.uri }) { file ->
                Row {
                    Checkbox(file.uri in selected, enabled = enabled && file.kind == ScanKind.COMPATIBLE,
                        onCheckedChange = { selected = if (it) selected + file.uri else selected - file.uri })
                    Column(Modifier.weight(1f)) {
                        Text(file.name)
                        Text(stringResource(kindLabel(file.kind)), style = MaterialTheme.typography.labelMedium)
                        Text(stringResource(changeLabel(file.change)), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
@Composable
private fun FixturePreview(vm: LabViewModel, name: String, modifier: Modifier) {
    var bitmap by remember(name) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(name) { bitmap = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(vm.packages.file(name).path) } }
    bitmap?.let { Image(it.asImageBitmap(), stringResource(R.string.lab_fixture_preview), modifier) }
}
fun clientLabel(client: LabClient) = if (client == LabClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business
fun stateLabel(state: PackState) = when (state) {
    PackState.ADDED -> R.string.lab_added
    PackState.NOT_ADDED -> R.string.lab_not_added
    PackState.UNKNOWN -> R.string.lab_unknown
    PackState.UNAVAILABLE -> R.string.lab_unavailable
}
fun exportLabel(result: ExportResult) = when (result) {
    ExportResult.RETURNED_UNCONFIRMED -> R.string.lab_returned
    ExportResult.CANCELLED_OR_UNKNOWN -> R.string.lab_cancelled_export
    ExportResult.REJECTED -> R.string.lab_rejected
    ExportResult.LAUNCH_FAILED -> R.string.lab_launch_failed
    ExportResult.ALREADY_ADDED -> R.string.lab_already_added
}
fun kindLabel(kind: ScanKind) = when (kind) {
    ScanKind.COMPATIBLE -> R.string.lab_compatible
    ScanKind.DUPLICATE -> R.string.lab_duplicate
    ScanKind.UNSUPPORTED -> R.string.lab_unsupported
    ScanKind.INACCESSIBLE -> R.string.lab_inaccessible
    ScanKind.CHANGING -> R.string.lab_changing
    ScanKind.TOO_LARGE -> R.string.lab_too_large
}
fun changeLabel(change: ScanChange) = when (change) {
    ScanChange.NEW -> R.string.lab_new
    ScanChange.CHANGED -> R.string.lab_changed
    ScanChange.UNCHANGED -> R.string.lab_unchanged
    ScanChange.METADATA_ONLY -> R.string.lab_metadata_only
    ScanChange.RETRY -> R.string.lab_retry_scan
}
