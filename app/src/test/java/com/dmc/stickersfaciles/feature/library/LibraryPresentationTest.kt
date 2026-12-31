package com.dmc.stickersfaciles.feature.library

import com.dmc.stickersfaciles.core.library.*
import org.junit.Assert.*
import org.junit.Test

class LibraryPresentationTest {
    private val image = Asset("asset", "hash", "image", "image/webp", 100, 512, 512, false)
    private val audio = Asset("audio", "sound", "audio", "audio/wav", 100, 0, 0, false)
    private fun sticker(id: String, type: StickerType = StickerType.STATIC, sound: Boolean = false,
        favorite: Boolean = false, deleted: Long? = null) =
        Sticker(id, id, type, image.copy(animated = type == StickerType.ANIMATED), favorite, 1, 1,
            audio = if (sound) audio else null, deletedAt = deleted)
    private val library = Library(
        stickers = listOf(sticker("sol", favorite = true), sticker("gato", StickerType.ANIMATED),
            sticker("voz", sound = true), sticker("nube", StickerType.ANIMATED, true, true),
            sticker("borrado", sound = true, deleted = 1)),
        tags = listOf(Tag("tag", "Hogar")),
        packs = listOf(Pack("pack", "Viaje", 1, 1)),
        labels = listOf(Label("voz", "tag"), Label("nube", "tag")),
        memberships = listOf(Membership("pack", "sol", 0), Membership("pack", "nube", 1)),
    )

