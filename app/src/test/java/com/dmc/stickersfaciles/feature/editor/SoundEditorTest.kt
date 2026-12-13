package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

/** Opaque storage bytes test persistence, not Android codec support. */
class SoundEditorTest {
    private fun project(animated:Boolean=false)=EditorProject(UUID.randomUUID().toString(),"Local","a".repeat(64),64,64,
        if(animated) "video/mp4" else "image/png",1,1,0,EditRecipe(width=64,height=64),
        if(animated) AnimatedEdit(5_000_000,AnimationSelection(0,5_000_000)) else null)
    private fun sound(duration:Long=2_000_000,pts:Long=0)=SoundEdit.initial("b".repeat(64),4,AudioTrackInfo(0,"audio/raw",48000,1,duration,pts,null))
    private fun edit(p:EditorProject)=EditorEdit(p.recipe,p.animation,p.sound)
    private fun bad(block:()->Unit) { try { block();fail("must reject") } catch(_:IllegalArgumentException) {} }
    @Test fun soundIsIndependentOfStaticVisual() { val p=project().copy(sound=sound());p.validate();assertNull(p.animation);assertEquals("image/png",p.mime) }
    @Test fun soundIsIndependentOfAnimatedVisual() { val p=project(true).copy(sound=sound());p.validate();assertNotNull(p.animation);assertEquals("video/mp4",p.mime) }
    @Test fun localThirtySecondsDoesNotAdoptExternalLimit() { assertEquals(30_000_000,sound(120_000_000).durationUs) }
    @Test fun defaultVolumeIsOne() { assertEquals(1f,sound().selection.gain,0f) }
    @Test fun commonVideoPtsAddsRealLead() {
        val t=sound(5_000_000,1_000_000).track
        val s=SoundEdit.initial("b".repeat(64),4,t,true,0,200_000)
        assertEquals(800_000,s.selection.offsetUs);assertEquals(0,s.selection.startUs)
    }
    @Test fun commonVideoPtsCropsUsingVisualStart() {
        val s=SoundEdit.initial("b".repeat(64),4,sound(20_000_000,200_000).track,true,3_000_000,500_000)
        assertEquals(3_300_000,s.selection.startUs);assertEquals(0,s.selection.offsetUs)
    }
    @Test fun sourceStillHasFullDurationAfterInitialSelection() { val s=sound(60_000_000);assertEquals(60_000_000,s.track.durationUs);assertEquals(30_000_000,s.selection.endUs) }
    @Test fun invalidHashRejected() { bad { sound().copy(hash="../x").validate() } }
    @Test fun invalidTrackRejected() { bad { sound().copy(track=sound().track.copy(channels=99)).validate() } }
    @Test fun historyAddReplaceRemoveKeepsVisuals() {
        val p=project();val h=EditorHistory(edit(p))
        val visual=p.recipe.copy(angle=90f)
        h.commit(h.current.copy(visual=visual));h.commit(h.current.copy(sound=sound()))
        val first=h.current
        h.commit(h.current.copy(sound=sound().copy(selection=AudioSelection(0,1_000_000,gain=.5f))))
        h.commit(h.current.copy(sound=null))
        h.undo();assertEquals(.5f,h.current.sound!!.selection.gain,0f);assertEquals(visual,h.current.visual)
        h.undo();assertEquals(first,h.current);h.undo();assertNull(h.current.sound);assertEquals(visual,h.current.visual)
    }
    @Test fun cancellingProvisionalReplacementDoesNotCommit() {
        val h=EditorHistory(edit(project().copy(sound=sound())))
        val candidate=sound().copy(selection=AudioSelection(0,1_000_000))
        assertNotEquals(candidate,h.current.sound);assertFalse(h.canUndo)
    }
    @Test fun redoKeepsAnimationAndSound() {
        val h=EditorHistory(edit(project(true)));h.commit(h.current.copy(sound=sound()))
        val combined=h.current;h.undo();h.redo();assertEquals(combined,h.current)
    }
    @Test fun fortyStateBoundRemainsShared() {
        val h=EditorHistory(edit(project()))
        repeat(80) { h.commit(h.current.copy(sound=sound().copy(selection=AudioSelection(0,1_000_000,gain=it/80f)))) }
        var count=0;while(h.canUndo) { h.undo();count++ };assertEquals(40,count)
    }
    @Test fun visualTailLastFrameWhenAudioIsLonger() {
        val p=project(true).copy(sound=sound(8_000_000))
        assertEquals(8_000_000,SoundTimeline.durationUs(p));assertEquals(4_999_999,SoundTimeline.visualUs(p,7_000_000))
    }
    @Test fun visualContinuesWhenAudioIsShorter() { assertEquals(5_000_000,SoundTimeline.durationUs(project(true).copy(sound=sound()))) }
    @Test fun timelineUsesSpeedAndSourceCrop() {
        val p=project(true).let { it.copy(animation=it.animation!!.copy(selection=AnimationSelection(1_000_000,5_000_000,2000)),sound=sound()) }
        assertEquals(3_000_000,SoundTimeline.visualUs(p,1_000_000))
    }
    @Test fun staticTimelineUsesSoundDuration() { assertEquals(2_000_000,SoundTimeline.durationUs(project().copy(sound=sound()))) }
    @Test fun codecV4RoundTripsBothVisualKinds() { for(a in listOf(false,true)) { val p=project(a).copy(sound=sound());assertEquals(p,DraftCodec.decode(DraftCodec.encode(p))) } }
    @Test fun codecVersionsOneTwoThreeStillWritten() {
        val p=project()
        assertEquals(1,ByteBuffer.wrap(DraftCodec.encode(p)).getInt(4))
        assertEquals(2,ByteBuffer.wrap(DraftCodec.encode(p.copy(recipe=p.recipe.copy(mask=EditMaskRef("c".repeat(64),2,2))))).getInt(4))
        assertEquals(3,ByteBuffer.wrap(DraftCodec.encode(project(true))).getInt(4))
    }
    @Test fun removalReturnsToVisualCodecWithoutConversion() { val p=project(true).copy(sound=sound()).copy(sound=null);assertEquals(3,ByteBuffer.wrap(DraftCodec.encode(p)).getInt(4)) }
    @Test fun codecCorruptionRejected() { val b=DraftCodec.encode(project().copy(sound=sound()));b[20]=(b[20].toInt() xor 1).toByte();bad { DraftCodec.decode(b) } }
    @Test fun soundChangesOutputIdentity() { val p=project();assertNotEquals(p.outputId(),p.copy(sound=sound()).outputId()) }
    @Test fun soundFilterPreservesVisualKind() {
        val asset=Asset("a","a".repeat(64),"originals/a","image/webp",10,64,64,true)
        val s=Sticker("id","Nombre",StickerType.ANIMATED,asset,false,1,1,audio=asset.copy(id="audio",mime="audio/wav",animated=false))
        val library=Library(stickers=listOf(s,s.copy(id="silent",audio=null)))
        assertEquals(listOf("id"),LibraryFilter(type=StickerType.SOUND).apply(library).map { it.id })
        assertEquals(2,LibraryFilter(type=StickerType.ANIMATED).apply(library).size)
        assertEquals("ANIMATED",ExportProfile.kind(listOf(s)))
    }
    @Test fun contentFingerprintDetectsAudioAndRemoval() {
        val a=Asset("a","a","originals/a","image/png",1,1,1,false)
        val s=Sticker("s","s",StickerType.STATIC,a,false,1,1)
        assertEquals(a.hash,s.contentHash);assertNotEquals(s.contentHash,s.copy(audio=a.copy(hash="b")).contentHash)
    }
    @Test fun publicationGateAllowsPreviousVisualExports() { assertTrue(SoundExportAvailability.canPublish(false));SoundExportAvailability.requirePublication(false) }
    @Test fun publicationGateCannotBeEnabledByClientVersion() {
        assertFalse(SoundExportAvailability.enabled);assertFalse(SoundExportAvailability.canPublish(true))
        try { SoundExportAvailability.requirePublication(true);fail() } catch(e:ExportFailure) { assertEquals(ExportIssue.SOUND_PENDING,e.issue) }
    }
    @Test fun officialSoundRoutesAreStrict() {
        val base="/stickers_asset/sf_pack/s_"+"a".repeat(32)+"_001"
        ExportProfile.route(base+".opus");ExportProfile.route(base+".m4a")
        listOf(base+".wav",base+"/../audio.opus",base+"%2f.opus","/drafts/audio.opus").forEach { bad { ExportProfile.route(it) } }
    }
    private fun stored(block:(DraftFiles,EditorProject,File)->Unit) {
        val root=Files.createTempDirectory("sound-draft-").toFile()
        try {
            val drafts=DraftFiles(root);val p=project()
            val hash=drafts.create(p.id,byteArrayOf(1,2,3).inputStream())
            val input=File(root,"own-audio").apply { writeBytes(byteArrayOf(4,5,6,7)) }
            val sh=AudioEngine.hash(input);drafts.saveAudio(p.id,input,sh)
            block(drafts,p.copy(originalHash=hash,sound=sound().copy(hash=sh)),root)
        } finally { root.deleteRecursively() }
    }
    @Test fun draftSurvivesReopenWithImmutableSound()=stored { d,p,_ -> d.save(p);assertEquals(p,d.load(p.id).first);d.verifySound(p) }
    @Test fun missingCurrentSoundFallsBackToPreviousVisualDraft()=stored { d,p,_ ->
        d.save(p.copy(sound=null));d.save(p);d.audioFile(p.id,p.sound!!.hash).delete()
        val loaded=d.load(p.id);assertTrue(loaded.second);assertNull(loaded.first.sound)
    }
    @Test fun corruptCurrentStateRecoversSoundAndOriginal()=stored { d,p,_ ->
        d.save(p);d.save(p.copy(revision=1));File(d.directory(p.id),"state.bin").writeText("interrupted")
        val result=d.load(p.id);assertTrue(result.second);assertEquals(p,result.first);assertArrayEquals(byteArrayOf(1,2,3),d.original(p.id).readBytes())
    }
    @Test fun resourcesMustExistBeforeReferencing()=stored { d,p,_ ->
        d.audioFile(p.id,p.sound!!.hash).delete();bad { d.save(p) };assertFalse(File(d.directory(p.id),"state.bin").exists())
    }
    @Test fun sharedVideoSoundReusesPrivateVisualOriginal()=stored { d,p,_ ->
        val video=p.copy(mime="video/mp4",animation=AnimatedEdit.initial(5_000_000),
            sound=sound().copy(hash=p.originalHash,bytes=d.original(p.id).length(),fromVideo=true))
        d.save(video)
        assertEquals(d.original(p.id),d.soundFile(video,video.sound!!))
        assertEquals(video,d.load(video.id).first)
    }
    @Test fun copiedSourceCancellationCannotPublishPartialResource()=stored { d,p,root ->
        val input=File(root,"cancel-input").apply { writeBytes(ByteArray(70000) { 7 }) }
        val hash=AudioEngine.hash(input)
        try { d.saveAudio(p.id,input,hash) { throw java.util.concurrent.CancellationException("test") };fail() }
        catch(_:java.util.concurrent.CancellationException) {}
        assertFalse(d.audioFile(p.id,hash).exists())
        assertTrue(d.original(p.id).isFile)
    }
    @Test fun sameHashUsesSingleImmutableResourceAcrossRevisions()=stored { d,p,root ->
        val source=File(root,"own-audio")
        d.saveAudio(p.id,source,p.sound!!.hash);d.save(p);d.save(p.copy(revision=1))
        assertEquals(1,d.audioFile(p.id,p.sound.hash).parentFile!!.listFiles()!!.size)
    }
}
