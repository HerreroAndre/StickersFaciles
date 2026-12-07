package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.core.library.LibraryRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class LabState(
    val version: Int = 0, val statuses: Map<LabClient, ClientStatus> = emptyMap(),
    val folders: Map<LabClient, FolderAccess> = emptyMap(), val reports: Map<LabClient, ScanReport> = emptyMap(),
    val exportResults: Map<LabClient, ExportResult> = emptyMap(), val busy: Boolean = false,
    val scanned: Int = 0, val error: Boolean = false, val cancelled: Boolean = false,
    val pendingExport: LabClient? = null
)
class LabViewModel(
    val packages: PocPackStore, private val clients: WhatsAppClientAccess,
    private val trees: TreeSourceAccess, private val scanner: TreeScanner,
    private val library: LibraryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LabState())
    val state = _state.asStateFlow()
    private var operation: Job? = null
    init { refresh() }
    private fun operate(block: suspend () -> Unit) {
        if (operation?.isActive == true) return
        operation = viewModelScope.launch {
            _state.update { it.copy(busy = true, error = false, cancelled = false) }
            try { block() }
            catch (e: CancellationException) { _state.update { it.copy(cancelled = true) }; throw e }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    fun refresh() = operate {
        val data = withContext(Dispatchers.IO) {
            Triple(packages.current(), LabClient.entries.associateWith(clients::query), LabClient.entries.associateWith { trees.access(it) })
        }
        _state.update { it.copy(version = data.first, statuses = data.second, folders = data.third) }
    }
    fun publish(version: Int) = operate {
        check(_state.value.pendingExport == null)
        withContext(Dispatchers.IO) { packages.prepareAndPublish(version) }
        _state.update { it.copy(version = version) }
    }
    fun query(client: LabClient) = operate {
        val status = withContext(Dispatchers.IO) { clients.query(client) }
        _state.update { it.copy(statuses = it.statuses + (client to status)) }
    }
    fun beginExport(client: LabClient, launch: (android.content.Intent) -> Unit) = operate {
        check(_state.value.version != 0 && _state.value.pendingExport == null)
        val status = withContext(Dispatchers.IO) { clients.query(client) }
        _state.update { it.copy(statuses = it.statuses + (client to status)) }
        when (status.state) {
            PackState.UNAVAILABLE -> Unit
            else -> {
                if (status.state == PackState.ADDED) _state.update { it.copy(exportResults = it.exportResults + (client to ExportResult.ALREADY_ADDED)) }
                _state.update { it.copy(pendingExport = client) }
                try { launch(clients.addIntent(client)) }
                catch (_: Exception) { _state.update { it.copy(pendingExport = null, exportResults = it.exportResults + (client to ExportResult.LAUNCH_FAILED)) } }
            }
        }
    }
    fun returned(resultCode: Int, rejected: Boolean) {
        val client = _state.value.pendingExport ?: return
        _state.update { it.copy(pendingExport = null, exportResults = it.exportResults + (client to exportResult(resultCode, rejected))) }
        query(client)
    }
    fun abandonPending() { _state.update { it.copy(pendingExport = null) }; refresh() }
    fun link(client: LabClient, uri: Uri, flags: Int) = operate {
        val folder = trees.link(client, uri, flags)
        _state.update { it.copy(folders = it.folders + (client to folder), reports = it.reports - client) }
    }
    fun unlink(client: LabClient) = operate {
        trees.unlink(client)
        _state.update { it.copy(folders = it.folders + (client to FolderAccess()), reports = it.reports - client) }
    }
    fun scan(client: LabClient) = operate {
        val folder = trees.access(client)
        _state.update { it.copy(folders = it.folders + (client to folder), scanned = 0) }
        check(folder.readable)
        val known = library.library.first().stickers.map { it.asset.hash }.toSet()
        val report = scanner.scan(Uri.parse(requireNotNull(folder.uri)), _state.value.reports[client]?.files.orEmpty(), known) { count ->
            _state.update { it.copy(scanned = count) }
        }
        _state.update { it.copy(reports = it.reports + (client to report)) }
    }
    fun cancel() { operation?.cancel() }
}
