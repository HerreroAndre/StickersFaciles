package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Solo compilada: las pruebas físicas/TalkBack permanecen pendientes. */
class EditorStudioUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val layerId = "00000000-0000-0000-0000-000000000001"
    private fun project() = EditorProject("00000000-0000-0000-0000-000000000002",
        "Prueba", "a".repeat(64), 64, 64, "image/png", 1, 1, 0,
        EditRecipe(width = 64, height = 64, layers = listOf(EditLayer(layerId, LayerKind.TEXT, "Hola"))))
    private fun text(id: Int) = compose.activity.getString(id)
    private fun studio(state: EditorUiState = EditorUiState(project = project(), canUndo = true, canRedo = true),
        onClose: () -> Unit = {}, onSave: () -> Unit = {}) {
        compose.setContent { StickersFacilesTheme(dynamicColor = false) {
            EditorStudio(state, null, PaddingValues(), onClose, onSave)
        } }
    }
    private fun tool(group: String) = compose.onNodeWithTag("editor_tool_" + group).performScrollTo()
    private fun crop() {
        tool("ADJUST").performClick()
        compose.onNodeWithTag("editor_subtool_0").performScrollTo().performClick()
    }
    @Test fun allPrimaryGroupsAndSecondaryVisualToolsRemainAccessible() {
        studio()
        listOf("ADJUST", "BACKGROUND", "TEXT", "EMOJI", "MORE").forEach { tool(it).performClick().assertIsSelected() }
        compose.onNodeWithTag("editor_subtool_7").performScrollTo().performClick()
        compose.onNodeWithText("Hola").performScrollTo().assertIsDisplayed()
        tool("SOUND").performClick().assertIsSelected()
    }
    @Test fun cropDisablesIncompatibleToolsAndKeepsDecisionsVisibleWhenFolded() {
        var closed = false
        studio(onClose = { closed = true })
        crop()
        compose.onNodeWithTag("editor_undo").assertIsNotEnabled()
        compose.onNodeWithTag("editor_redo").assertIsNotEnabled()
        compose.onNodeWithTag("editor_save").assertIsNotEnabled()
        tool("TEXT").assertIsNotEnabled()
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.onNodeWithTag("editor_crop_apply").assertIsDisplayed()
        compose.onNodeWithTag("editor_crop_cancel").assertIsDisplayed()
        compose.onNodeWithTag("editor_back").performClick()
        compose.runOnIdle { assertFalse(closed) }
        compose.onNodeWithTag("editor_crop_cancel").performClick()
        compose.onNodeWithTag("editor_save").assertIsEnabled()
    }
    @Test fun foldingRetainsProvisionalCropCoordinates() {
        studio(); crop()
        val slider = compose.onNodeWithContentDescription(text(R.string.edit_crop_left))
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(.2f) }
        compose.onNodeWithTag("editor_panel_toggle").performClick().performClick()
        compose.onNodeWithContentDescription(text(R.string.edit_crop_left)).performScrollTo()
            .assert(SemanticsMatcher("same crop coordinate") {
                kotlin.math.abs(it.config[SemanticsProperties.ProgressBarRangeInfo].current - .2f) < .001f
            })
    }
    @Test fun restoringPresentationRetainsPendingCropAndCollapsedState() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { StickersFacilesTheme(dynamicColor = false) {
            EditorStudio(EditorUiState(project = project()), null, PaddingValues(), {}, {})
        } }
        crop()
        compose.onNodeWithContentDescription(text(R.string.edit_crop_left)).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.15f) }
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("editor_crop_apply").assertIsDisplayed()
        compose.onNodeWithTag("editor_panel_toggle").assertTextContains(text(R.string.studio_expand))
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.onNodeWithContentDescription(text(R.string.edit_crop_left)).performScrollTo()
            .assert(SemanticsMatcher("restored crop") {
                kotlin.math.abs(it.config[SemanticsProperties.ProgressBarRangeInfo].current - .15f) < .001f
            })
    }
    @Test fun unappliedLayerTextSurvivesFoldingAndToolChanges() {
        studio()
        tool("MORE").performClick()
        compose.onNodeWithTag("editor_subtool_7").performScrollTo().performClick()
        compose.onNodeWithText("Hola").performScrollTo().performClick()
        tool("TEXT").performClick()
        compose.onNodeWithText(text(R.string.edit_content)).performScrollTo().performTextInput(" pendiente")
        compose.onNodeWithTag("editor_panel_toggle").performClick().performClick()
        compose.onNodeWithText(text(R.string.edit_content)).performScrollTo().assertTextContains("pendiente")
        tool("MORE").performClick()
        tool("TEXT").performClick()
        compose.onNodeWithText(text(R.string.edit_content)).performScrollTo().assertTextContains("pendiente")
    }
    @Test fun provisionalFieldsDoNotLeakToAnotherProjectInTheSameEditor() {
        val value = androidx.compose.runtime.mutableStateOf(EditorUiState(project = project()))
        compose.setContent { StickersFacilesTheme(dynamicColor = false) {
            EditorStudio(value.value, null, PaddingValues(), {}, {})
        } }
        tool("MORE").performClick()
        compose.onNodeWithTag("editor_subtool_7").performScrollTo().performClick()
        compose.onNodeWithText("Hola").performScrollTo().performClick()
        tool("TEXT").performClick()
        compose.onNodeWithText(text(R.string.edit_content)).performScrollTo().performTextInput(" pendiente")
        compose.runOnIdle {
            value.value = EditorUiState(project = project().copy(id = "00000000-0000-0000-0000-000000000003",
                recipe = EditRecipe(width = 64, height = 64, layers = listOf(EditLayer(
                    "00000000-0000-0000-0000-000000000004", LayerKind.TEXT, "Otro")))))
        }
        tool("MORE").performClick()
        compose.onNodeWithTag("editor_subtool_7").performScrollTo().performClick()
        compose.onNodeWithText("Otro").performScrollTo().performClick()
        tool("TEXT").performClick()
        compose.onNodeWithText(text(R.string.edit_content)).performScrollTo().assertTextContains("Otro")
            .assert(SemanticsMatcher("without previous project draft") {
                it.config.getOrElse(SemanticsProperties.EditableText) { androidx.compose.ui.text.AnnotatedString("") }.text == "Otro"
            })
    }
    @Test fun animatedAndSoundContextsKeepTheirToolsWithoutAutoplay() {
        val p = project().copy(mime = "image/webp", animation = AnimatedEdit.initial(1_000_000, false))
        studio(EditorUiState(project = p))
        tool("MORE").performClick()
        compose.onNodeWithTag("editor_subtool_8").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("editor_subtool_9").performScrollTo().performClick().assertIsSelected()
        compose.runOnIdle { assertNull(p.sound) }
    }
    @Test fun pendingSoundBlocksToolSwitchAndBackUntilItsExistingDecision() {
        var closed = false
        studio(EditorUiState(project = project(), soundTool = SoundToolState()), onClose = { closed = true })
        tool("SOUND").assertIsSelected()
        tool("BACKGROUND").assertIsNotEnabled()
        compose.onNodeWithTag("editor_back").performClick()
        compose.runOnIdle { assertFalse(closed) }
    }
    @Test fun cropActionsHaveMinimumTargetsAt320DpAndDoubleFont() {
        compose.setContent { StickersFacilesTheme(dynamicColor = false) {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                Box(Modifier.size(320.dp, 640.dp)) {
                    EditorStudio(EditorUiState(project = project()), null, PaddingValues(), {}, {})
                }
            }
        } }
        crop()
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.onNodeWithTag("editor_crop_apply").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("editor_crop_cancel").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
