package com.dmc.stickersfaciles.feature.whatsapp

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class SharedReview(
    val started: Boolean = false, val busy: Boolean = false, val files: List<SharedFile> = emptyList(),
    val selected: Set<Int> = emptySet(), val done: Int = 0, val total: Int = 0, val failed: Boolean = false,
    val summary: ImportSummary? = null, val draft: String? = null, val incoming: Boolean = false
)
class SharedImportViewModel(private val imports: SharedImports) : ViewModel() {
    private val mutable = MutableStateFlow(SharedReview())
    val state = mutable.asStateFlow()
    private var work: Job? = null
    private var pending: List<String>? = null
    fun offer(uris: List<String>) {
        if(!state.value.started) receive(uris)
        else if(uris.isNotEmpty()) { pending = uris; mutable.update { it.copy(incoming = true) } }
    }
    fun reviewIncoming() {
        if(state.value.busy) return
        val next = pending ?: return
        pending = null
        mutable.update { it.copy(busy = true, done = 0, total = 0) }
        work = viewModelScope.launch {
            withContext(Dispatchers.IO) { imports.dispose() }
            mutable.value = SharedReview()
            receive(next)
        }
    }
    fun receive(uris: List<String>) {
        if (state.value.started) return
        mutable.value = SharedReview(started = true, busy = uris.isNotEmpty(), failed = uris.isEmpty(), total = uris.size)
        if (uris.isEmpty()) return
        work = viewModelScope.launch {
            try {
                val files = imports.receive(uris) { done -> mutable.update { it.copy(done = done) } }
                mutable.update { it.copy(files = files, selected = files.filter { f -> f.kind != SharedKind.INVALID }.map { f -> f.index }.toSet()) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(failed = true) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun select(index: Int) {
        if (state.value.busy || state.value.files.none { it.index == index && it.kind != SharedKind.INVALID }) return
        mutable.update { it.copy(selected = if (index in it.selected) it.selected - index else it.selected + index, summary = null) }
    }
    suspend fun preview(file: SharedFile): Bitmap? = imports.preview(file)
    fun save() {
        val selected = state.value.files.filter { it.index in state.value.selected }
        if (state.value.busy || selected.isEmpty() || selected.any { it.kind != SharedKind.IMAGE }) return
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, failed = false, done = 0, total = selected.size) }
            var summary = ImportSummary(total = selected.size)
            try {
                for ((index,file) in selected.withIndex()) {
                    ensureActive()
                    summary = try {
                        val result = imports.import(file)
                        if(result.trashedIds.isNotEmpty()) summary.copy(failures = summary.failures + 1)
                        else summary.copy(imported = summary.imported + if(result.created) 1 else 0, duplicates = summary.duplicates + if(result.created) 0 else 1)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { summary.copy(failures = summary.failures + 1) }
                    summary = summary.copy(done = index + 1)
                    mutable.update { it.copy(done = index + 1, summary = summary) }
                }
            } finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun edit(visualUri: String? = null) {
        val selected = state.value.files.filter { it.index in state.value.selected }
        val kinds = selected.map { it.kind }
        if (state.value.busy || !(sharedPair(kinds) || selected.size == 1 && (kinds.single() != SharedKind.AUDIO || visualUri != null))) return
        val visual = selected.singleOrNull { it.kind == SharedKind.IMAGE || it.kind == SharedKind.VIDEO }
        val audio = selected.singleOrNull { it.kind == SharedKind.AUDIO }
        work = viewModelScope.launch {
            mutable.update { it.copy(busy = true, failed = false, done = 0, total = 0, summary = null) }
            try {
                val id = imports.editor(visual, visualUri, audio)
                ensureActive()
                mutable.update { it.copy(draft = id) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutable.update { it.copy(failed = true) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun cancel() { work?.cancel() }
    override fun onCleared() {
        work?.cancel()
        // Runs only after the operation has released its own streams.
        CoroutineScope(Dispatchers.IO).launch { work?.join(); imports.dispose() }
    }
}
