package com.dmc.stickersfaciles.feature.whatsapp

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.ScreenContent
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

@Composable
fun WhatsAppScreen(padding: PaddingValues, vm: IntegrationViewModel? = null, onReview: (String?) -> Unit = {}, onManualImport: () -> Unit = {}, exportVm: com.dmc.stickersfaciles.feature.whatsapp.export.ExportViewModel? = null, onExport: () -> Unit = {}, onManage: () -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: IntegrationUiState(loading = false)
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerError by rememberSaveable { mutableStateOf(false) }
    var unlink by rememberSaveable { mutableStateOf<String?>(null) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val client = requested?.let(SourceClient::valueOf)
        requested = null
        if (result.resultCode == Activity.RESULT_OK && client != null) {
            val uri = result.data?.data
            if (uri == null) pickerError = true else vm?.link(client, uri.toString(), result.data?.flags ?: 0)
        }
    }
    ScreenContent(padding) {
        WhatsAppLabEntry()
        Text(stringResource(R.string.sync_intro))
        IntegrationFeedback(state, vm)
        if (pickerError) Text(stringResource(R.string.sync_error))
        if (state.data.sources.isEmpty()) Text(stringResource(R.string.no_linked_folders))
        SourceClient.entries.forEach { client ->
            val source = state.data.sources.firstOrNull { it.client == client }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(clientLabel(client)), style = MaterialTheme.typography.titleLarge)
                    if (source != null) {
                        Text(stringResource(R.string.sync_folder, source.name))
                        Text(stringResource(accessLabel(source.access)))
                        Text(stringResource(R.string.sync_last, source.lastComplete?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: stringResource(R.string.sync_never)))
                        Text(stringResource(R.string.sync_pending, state.data.candidates.count { it.sourceId == source.id && it.state == CandidateState.PENDING }))
                        if (source.checkpoint != null) Text(stringResource(R.string.sync_partial))
                        SyncToggle(stringResource(R.string.sync_auto), source.automatic, !state.busy && vm != null && (source.persisted || source.automatic)) { vm?.automatic(source.id, it) }
                    }
                    OutlinedButton(enabled = !state.busy && requested == null && vm != null, onClick = {
                        requested = client.name; pickerError = false
                        try { tree.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)) }
                        catch (_: Exception) { requested = null; pickerError = true }
                    }) { Text(stringResource(R.string.sync_link)) }
                    if (source != null) {
                        TextButton(enabled = !state.busy, onClick = { vm?.scan(source.id) }) { Text(stringResource(R.string.sync_scan)) }
                        TextButton(enabled = !state.busy, onClick = { vm?.stopScan(source.id) }) { Text(stringResource(R.string.sync_stop_scan)) }
                        TextButton(onClick = { onReview(source.id) }) { Text(stringResource(R.string.sync_review)) }
                        TextButton(enabled = !state.busy, onClick = { unlink = source.id }) { Text(stringResource(R.string.sync_unlink)) }
                    }
                }
            }
        }
        Text(stringResource(R.string.sync_folder_help))
        OutlinedButton(onClick = onManualImport) { Text(stringResource(R.string.sync_manual)) }
        Text(stringResource(R.string.sync_delay))
        com.dmc.stickersfaciles.feature.whatsapp.export.OwnExports(exportVm, onExport, onManage)
    }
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
    if (state.queued) Text(stringResource(R.string.sync_queued))
    if (state.cancelled) Text(stringResource(R.string.import_cancelled))
}
fun clientLabel(client: SourceClient): Int = if (client == SourceClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business
fun accessLabel(access: AccessState): Int = when (access) {
    AccessState.READY -> R.string.sync_access_ready
    AccessState.TEMPORARY -> R.string.sync_access_temporary
    AccessState.REVOKED -> R.string.sync_access_revoked
    AccessState.ERROR -> R.string.sync_access_error
    AccessState.UNKNOWN -> R.string.sync_access_unknown
}
