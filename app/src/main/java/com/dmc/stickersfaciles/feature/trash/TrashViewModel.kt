package com.dmc.stickersfaciles.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.core.library.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class TrashUiState(val stickers: List<Sticker> = emptyList(), val loading: Boolean = true, val busy: Boolean = false,
    val error: Boolean = false, val result: TrashResult? = null, val repaired: Boolean = false)
class TrashViewModel(val repository: LibraryRepository) : ViewModel() {
    private val mutable = MutableStateFlow(TrashUiState())
    val state = mutable.asStateFlow()
    private var work: Job? = null
    private var observation: Job? = null
    init { observe() }
    private fun observe() {
        observation?.cancel()
        observation = viewModelScope.launch {
            repository.trash.catch { mutable.update { it.copy(error = true,loading = false) } }
                .collect { rows -> mutable.update { it.copy(stickers = rows,loading = false) } }
        }
    }
    private fun run(block: suspend () -> TrashResult) {
        if(work?.isActive == true) return
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true,error = false,result = null,repaired = false) }
            try { val result = block(); mutable.update { it.copy(result = result) } }
            catch(e: CancellationException) { throw e }
            catch(_: Exception) { mutable.update { it.copy(error = true) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun restore(ids: Set<String>) = run { repository.restoreTrash(ids) }
    fun delete(ids: Set<String>) = run { repository.deleteTrash(ids) }
    fun repair(uri: String) = run {
        val repaired = repository.repairTrashMedia(uri)
        mutable.update { it.copy(repaired = repaired,error = !repaired) }
        TrashResult()
    }
    fun cancel() { work?.cancel() }
    fun review() = run {
        val result = repository.maintainTrash()
        observe() // A failed database flow has completed; retry must subscribe again.
        result
    }
}
