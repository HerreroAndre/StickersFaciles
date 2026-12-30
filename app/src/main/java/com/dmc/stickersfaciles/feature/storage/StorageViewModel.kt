package com.dmc.stickersfaciles.feature.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.core.storage.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class StorageUiState(val report: StorageReport? = null, val busy: Boolean = false, val error: Boolean = false,
    val done: Int = 0, val total: Int = 0, val plan: CachePlan? = null,
    val cleaned: CacheResult? = null, val repaired: Boolean = false)
class StorageViewModel(private val repository: StorageRepository) : ViewModel() {
    private val mutable = MutableStateFlow(StorageUiState())
    val state = mutable.asStateFlow()
    private var work: Job? = null
    init { load(false) }
    private fun run(block: suspend () -> Unit) {
        if(work?.isActive == true) return
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true,error = false,done = 0,total = 0,repaired = false) }
            try { block() }
            catch(e: CancellationException) { throw e }
            catch(_: Exception) { mutable.update { it.copy(error = true) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    private suspend fun read(deep: Boolean) {
        val report = repository.read(deep) { done,total -> mutable.update { it.copy(done = done,total = total) } }
        currentCoroutineContext().ensureActive()
        mutable.update { it.copy(report = report) }
    }
    fun load(deep: Boolean) = run { read(deep) }
    fun plan() = run {
        val plan = repository.cachePlan()
        currentCoroutineContext().ensureActive()
        mutable.update { it.copy(plan = plan) }
    }
    fun dismissPlan() { mutable.update { it.copy(plan = null) } }
    fun clean(plan: CachePlan) = run {
        mutable.update { it.copy(plan = null,cleaned = CacheResult(complete = false)) }
        val result = repository.clean(plan) { partial -> mutable.update { it.copy(cleaned = partial.copy(complete = false)) } }
        currentCoroutineContext().ensureActive()
        mutable.update { it.copy(cleaned = result) }
        read(false)
    }
    fun repair(uri: String) = run {
        val repaired = repository.repair(uri)
        currentCoroutineContext().ensureActive()
        mutable.update { it.copy(repaired = repaired,error = !repaired) }
        read(false)
    }
    fun cancel() { work?.cancel();dismissPlan() }
}
