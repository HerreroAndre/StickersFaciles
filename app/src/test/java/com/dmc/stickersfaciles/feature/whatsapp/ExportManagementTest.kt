package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExportManagementTest {
    private val a=OriginItem("a","hash-a","A",sourceOrder=0)
    private val b=OriginItem("b","hash-b","B",sourceOrder=1)
    private val c=OriginItem("c","hash-c","C",sourceOrder=2)
    private fun diff(old:List<OriginItem>,now:List<OriginItem>?,mode:String="FULL",library:List<OriginItem> = now.orEmpty()) =
        ExportManagement.differences(old,now,mode,"Origen","Origen",library)
    @Test fun versionNumbersNeverReusePreparedOrPublishedVersions() {
        assertEquals(1,ExportManagement.nextVersion(emptyList()))
        assertEquals(8,ExportManagement.nextVersion(listOf(1,7,4)))
        assertEquals(9,ExportManagement.nextVersion(listOf(8,1,7,4)))
        assertThrows(IllegalArgumentException::class.java) { ExportManagement.nextVersion(listOf(Int.MAX_VALUE)) }
    }
    @Test fun tenSlotsAllowUpdatingAnActiveIdentityButNotAnEleventh() {
        assertTrue(ExportManagement.canPublish(9,false)); assertFalse(ExportManagement.canPublish(10,false))
        assertTrue(ExportManagement.canPublish(10,true)); assertTrue(ExportManagement.canPublish(9,true))
    }
    @Test fun fullOriginDetectsAdditionsRemovalsAndRelativeOrder() {
        val d=diff(listOf(a,b,c),listOf(c,a,OriginItem("d","d","D")))
        assertEquals(listOf("d"),d.added); assertEquals(listOf("b"),d.removed); assertTrue(d.reordered); assertTrue(d.pending)
    }
    @Test fun identicalOriginHasNoPendingChange() { assertFalse(diff(listOf(a,b,c),listOf(a,b,c)).pending) }
    @Test fun subsetIgnoresUnselectedAdditions() {
        val d=diff(listOf(a,b),listOf(a,b,c),"SUBSET")
        assertTrue(d.added.isEmpty()); assertEquals(1,d.outsideSelection); assertFalse(d.pending)
    }
    @Test fun dividedPartIgnoresOtherPartsWithoutDiscardingItsMembers() {
        val d=diff(listOf(c),listOf(a,b,c),"SUBSET")
        assertEquals(2,d.outsideSelection); assertFalse(d.pending)
    }
    @Test fun manualExportOrderDoesNotPretendSourceOrderChanged() {
        val d=diff(listOf(c,a,b),listOf(a,b,c),"SUBSET")
        assertFalse(d.reordered); assertFalse(d.pending)
    }
    @Test fun manuallyAddedLibraryMemberOutsideOriginIsNotReportedRemoved() {
        val external=c.copy(sourceOrder=null,trackedMember=false)
        val d=diff(listOf(a,b,external),listOf(a,b),"SUBSET",listOf(a,b,c))
        assertTrue(d.removed.isEmpty()); assertFalse(d.pending)
    }
    @Test fun hashesAndNamesMatterRegardlessOfModificationDate() {
        val changed=a.copy(hash="new",name="Otro")
        val d=diff(listOf(a,b,c),listOf(changed,b,c))
        assertEquals(listOf("a"),d.content); assertEquals(listOf("a"),d.renamed)
    }
    @Test fun incompatibleAndMissingFilesAreSeparateDiagnostics() {
        val d=diff(listOf(a,b,c),listOf(a,b.copy(compatible=false),c.copy(available=false)))
        assertEquals(listOf("b"),d.incompatible); assertEquals(listOf("c"),d.missing)
    }
    @Test fun deletedOriginDoesNotDeleteOrInventRemovalOfExportedMembers() {
        val d=diff(listOf(a,b,c),null,library=listOf(a,b,c))
        assertTrue(d.originMissing); assertTrue(d.removed.isEmpty()); assertFalse(d.pending)
    }
    @Test fun legacyUnknownBaselinesDoNotInventContentChanges() {
        val old=a.copy(hash=null,name=null,sourceOrder=null,trackedMember=false)
        val d=diff(listOf(old),listOf(a,b,c),"SUBSET")
        assertTrue(d.baselineUnknown); assertTrue(d.content.isEmpty()); assertTrue(d.renamed.isEmpty()); assertFalse(d.pending)
    }
    @Test fun acceptedManualContentCanRemainDifferentWithoutAnImmediatePendingFlag() {
        // Baseline is observed origin content, independent from the retained derivative's original hash.
        val observed=a.copy(hash="current")
        assertFalse(diff(listOf(observed),listOf(observed),"SUBSET").pending)
    }
    @Test fun manuallyAddedMemberStillTracksLaterChangesToItsOwnOriginal() {
        val external=c.copy(sourceOrder=null,trackedMember=false)
        val d=diff(listOf(a,b,external),listOf(a,b),"SUBSET",listOf(a,b,c.copy(hash="changed")))
        assertEquals(listOf("c"),d.content);assertTrue(d.removed.isEmpty())
    }
    @Test fun sourceRenameIsDetectedOnlyWhenBaselineIsKnownAndFollowed() {
        assertTrue(ExportManagement.differences(listOf(a),listOf(a),"FULL","Viejo","Nuevo",listOf(a)).originRenamed)
        assertFalse(ExportManagement.differences(listOf(a),listOf(a),"SUBSET","Viejo","Nuevo",listOf(a)).originRenamed)
        assertFalse(ExportManagement.differences(listOf(a),listOf(a),"FULL",null,"Nuevo",listOf(a)).originRenamed)
    }
    @Test fun observationAgingDoesNotInventAnExternalInstalledVersion() {
        assertFalse(ExportManagement.stale(1000,1001))
        assertTrue(ExportManagement.stale(1000,1000+86400000L))
        assertTrue(ExportManagement.stale(null,1001))
    }
}
