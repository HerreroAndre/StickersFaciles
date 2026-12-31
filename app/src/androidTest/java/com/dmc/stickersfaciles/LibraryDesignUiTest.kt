package com.dmc.stickersfaciles

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.initializer
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.*
import com.dmc.stickersfaciles.feature.settings.SettingsUiState
import com.dmc.stickersfaciles.navigation.StickersFacilesApp
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Suite solo compilada. Ninguna prueba usa clientes externos o medios personales. */
class LibraryDesignUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val asset = Asset("asset", "hash", "not-present", "image/webp", 100, 512, 512, false)
    private val sol = Sticker("sol", "Sol", StickerType.STATIC, asset, false, 1, 1)
    private val nube = Sticker("nube", "Nube", StickerType.ANIMATED, asset.copy(animated = true), true, 1, 1, audio = asset)
    private val repo = FakeRepository(Library(stickers = listOf(sol, nube),
        packs = listOf(Pack("pack", "Grupo", 1, 1)), memberships = listOf(Membership("pack", "sol", 0))))
    private fun text(id: Int) = compose.activity.getString(id)

    private fun app() {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<LibraryViewModel>(
                factory = androidx.lifecycle.viewmodel.viewModelFactory {
                    initializer { LibraryViewModel(repo) }
                })
            StickersFacilesTheme(dynamicColor = false) {
                StickersFacilesApp(SettingsUiState(isLoading = false), false, "test",
                    {}, {}, {}, {}, libraryViewModel = vm)
            }
        }
    }

    @Test fun visibleSelectionButtonAndAndroidBackRestoreRootNavigation() {
        app()
        compose.onNodeWithTag("library_select").performClick()
        compose.onNodeWithTag("library_selection_bar").assertIsDisplayed()
        compose.onNodeWithTag("nav_library").assertDoesNotExist()
        compose.onNodeWithTag("sticker_sol").performClick().assertIsSelected()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("nav_library").assertIsSelected()
        compose.onNodeWithTag("library_selection_bar").assertDoesNotExist()
    }

    @Test fun longPressAndSelectAllHaveExplicitSelectionState() {
        app()
        compose.onNodeWithTag("sticker_sol").performTouchInput { longClick() }
        compose.onNodeWithTag("sticker_sol").assertIsSelected()
        compose.onNodeWithTag("library_select_all").performClick()
        compose.onNodeWithTag("sticker_nube").assertIsSelected()
        compose.onNodeWithTag("library_select_all").performClick()
        compose.onNodeWithTag("sticker_sol").assertIsNotSelected()
        compose.onNodeWithTag("library_selection_bar").assertIsDisplayed()
    }

    @Test fun detailReturnsToSameQueryAndHasEditExportAndCollapsedMetadata() {
        app()
        compose.onNodeWithTag("library_search").performTextInput("Sol")
        compose.onNodeWithTag("sticker_sol").performClick()
        compose.onNodeWithTag("detail_edit").assertIsDisplayed()
        compose.onNodeWithTag("detail_export").assertIsDisplayed()
        val metadata = compose.activity.getString(R.string.media_metadata, asset.mime, asset.width, asset.height, asset.bytes)
        compose.onNodeWithText(metadata).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.library_technical_info)).performScrollTo().performClick()
        compose.onNodeWithText(metadata).assertIsDisplayed()
        compose.onNodeWithTag("nav_library").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        compose.onNodeWithTag("library_search").assertTextContains("Sol")
        compose.onNodeWithTag("nav_library").assertIsSelected()
    }

    @Test fun packOriginOffersTheSameEditAndExportActions() {
        app()
        compose.onNodeWithTag("nav_packs").performClick()
        compose.onNodeWithText("Grupo").performClick()
        compose.onNodeWithTag("sticker_sol").performScrollTo().performClick()
        compose.onNodeWithTag("detail_edit").assertIsDisplayed()
        compose.onNodeWithTag("detail_export").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.navigate_back)).performClick()
        compose.onNodeWithText("Grupo").assertIsDisplayed()
    }

    @Test fun visualPickerRetainsChoicesAcrossSearchAndConfirmsEligibleIdentities() {
        var result = emptySet<String>()
        compose.setContent {
            StickersFacilesTheme(dynamicColor = false) {
                StickerPickerDialog(repo.library.collectAsState().value, null, StickerPickerMode.MULTIPLE,
                    onDismiss = {}, onConfirm = { result = it })
            }
        }
        compose.onNodeWithTag("sticker_sol").performClick()
        compose.onNodeWithTag("picker_search").performTextInput("Nube")
        compose.onNodeWithTag("sticker_nube").performClick()
        compose.onNodeWithTag("picker_confirm").performClick()
        compose.runOnIdle { assertEquals(setOf("sol", "nube"), result) }
    }

    @Test fun singlePickerReplacesThePreviousChoice() {
        var result = emptySet<String>()
        compose.setContent {
            StickersFacilesTheme(dynamicColor = false) {
                StickerPickerDialog(repo.library.collectAsState().value, null, StickerPickerMode.SINGLE,
                    onDismiss = {}, onConfirm = { result = it })
            }
        }
        compose.onNodeWithTag("sticker_sol").performClick()
        compose.onNodeWithTag("sticker_nube").performClick()
        compose.onNodeWithTag("picker_confirm").performClick()
        compose.runOnIdle { assertEquals(setOf("nube"), result) }
    }

    @Test fun organizationIsImmediateAndTagEditingUsesOneDialog() {
        app()
        compose.onNodeWithTag("library_select").performClick()
        compose.onNodeWithTag("library_select_all").performClick()
        compose.onNodeWithText(text(R.string.organize)).performClick()
        compose.onNodeWithText("Grupo").performClick()
        compose.runOnIdle { assertEquals(setOf("sol", "nube"), repo.assigned) }
        compose.onNodeWithText(text(R.string.library_manage_tags)).performClick()
        compose.onNodeWithText(text(R.string.create_tag)).performClick()
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        compose.onNodeWithText(text(R.string.tag_name)).performTextInput("Casa")
        compose.onNodeWithText(text(R.string.save)).performClick()
        compose.runOnIdle { assertEquals("Casa", repo.savedTag) }
    }

    @Test fun thumbnailHasNoVisibleNameAndCoexistingAccessibleIndicators() {
        compose.setContent {
            StickersFacilesTheme(dynamicColor = false) {
                StickerThumbnail(nube, null, true, true, {})
            }
        }
        compose.onNodeWithTag("sticker_nube").assertContentDescriptionEquals("Nube").assertIsSelected()
        compose.onNodeWithText("Nube").assertDoesNotExist()
        compose.onNodeWithTag("sticker_nube").assert(SemanticsMatcher("all indicators") {
            val state = it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
            state.contains(text(R.string.favorite_badge)) && state.contains(text(R.string.filter_animated)) &&
                state.contains(text(R.string.sound_badge))
        })
    }

    private class FakeRepository(initial: Library) : LibraryRepository {
        override val library = MutableStateFlow(initial)
        var assigned = emptySet<String>()
        var savedTag = ""
        override suspend fun import(source: String) = false
        override suspend fun reconcile() = 0
        override fun file(path: String) = File(path)
        override suspend fun renameSticker(id: String, name: String) {}
        override suspend fun favorite(ids: Set<String>, value: Boolean) {}
        override suspend fun saveTag(id: String?, name: String) { savedTag = name }
        override suspend fun deleteTag(id: String) {}
        override suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean) {}
        override suspend fun savePack(id: String?, name: String) {}
        override suspend fun deletePack(id: String) {}
        override suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean) { this.assigned = ids }
        override suspend fun move(packId: String, stickerId: String, offset: Int) {}
    }
}
