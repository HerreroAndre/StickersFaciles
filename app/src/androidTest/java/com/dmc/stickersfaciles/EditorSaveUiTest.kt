package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Solo compilada. No acredita TalkBack, teclado, accesibilidad física ni reproducción. */
class EditorSaveUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun project(animated: Boolean = false, audio: Boolean = false) = EditorProject(
        "00000000-0000-0000-0000-000000000001", "Nuevo", "a".repeat(64), 64, 64,
        if (animated) "image/webp" else "image/png", 1, 1, 0, EditRecipe(width = 64, height = 64),
        if (animated) AnimatedEdit(3_000_000, AnimationSelection(0, 3_000_000)) else null,
        if (audio) SoundEdit.initial("b".repeat(64), 100, AudioTrackInfo(0, "audio/raw", 48000, 1, 2_000_000, 0, null)) else null)
    private fun surface(p: EditorProject, state: EditorUiState = EditorUiState(project = p),
        saved: (EditorSaveDestination) -> Unit = {}) {
        compose.setContent { StickersFacilesTheme(dynamicColor = false) {
            var form by rememberSaveable(stateSaver = EditorSaveFormSaver) { mutableStateOf(EditorSaveForm(p.name)) }
            EditorSaveSurface(state, Library(), null, form, { form = it }, {}, {}, saved)
        } }
    }
    private fun basic(p: EditorProject) {
        var destination: EditorSaveDestination? = null
        surface(p, saved = { destination = it })
        compose.onNodeWithTag("save_library").assertIsEnabled()
        compose.onNodeWithTag("save_export").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(EditorSaveDestination.EXPORT, destination) }
        compose.onNodeWithText(compose.activity.getString(R.string.favorite)).assertDoesNotExist()
    }
    @Test fun staticUsesBasicSaveAndFoldedAdvanced() = basic(project())
    @Test fun animationUsesSameBasicSave() = basic(project(true))
    @Test fun staticWithSoundCanContinueToExport() = basic(project(audio = true))
    @Test fun animationWithSoundCanContinueToExport() = basic(project(true, true))
    @Test fun foldingAndRecreationKeepDeferredMetadata() {
        val restore = StateRestorationTester(compose)
        var captured = EditorSaveForm()
        restore.setContent { StickersFacilesTheme(dynamicColor = false) {
            var form by rememberSaveable(stateSaver = EditorSaveFormSaver) { mutableStateOf(EditorSaveForm("Original")) }
            captured = form
            EditorSaveSurface(EditorUiState(project = project()), Library(), null, form, { form = it }, {}, {}, {})
        } }
        compose.onNodeWithTag("save_name").performTextReplacement("Editado")
        compose.onNodeWithTag("save_advanced").performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.favorite)).performScrollTo().performClick()
        compose.onNodeWithTag("save_advanced").performScrollTo().performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals("Editado", captured.name); assertTrue(captured.favorite); assertFalse(captured.advancedExpanded) }
    }
    @Test fun organizationSelectionsSurviveFoldingAndRecreationWithoutImmediateRelations() {
        val restore = StateRestorationTester(compose)
        val library = Library(packs = listOf(Pack("p1", "Uno", 1, 1), Pack("p2", "Dos", 1, 1)),
            tags = listOf(Tag("t1", "Etiqueta")))
        var captured = EditorSaveForm()
        restore.setContent { StickersFacilesTheme(dynamicColor = false) {
            var form by rememberSaveable(stateSaver = EditorSaveFormSaver) { mutableStateOf(EditorSaveForm("Nuevo")) }
            captured = form
            EditorSaveSurface(EditorUiState(project = project()), library, null, form, { form = it }, {}, {}, {})
        } }
        compose.onNodeWithTag("save_organization").performScrollTo().performClick()
        listOf("Uno", "Dos", "Etiqueta").forEach { compose.onNodeWithText(it).performScrollTo().performClick() }
        compose.onNodeWithTag("save_organization").performScrollTo().performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertEquals(setOf("p1", "p2"), captured.packs); assertEquals(setOf("t1"), captured.tags)
            assertTrue(library.memberships.isEmpty()); assertTrue(library.labels.isEmpty())
            assertFalse(captured.organizationExpanded)
        }
    }
    @Test fun confirmedExitRetryDoesNotOfferAnotherSave() {
        val p = project(audio = true)
        surface(p, EditorUiState(project = p, error = true, draftError = true,
            saveReceipt = EditorSaveReceipt(p.id, "persisted", p.name, EditorSaveDestination.EXPORT)))
        compose.onNodeWithTag("save_continue").assertIsEnabled()
        compose.onNodeWithTag("save_library").assertDoesNotExist()
        compose.onNodeWithTag("save_export").assertDoesNotExist()
        compose.onNodeWithTag("save_name").assertIsNotEnabled()
        compose.onNodeWithTag("save_back").assertIsNotEnabled()
        compose.onNodeWithTag("save_error").performScrollTo().assertIsDisplayed()
    }
    @Test fun busyWizardBlocksOnlyExportAndExplainsHowToProceed() {
        compose.setContent { StickersFacilesTheme(dynamicColor = false) {
            EditorSaveSurface(EditorUiState(project = project(audio = true)), Library(), null,
                EditorSaveForm("Nuevo"), {}, {}, {}, {}, exportAvailable = false)
        } }
        compose.onNodeWithTag("save_library").assertIsEnabled()
        compose.onNodeWithTag("save_export").assertIsNotEnabled()
        compose.onNodeWithText(compose.activity.getString(R.string.save_export_busy)).performScrollTo().assertIsDisplayed()
    }
    @Test fun recoverableSaveErrorKeepsBasicRetryActions() {
        val p = project()
        surface(p, EditorUiState(project = p, error = true))
        compose.onNodeWithTag("save_error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("save_library").assertIsEnabled()
        compose.onNodeWithTag("save_back").assertIsEnabled()
    }
}
