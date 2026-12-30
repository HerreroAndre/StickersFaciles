package com.dmc.stickersfaciles.feature.editor.segmentation

import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import kotlinx.coroutines.*

/** Generates immutable resources only; applying a candidate remains the editor's responsibility. */
class BackgroundProcessor(private val drafts:DraftFiles,private val animations:AnimationEngine,private val cpu:U2NetCpu) {
    val available get()=cpu.available
    suspend fun process(project:EditorProject,progress:(BackgroundProgress)->Unit):EditRecipe {
        withContext(Dispatchers.IO) { drafts.verify(project) }
        val animation=project.animation
        if(animation==null) {
            progress(BackgroundProgress(0,1))
            val result=cpu.segment(drafts.original(project.id))
            currentCoroutineContext().ensureActive()
            val ref=withContext(Dispatchers.IO) { drafts.saveMask(project.id,result.mask) }
            progress(BackgroundProgress(1,1))
            return project.recipe.copy(mask=ref,temporalMask=null,strokes=emptyList())
        }
        val info=animations.inspect(drafts.original(project.id))
        if(info.durationUs!=animation.durationUs || info.mime!=project.mime) throw BackgroundFailure(BackgroundIssue.STALE)
        val frames=TemporalMasks.selected(info,animation.selection)
        if(drafts.directory(project.id).usableSpace<BackgroundLimits.MAX_MASK_BYTES*2) throw BackgroundFailure(BackgroundIssue.STORAGE)
        progress(BackgroundProgress(0,frames.size))
        // Fresh inference per source frame; no mask propagation or blend across moving subjects/scene cuts.
        return cpu.withSession { session ->
            val masks=mutableListOf<TimedMask>()
            openFrameReader(drafts.original(project.id),info,320).use { reader ->
                frames.forEachIndexed { index,frame ->
                    currentCoroutineContext().ensureActive()
                    val bitmap=reader.frame(frame.index,frame.timestampUs)
                    val mask=try { session.infer(bitmap) } finally { bitmap.recycle() }
                    currentCoroutineContext().ensureActive()
                    val ref=withContext(Dispatchers.IO) { drafts.saveMask(project.id,mask) }
                    masks+=TimedMask(frame.index,frame.timestampUs,frame.timestampUs+frame.durationUs,ref)
                    progress(BackgroundProgress(index+1,frames.size))
                }
            }
            currentCoroutineContext().ensureActive()
            val ref=withContext(Dispatchers.IO) { drafts.saveTemporal(project.id,TemporalMasks(project.originalHash,masks)) }
            project.recipe.copy(mask=null,temporalMask=ref,strokes=emptyList())
        }
    }
}
