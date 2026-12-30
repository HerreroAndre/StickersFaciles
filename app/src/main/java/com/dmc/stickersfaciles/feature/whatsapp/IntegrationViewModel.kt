package com.dmc.stickersfaciles.feature.whatsapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class IntegrationUiState(
    val data: SyncSnapshot = SyncSnapshot(), val loading: Boolean = true, val busy: Boolean = false,
    val error: Boolean = false, val queued: Boolean = false, val cancelled: Boolean = false,
    val progress: ImportSummary = ImportSummary(),
    val links: Map<SourceClient, ClientLinkState> = emptyMap(),
    val scans: Map<String, ScanState> = emptyMap(),
    val installed: Map<SourceClient, Boolean?> = emptyMap()
)
class IntegrationViewModel(
    private val repository: SyncRepository,
    private val access: SourceLinkAccess? = null,
    private val notifyChanges: suspend () -> Unit = {}
) : ViewModel() {
    private val _state = MutableStateFlow(IntegrationUiState())
    val state = _state.asStateFlow()
    private var observation: Job? = null
    private var mutation: Job? = null
    private val linking = mutableMapOf<SourceClient, Job>()
    private val selectedRetry = mutableSetOf<SourceClient>()
    private var repeatAction: (() -> Unit)? = null
    init {
        observe()
        viewModelScope.launch { repository.scans.catch { emit(emptyMap()) }.collect { scans ->
            _state.update { it.copy(scans = scans) }
        } }
    }
    private fun observe() {
        observation?.cancel()
        observation = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = false) }
            repository.snapshot.catch { _state.update { it.copy(loading = false, error = true) } }
                .collect { data -> _state.update { it.copy(data = data, loading = false) } }
        }
    }
    fun retry() { val repeat = repeatAction; if (repeat == null) observe() else repeat() }
    private fun action(block: suspend () -> Unit) {
        if (mutation?.isActive == true) return
        repeatAction = { action(block) }
        mutation = viewModelScope.launch {
            _state.update { it.copy(busy = true, error = false, queued = false, cancelled = false) }
            try { block(); notifyChanges(); repeatAction = null }
            catch (e: CancellationException) { _state.update { it.copy(cancelled = true) }; throw e }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    private fun stage(client: SourceClient, stage: LinkStage, issue: LinkIssue? = null) {
        access?.diagnostic(client, stage)
        if(issue != null) access?.failure(client, issue)
        _state.update { state -> state.copy(links = state.links + (client to
            (state.links[client] ?: ClientLinkState()).let { it.copy(stage = stage, issue = issue,
                indexed = if(stage == LinkStage.LOCATING || stage == LinkStage.SCAN_QUEUED) IndexedResult.NOT_CHECKED else it.indexed) })) }
    }
    private fun linkAction(client: SourceClient, block: suspend () -> Unit) {
        if (linking[client]?.isActive == true) return
        linking[client] = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { stage(client, LinkStage.CANCELLED); throw e }
            catch (e: Exception) {
                val issue = when (e) {
                    is SourceAccessFailure -> e.issue
                    is SecurityException -> LinkIssue.DENIED
                    is IllegalArgumentException -> LinkIssue.INVALID_RESULT
                    is java.io.FileNotFoundException -> LinkIssue.FOLDER_NOT_FOUND
                    else -> LinkIssue.UNAVAILABLE
                }
                stage(client, LinkStage.ERROR, issue)
            }
        }
    }
    fun connect(client: SourceClient) = linkAction(client) {
        selectedRetry.remove(client)
        stage(client, LinkStage.LOCATING)
        val adapter = access ?: throw SourceAccessFailure(LinkIssue.UNAVAILABLE)
        val installed = adapter.installed(client)
        _state.update { it.copy(installed = it.installed + (client to installed)) }
        val previous = repository.snapshot.first().sources.firstOrNull { it.client == client }
        val result = adapter.locate(client, previous) { stage(client, it) }
        if (result.reusable != null) {
            repository.link(client, result.reusable, READ_FLAG)
            stage(client, LinkStage.SCAN_QUEUED)
        } else {
            _state.update { it.copy(links = it.links + (client to ClientLinkState(
                LinkStage.NEEDS_AUTHORIZATION, if (previous?.access == AccessState.REVOKED) LinkIssue.REVOKED else null,
                result.suggestions, indexed = result.indexed))) }
        }
    }
    fun search() { SourceClient.entries.forEach(::connect) }
    fun retryLink(client: SourceClient) {
        if (client in selectedRetry) authorize(client) else connect(client)
    }
    suspend fun manualInitialUri(client: SourceClient): String? =
        state.value.links[client]?.initialUri ?: access?.suggestions(client)?.firstOrNull()
    fun authorize(client: SourceClient) {
        _state.update { s -> s.copy(links = s.links + (client to (s.links[client] ?: ClientLinkState()).copy(indexed = IndexedResult.NOT_CHECKED))) }
        stage(client, LinkStage.NEEDS_AUTHORIZATION)
    }
    fun anotherLocation(client: SourceClient) {
        _state.update { s ->
            val old = s.links[client] ?: ClientLinkState()
            s.copy(links = s.links + (client to old.copy(stage = LinkStage.NEEDS_AUTHORIZATION,
                issue = null, indexed = IndexedResult.NOT_CHECKED, suggestionIndex = if (old.suggestions.isEmpty()) 0 else (old.suggestionIndex + 1) % old.suggestions.size)))
        }
    }
    fun pickerOpened(client: SourceClient) { stage(client, LinkStage.SELECTOR_OPEN) }
    fun pickerFailed(client: SourceClient) { stage(client, LinkStage.ERROR, LinkIssue.PICKER_UNAVAILABLE) }
    fun pickerResult(client: SourceClient, accepted: Boolean, uri: String?, flags: Int) {
        selectedRetry.add(client)
        stage(client, LinkStage.RESULT_RECEIVED)
        access?.diagnostic(client, LinkStage.FLAGS_RECEIVED, flags)
        if (!accepted) { stage(client, LinkStage.CANCELLED); return }
        if (uri.isNullOrBlank()) { stage(client, LinkStage.ERROR, LinkIssue.INVALID_RESULT); return }
        stage(client, LinkStage.URI_RECEIVED)
        if (flags and READ_FLAG == 0) { stage(client, LinkStage.ERROR, LinkIssue.DENIED); return }
        linkAction(client) {
            val selected = access?.selected(client, uri) { stage(client, it) } ?: uri
            repository.link(client, selected, flags)
            stage(client, LinkStage.SCAN_QUEUED)
        }
    }
    // Retained for callers of the previous API; validation remains in the repository.
    fun link(client: SourceClient, uri: String, flags: Int) = pickerResult(client, true, uri, flags)
    fun cancelLink(client: SourceClient) { linking[client]?.cancel(); stage(client, LinkStage.CANCELLED) }
    fun manualResult(client: SourceClient, accepted: Boolean, hasFiles: Boolean, flags: Int) {
        stage(client, LinkStage.RESULT_RECEIVED)
        access?.diagnostic(client, LinkStage.FLAGS_RECEIVED, flags)
        stage(client, when { !accepted -> LinkStage.CANCELLED; hasFiles -> LinkStage.URI_RECEIVED; else -> LinkStage.ERROR },
            if (accepted && !hasFiles) LinkIssue.INVALID_RESULT else null)
    }
    fun unlink(id: String) = action { repository.unlink(id) }
    fun automatic(id: String, enabled: Boolean) = action { repository.automatic(id, enabled) }
    fun options(options: SyncOptions) = action { repository.options(options) }
    fun scan(id: String) = action {
        repository.scan(id); _state.update { it.copy(queued = true) }
    }
    fun stopScan(id: String) = action { repository.stopScan(id) }
    fun ignore(ids: Set<String>) = action { repository.ignore(ids) }
    fun import(ids: Set<String>) = action {
        repository.importSelected(ids) { progress -> _state.update { it.copy(progress = progress) } }
    }
    fun permissionChanged() {
        viewModelScope.launch {
            try { notifyChanges() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
        }
    }
    fun cancel() { mutation?.cancel() }
    companion object { private const val READ_FLAG = 1 }
}
