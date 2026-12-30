package com.dmc.stickersfaciles.core.library

import org.junit.Assert.*
import org.junit.Test

class TrashPolicyTest {
    @Test fun activeNeverExpires() { assertFalse(TrashPolicy.expired(null,Long.MAX_VALUE)) }
    @Test fun beforeThirtyDaysIsRetained() { assertFalse(TrashPolicy.expired(1000,1000+TrashPolicy.RETENTION_MS-1)) }
    @Test fun exactlyThirtyDaysExpires() { assertTrue(TrashPolicy.expired(1000,1000+TrashPolicy.RETENTION_MS)) }
    @Test fun afterThirtyDaysExpires() { assertTrue(TrashPolicy.expired(1000,1001+TrashPolicy.RETENTION_MS)) }
    @Test fun backwardClockDoesNotDeleteEarly() { assertFalse(TrashPolicy.expired(1000,999)); assertEquals(30,TrashPolicy.remainingDays(1000,999)) }
    @Test fun epochZeroIsValid() { assertTrue(TrashPolicy.expired(0,TrashPolicy.RETENTION_MS)) }
    @Test fun invalidNegativeTimestampIsConserved() { assertFalse(TrashPolicy.expired(-1,Long.MAX_VALUE)) }
    @Test fun extremeFutureTimestampDoesNotOverflow() { assertFalse(TrashPolicy.expired(Long.MAX_VALUE,0));assertEquals(30,TrashPolicy.remainingDays(Long.MAX_VALUE,0)) }
    @Test fun largeElapsedTimeClampsAtZeroDays() { assertEquals(0,TrashPolicy.remainingDays(0,Long.MAX_VALUE)) }
    @Test fun remainingDaysRoundUpUntilDeadline() {
        assertEquals(30,TrashPolicy.remainingDays(0,1))
        assertEquals(29,TrashPolicy.remainingDays(0,TrashPolicy.DAY_MS))
        assertEquals(1,TrashPolicy.remainingDays(0,TrashPolicy.RETENTION_MS-1))
        assertEquals(0,TrashPolicy.remainingDays(0,TrashPolicy.RETENTION_MS))
    }
    @Test fun onlyColdStartAndCompleteAuditPermitDeletion() { assertTrue(canDeleteMedia(0,true,RetentionReason.FREE,true)) }
    @Test fun liveSessionReadersAreConserved() { assertFalse(canDeleteMedia(0,true,RetentionReason.FREE,false)) }
    @Test fun unmarkedOrphansAreNeverSwept() { assertFalse(canDeleteMedia(0,false,RetentionReason.FREE,true)) }
    @Test fun otherIdentitiesIncludingSoundVariantsProtectBytes() { assertFalse(canDeleteMedia(1,true,RetentionReason.FREE,true));assertFalse(canDeleteMedia(2,true,RetentionReason.FREE,true)) }
    @Test fun everyUncertainReferencePreventsDeletion() {
        RetentionReason.entries.filter { it != RetentionReason.FREE }.forEach { assertFalse(canDeleteMedia(0,true,it,true)) }
    }
    private fun sticker(id: String, deleted: Long?) = Sticker(id,"Nombre",StickerType.ANIMATED,
        Asset("a","h","p","image/webp",1,1,1,true),true,1,1,deletedAt = deleted)
    @Test fun trashIsExcludedEvenFromAnUnfilteredLibrarySnapshot() {
        val library = Library(listOf(sticker("active",null),sticker("trash",0)))
        assertEquals(listOf("active"),LibraryFilter().apply(library).map { it.id })
        assertEquals(listOf("active"),LibraryFilter(favorites = true,type = StickerType.ANIMATED).apply(library).map { it.id })
    }
    @Test fun trashDoesNotLeakThroughMatchingTagsAndPacks() {
        val library = Library(listOf(sticker("trash",0)),listOf(Pack("p","P",1,1)),listOf(Tag("t","T")),
            listOf(Membership("p","trash",0)),listOf(Label("trash","t")))
        assertTrue(LibraryFilter(query = "T",tagId = "t",packId = "p").apply(library).isEmpty())
    }
}
