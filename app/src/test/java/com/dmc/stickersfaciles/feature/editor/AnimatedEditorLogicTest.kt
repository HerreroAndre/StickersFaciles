package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** Persistence tests use opaque bytes; actual Android encoding is in the instrumented suite. */
class AnimatedEditorLogicTest {
    private fun project()=EditorProject(UUID.randomUUID().toString(),"Animación","a".repeat(64),640,480,"video/mp4",1,2,0,
        EditRecipe(width=640,height=480),AnimatedEdit.initial(90_000_000,true))
    private fun rejected(block:()->Unit) { try { block();fail() } catch (_:IllegalArgumentException) {} }
    @Test fun initialLongSourceKeepsFullDurationAndSelectsLocalBudget() {
        val a=project().animation!!
        assertEquals(90_000_000,a.durationUs);assertEquals(30_000_000,a.selection.endUs)
        assertTrue(a.localCompatible);assertFalse(a.whatsappCompatible);assertTrue(a.audioOmitted)
    }
    @Test fun fittedAnimationCoordinatesPreserveAspectAndInvertThroughPadding() {
        val r=EditRecipe(width=512,height=512,border=.04f)
        val left=EditGeometry.map(EditPoint(0f,.5f),r,1000,100,fit=true)
        val top=EditGeometry.map(EditPoint(.5f,0f),r,1000,100,fit=true)
        assertTrue(top.y>.4f);assertTrue(left.x<.1f)
        val point=EditPoint(.2f,.8f)
        val mapped=EditGeometry.map(point,r,1000,100,fit=true)
        val back=EditGeometry.map(mapped,r,1000,100,true,true)
        assertEquals(point.x,back.x,.00001f);assertEquals(point.y,back.y,.00001f)
    }
    @Test fun initialShortSourceIsNotPaddedWithFakeFrames() {
        assertEquals(400_000,AnimatedEdit.initial(400_000).selection.endUs)
    }
    @Test fun speedChangesResultWithoutChangingSourceOrSelection() {
        val a=project().animation!!.copy(selection=AnimationSelection(20_000_000,40_000_000,2000))
        assertEquals(10_000,a.resultMs);assertTrue(a.whatsappCompatible);assertEquals(90_000_000,a.durationUs)
    }
    @Test fun slowSelectionCanRemainEditableWhileNotReadyToSave() {
        val a=project().animation!!.copy(selection=AnimationSelection(0,30_000_000,500))
        a.validate();assertEquals(60_000,a.resultMs);assertFalse(a.localCompatible)
    }
    @Test fun temporalBoundariesRejectEmptyOutsideAndInvalidSpeed() {
        rejected { AnimatedEdit(100,AnimationSelection(1,1)).validate() }
        rejected { AnimatedEdit(100,AnimationSelection(0,101)).validate() }
        rejected { AnimatedEdit(100,AnimationSelection(0,100,0)).validate() }
        rejected { AnimatedEdit(100,AnimationSelection(-1,100)).validate() }
        rejected { AnimatedEdit(Long.MAX_VALUE,AnimationSelection(Long.MAX_VALUE,Long.MAX_VALUE)).validate() }
    }
    @Test fun animationRejectsStaticMasksAndExcessiveResolution() {
        rejected { project().copy(recipe=EditRecipe(width=1025,height=500)).validate() }
        rejected { project().copy(recipe=EditRecipe(strokes=listOf(MaskStroke(false,.1f,0f,listOf(EditPoint(.5f,.5f)))))).validate() }
    }
    @Test fun v3RoundTripPreservesEveryTemporalAndLayerProperty() {
        val p=project().copy(recipe=EditRecipe(width=512,height=384,flipX=true,border=.04f,
            layers=listOf(EditLayer(UUID.randomUUID().toString(),LayerKind.TEXT,"¡Hola! 👩‍👩‍👧‍👦",bold=true,font=2,alignment=0,angle=15f))),
            animation=AnimatedEdit(90_000_000,AnimationSelection(50_000_000,60_000_000,750,1),true))
        val bytes=DraftCodec.encode(p)
        assertEquals(3,bytes[7].toInt());assertEquals(p,DraftCodec.decode(bytes))
    }
    @Test fun staticV1StaysV1AndReadable() {
        val p=project().copy(mime="image/png",animation=null)
        val bytes=DraftCodec.encode(p);assertEquals(1,bytes[7].toInt());assertEquals(p,DraftCodec.decode(bytes))
    }
    @Test fun staticMaskV2StaysV2AndReadable() {
        val p=project().copy(mime="image/png",animation=null,recipe=EditRecipe(mask=EditMaskRef("b".repeat(64),1,1)))
        val bytes=DraftCodec.encode(p);assertEquals(2,bytes[7].toInt());assertEquals(p,DraftCodec.decode(bytes))
    }
    @Test fun v3RejectsCorruptChecksumTruncationAndUnknownVersion() {
        val bytes=DraftCodec.encode(project())
        rejected { DraftCodec.decode(bytes.copyOf(bytes.size-1)) }
        rejected { DraftCodec.decode(bytes.copyOf().also { it[20]=(it[20].toInt() xor 1).toByte() }) }
        rejected { DraftCodec.decode(bytes.copyOf().also { it[7]=4 }) }
        rejected { DraftCodec.decode(bytes+byteArrayOf(0)) }
    }
    @Test fun historyRestoresTemporalAndSpatialEditsTogether() {
        val p=project();val a=p.animation!!;val h=AnimatedHistory(p.recipe to a)
        val spatial=p.recipe.copy(angle=90f,flipY=true)
        h.commit(spatial to a.copy(selection=a.selection.copy(speedPermille=1500)))
        h.undo();assertEquals(p.recipe to a,h.current)
        h.redo();assertEquals(spatial,h.current.first);assertEquals(1500,h.current.second.selection.speedPermille)
    }
    @Test fun historyPreservesOtherToolsAcrossTrimAndRedoBranch() {
        val p=project();val a=p.animation!!;val r=p.recipe.copy(border=.03f)
        val h=AnimatedHistory(r to a)
        h.commit(r to a.copy(selection=a.selection.copy(startUs=1_000_000)))
        h.undo();h.commit(r.copy(flipX=true) to a)
        assertFalse(h.canRedo);assertEquals(.03f,h.current.first.border);assertTrue(h.current.first.flipX)
    }
    @Test fun historyHasFortyRecipesAndIgnoresNoOps() {
        val p=project();val h=AnimatedHistory(p.recipe to p.animation!!)
        h.commit(h.current);assertFalse(h.canUndo)
        repeat(60) { h.commit(h.current.first.copy(angle=(it+1).toFloat()) to h.current.second) }
        var n=0;while(h.canUndo) { h.undo();n++ };assertEquals(40,n)
    }
    @Test fun immutableOutputIdentityIncludesTemporalRecipe() {
        val p=project()
        assertEquals(p.outputId(),p.copy().outputId())
        assertNotEquals(p.outputId(),p.copy(animation=p.animation!!.copy(selection=p.animation.selection.copy(speedPermille=2000))).outputId())
    }
    @Test fun animationDraftRecoversFallbackWithoutChangingSource() {
        val root=Files.createTempDirectory("animated-draft").toFile()
        try {
            val files=DraftFiles(root);val p=project()
            val hash=files.create(p.id,ByteArrayInputStream(byteArrayOf(1,2,3)))
            val first=p.copy(originalHash=hash);files.save(first)
            files.save(first.copy(revision=1,animation=first.animation!!.copy(selection=AnimationSelection(5_000_000,10_000_000))))
            files.directory(p.id).resolve("state.bin").writeBytes(byteArrayOf(0))
            assertEquals(first to true,DraftFiles(root).load(p.id))
            assertTrue(files.list().single().animated)
            assertArrayEquals(byteArrayOf(1,2,3),files.original(p.id).readBytes())
        } finally { root.deleteRecursively() }
    }
    @Test fun cancelledAnimatedCopyHasNoVisibleDraft() {
        val root=Files.createTempDirectory("animated-copy").toFile()
        try {
            val f=DraftFiles(root);val id=UUID.randomUUID().toString()
            try { f.create(id,ByteArrayInputStream(ByteArray(100000))) { throw java.io.InterruptedIOException() };fail() }
            catch (_:java.io.InterruptedIOException) {}
            assertTrue(f.list().isEmpty());assertFalse(f.original(id).exists())
        } finally { root.deleteRecursively() }
    }
    private fun sticker(type:StickerType,animated:Boolean)=Sticker(UUID.randomUUID().toString(),"x",type,Asset("a","h","originals/h","image/webp",1,512,512,animated),false,1,1)
    @Test fun exportSelectionDistinguishesHomogeneousTypes() {
        val a=sticker(StickerType.ANIMATED,true);val s=sticker(StickerType.STATIC,false)
        assertEquals("ANIMATED",ExportProfile.kind(listOf(a,a.copy(id="b"))))
        assertEquals("STATIC",ExportProfile.kind(listOf(s)))
        assertNull(ExportProfile.kind(listOf(a,s)));assertNull(ExportProfile.kind(emptyList()))
    }
    @Test fun externalIdentityCannotReceiveOtherMediaType() {
        assertFalse(ExportProfile.member("STATIC",sticker(StickerType.ANIMATED,true)))
        assertFalse(ExportProfile.member("ANIMATED",sticker(StickerType.STATIC,false)))
        assertFalse(ExportProfile.member("ANIMATED",sticker(StickerType.ANIMATED,false)))
        assertFalse(ExportProfile.member("SOUND",sticker(StickerType.SOUND,false)))
    }
    @Test fun splitAnimationPreservesAllMembersAndMinimums() {
        for(size in listOf(31,32,33,60,61,62,303)) {
            val members=(0 until size).toList();val split=ExportProfile.split(members)
            assertEquals(members,split.flatten());assertTrue(split.all { it.size in 3..30 })
        }
    }
}
