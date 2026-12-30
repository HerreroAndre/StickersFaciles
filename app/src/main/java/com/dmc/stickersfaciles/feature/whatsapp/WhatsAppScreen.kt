package com.dmc.stickersfaciles.feature.whatsapp

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.ScreenContent
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.launch

@Composable
fun WhatsAppScreen(
    padding: PaddingValues, vm: IntegrationViewModel? = null, onReview: (String?) -> Unit = {},
    onManualImport: () -> Unit = {},
    exportVm: com.dmc.stickersfaciles.feature.whatsapp.export.ExportViewModel? = null,
    onExport: () -> Unit = {}, onManage: () -> Unit = {}, libraryVm: LibraryViewModel? = null
) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: IntegrationUiState(loading = false)
    val importing = libraryVm?.progress?.collectAsStateWithLifecycle()?.value
    val pickerScope = rememberCoroutineScope()
    val imagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm?.search() }
    var manualRetry by rememberSaveable { mutableStateOf(listOf<String>()) }
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    var fileRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var lastFiles by rememberSaveable { mutableStateOf(listOf<String>()) }
    var unlink by rememberSaveable { mutableStateOf<String?>(null) }
    var help by rememberSaveable { mutableStateOf<String?>(null) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val client = requested?.let(SourceClient::valueOf)
        requested = null
        if (client != null) vm?.pickerResult(client, result.resultCode == Activity.RESULT_OK,
            result.data?.data?.toString(), result.data?.flags ?: 0)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val client = fileRequest?.let(SourceClient::valueOf)
        fileRequest = null
        val selected = if (result.resultCode == Activity.RESULT_OK) selectedSourceFiles(result.data) else emptyList()
        if (client != null) vm?.manualResult(client, result.resultCode == Activity.RESULT_OK, selected.isNotEmpty(), result.data?.flags ?: 0)
        if (selected.isNotEmpty()) { lastFiles = selected; libraryVm?.import(selected) }
    }
    val pickerAvailable = requested == null && fileRequest == null && importing?.running != true && !state.busy
    fun openTree(client: SourceClient, guided: Boolean = true) {
        manualRetry = manualRetry - client.name
        requested = client.name
        vm?.pickerOpened(client)
        try { tree.launch(sourceTreeIntent(if (guided) state.links[client]?.initialUri else null)) }
        catch (_: Exception) { requested = null; vm?.pickerFailed(client) }
    }
    fun openFiles(client: SourceClient) {
        if (libraryVm == null) { onManualImport(); return }
        manualRetry = (manualRetry + client.name).distinct()
        fileRequest = client.name
        pickerScope.launch {
            try {
                val initial = vm?.manualInitialUri(client)
                vm?.pickerOpened(client)
                files.launch(sourceFilesIntent(initial))
            } catch (e: kotlinx.coroutines.CancellationException) { fileRequest = null; throw e }
            catch (_: Exception) { fileRequest = null; vm?.pickerFailed(client) }
        }
    }
    ScreenContent(padding) {
        Text(stringResource(R.string.link_intro))
        Button(enabled = pickerAvailable && vm != null, onClick = { vm?.search() }) { Text(stringResource(R.string.source_search)) }
        Text(stringResource(R.string.source_share_help))
        Text(stringResource(R.string.source_file_budget), style = MaterialTheme.typography.bodySmall)
        IntegrationFeedback(state, vm)
        SourceClient.entries.forEach { client ->
            val source = state.data.sources.firstOrNull { it.client == client }
            val link = state.links[client] ?: ClientLinkState()
            val scan = source?.let { state.scans[it.id] } ?: ScanState.IDLE
            val locating = link.stage in setOf(LinkStage.LOCATING, LinkStage.CHECKING, LinkStage.URI_VALIDATED,
                LinkStage.ROOT_READ, LinkStage.FOLDER_VALIDATED, LinkStage.ENUMERATING, LinkStage.TEMPORARY, LinkStage.PERSISTED)
            val candidates = state.data.candidates.filter { it.sourceId == source?.id }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(clientLabel(client)), style = MaterialTheme.typography.titleLarge)
                    state.installed[client]?.let { Text(stringResource(if(it) R.string.source_client_available else R.string.source_client_absent)) }
                    if (link.indexed != IndexedResult.NOT_CHECKED) {
                        Text(stringResource(when(link.indexed) {
                            IndexedResult.PERMISSION_REQUIRED -> R.string.source_index_permission
                            IndexedResult.PARTIAL -> R.string.source_index_partial
                            IndexedResult.EMPTY_OR_UNINDEXED -> R.string.source_index_empty
                            else -> R.string.source_index_unavailable
                        }))
                        if (link.indexed == IndexedResult.PERMISSION_REQUIRED || link.indexed == IndexedResult.PARTIAL)
                            TextButton(enabled = pickerAvailable, onClick = { imagePermission.launch(com.dmc.stickersfaciles.feature.whatsapp.data.imagePermissions()) }) { Text(stringResource(R.string.source_index_allow)) }
                        TextButton(enabled = pickerAvailable, onClick = { openTree(client) }) { Text(stringResource(R.string.link_grant)) }
                    }
                    val status = when {
                        scan == ScanState.RUNNING -> R.string.link_scanning
                        scan == ScanState.QUEUED -> R.string.link_queued
                        link.stage == LinkStage.ERROR -> linkIssueLabel(link.issue)
                        link.stage == LinkStage.CANCELLED -> R.string.link_cancelled
                        locating -> if (link.stage == LinkStage.LOCATING) R.string.link_locating else R.string.link_checking
                        link.stage == LinkStage.NEEDS_AUTHORIZATION || link.stage == LinkStage.SELECTOR_OPEN -> R.string.link_waiting
                        source != null -> accessLabel(source.access)
                        else -> R.string.link_not_linked
                    }
                    Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (locating || scan == ScanState.RUNNING) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (locating) TextButton(onClick = { vm?.cancelLink(client) }) { Text(stringResource(R.string.cancel)) }
                    if (source == null || link.stage == LinkStage.ERROR || link.stage == LinkStage.CANCELLED) {
                        Button(enabled = pickerAvailable && !locating && vm != null, onClick = {
                            if (client.name in manualRetry) openFiles(client)
                            else if (link.stage == LinkStage.ERROR || link.stage == LinkStage.CANCELLED) vm?.retryLink(client)
                            else vm?.connect(client)
                        }) {
                            Text(stringResource(if (source == null && link.stage != LinkStage.ERROR && link.stage != LinkStage.CANCELLED) {
                                if (client == SourceClient.CONSUMER) R.string.link_consumer else R.string.link_business
                            } else R.string.retry))
                        }
                    }
                    if (link.stage == LinkStage.ERROR || source?.access in listOf(AccessState.REVOKED, AccessState.ERROR)) {
                        TextButton(enabled = pickerAvailable && !locating, onClick = { vm?.authorize(client) }) {
                            Text(stringResource(R.string.link_grant))
                        }
                    }
                    if (scan == ScanState.FAILED || scan == ScanState.INTERRUPTED) {
                        Text(stringResource(if (scan == ScanState.FAILED) R.string.link_scan_failed else R.string.link_interrupted))
                    }
                    if (source != null) {
                        if (IndexedSources.client(source.uri) != null && !source.persisted) {
                            Text(stringResource(R.string.source_index_partial))
                            TextButton(enabled = pickerAvailable, onClick = { imagePermission.launch(com.dmc.stickersfaciles.feature.whatsapp.data.imagePermissions()) }) { Text(stringResource(R.string.source_index_allow)) }
                        }
                        Text(stringResource(R.string.sync_pending, candidates.count { it.state == CandidateState.PENDING }))
                        Text(stringResource(R.string.sync_last, source.lastComplete?.let {
                            java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))
                        } ?: stringResource(R.string.sync_never)))
                        if (source.checkpoint != null) Text(stringResource(R.string.sync_partial))
                        if (source.lastComplete != null && scan == ScanState.IDLE && candidates.none { it.state == CandidateState.PENDING }) {
                            Text(stringResource(if (IndexedSources.client(source.uri) != null && candidates.isEmpty())
                                R.string.source_index_empty else if (candidates.isEmpty() || candidates.all { it.state == CandidateState.UNSUPPORTED })
                                R.string.link_no_compatible else R.string.link_no_new))
                        }
                        OutlinedButton(onClick = { onReview(source.id) }) { Text(stringResource(R.string.link_review)) }
                        TextButton(enabled = pickerAvailable && !locating, onClick = { vm?.scan(source.id) }) {
                            Text(stringResource(if (scan in listOf(ScanState.FAILED, ScanState.INTERRUPTED)) R.string.retry else R.string.sync_scan))
                        }
                        if (scan == ScanState.RUNNING || scan == ScanState.QUEUED) {
                            TextButton(onClick = { vm?.stopScan(source.id) }) { Text(stringResource(R.string.sync_stop_scan)) }
                        }
                        SyncToggle(stringResource(R.string.sync_auto), source.automatic,
                            pickerAvailable && !locating && (source.persisted || source.automatic)) { vm?.automatic(source.id, it) }
                        TextButton(enabled = pickerAvailable && !locating, onClick = { unlink = source.id }) { Text(stringResource(R.string.sync_unlink)) }
                    }
                    TextButton(enabled = pickerAvailable && !locating, onClick = { openFiles(client) }) { Text(stringResource(R.string.link_import_files)) }
                    TextButton(onClick = { help = if (help == client.name) null else client.name }) { Text(stringResource(R.string.link_help)) }
                    if (help == client.name) {
                        Text(stringResource(R.string.link_help_text))
                        TextButton(enabled = pickerAvailable && !locating, onClick = { openTree(client, false) }) { Text(stringResource(R.string.link_choose_folder)) }
                        TextButton(enabled = pickerAvailable && !locating, onClick = { vm?.anotherLocation(client) }) { Text(stringResource(R.string.link_other_location)) }
                    }
                }
            }
        }
        if (lastFiles.isNotEmpty() && importing != null && importing.total > 0) {
            Text(stringResource(R.string.import_summary, importing.completed, importing.total, importing.imported, importing.duplicates, importing.errors.size))
            if (importing.errors.isNotEmpty()) {
                Text(stringResource(R.string.link_import_error))
                TextButton(enabled = !importing.running, onClick = {
                    val failed = importing.errors.mapNotNull { lastFiles.getOrNull(it - 1) }
                    lastFiles = failed; libraryVm?.import(failed)
                }) { Text(stringResource(R.string.retry)) }
            }
            if (importing.running) TextButton(onClick = { libraryVm?.cancelImport() }) { Text(stringResource(R.string.cancel)) }
            if (importing.cancelled) Text(stringResource(R.string.import_cancelled))
        }
        Text(stringResource(R.string.sync_delay))
        WhatsAppLabEntry()
        com.dmc.stickersfaciles.feature.whatsapp.export.OwnExports(exportVm, onExport, onManage)
    }
    val authorization = SourceClient.entries.firstOrNull { state.links[it]?.let { link -> link.stage == LinkStage.NEEDS_AUTHORIZATION && link.indexed == IndexedResult.NOT_CHECKED } == true }
    if (authorization != null && pickerAvailable) AlertDialog(
        onDismissRequest = { vm?.cancelLink(authorization) },
        title = { Text(stringResource(clientLabel(authorization))) },
        text = { Text(stringResource(R.string.link_explanation)) },
        confirmButton = { TextButton(onClick = { openTree(authorization) }) { Text(stringResource(R.string.link_continue)) } },
        dismissButton = { TextButton(onClick = { vm?.cancelLink(authorization) }) { Text(stringResource(R.string.cancel)) } }
    )
    if (unlink != null) AlertDialog(onDismissRequest = { unlink = null }, title = { Text(stringResource(R.string.sync_unlink)) },
        text = { Text(stringResource(R.string.sync_unlink_notice)) },
        confirmButton = { TextButton(onClick = { unlink?.let { vm?.unlink(it) }; unlink = null }) { Text(stringResource(R.string.sync_unlink)) } },
        dismissButton = { TextButton(onClick = { unlink = null }) { Text(stringResource(R.string.cancel)) } })
}
@Composable
fun IntegrationFeedback(state: IntegrationUiState, vm: IntegrationViewModel?) {
    if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.busy) {
        Text(stringResource(R.string.sync_busy))
        TextButton(onClick = { vm?.cancel() }) { Text(stringResource(R.string.cancel)) }
    }
    if (state.error) {
        Text(stringResource(R.string.sync_error), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { vm?.retry() }) { Text(stringResource(R.string.retry)) }
    }
    if (state.queued && state.scans.values.any { it == ScanState.QUEUED }) Text(stringResource(R.string.link_queued))
    if (state.cancelled) Text(stringResource(R.string.import_cancelled))
    if (state.progress.failures > 0) Text(stringResource(R.string.link_import_error))
}
fun linkIssueLabel(issue: LinkIssue?): Int = when (issue) {
    LinkIssue.CLIENT_MISSING -> R.string.link_client_missing
    LinkIssue.FOLDER_NOT_FOUND -> R.string.link_folder_missing
    LinkIssue.INVALID_RESULT -> R.string.link_invalid
    LinkIssue.DENIED -> R.string.link_denied
    LinkIssue.REVOKED -> R.string.sync_access_revoked
    LinkIssue.PICKER_UNAVAILABLE -> R.string.link_picker_unavailable
    else -> R.string.sync_access_error
}
fun clientLabel(client: SourceClient): Int = if (client == SourceClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business
fun accessLabel(access: AccessState): Int = when (access) {
    AccessState.READY -> R.string.link_linked
    AccessState.TEMPORARY -> R.string.sync_access_temporary
    AccessState.REVOKED -> R.string.sync_access_revoked
    AccessState.ERROR -> R.string.sync_access_error
    AccessState.UNKNOWN -> R.string.sync_access_unknown
}
