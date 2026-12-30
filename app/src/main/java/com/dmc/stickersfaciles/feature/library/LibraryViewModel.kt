package com.dmc.stickersfaciles.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.core.library.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ImportProgress(val completed: Int = 0, val total: Int = 0, val imported: Int = 0, val duplicates: Int = 0, val errors: List<Int> = emptyList(), val running: Boolean = false, val cancelled: Boolean = false)
data class LibraryUiState(val library: Library = Library(), val loading: Boolean = true, val error: Boolean = false, val missingFiles: Int = 0)

class LibraryViewModel(val repository: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state = _state.asStateFlow()
    private val _progress = MutableStateFlow(ImportProgress())
    val progress = _progress.asStateFlow()
    private val undo = MutableStateFlow<TrashToken?>(null)
    val trashUndo = undo.asStateFlow()
    fun trash(ids: Set<String>) { viewModelScope.launch {
        try { undo.value = repository.moveToTrash(ids) }
        catch(e: CancellationException) { throw e }
        catch(_: Exception) { _state.update { it.copy(error = true) } }
    } }
    fun undoTrash(token: TrashToken) { viewModelScope.launch {
        try { val result = repository.restoreTrash(token.generations.keys,token); if(result.failed.isNotEmpty()) _state.update { it.copy(error = true) } }
        catch(e: CancellationException) { throw e }
        catch(_: Exception) { _state.update { it.copy(error = true) } }
    } }
    fun dismissUndo(token: TrashToken) { undo.compareAndSet(token,null) }
    private var observation: Job? = null
    private var importing: Job? = null
    init { retry() }
    fun retry() {
        observation?.cancel()
        observation = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = false) }
            try {
                val missing = repository.reconcile()
                _state.update { it.copy(missingFiles = missing) }
                repository.library.collect { library ->
                    _state.update { it.copy(library = library, loading = false, error = false) }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(loading = false, error = true) } }
        }
    }
    fun action(block: suspend LibraryRepository.() -> Unit) {
        viewModelScope.launch {
            try { repository.block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
        }
    }
    fun dismissError() { _state.update { it.copy(error = false) } }
    fun import(uris: List<String>) {
        if (importing?.isActive == true || uris.isEmpty()) return
        _progress.value = ImportProgress(total = uris.size, running = true)
        importing = viewModelScope.launch {
            try {
                uris.forEachIndexed { index, uri ->
                    ensureActive()
                    try {
                        val added = repository.import(uri)
                        _progress.update { it.copy(completed = index + 1, imported = it.imported + if (added) 1 else 0, duplicates = it.duplicates + if (added) 0 else 1) }
                    } catch (e: StickerInTrash) { _progress.update { it.copy(completed = index + 1) } }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { _progress.update { it.copy(completed = index + 1, errors = it.errors + (index + 1)) } }
                }
                val missing = repository.reconcile()
                _state.update { it.copy(missingFiles = missing) }
            } catch (e: CancellationException) {
                _progress.update { it.copy(cancelled = true) }
                throw e
            } catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _progress.update { it.copy(running = false) } }
        }
    }
    fun cancelImport() { importing?.cancel() }
    fun dismissProgress() { if (!_progress.value.running) _progress.value = ImportProgress() }
}
