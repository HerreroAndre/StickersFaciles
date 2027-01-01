package com.dmc.stickersfaciles

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.StickerType
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Compilada, no ejecutada: fuentes sintéticas propias y Room/renderer reales. */
class EditorStudioIntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var root: File
    private lateinit var db: LibraryDatabase
    private lateinit var library: RoomLibraryRepository
    private lateinit var editor: EditorRepository
    private lateinit var source: File
    private lateinit var project: EditorProject
    private lateinit var vm: EditorViewModel
    private var returned = false
    @Before fun setup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        root = File(context.cacheDir, "studio-" + UUID.randomUUID()).apply { mkdirs() }
        db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        library = RoomLibraryRepository(db, PrivateMediaStore(File(root, "media")), context.contentResolver)
        editor = EditorRepository(DraftFiles(File(root, "drafts")), context.contentResolver, library, File(root, "output"))
        source = File(root, "own.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        try { source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
        project = editor.create(Uri.fromFile(source).toString())
        compose.setContent {
            vm = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = androidx.lifecycle.viewmodel.viewModelFactory {
                    initializer { EditorViewModel(editor, SavedStateHandle(mapOf("draft" to project.id))) }
                })
            StickersFacilesTheme(dynamicColor = false) {
                EditorScreen(PaddingValues(), vm, null, {}, { returned = true }, { _, _, _ -> })
            }
        }
        compose.waitUntil(15_000) { ::vm.isInitialized && vm.state.value.project != null && !vm.state.value.busy && !vm.state.value.rendering }
    }
    @After fun cleanup() = runBlocking {
        if (::vm.isInitialized) withContext(Dispatchers.Main) {
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        if (::db.isInitialized) db.close()
        if (::root.isInitialized) root.deleteRecursively()
    }
    private fun crop() {
        compose.onNodeWithTag("editor_tool_ADJUST").performScrollTo().performClick()
        compose.onNodeWithTag("editor_subtool_0").performScrollTo().performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.edit_crop_left)).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.2f) }
    }
    @Test fun foldingAndCancelDoNotChangeRecipeRevisionOrHistory() {
        val bytes = source.readBytes()
        crop()
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.runOnIdle {
            assertEquals(project.recipe, vm.state.value.project!!.recipe)
            assertEquals(project.revision, vm.state.value.project!!.revision)
            assertFalse(vm.state.value.canUndo)
        }
        compose.onNodeWithTag("editor_crop_cancel").performClick()
        compose.runOnIdle {
            assertEquals(project.recipe, vm.state.value.project!!.recipe)
            assertFalse(vm.state.value.canUndo)
        }
        assertArrayEquals(bytes, source.readBytes())
        assertEquals(project, runBlocking { editor.drafts.load(project.id).first })
    }
    @Test fun layerDragUsesNewViewportGeometryAfterPanelFolds() {
        compose.onNodeWithTag("editor_tool_TEXT").performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.edit_add_text)).performScrollTo().performClick()
        compose.waitUntil(15_000) { vm.state.value.project?.recipe?.layers?.size == 1 && !vm.state.value.rendering }
        compose.onNodeWithTag("editor_panel_toggle").performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.edit_preview)).performTouchInput {
            val distance = minOf(width, height) * .088f
            down(center)
            moveTo(center + androidx.compose.ui.geometry.Offset(distance, 0f))
            up()
        }
        compose.waitUntil(15_000) { !vm.state.value.rendering && vm.state.value.project!!.recipe.layers.single().x > .55f }
        compose.runOnIdle { assertEquals(.6f, vm.state.value.project!!.recipe.layers.single().x, .02f) }
    }
    @Test fun applyingCropKeepsUndoRedoAndExistingSaveReturnWithOriginalIntact() {
        val original = source.readBytes()
        crop()
        compose.onNodeWithTag("editor_crop_apply").performClick()
        compose.waitUntil(15_000) { vm.state.value.canUndo && !vm.state.value.rendering }
        compose.runOnIdle { assertEquals(.2f, vm.state.value.project!!.recipe.crop.left, .001f) }
        compose.onNodeWithTag("editor_undo").performClick()
        compose.waitUntil(15_000) { vm.state.value.canRedo && !vm.state.value.rendering }
        compose.runOnIdle { assertEquals(project.recipe, vm.state.value.project!!.recipe) }
        compose.onNodeWithTag("editor_redo").performClick()
        compose.waitUntil(15_000) { vm.state.value.canUndo && !vm.state.value.rendering }
        compose.onNodeWithTag("editor_save").performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.edit_save_library)).performClick()
        compose.waitUntil(20_000) { returned }
        val saved = runBlocking { library.library.first().stickers.single() }
        assertEquals(StickerType.STATIC, saved.type)
        assertArrayEquals(original, source.readBytes())
        assertArrayEquals(original, editor.drafts.original(project.id).readBytes())
    }
}
