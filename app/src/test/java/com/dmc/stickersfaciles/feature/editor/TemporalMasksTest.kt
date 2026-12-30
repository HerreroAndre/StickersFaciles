package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.editor.segmentation.U2NetMath
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** Synthetic masks test persistence/timing only, never model inference or quality. */
class TemporalMasksTest {
    private val first=EditMaskRef("b".repeat(64),2,2)
    private val second=EditMaskRef("c".repeat(64),2,2)
    private fun masks()=TemporalMasks("a".repeat(64),listOf(TimedMask(0,0,200_000,first),TimedMask(1,200_000,1_000_000,second)))
    private fun project()=EditorProject(UUID.randomUUID().toString(),"Original","a".repeat(64),64,64,"image/webp",1,1,0,
        EditRecipe(width=64,height=64),AnimatedEdit.initial(1_000_000))
    private fun ref()=TemporalMaskRef("d".repeat(64),0,1_000_000,2)
    private fun bad(block:()->Unit) { try { block();fail("must reject") } catch(_:IllegalArgumentException) {} catch(_:java.io.EOFException) {} }
    @Test fun variableDurationsChooseExactSourceFrame() {
        assertEquals(first,masks().at(0));assertEquals(first,masks().at(199_999))
        assertEquals(second,masks().at(200_000));assertEquals(second,masks().at(999_999))
    }
    @Test fun endExclusiveNeverReusesLastMask() { bad { masks().at(1_000_000) } }
    @Test fun negativeTimeNeverReusesFirstMask() { bad { masks().at(-1) } }
    @Test fun freshSceneCannotReceivePreviousMask() { assertNotEquals(masks().at(199_999),masks().at(200_000)) }
    @Test fun timeGapsRejected() { bad { masks().copy(frames=masks().frames.map { if(it.index==1) it.copy(startUs=300_000) else it }).validate() } }
    @Test fun overlappingTimesRejected() { bad { masks().copy(frames=masks().frames.map { if(it.index==1) it.copy(startUs=100_000) else it }).validate() } }
    @Test fun duplicateFrameIndexRejected() { bad { masks().copy(frames=masks().frames.map { it.copy(index=0) }).validate() } }
    @Test fun pathLikeSourceHashesRejected() { bad { masks().copy(sourceHash="../original").validate() } }
    @Test fun manifestRoundTripIsDeterministic() {
        val m=masks();assertEquals(m,TemporalMasks.decode(m.encode()));assertArrayEquals(m.encode(),TemporalMasks.decode(m.encode()).encode())
    }
    @Test fun truncatedManifestRejected() { val b=masks().encode();bad { TemporalMasks.decode(b.copyOf(b.size-1)) } }
    @Test fun trailingManifestBytesRejected() { bad { TemporalMasks.decode(masks().encode()+byteArrayOf(1)) } }
    @Test fun temporalReferenceCoverageIsExact() { assertTrue(ref().covers(200_000,500_000));assertFalse(ref().covers(0,1_000_001));assertFalse(ref().covers(-1,100)) }
    @Test fun tooManyMasksRejected() { bad { masks().copy(frames=List(121) { TimedMask(it,it.toLong(),it+1L,first) }).validate() } }
    @Test fun sourceBudgetNeverChangesSelectionOrFrameRate() {
        val frames=List(121) { SourceFrame(it,it*10_000L,10_000) }
        val info=AnimationInfo(AnimationKind.MP4,100,64,64,1_210_000,frames)
        val selection=AnimationSelection(0,1_210_000)
        try { TemporalMasks.selected(info,selection);fail() } catch(e:BackgroundFailure) { assertEquals(BackgroundIssue.BUDGET,e.issue) }
        assertEquals(121,frames.size);assertEquals(1_210_000L,selection.endUs)
    }
    @Test fun onlyIntersectingSourceFramesAreSelected() {
        val info=AnimationInfo(AnimationKind.GIF,100,64,64,1_000_000,listOf(SourceFrame(0,0,200_000),SourceFrame(1,200_000,800_000)))
        assertEquals(listOf(1),TemporalMasks.selected(info,AnimationSelection(300_000,700_000)).map { it.index })
    }
    @Test fun selectedBoundaryIncludesContainingFrame() {
        val info=AnimationInfo(AnimationKind.WEBP,100,64,64,1_000_000,listOf(SourceFrame(0,0,200_000),SourceFrame(1,200_000,800_000)))
        assertEquals(listOf(0,1),TemporalMasks.selected(info,AnimationSelection(100_000,300_000)).map { it.index })
    }
    @Test fun speedUsesSourceClockWithoutReindexingMasks() {
        val p=project().copy(animation=AnimatedEdit(1_000_000,AnimationSelection(0,1_000_000,2000)),recipe=project().recipe.copy(temporalMask=ref()))
        assertEquals(second,masks().at(SoundTimeline.visualUs(p,150_000)))
        assertEquals(500L,p.animation!!.resultMs)
    }
    @Test fun spatialChangesKeepMaskReferences() {
        val p=project().copy(recipe=project().recipe.copy(temporalMask=ref()))
        val changed=p.copy(recipe=p.recipe.copy(crop=EditCrop(.1f,.2f,.8f,.9f),angle=90f,flipX=true,width=128,height=128))
        changed.validate();assertEquals(p.recipe.temporalMask,changed.recipe.temporalMask)
    }
    @Test fun selectionOutsideCoverageIsInvalid() {
        val p=project().copy(recipe=project().recipe.copy(temporalMask=ref().copy(startUs=200_000)))
        bad { p.validate() }
    }
    @Test fun staticProjectCannotUseTemporalMasks() {
        bad { project().copy(animation=null,recipe=project().recipe.copy(temporalMask=ref())).validate() }
    }
    @Test fun fixedAndTemporalMasksCannotBeCombined() { bad { project().recipe.copy(mask=first,temporalMask=ref()).validate() } }
    @Test fun animatedManualTrackingIsNotPretended() { bad { project().copy(recipe=project().recipe.copy(strokes=listOf(MaskStroke(false,.1f,0f,listOf(EditPoint(.5f,.5f)))))).validate() } }
    @Test fun v5PreservesSoundAndVisualRecipe() {
        val sound=SoundEdit("e".repeat(64),4,AudioTrackInfo(0,"audio/raw",48000,1,500_000,0,null),AudioSelection(0,500_000))
        val p=project().copy(sound=sound,recipe=project().recipe.copy(temporalMask=ref(),angle=90f))
        val bytes=DraftCodec.encode(p)
        assertEquals(5,ByteBuffer.wrap(bytes).getInt(4));assertEquals(p,DraftCodec.decode(bytes))
    }
    @Test fun noTemporalMasksKeepLegacyVersions() {
        val p=project();assertEquals(3,ByteBuffer.wrap(DraftCodec.encode(p)).getInt(4))
        val still=p.copy(animation=null);assertEquals(1,ByteBuffer.wrap(DraftCodec.encode(still)).getInt(4))
        assertEquals(2,ByteBuffer.wrap(DraftCodec.encode(still.copy(recipe=still.recipe.copy(mask=first)))).getInt(4))
    }
    @Test fun corruptV5Rejected() { val bytes=DraftCodec.encode(project().copy(recipe=project().recipe.copy(temporalMask=ref())));bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();bad { DraftCodec.decode(bytes) } }
    @Test fun historyBackgroundChangePreservesAudioAndAnimation() {
        val s=SoundEdit("e".repeat(64),4,AudioTrackInfo(0,"audio/raw",48000,1,500_000,0,null),AudioSelection(0,500_000,offsetUs=100_000,gain=.5f))
        val p=project().copy(sound=s);val h=EditorHistory(EditorEdit(p.recipe,p.animation,s))
        h.commit(h.current.copy(visual=p.recipe.copy(temporalMask=ref())))
        h.undo();assertNull(h.current.visual.temporalMask);assertEquals(p.animation,h.current.animation)
        h.redo();assertEquals(ref(),h.current.visual.temporalMask);assertEquals(s,h.current.sound)
    }
    @Test fun reusableInputScratchIsNumericallyIdentical() {
        val pixels=IntArray(320*320) { if(it%2==0) -1 else 0xff803000.toInt() }
        val scratch=FloatArray(pixels.size*3)
        assertSame(scratch,U2NetMath.input(pixels,scratch));assertArrayEquals(U2NetMath.input(pixels),scratch,0f)
        pixels.fill(0xff000000.toInt())
        assertArrayEquals(U2NetMath.input(pixels),U2NetMath.input(pixels,scratch),0f)
    }
    private fun stored(block:(DraftFiles,EditorProject,TemporalMaskRef,File)->Unit) {
        val root=Files.createTempDirectory("temporal-test-").toFile()
        try {
            val d=DraftFiles(root);val p=project()
            val hash=d.create(p.id,byteArrayOf(1,2,3).inputStream())
            val a=d.saveMask(p.id,SoftMask(2,2,byteArrayOf(0,64,-128,-1)))
            val b=d.saveMask(p.id,SoftMask(2,2,byteArrayOf(-1,-128,64,0)))
            val r=d.saveTemporal(p.id,TemporalMasks(hash,listOf(TimedMask(0,0,200_000,a),TimedMask(1,200_000,1_000_000,b))))
            block(d,p.copy(originalHash=hash),r,root)
        } finally { root.deleteRecursively() }
    }
    @Test fun resourcesPublishBeforeRecipeAndSurviveReopen()=stored { d,p,r,_ ->
        val ready=p.copy(recipe=p.recipe.copy(temporalMask=r))
        d.save(ready);assertEquals(ready,d.load(p.id).first);d.verifyMasks(ready)
    }
    @Test fun missingTemporalResourceRejectsSave()=stored { d,p,r,_ -> d.temporalFile(p.id,r.hash).delete();bad { d.save(p.copy(recipe=p.recipe.copy(temporalMask=r))) } }
    @Test fun corruptMaskRecoversPreviousDraft()=stored { d,p,r,_ ->
        d.save(p);d.save(p.copy(recipe=p.recipe.copy(temporalMask=r)))
        val mask=d.readTemporal(p.id,r).frames.first().mask
        File(File(d.directory(p.id),"masks"),mask.hash+".bin").writeBytes(byteArrayOf(1))
        val loaded=d.load(p.id);assertTrue(loaded.second);assertNull(loaded.first.recipe.temporalMask)
    }
    @Test fun corruptManifestRecoversPreviousDraft()=stored { d,p,r,_ ->
        d.save(p);d.save(p.copy(recipe=p.recipe.copy(temporalMask=r)))
        d.temporalFile(p.id,r.hash).writeBytes(byteArrayOf(1))
        assertTrue(d.load(p.id).second)
    }
    @Test fun cancellingProvisionalResultLeavesAppliedStateAndOriginalIntact()=stored { d,p,_,_ ->
        d.save(p);val original=d.original(p.id).readBytes()
        assertNull(d.load(p.id).first.recipe.temporalMask);assertArrayEquals(original,d.original(p.id).readBytes())
    }
    @Test fun masksDeduplicateAndHistoryDoesNotCopyFiles()=stored { d,p,r,_ ->
        val old=d.readTemporal(p.id,r)
        assertEquals(r,d.saveTemporal(p.id,old))
        assertEquals(1,d.temporalFile(p.id,r.hash).parentFile!!.listFiles()!!.size)
        d.save(p.copy(recipe=p.recipe.copy(temporalMask=r)))
        d.save(p.copy(revision=1,recipe=p.recipe.copy(temporalMask=r,angle=90f)))
        assertEquals(2,File(d.directory(p.id),"masks").listFiles()!!.size)
    }
    @Test fun sourceHashMismatchIsRejected()=stored { d,p,r,_ ->
        val wrong=d.saveTemporal(p.id,d.readTemporal(p.id,r).copy(sourceHash="e".repeat(64)))
        bad { d.save(p.copy(recipe=p.recipe.copy(temporalMask=wrong))) }
    }
}
