package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewmodel.initializer
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.editor.CreateScreen
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import com.dmc.stickersfaciles.feature.packs.*
import com.dmc.stickersfaciles.feature.settings.SettingsUiState
import com.dmc.stickersfaciles.navigation.StickersFacilesApp
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Compilar no acredita gestos, TalkBack ni diseño en un dispositivo físico. */
class PacksCreateUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val repo = Repository()
    private fun text(id: Int) = compose.activity.getString(id)
    private fun app() {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<LibraryViewModel>(
                factory = androidx.lifecycle.viewmodel.viewModelFactory { initializer { LibraryViewModel(repo) } })
            StickersFacilesTheme(dynamicColor = false) {
                StickersFacilesApp(SettingsUiState(isLoading = false), false, "test", {}, {}, {}, {}, libraryViewModel = vm)
            }
        }
        compose.onNodeWithTag("nav_packs").performClick()
    }
    private fun openPack() { app(); compose.onNodeWithTag("pack_p").performClick() }
    private fun menu() {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.pack_actions, "Grupo")).performClick()
    }
    @Test fun createPackOpensItsEmptyDetailWithoutSearchingAgain() {
        app()
        compose.onNodeWithTag("packs_search").performTextInput("Grupo")
        compose.onNodeWithText(text(R.string.create_pack)).performClick()
        compose.onNodeWithText(text(R.string.pack_name)).performTextInput("Nuevo")
        compose.onNodeWithText(text(R.string.save)).performClick()
        compose.onNodeWithText("Nuevo").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.pack_add)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.pack_no_stickers)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        compose.onNodeWithTag("packs_search").assertTextContains("Grupo")
        compose.runOnIdle { assertEquals(2, repo.library.value.packs.size) }
    }
    @Test fun fullCompositionKeepsExistingMembersHiddenByQuery() {
        openPack(); menu()
        compose.onNodeWithText(text(R.string.manage_content)).performClick()
        compose.onNodeWithTag("sticker_a").assertIsSelected()
        compose.onNodeWithTag("picker_search").performTextInput("Luna")
        compose.onNodeWithTag("sticker_c").performClick()
        compose.onNodeWithTag("picker_confirm").performClick()
        compose.runOnIdle { assertEquals(setOf("a", "b", "c"), packMembers(repo.library.value, "p").map { it.id }.toSet()) }
    }
    @Test fun addOnlyPickerCannotRemoveCurrentMembers() {
        openPack()
        compose.onNodeWithText(text(R.string.pack_add)).performClick()
        compose.onNodeWithTag("sticker_a").assertDoesNotExist()
        compose.onNodeWithTag("sticker_c").performClick()
        compose.onNodeWithTag("picker_confirm").performClick()
        compose.runOnIdle { assertEquals(listOf("a", "b", "c"), packMembers(repo.library.value, "p").map { it.id }) }
    }
    @Test fun accessibleReorderPersistsOnceAndCanReturnToTheList() {
        openPack(); menu()
        compose.onNodeWithText(text(R.string.pack_reorder)).performClick()
        compose.onNodeWithTag("move_down_a").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, repo.moves); assertEquals(listOf("b", "a"), packMembers(repo.library.value, "p").map { it.id }) }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(text(R.string.pack_add)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        compose.onNodeWithTag("pack_p").assertIsDisplayed()
    }
    @Test fun cancelledDragDoesNotPersistAnyMove() {
        openPack(); menu()
        compose.onNodeWithText(text(R.string.pack_reorder)).performClick()
        compose.onNodeWithTag("drag_a").performScrollTo().performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(12f, 20f)); cancel()
        }
        compose.runOnIdle { assertEquals(0, repo.moves); assertEquals(listOf("a", "b"), packMembers(repo.library.value, "p").map { it.id }) }
    }
    @Test fun removingSelectedMembersKeepsLibraryAndOtherPacks() {
        openPack()
        compose.onNodeWithTag("sticker_a").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText(text(R.string.remove_from_pack)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("b"), packMembers(repo.library.value, "p").map { it.id })
            assertEquals(3, repo.library.value.stickers.size)
            assertTrue(repo.library.value.memberships.any { it.packId == "other" && it.stickerId == "a" })
        }
    }
    @Test fun createPresentsOneVisualOriginAndTruthfulEmptyDrafts() {
        compose.setContent { StickersFacilesTheme(dynamicColor = false) { CreateScreen(PaddingValues()) } }
        compose.onNodeWithText(text(R.string.create_intro)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.create_choose_file)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.static_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.sound_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.create_recent_drafts)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.edit_empty_drafts)).performScrollTo().assertIsDisplayed()
    }

    private class Repository : LibraryRepository {
        private val asset = Asset("asset", "hash", "missing", "image/png", 8, 32, 32, false)
        override val library = MutableStateFlow(Library(
            stickers = listOf("a" to "Sol", "b" to "Nube", "c" to "Luna").map { (id, name) ->
                Sticker(id, name, StickerType.STATIC, asset, false, 1, 1) },
            packs = listOf(Pack("p", "Grupo", 1, 1)),
            memberships = listOf(Membership("p", "a", 0), Membership("p", "b", 1), Membership("other", "a", 0)),
        ))
        var moves = 0
        override suspend fun reconcile() = 0
        override suspend fun import(source: String) = false
        override fun file(path: String) = File(path)
        override suspend fun renameSticker(id: String, name: String) {}
        override suspend fun favorite(ids: Set<String>, value: Boolean) {}
        override suspend fun saveTag(id: String?, name: String) {}
        override suspend fun deleteTag(id: String) {}
        override suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean) {}
        override suspend fun savePack(id: String?, name: String) {
            library.value = library.value.copy(packs = library.value.packs + Pack(requireNotNull(id), name.trim(), 1, 1))
        }
        override suspend fun deletePack(id: String) {
            library.value = library.value.copy(packs = library.value.packs.filterNot { it.id == id },
                memberships = library.value.memberships.filterNot { it.packId == id })
        }
        override suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean) {
            val old = library.value.memberships
            library.value = library.value.copy(memberships = if (!assigned) old.filterNot { it.packId == packId && it.stickerId in ids }
                else old + ids.filterNot { id -> old.any { it.packId == packId && it.stickerId == id } }
                    .mapIndexed { i, id -> Membership(packId, id, (old.filter { it.packId == packId }.maxOfOrNull { it.position } ?: -1) + i + 1) })
        }
        override suspend fun move(packId: String, stickerId: String, offset: Int) {
            moves++
            val current = packMembers(library.value, packId).map { it.id }
            val order = movePackPreview(current, stickerId, current.indexOf(stickerId) + offset)
            library.value = library.value.copy(memberships = library.value.memberships.filterNot { it.packId == packId } +
                order.mapIndexed { i, id -> Membership(packId, id, i) })
        }
    }
}
