package com.dmc.stickersfaciles.feature.packs

import com.dmc.stickersfaciles.core.library.*
import org.junit.Assert.*
import org.junit.Test

class PackPresentationTest {
    private val asset = Asset("asset", "hash", "original", "image/png", 20, 32, 32, false)
    private fun sticker(id: String, deleted: Long? = null) = Sticker(id, id, StickerType.STATIC, asset, false, 1, 1, deletedAt = deleted)
    private fun library() = Library(
        stickers = listOf(sticker("a"), sticker("b"), sticker("c"), sticker("d"), sticker("e"), sticker("gone", 2)),
        memberships = listOf(Membership("p", "b", 5), Membership("other", "a", 0), Membership("p", "gone", 1),
            Membership("p", "a", 2), Membership("p", "c", 8), Membership("p", "missing", 3),
            Membership("p", "d", 9), Membership("p", "e", 10)),
    )
    @Test fun coverUsesFourOwnActiveStickersInPersistedOrder() {
        assertEquals(listOf("a", "b", "c", "d"), packCover(library(), "p").map { it.id })
    }
    @Test fun coverNeverBorrowsFromAnotherPack() { assertEquals(listOf("a"), packCover(library(), "other").map { it.id }) }
    @Test fun emptyPackHasNoInventedCover() { assertTrue(packCover(library(), "empty").isEmpty()) }
    @Test fun membersExcludeDeletedAndMissingWithoutChangingRelations() {
        val source = library()
        assertEquals(listOf("a", "b", "c", "d", "e"), packMembers(source, "p").map { it.id })
        assertEquals(8, source.memberships.size)
    }
    @Test fun singleMemberCoverUsesTheSameOriginalReference() {
        assertSame(library().stickers.first().asset, packCover(library(), "other").single().asset)
    }
    @Test fun additionNeverRemovesExistingOrAddsDuplicates() {
        assertEquals(PackMembershipChange(emptySet(), setOf("c")),
            packMembershipChange(setOf("a", "b"), setOf("b", "c"), setOf("a", "b", "c"), true))
    }
    @Test fun fullCompositionPreservesSelectedMembersHiddenBySearch() {
        assertEquals(PackMembershipChange(emptySet(), setOf("c")),
            packMembershipChange(setOf("a", "b"), setOf("a", "b", "c"), setOf("a", "b", "c"), false))
    }
    @Test fun removalIsExplicitAndLeavesOtherMembershipsAlone() {
        assertEquals(PackMembershipChange(setOf("b"), emptySet()),
            packMembershipChange(setOf("a", "b"), setOf("a"), setOf("a", "b"), false))
    }
    @Test fun emptyConfirmedCompositionCanRemoveAllActiveMembers() {
        assertEquals(setOf("a", "b"), packMembershipChange(setOf("a", "b"), emptySet(), setOf("a", "b"), false).remove)
    }
    @Test fun deletedOrUnknownSelectionsAreNeverAdded() {
        assertTrue(packMembershipChange(emptySet(), setOf("gone"), setOf("a"), false).add.isEmpty())
    }
    @Test fun nonEligibleHistoricalMembershipIsNotSilentlyRemoved() {
        assertTrue(packMembershipChange(setOf("a", "gone"), setOf("a"), setOf("a"), false).remove.isEmpty())
    }
    @Test fun dragMovesOneIdentityAcrossRowsAndPreservesOthers() {
        val before = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("b", "c", "d", "a", "e"), movePackPreview(before, "a", 3))
        assertEquals(listOf("a", "b", "c", "d", "e"), before)
    }
    @Test fun upwardMovementPreservesSetAndOrderOfUnaffectedMembers() {
        assertEquals(listOf("a", "d", "b", "c"), movePackPreview(listOf("a", "b", "c", "d"), "d", 1))
    }
    @Test fun invalidOrMissingDragDoesNotChangeOrder() {
        val before = listOf("a", "b")
        assertSame(before, movePackPreview(before, "missing", 1))
        assertSame(before, movePackPreview(before, "a", -1))
        assertSame(before, movePackPreview(before, "a", 2))
    }
    @Test fun droppingAtOriginDoesNotRequireNewOrder() {
        val before = listOf("a", "b")
        assertSame(before, movePackPreview(before, "a", 0))
    }
    @Test fun cancellingPreviewLeavesPersistedSnapshotIntact() {
        val source = library()
        val before = packMembers(source, "p").map { it.id }
        movePackPreview(before, "a", 4)
        assertEquals(before, packMembers(source, "p").map { it.id })
    }
}
