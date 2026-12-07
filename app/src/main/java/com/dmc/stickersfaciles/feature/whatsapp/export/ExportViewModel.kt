package com.dmc.stickersfaciles.feature.whatsapp.export

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ExportUiState(val bundles: List<ExportBundle> = emptyList(), val busy: Boolean = false, val progress: ExportProgress = ExportProgress(),
    val issue: ExportIssue? = null, val failedPosition: Int? = null, val prepared: List<String> = emptyList(), val cancelled: Boolean = false)
data class ExportLaunch(val packId: String, val client: ExportClient, val intent: Intent)
class ExportViewModel(val repository: ExportRepository, private val clients: ExportClients, private val saved: SavedStateHandle) : ViewModel() {
    private val mutable = MutableStateFlow(ExportUiState(prepared = saved.get<List<String>>("export.prepared") ?: emptyList()))
    val state = mutable.asStateFlow()
    private val launchChannel = kotlinx.coroutines.channels.Channel<ExportLaunch>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val launches = launchChannel.receiveAsFlow()
    private var work: Job? = null
    private var catalog: Job? = null
    init { retryCatalog() }
    fun retryCatalog() {
        catalog?.cancel()
        catalog = viewModelScope.launch {
            mutable.update { it.copy(issue = null) }
            try {
                repository.initialize()
                repository.bundles.collect { bundles -> mutable.update { it.copy(bundles = bundles) } }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
        }
    }
    fun prepare(request: ExportRequest) {
        if (state.value.busy) return
        saved.remove<List<String>>("export.prepared")
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, issue = null, failedPosition = null, prepared = emptyList(), cancelled = false) }
            try {
                val ids = repository.prepare(request) { progress -> mutable.update { it.copy(progress = progress) } }
                saved["export.prepared"] = ids
                mutable.update { it.copy(prepared = ids) }
            } catch (e: CancellationException) { mutable.update { it.copy(cancelled = true) }; throw e }
            catch (e: ExportFailure) { mutable.update { it.copy(issue = e.issue, failedPosition = e.position) } }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun cancel() { work?.cancel() }
    fun clear() { if (!state.value.busy) { saved.remove<List<String>>("export.prepared"); mutable.update { it.copy(prepared = emptyList(), issue = null, cancelled = false, progress = ExportProgress()) } } }
    fun available(client: ExportClient) = try { clients.available(client) } catch (_: Exception) { false }
    fun send(id: String, client: ExportClient) {
        if (state.value.busy || saved.get<String>("export.pending.pack") != null) return
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, issue = null) }
            try {
                repository.publish(id)
                val b = state.value.bundles.firstOrNull { it.pack.id == id } ?: throw ExportFailure(ExportIssue.INTEGRITY)
                val known = clients.query(b.pack, client)
                if (known == OwnPackState.ADDED) {
                    repository.observe(id, client, known, AttemptResult.ALREADY_ADDED, true, clients.version(client))
                } else if (known == OwnPackState.UNAVAILABLE) {
                    repository.observe(id, client, known, AttemptResult.LAUNCH_ERROR, true, clients.version(client))
                } else if (!clients.resolves(b.pack, client)) {
                    repository.observe(id, client, known, AttemptResult.INTENT_UNAVAILABLE, true, clients.version(client))
                } else {
                    repository.observe(id, client, OwnPackState.UNKNOWN, AttemptResult.PENDING, true, clients.version(client))
                    saved["export.pending.pack"] = id; saved["export.pending.client"] = client.name
                    launchChannel.send(ExportLaunch(id, client, clients.intent(b.pack, client)))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: ExportFailure) { mutable.update { it.copy(issue = e.issue, failedPosition = e.position) } }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun returned(cancelled: Boolean, rejected: Boolean, launchError: Boolean = false) {
        val id = saved.get<String>("export.pending.pack") ?: return
        val client = saved.get<String>("export.pending.client")?.let(ExportClient::valueOf) ?: return
        saved.remove<String>("export.pending.pack"); saved.remove<String>("export.pending.client")
        viewModelScope.launch {
            try {
                val b = repository.bundle(id) ?: return@launch
                val result = when { launchError -> AttemptResult.LAUNCH_ERROR; rejected -> AttemptResult.REJECTED; cancelled -> AttemptResult.CANCELLED; else -> AttemptResult.RETURNED }
                repository.observe(id, client, clients.query(b.pack, client), result, clientVersion = clients.version(client))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
        }
    }
    fun refresh(id: String, client: ExportClient) {
        viewModelScope.launch {
            try {
                val b = repository.bundle(id) ?: return@launch
                repository.observe(id, client, clients.query(b.pack, client), AttemptResult.QUERIED, clientVersion = clients.version(client))
                if (saved.get<String>("export.pending.pack") == id) {
                    saved.remove<String>("export.pending.pack"); saved.remove<String>("export.pending.client")
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
        }
    }
}
