package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection
import com.dmc.stickersfaciles.feature.editor.audio.*
import org.junit.Assert.*
import org.junit.Test

class EditorMediaPresentationTest {
    private fun sound(duration:Long=2_000_000) = SoundEdit.initial("b".repeat(64),100,
        AudioTrackInfo(0,"audio/raw",48000,1,duration,0,null))
    private fun project(animated:Boolean=false,audio:Boolean=false) = EditorProject(
        "00000000-0000-0000-0000-000000000001","Prueba","a".repeat(64),64,64,
        if(animated) "image/webp" else "image/png",1,1,0,EditRecipe(width=64,height=64),
        if(animated) AnimatedEdit(8_000_000,AnimationSelection(1_000_000,4_000_000,1000,1)) else null,
        if(audio) sound() else null)
    private fun media(p:EditorProject,state:EditorUiState=EditorUiState())=editorMediaPresentation(p,state)
    @Test fun staticWithoutSoundDoesNotInventTemporalPlayback() {
        val m=media(project());assertFalse(m.temporal);assertEquals(0,m.durationUs);assertFalse(m.playing)
    }
    @Test fun silentAnimationUsesEffectiveSelectedDuration() {
        val m=media(project(true));assertTrue(m.temporal);assertEquals(3_000_000,m.durationUs)
    }
    @Test fun staticSoundUsesAudioDuration() { assertEquals(2_000_000,media(project(audio=true)).durationUs) }
    @Test fun jointDurationKeepsVisualTailWhenItIsLonger() { assertEquals(3_000_000,media(project(true,true)).durationUs) }
    @Test fun jointDurationKeepsSoundTailWhenItIsLonger() {
        assertEquals(5_000_000,media(project(true,true).copy(sound=sound(5_000_000))).durationUs)
    }
    @Test fun silentAnimationMapsSourcePositionAtCurrentSpeedForDisplayOnly() {
        val p=project(true).let { it.copy(animation=it.animation!!.copy(selection=it.animation.selection.copy(speedPermille=500))) }
        assertEquals(2_000_000L,media(p,EditorUiState(positionUs=2_000_000)).positionUs)
        assertEquals(500,p.animation!!.selection.speedPermille)
    }
    @Test fun positionBeforeSelectionIsShownAtBeginning() {
        assertEquals(0L,media(project(true),EditorUiState(positionUs=0)).positionUs)
    }
    @Test fun positionAfterSelectionIsClampedForDisplay() {
        assertEquals(3_000_000L,media(project(true),EditorUiState(positionUs=9_000_000)).positionUs)
    }
    @Test fun soundClockIsAuthorityForCombinedPreview() {
        assertEquals(900_000L,media(project(true,true),EditorUiState(positionUs=3_000_000,soundPositionUs=900_000)).positionUs)
    }
    @Test fun candidatePositionIsNotReportedAsStickerPosition() {
        val m=media(project(true,true),EditorUiState(playing=true,soundPositionUs=900_000,playbackTarget=EditorPlaybackTarget.CANDIDATE))
        assertNull(m.positionUs);assertFalse(m.playing)
    }
    @Test fun candidatePreparationDoesNotAppearAsMainPreparation() {
        assertFalse(media(project(true),EditorUiState(playbackPreparing=true,playbackTarget=EditorPlaybackTarget.CANDIDATE)).preparing)
        assertNull(candidateWaveMarkers(sound(),2_000_000,EditorUiState(playbackPreparing=true,playbackTarget=EditorPlaybackTarget.CANDIDATE)).playhead)
    }
    @Test fun mainPreparationIsARealIndependentState() {
        val m=media(project(audio=true),EditorUiState(playbackPreparing=true))
        assertTrue(m.preparing);assertFalse(m.playing);assertNull(m.positionUs)
    }
    @Test fun soundRepeatUsesExistingPreviewFlag() {
        assertTrue(media(project(audio=true),EditorUiState(soundRepeat=true)).repeat)
    }
    @Test fun silentAnimationRepeatUsesRecipeLoopValue() {
        assertFalse(media(project(true),EditorUiState(soundRepeat=true)).repeat)
        val p=project(true).let { it.copy(animation=it.animation!!.copy(selection=it.animation.selection.copy(loops=0))) }
        assertTrue(media(p).repeat)
    }
    @Test fun seekingEffectiveTimeUsesExistingVisualMapping() {
        val p=project(true).let { it.copy(animation=it.animation!!.copy(selection=it.animation.selection.copy(speedPermille=2000))) }
        assertEquals(2_000_000,editorVisualSeekUs(p,500_000))
    }
    @Test fun seekBeforeCycleStaysAtSelectedStart() { assertEquals(1_000_000,editorVisualSeekUs(project(true),-100)) }
    @Test fun seekPastCycleStaysInsideSelectedEnd() { assertEquals(3_999_999,editorVisualSeekUs(project(true),99_000_000)) }
    @Test fun staticVisualHasNoSourceTimeToSeek() { assertEquals(0,editorVisualSeekUs(project(audio=true),1_000_000)) }
    @Test fun processedWaveWithoutSilenceSpansItsResult() {
        val m=candidateWaveMarkers(sound(),2_000_000,EditorUiState())
        assertEquals(0f,m.from,0f);assertEquals(1f,m.to,0f);assertNull(m.playhead)
    }
    @Test fun leadingSilenceMarkersUseProcessedOutputRatherThanSourceCrop() {
        val s=sound().copy(selection=AudioSelection(0,2_000_000,offsetUs=500_000))
        val m=candidateWaveMarkers(s,2_500_000,EditorUiState())
        assertEquals(.2f,m.from,.0001f);assertEquals(1f,m.to,0f)
    }
    @Test fun trailingSilenceIsOutsideTheAudioContentMarker() {
        val s=sound().copy(selection=AudioSelection(0,2_000_000,tailUs=500_000))
        assertEquals(.8f,candidateWaveMarkers(s,2_500_000,EditorUiState()).to,.0001f)
    }
    @Test fun candidateWavePlayheadUsesOnlyCandidatePublishedClockAndClampsVisualTail() {
        val state=EditorUiState(soundPositionUs=3_000_000,playbackTarget=EditorPlaybackTarget.CANDIDATE)
        assertEquals(1f,candidateWaveMarkers(sound(),2_000_000,state).playhead!!,0f)
        assertNull(candidateWaveMarkers(sound(),2_000_000,state.copy(playbackTarget=EditorPlaybackTarget.STICKER)).playhead)
    }
    @Test fun provisionalSoundDoesNotChangeAppliedCycleDurationOrRecipe() {
        val p=project(audio=true)
        val state=EditorUiState(project=p,soundTool=SoundToolState(candidate=sound(7_000_000)))
        assertEquals(2_000_000,media(p,state).durationUs)
        assertEquals(2_000_000,p.sound!!.durationUs)
        assertEquals(0,p.revision)
    }
}
