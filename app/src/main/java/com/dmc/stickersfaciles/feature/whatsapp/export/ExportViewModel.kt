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
    val issue: ExportIssue? = null, val failedPosition: Int? = null, val prepared: List<String> = emptyList(), val cancelled: Boolean = false, val differences: Map<String, OriginDifference> = emptyMap(), val retirementReady: String? = null, val preparedCopy: String? = null)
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
            mutable.update { it.copy(busy = true, issue = null, failedPosition = null, prepared = emptyList(), cancelled = false, progress = ExportProgress()) }
            try {
                val ids = repository.prepare(request) { progress -> mutable.update { it.copy(progress = progress) } }
                saved["export.prepared"] = ids
                mutable.update { it.copy(prepared = ids) }
            } catch (e: CancellationException) { mutable.update { it.copy(cancelled = true) }; throw e }
            catch (e: ExportFailure) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,member=e.position,issue=e.issue));mutable.update { it.copy(issue = e.issue, failedPosition = e.position) } }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun cancel() { ExportDiagnostics.record(ExportDiagnostic(ExportStage.CANCEL));work?.cancel() }
    fun clear() { if (!state.value.busy) { saved.remove<List<String>>("export.prepared"); mutable.update { it.copy(prepared = emptyList(), issue = null, cancelled = false, progress = ExportProgress()) } } }
    fun clientVersion(client: ExportClient) = clients.version(client)
    fun soundClientStatus(client: ExportClient) = SoundClientCompatibility.status(clientVersion(client))
    fun available(client: ExportClient) = try { clients.available(client) } catch (_: Exception) { false }
    fun send(id: String, client: ExportClient, snapshotId: String? = null) {
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.ADD_REQUEST,client=client))
        if (state.value.busy) return
        if (saved.get<String>("export.pending.pack") != null) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,issue=ExportIssue.CONFLICT));mutable.update { it.copy(issue = ExportIssue.CONFLICT) }; return }
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, issue = null, failedPosition = null, progress = ExportProgress()) }
            try {
                val before = repository.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
                val requested = snapshotId ?: before.pack.publishedSnapshot ?: before.snapshot.id
                repository.publish(id, requested) { p -> mutable.update { it.copy(progress=p) } }
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.PUBLISHED,client=client))
                val loaded = repository.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
                val v = loaded.history.first { it.snapshot.id == requested }
                val b = ExportBundle(loaded.pack.copy(name = v.snapshot.name, publisher = v.snapshot.publisher), v.snapshot, v.stickers, loaded.observations)
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.CLIENT_CHECK,client=client))
                val known = clients.query(b.pack, client)
                if (known == OwnPackState.UNAVAILABLE) {
                    repository.observe(id, client, known, AttemptResult.LAUNCH_ERROR, true, clients.version(client), b.snapshot.version)
                    mutable.update { it.copy(issue=ExportIssue.CLIENT_UNAVAILABLE) }
                } else if (!clients.resolves(b.pack, client)) {
                    repository.observe(id, client, known, AttemptResult.INTENT_UNAVAILABLE, true, clients.version(client), b.snapshot.version)
                    mutable.update { it.copy(issue=ExportIssue.CLIENT_INTENT) }
                } else {
                    repository.observe(id, client, OwnPackState.UNKNOWN, AttemptResult.PENDING, true, clients.version(client), b.snapshot.version)
                    saved["export.pending.pack"] = id; saved["export.pending.client"] = client.name
                    saved["export.pending.version"] = b.snapshot.version
                    ExportDiagnostics.record(ExportDiagnostic(ExportStage.INTENT,animated=b.animated,sound=b.hasSound,selected=b.stickers.size,client=client))
                    launchChannel.send(ExportLaunch(id, client, clients.intent(b.pack, client)))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: ExportFailure) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,member=e.position,issue=e.issue));mutable.update { it.copy(issue = e.issue, failedPosition = e.position) } }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun intentLaunched(client:ExportClient) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.INTENT_LAUNCHED,client=client)) }
    fun returned(cancelled: Boolean, rejected: Boolean, launchError: Boolean = false, validationError:String?=null, returnCode:Int?=null) {
        val errorCategory=ExportClientErrorClassifier.classify(validationError)
        val id = saved.get<String>("export.pending.pack") ?: return
        val client = saved.get<String>("export.pending.client")?.let(ExportClient::valueOf) ?: return
        saved.remove<String>("export.pending.pack"); saved.remove<String>("export.pending.client")
        viewModelScope.launch {
            try {
                val b = repository.bundle(id) ?: return@launch
                val result = ExportResultPolicy.returned(cancelled,rejected,launchError)
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.RETURN,client=client,result=result,clientError=errorCategory,returnCode=returnCode))
                if(rejected) mutable.update { it.copy(issue=ExportIssue.CLIENT_REJECTED,failedPosition=null) }
                repository.observe(id, client, clients.query(b.pack, client), result, clientVersion = clients.version(client))
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
        }
    }
    fun prepareUpdate(id: String, expected: String, edit: ExportEdit) = action {
        repository.prepareUpdate(id, expected, edit) { p -> mutable.update { it.copy(progress = p) } }
        mutable.update { it.copy(prepared = listOf(id)) }
    }
    fun prepareWithoutSound(id: String, snapshot: String, name: String) = action {
        val prepared = repository.prepareWithoutSound(id, snapshot, SoundExportMode.WITHOUT_SOUND_CONFIRMED, name) { p -> mutable.update { it.copy(progress = p) } }
        saved["export.prepared"] = listOf(prepared)
        mutable.update { it.copy(prepared = listOf(prepared), preparedCopy = prepared) }
    }
    fun acknowledgeCopy() { mutable.update { it.copy(preparedCopy = null) } }
    fun restore(id: String, snapshot: String) = action {
        repository.restore(id, snapshot) { p -> mutable.update { it.copy(progress = p) } }
        mutable.update { it.copy(prepared = listOf(id)) }
    }
    fun publish(id: String, snapshot: String) {
        if (saved.get<String>("export.pending.pack") != null) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,issue=ExportIssue.CONFLICT));mutable.update { it.copy(issue = ExportIssue.CONFLICT) }; return }
        action { repository.publish(id, snapshot) { p -> mutable.update { it.copy(progress=p) } } }
    }
    fun revalidate(id: String) = action { repository.revalidate(id) }
    fun retire(id: String) {
        if (saved.get<String>("export.pending.pack") != null) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,issue=ExportIssue.CONFLICT));mutable.update { it.copy(issue = ExportIssue.CONFLICT) }; return }
        action {
            repository.retire(id)
            mutable.update { it.copy(retirementReady = null) }
        }
    }
    fun cancelRetirement() { mutable.update { it.copy(retirementReady = null) } }
    fun review(id: String, forRetirement: Boolean = false) = action {
        val b = repository.bundle(id) ?: return@action
        for (client in ExportClient.entries) {
            repository.observe(id, client, clients.query(b.pack, client), AttemptResult.QUERIED, clientVersion = clients.version(client))
        }
        val diff = repository.differences(id)
        mutable.update { it.copy(differences = it.differences + (id to diff), retirementReady = if (forRetirement) id else it.retirementReady) }
    }
    fun compareAll() = action {
        val differences = state.value.bundles.associate { it.pack.id to repository.differences(it.pack.id) }
        mutable.update { it.copy(differences = differences) }
    }
    private fun action(block: suspend () -> Unit) {
        if (state.value.busy) return
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, issue = null, progress = ExportProgress()) }
            try { block() }
            catch (e: CancellationException) { mutable.update { it.copy(cancelled = true) }; throw e }
            catch (e: ExportFailure) { ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,member=e.position,issue=e.issue));mutable.update { it.copy(issue = e.issue, failedPosition = e.position) } }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun refresh(id: String, client: ExportClient) {
        viewModelScope.launch {
            try {
                val b = repository.bundle(id) ?: return@launch
                repository.observe(id, client, clients.query(b.pack, client), AttemptResult.QUERIED, clientVersion = clients.version(client))
                if (saved.get<String>("export.pending.pack") == id && saved.get<String>("export.pending.client") == client.name) {
                    saved.remove<String>("export.pending.pack"); saved.remove<String>("export.pending.client")
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(issue = ExportIssue.STORAGE) } }
        }
    }
}
