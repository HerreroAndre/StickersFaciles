package com.dmc.stickersfaciles.feature.editor.experimental

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.editor.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class BackgroundExperimentState(val running: Boolean = false, val failed: Boolean = false,
    val preview: Bitmap? = null, val original: Bitmap? = null, val diagnostics: String = "")
class BackgroundExperimentViewModel(private val editor: EditorViewModel, private val engine: U2NetCpu) : ViewModel() {
    private val mutable = MutableStateFlow(BackgroundExperimentState())
    val state = mutable.asStateFlow()
    private val gate = SegmentationRequestGate()
    private var job: Job? = null
    private var source: EditorProject? = null
    private var candidate: EditMaskRef? = null
    fun start() {
        cancel()
        val p = editor.state.value.project ?: return
        if (editor.state.value.busy) return
        source = p
        val token = gate.begin()
        fun current(): Boolean {
            val now = editor.state.value.project
            return gate.accepts(token, p.id, p.revision, now?.id, now?.revision)
        }
        mutable.value = BackgroundExperimentState(running = true)
        job = viewModelScope.launch {
            try {
                val result = engine.segment(editor.originalForTool(p.id))
                ensureActive(); check(current())
                val (ref, preview) = editor.maskPreview(p, result.mask)
                val original = editor.originalPreview(p)
                ensureActive(); check(current())
                candidate = ref
                mutable.value = BackgroundExperimentState(preview = preview, original = original, diagnostics = result.diagnostics)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (gate.isCurrent(token)) { android.util.Log.e(U2NetCpu.TAG, "editor stage=preview_or_apply type=" + e.javaClass.simpleName); mutable.value = BackgroundExperimentState(failed = true) } }
            catch (e: OutOfMemoryError) { if (gate.isCurrent(token)) { android.util.Log.e(U2NetCpu.TAG, "editor stage=preview_or_apply type=" + e.javaClass.simpleName); mutable.value = BackgroundExperimentState(failed = true) } }
            catch (e: LinkageError) { if (gate.isCurrent(token)) { android.util.Log.e(U2NetCpu.TAG, "editor stage=preview_or_apply type=" + e.javaClass.simpleName); mutable.value = BackgroundExperimentState(failed = true) } }
        }
    }
    fun apply(): Boolean {
        val p = source ?: return false
        val ref = candidate ?: return false
        val accepted = editor.acceptMask(p.id, p.revision, ref)
        if (accepted) cancel() else mutable.value = BackgroundExperimentState(failed = true)
        return accepted
    }
    fun cancel() {
        gate.cancel(); job?.cancel(); job = null; source = null; candidate = null
        mutable.value = BackgroundExperimentState()
    }
    override fun onCleared() { cancel() }
}
