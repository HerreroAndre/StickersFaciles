package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Estados sintéticos de UI: compilados, sin acreditar reproducción/codec ni muestras de producción. */
class EditorMediaUiTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private fun sound()=SoundEdit.initial("b".repeat(64),100,AudioTrackInfo(0,"audio/raw",48000,1,2_000_000,0,null))
    private fun project(animated:Boolean=false,audio:Boolean=false)=EditorProject(
        "00000000-0000-0000-0000-000000000001","Prueba","a".repeat(64),64,64,
        if(animated) "image/webp" else "image/png",1,1,0,EditRecipe(width=64,height=64),
        if(animated) AnimatedEdit(8_000_000,AnimationSelection(1_000_000,4_000_000)) else null,
        if(audio) sound() else null)
    private fun text(id:Int)=compose.activity.getString(id)
    @Test fun fourContentKindsHaveAtMostOneMainTransport() {
        val state=mutableStateOf(EditorUiState(project=project()))
        compose.setContent { StickersFacilesTheme(dynamicColor=false) {
            EditorStudio(state.value,null,PaddingValues(),{}, {})
        } }
        compose.onAllNodesWithTag("editor_main_playback").assertCountEquals(0)
        listOf(project(true),project(audio=true),project(true,true)).forEach { p ->
            compose.runOnIdle { state.value=EditorUiState(project=p) }
            compose.onAllNodesWithTag("editor_main_playback").assertCountEquals(1)
        }
    }
    @Test fun timelineExpandsAndCollapsesWithoutChangingPublishedPositionOrRecipe() {
        val p=project(true)
        val state=EditorUiState(project=p,positionUs=2_000_000)
        compose.setContent { StickersFacilesTheme(dynamicColor=false) { EditorStudio(state,null,PaddingValues(),{}, {}) } }
        compose.onNodeWithTag("editor_animation_range").assertDoesNotExist()
        compose.onNodeWithTag("editor_timeline_toggle").performClick()
        compose.onNodeWithTag("editor_animation_range").assertExists()
        compose.onAllNodesWithTag("editor_main_playback").assertCountEquals(1)
        compose.onNodeWithTag("editor_timeline_toggle").performClick()
        compose.onNodeWithTag("editor_animation_range").assertDoesNotExist()
        compose.runOnIdle { assertEquals(2_000_000,state.positionUs);assertEquals(1_000_000,p.animation!!.selection.startUs);assertEquals(0,p.revision) }
    }
    @Test fun candidatePlaybackDoesNotTurnMainButtonIntoPause() {
        val p=project(true,true)
        var starts=0
        compose.setContent { StickersFacilesTheme(dynamicColor=false) {
            EditorPlaybackControls(p,EditorUiState(playing=true,playbackTarget=EditorPlaybackTarget.CANDIDATE),
                true,false,{starts++},{},{},{})
        } }
        compose.onNodeWithTag("editor_main_play").assertContentDescriptionEquals(text(R.string.media_play)).performClick()
        compose.runOnIdle { assertEquals(1,starts) }
        compose.onNodeWithTag("editor_main_seek").assertIsNotEnabled()
    }
    @Test fun preparingMainPlaybackOffersCancellationWithoutFakePosition() {
        compose.setContent { StickersFacilesTheme(dynamicColor=false) {
            EditorPlaybackControls(project(audio=true),EditorUiState(playbackPreparing=true),true,false,{},{},{},{})
        } }
        compose.onNodeWithTag("editor_main_play").assertContentDescriptionEquals(text(R.string.media_preparing))
        compose.onNodeWithTag("editor_main_seek").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.media_preparing_state)).assertExists()
    }
    @Test fun foldingSoundKeepsExplicitApplyAndCancelVisible() {
        compose.setContent { StickersFacilesTheme(dynamicColor=false) {
            EditorStudio(EditorUiState(project=project(),soundTool=SoundToolState(candidate=sound())),null,PaddingValues(),{}, {})
        } }
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.onNodeWithTag("editor_sound_apply").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("editor_sound_cancel").assertIsDisplayed()
    }
    @Test fun recordingCannotHideStopOrStartMainPlayback() {
        compose.setContent { StickersFacilesTheme(dynamicColor=false) {
            EditorStudio(EditorUiState(project=project(audio=true),soundTool=SoundToolState(recording=true,busy=true,recordedUs=1_000_000)),
                null,PaddingValues(),{}, {})
        } }
        compose.onNodeWithTag("editor_panel_toggle").assertIsNotEnabled()
        compose.onNodeWithTag("editor_record_stop").assertIsDisplayed()
        compose.onNodeWithTag("editor_main_play").assertIsNotEnabled()
        compose.onNodeWithTag("editor_sound_cancel").assertIsDisplayed()
    }
    @Test fun animationRangeRestoresUncommittedEndpointsAsFloats() {
        val restore=StateRestorationTester(compose)
        restore.setContent { StickersFacilesTheme(dynamicColor=false) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                AnimatedTimeline(project(true),EditorUiState(),null,8)
            }
        } }
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).onFirst().performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }
        restore.emulateSavedInstanceStateRestore()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).onFirst().performScrollTo().assert(
            SemanticsMatcher("uncommitted range endpoint retained") {
                kotlin.math.abs(it.config[SemanticsProperties.ProgressBarRangeInfo].current-1.5f)<.001f
            })
    }
    @Test fun waveformShowsCandidatePositionOnlyForTheCandidateOwner() {
        val state=mutableStateOf(EditorUiState())
        val result=AudioResult(File("fixture-not-played"),2_000_000,"b".repeat(64),listOf(0f,.25f,.5f,.25f),null)
        compose.setContent { StickersFacilesTheme(dynamicColor=false) { CandidateWaveform(sound(),result,state.value) } }
        compose.onNodeWithTag("editor_candidate_wave").assert(
            SemanticsMatcher("main position is not candidate cursor") { !it.config.contains(SemanticsProperties.StateDescription) })
        compose.runOnIdle { state.value=EditorUiState(soundPositionUs=500_000,playbackTarget=EditorPlaybackTarget.CANDIDATE) }
        compose.onNodeWithTag("editor_candidate_wave").assert(
            SemanticsMatcher("candidate cursor is described") { it.config.contains(SemanticsProperties.StateDescription) })
    }
}