    @Test fun soundCombinesWithStaticType() {
        assertEquals(listOf("voz"), LibraryFilter(type = StickerType.STATIC, soundOnly = true).apply(library).map { it.id })
    }
    @Test fun animatedSoundAndFavoritesAreIndependent() {
        assertEquals(listOf("nube"), LibraryFilter(type = StickerType.ANIMATED, favorites = true, soundOnly = true).apply(library).map { it.id })
    }
    @Test fun legacySoundFilterRemainsCompatibleAndExcludesTrash() {
        assertEquals(setOf("voz", "nube"), LibraryFilter(type = StickerType.SOUND).apply(library).map { it.id }.toSet())
    }
    @Test fun queriesStillSearchTagAndPackNamesWithNormalization() {
        assertEquals(setOf("voz", "nube"), LibraryFilter(query = "  HOGAR  ").apply(library).map { it.id }.toSet())
        assertEquals(setOf("sol", "nube"), LibraryFilter(query = "viaje").apply(library).map { it.id }.toSet())
    }
    @Test fun relationshipsComposeWithoutChangingOrderingOrIdentities() {
        val result = LibraryFilter(tagId = "tag", packId = "pack", soundOnly = true).apply(library)
        assertEquals(listOf(library.stickers[3]), result)
        assertEquals(2, library.memberships.size)
        assertEquals(2, library.labels.size)
    }
    @Test fun visibleButtonCanStartSelectionWithoutSelectingAnything() {
        assertTrue(StickerSelection(active = true).active)
        assertTrue(StickerSelection(active = true).ids.isEmpty())
    }
    @Test fun selectingAndDeselectingLastItemKeepsSelectionMode() {
        val selected = StickerSelection().toggle("sol")
        assertEquals(setOf("sol"), selected.ids)
        val cleared = selected.toggle("sol")
        assertTrue(cleared.active)
        assertTrue(cleared.ids.isEmpty())
    }
    @Test fun selectAllAndDeselectAllApplyOnlyToRequestedResults() {
        val initial = StickerSelection(true, setOf("hidden"))
        val selected = initial.toggleAll(setOf("sol", "voz"))
        assertEquals(setOf("hidden", "sol", "voz"), selected.ids)
        assertEquals(initial, selected.toggleAll(setOf("sol", "voz")))
    }
    @Test fun filtersRemoveInvisibleIdsFromBulkScope() {
        val browser = LibraryBrowserState(selection = StickerSelection(true, setOf("sol", "voz", "nube")))
        val changed = browser.filtered(LibraryFilter(type = StickerType.ANIMATED), library)
        assertEquals(setOf("nube"), changed.selection.ids)
        assertTrue(changed.selection.active)
    }
    @Test fun deletionPrunesStaleSelectionWithoutLeavingMode() {
        val browser = LibraryBrowserState(selection = StickerSelection(true, setOf("sol", "borrado", "unknown")))
        assertEquals(setOf("sol"), browser.reconcile(library).selection.ids)
    }
    @Test fun pickerSearchCanRetainHiddenEligibleSelections() {
        val chosen = StickerSelection(true, setOf("sol", "voz"))
        val eligible = library.stickers.filter { it.deletedAt == null }.map { it.id }.toSet()
        assertEquals(chosen, chosen.retain(eligible))
        assertEquals(setOf("sol", "voz", "gato"), chosen.toggle("gato").ids)
    }
    @Test fun singlePickerReplacesPreviousChoiceAndAllowsDeselecting() {
        val selected = StickerSelection(true, setOf("sol")).toggle("voz", multiple = false)
        assertEquals(setOf("voz"), selected.ids)
        assertTrue(selected.toggle("voz", multiple = false).ids.isEmpty())
    }
    @Test fun filtersAndSelectionRestoreFromBundleCompatibleValues() {
        val browser = LibraryBrowserState(
            LibraryFilter("  texto  ", StickerType.ANIMATED, true, "tag", "pack", true),
            StickerSelection(true, setOf("nube", "voz")),
        )
        assertEquals(browser, LibraryBrowserState.restore(browser.saved()))
    }
    @Test fun restoredSelectionPreservesUserOrderForExportAndOrganization() {
        val browser = LibraryBrowserState(selection = StickerSelection(true, linkedSetOf("voz", "sol", "nube")))
        val restored = LibraryBrowserState.restore(browser.saved()).reconcile(library)
        assertEquals(listOf("voz", "sol", "nube"), restored.selection.ids.toList())
    }
    @Test fun malformedSavedStateHasSafeFallback() {
        assertEquals(LibraryBrowserState(), LibraryBrowserState.restore(listOf("old")))
        val values = listOf("", "INVALID_TYPE", "false", "", "", "false", "false", "sol")
        assertNull(LibraryBrowserState.restore(values).filter.type)
        assertTrue(LibraryBrowserState.restore(values).selection.ids.isEmpty())
    }
    @Test fun twoAndThreeColumnsRespectWidthAndFontScale() {
        assertEquals(3, libraryGridColumns(3, 304f, 1f))
        assertEquals(2, libraryGridColumns(3, 303f, 1f))
        assertEquals(2, libraryGridColumns(3, 304f, 2f))
        assertEquals(2, libraryGridColumns(2, 700f, 1f))
        assertEquals(1, libraryGridColumns(3, 90f, 1f))
        assertEquals(2, libraryGridColumns(99, 700f, 1f))
    }
    @Test fun assignmentCanBeNoneMixedOrAllWithoutVacuousAll() {
        assertEquals(AssignmentState.NONE, assignmentState(emptySet(), setOf("a")))
        assertEquals(AssignmentState.NONE, assignmentState(setOf("a"), emptySet()))
        assertEquals(AssignmentState.SOME, assignmentState(setOf("a", "b"), setOf("a")))
        assertEquals(AssignmentState.ALL, assignmentState(setOf("a", "b"), setOf("a", "b", "c")))
    }
    @Test fun detailOnlyResolvesActiveLibraryIdentity() {
        assertNull(activeDetailSticker(library, "borrado"))
        assertNull(activeDetailSticker(library, "external-candidate"))
        assertEquals("sol", activeDetailSticker(library, "sol")?.id)
    }
    @Test fun specialAndTrashedStatesDoNotAcquireEditOrExport() {
        assertFalse(canEditOrExport(sticker("trash", deleted = 1)))
        assertFalse(canEditOrExport(sticker("legacy", StickerType.SOUND, true)))
        assertTrue(canEditOrExport(sticker("static-audio", sound = true)))
        assertTrue(canEditOrExport(sticker("animated", StickerType.ANIMATED)))
    }
}
