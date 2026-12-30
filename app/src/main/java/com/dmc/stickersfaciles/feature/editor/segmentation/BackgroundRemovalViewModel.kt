package com.dmc.stickersfaciles.feature.editor.segmentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.editor.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class BackgroundRemovalState(val running:Boolean=false,val ready:Boolean=false,
    val progress:BackgroundProgress?=null,val issue:BackgroundIssue?=null,val compare:Boolean=false)
class BackgroundRemovalViewModel(private val editor:EditorViewModel,private val processor:BackgroundProcessor):ViewModel() {
    private val mutable=MutableStateFlow(BackgroundRemovalState())
    val state=mutable.asStateFlow()
    val available get()=processor.available
    private val gate=SegmentationRequestGate()
    private var job:Job?=null
    private var source:EditorProject?=null
    private var recipe:EditRecipe?=null
    fun start() {
        cancel()
        val p=editor.state.value.project ?: return
        if(editor.state.value.busy) return
        editor.cancelSoundTool();editor.pause()
        source=p
        val token=gate.begin()
        fun current():Boolean {
            val now=editor.state.value.project
            return gate.accepts(token,p.id,p.revision,now?.id,now?.revision)
        }
        mutable.value=BackgroundRemovalState(running=true)
        job=viewModelScope.launch {
            try {
                val candidate=processor.process(p) { progress ->
                    if(current()) mutable.update { it.copy(progress=progress) }
                }
                ensureActive()
                if(!current()) throw BackgroundFailure(BackgroundIssue.STALE)
                if(!editor.showBackgroundPreview(p,candidate)) throw BackgroundFailure(BackgroundIssue.STALE)
                recipe=candidate;mutable.update { it.copy(running=false,ready=true) }
            } catch(e:CancellationException) { throw e }
              catch(e:BackgroundFailure) { if(gate.isCurrent(token)) mutable.value=BackgroundRemovalState(issue=e.issue) }
              catch(_:OutOfMemoryError) { if(gate.isCurrent(token)) mutable.value=BackgroundRemovalState(issue=BackgroundIssue.RESOURCES) }
              catch(_:LinkageError) { if(gate.isCurrent(token)) mutable.value=BackgroundRemovalState(issue=BackgroundIssue.UNAVAILABLE) }
              catch(_:Exception) { if(gate.isCurrent(token)) mutable.value=BackgroundRemovalState(issue=BackgroundIssue.INFERENCE) }
        }
    }
    fun compare(value:Boolean) {
        val p=source ?: return
        val r=recipe ?: return
        if(!editor.showBackgroundPreview(p,if(value) p.recipe.copy(mask=null,temporalMask=null,strokes=emptyList()) else r)) {
            mutable.value=BackgroundRemovalState(issue=BackgroundIssue.STALE);return
        }
        mutable.update { it.copy(compare=value) }
    }
    fun apply():Boolean {
        val p=source ?: return false
        val r=recipe ?: return false
        if(editor.acceptBackground(p,r)) { cancel();return true }
        mutable.value=BackgroundRemovalState(issue=BackgroundIssue.STALE);return false
    }
    fun cancel() {
        gate.cancel();job?.cancel();job=null;source=null;recipe=null
        editor.clearBackgroundPreview();mutable.value=BackgroundRemovalState()
    }
    override fun onCleared() { cancel() }
}
