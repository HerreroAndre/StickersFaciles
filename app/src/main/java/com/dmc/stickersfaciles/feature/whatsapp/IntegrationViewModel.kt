package com.dmc.stickersfaciles.feature.whatsapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class IntegrationUiState(val data: SyncSnapshot = SyncSnapshot(), val loading: Boolean = true, val busy: Boolean = false, val error: Boolean = false, val queued: Boolean = false, val cancelled: Boolean = false, val progress: ImportSummary = ImportSummary())
class IntegrationViewModel(
    private val repository: SyncRepository,
    private val notifyChanges: suspend () -> Unit = {}
) : ViewModel() {
    private val _state = MutableStateFlow(IntegrationUiState())
    val state = _state.asStateFlow()
    private var observation: Job? = null
    private var mutation: Job? = null
    init { retry() }
    fun retry() {
        observation?.cancel()
        observation = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = false) }
            repository.snapshot.catch { _state.update { it.copy(loading = false, error = true) } }
                .collect { data -> _state.update { it.copy(data = data, loading = false) } }
        }
    }
    private fun action(block: suspend () -> Unit) {
        if (mutation?.isActive == true) return
        mutation = viewModelScope.launch {
            _state.update { it.copy(busy = true, error = false, queued = false, cancelled = false) }
            try { block(); notifyChanges() }
            catch (e: CancellationException) { _state.update { it.copy(cancelled = true) }; throw e }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    fun link(client: SourceClient, uri: String, flags: Int) = action { repository.link(client, uri, flags) }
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
}
