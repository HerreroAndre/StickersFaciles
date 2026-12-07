package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import org.junit.Assert.*
import org.junit.Test

class SyncPolicyTest {
    private val source = Source("id", SourceClient.CONSUMER, "content://test/tree/root", "Carpeta", AccessState.READY, true, true, 1, null, null, null)
    private val candidate = Candidate("c", "s", "d", "content://test/d", "file.webp", "image/webp", 10, 20, "hash", 1, 100, CandidateState.PENDING, false)
    @Test fun notificationClaimsAreIdempotentAndRespectDecisions() {
        assertTrue(shouldAnnounce(CandidateState.PENDING, "PENDING", false))
        assertFalse(shouldAnnounce(CandidateState.PENDING, "PENDING", true))
        assertFalse(shouldAnnounce(CandidateState.PENDING, "IGNORED", false))
        assertFalse(shouldAnnounce(CandidateState.PENDING, "IMPORTED", false))
        assertFalse(shouldAnnounce(CandidateState.DUPLICATE, "PENDING", false))
    }
    @Test fun pageSelectionIsProviderOrderIndependentAndHasNoCollectionMaximum() {
        val documents = (0..1004).reversed().map { DocumentInfo(it.toString().padStart(5, '0'), "uri:$it", "name", null, null) }
        val ids = mutableListOf<String>()
        var after: String? = null
        do {
            val page = selectDocumentPage(documents.asSequence(), after, 25)
            assertTrue(page.documents.size <= 25)
            ids += page.documents.map { it.id }
            after = page.documents.lastOrNull()?.id
        } while (page.more)
        assertEquals(1005, ids.size)
        assertEquals(ids.sorted(), ids)
        assertEquals(1005, ids.distinct().size)
    }
    @Test fun pageSelectionDoesNotCreateDuplicateDocumentIdentities() {
        val document = DocumentInfo("one", "uri", "file", 10, 20)
        val page = selectDocumentPage(sequenceOf(document, document), null, 25)
        assertEquals(1, page.documents.size)
        assertFalse(page.more)
        assertTrue(selectDocumentPage(sequenceOf(document), "one", 25).documents.isEmpty())
    }
    @Test fun defaultsAndIntervalsAreExplicit() {
        assertEquals(30L, SyncOptions().intervalMinutes)
        assertFalse(SyncOptions().notifications)
        assertEquals(listOf(15L, 30L, 60L, 180L, 360L), reviewIntervals)
    }
    @Test fun disabledOrRevokedOrTemporarySourcesNeverSchedule() {
        assertTrue(shouldSchedule(source))
        assertFalse(shouldSchedule(source.copy(automatic = false)))
        assertFalse(shouldSchedule(source.copy(persisted = false)))
        assertFalse(shouldSchedule(source.copy(access = AccessState.REVOKED)))
    }
    @Test fun periodicAndScanNamesAreStableAndDifferentPerSource() {
        assertEquals(periodicName("id"), periodicName("id"))
        assertNotEquals(periodicName("id"), scanName("id"))
        assertNotEquals(scanName("consumer"), scanName("business"))
    }
    @Test fun openReviewResumesCheckpointAndThrottlesCompletedRequests() {
        assertTrue(shouldScanOnOpen(source, SyncOptions(), 1_000_000))
        assertFalse(shouldScanOnOpen(source.copy(lastAttempt = 999_999), SyncOptions(), 1_000_000))
        assertTrue(shouldScanOnOpen(source.copy(lastAttempt = 999_999, checkpoint = "doc"), SyncOptions(), 1_000_000))
        assertFalse(shouldScanOnOpen(source, SyncOptions(reviewOnOpen = false), 1_000_000))
        assertFalse(shouldScanOnOpen(source.copy(automatic = false), SyncOptions(), 1_000_000))
    }
    @Test fun unchangedMetadataUsesBoundedRevalidationRatherThanReadingEveryTime() {
        assertFalse(needsVerification(candidate, 10, 20, 101, false))
        assertTrue(needsVerification(candidate, 10, 20, 101, true))
        assertTrue(needsVerification(candidate, 10, 20, 24 * 60 * 60_000L + 100, false))
    }
    @Test fun newChangedUnknownAndIncompleteDocumentsRequireHashing() {
        assertTrue(needsVerification(null, 10, 20, 101, false))
        assertTrue(needsVerification(candidate, 11, 20, 101, false))
        assertTrue(needsVerification(candidate, 10, 21, 101, false))
        assertTrue(needsVerification(candidate, null, 20, 101, false))
        assertTrue(needsVerification(candidate.copy(hash = null, state = CandidateState.RETRY), 10, 20, 101, false))
    }
    @Test fun repeatedImportedAndIgnoredHashesDoNotReappearAsNew() {
        assertEquals(CandidateState.DUPLICATE, classifyContent("hash", null, "IMPORTED", false, false))
        assertEquals(CandidateState.IMPORTED, classifyContent("hash", candidate.copy(state = CandidateState.IMPORTED), "IMPORTED", true, false))
        assertEquals(CandidateState.IGNORED, classifyContent("hash", null, "IGNORED", false, false))
    }
    @Test fun libraryAndOtherSourceContentAreDuplicates() {
        assertEquals(CandidateState.DUPLICATE, classifyContent("hash", null, null, true, false))
        assertEquals(CandidateState.DUPLICATE, classifyContent("hash", null, null, false, true))
        assertEquals(CandidateState.PENDING, classifyContent("newHash", candidate.copy(state = CandidateState.IGNORED), null, false, false))
    }
    @Test fun unlinkedRepresentativeCanPromoteAnotherCandidate() {
        assertEquals(CandidateState.PENDING, classifyContent("hash", candidate.copy(state = CandidateState.DUPLICATE), "PENDING", false, false))
    }
}
