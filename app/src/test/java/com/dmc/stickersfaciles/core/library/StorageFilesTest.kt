package com.dmc.stickersfaciles.core.library

import com.dmc.stickersfaciles.core.storage.*
import java.io.File
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder

class StorageFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val currentId = "10000000-0000-0000-0000-000000000001"
    private val oldId = "20000000-0000-0000-0000-000000000002"
    private fun file(path: String, bytes: Int = 7): File =
        File(temp.root,path).apply { parentFile!!.mkdirs();writeBytes(ByteArray(bytes) { 42 }) }
    private fun sessions() = CacheSessions(temp.root,currentId)
    private fun old(path: String = "media.part", bytes: Int = 7) = file("storage-sessions/$oldId/editor/$path",bytes)
    @Test fun overlappingRootsDoNotDoubleCountPhysicalFiles() = runBlocking {
        file("nested/a",3);file("b",5)
        val usage = StorageFiles.usage(listOf(temp.root,File(temp.root,"nested"))) { StorageCategory.CACHE }
        assertTrue(usage.complete);assertEquals(8,usage.total);assertEquals(2,usage.files)
    }
    @Test fun independentIdenticalCopiesOccupySeparateBytes() = runBlocking {
        file("a",9);file("b",9)
        assertEquals(18,StorageFiles.usage(listOf(temp.root)) { StorageCategory.LIBRARY }.total)
    }
    @Test fun distributionAddsUpToMeasuredTotalWithoutPendingSubtotals() = runBlocking {
        file("original",12);file("cached",8)
        val usage = StorageFiles.usage(listOf(temp.root)) { if(it.name == "original") StorageCategory.LIBRARY else StorageCategory.CACHE }
        assertEquals(20,usage.total);assertEquals(12L,usage.bytes[StorageCategory.LIBRARY]);assertEquals(8L,usage.bytes[StorageCategory.CACHE])
    }
    @Test fun missingOptionalDirectoriesMeasureZero() = runBlocking {
        val usage = StorageFiles.usage(listOf(File(temp.root,"missing"))) { StorageCategory.OTHER }
        assertTrue(usage.complete);assertEquals(0,usage.total)
    }
    @Test fun traversalBudgetReportsPartialInsteadOfAnExactTotal() = runBlocking {
        file("a");file("b")
        assertFalse(StorageFiles.usage(listOf(temp.root),1) { StorageCategory.OTHER }.complete)
    }
    @Test fun depthBudgetDoesNotSilentlyOmitFiles() = runBlocking {
        file((1..42).joinToString("/") { "d" } + "/a")
        assertFalse(StorageFiles.usage(listOf(temp.root)) { StorageCategory.OTHER }.complete)
    }
    @Test fun traversalCooperatesWithCancellation() = runBlocking {
        repeat(4) { file("f$it") };var visited = 0
        val job = launch {
            StorageFiles.visit(listOf(temp.root)) { _,_ -> visited++;currentCoroutineContext().cancel() }
        }
        job.join();assertTrue(job.isCancelled);assertEquals(1,visited)
    }
    @Test fun currentEditorAndReviewSessionsAreProtected() = runBlocking {
        val sessions = sessions()
        file("storage-sessions/$currentId/editor/preview");file("storage-sessions/$currentId/shared/review")
        assertTrue(StorageFiles.plan(listOf(temp.root),sessions::retired).entries.isEmpty())
    }
    @Test fun priorEditorAndReviewCopiesCanBeReclaimed() = runBlocking {
        val sessions = sessions();old(bytes = 3);file("storage-sessions/$oldId/shared/0.media",5)
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        assertEquals(8,plan.bytes);assertEquals(2,plan.entries.size)
    }
    @Test fun unrecognizedNamespacesRemainUnknownAndUntouched() = runBlocking {
        val sessions = sessions()
        file("storage-sessions/$oldId/drafts/original")
        file("storage-sessions/not-a-session/editor/a")
        file("editor-output/legacy")
        assertTrue(StorageFiles.plan(listOf(temp.root),sessions::retired).entries.isEmpty())
    }
    @Test fun cleanupCannotReachOriginalsDraftsMasksOrSnapshots() = runBlocking {
        val sessions = sessions()
        val protected = listOf(file("media/originals/a"),file("editor/current/masks/a"),file("editor/discarded/original"),file("exports/snapshots/a"),file("media/recovery/a"))
        old();val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        assertEquals(7,StorageFiles.clean(plan,sessions::retired).deletedBytes)
        assertTrue(protected.all { it.isFile })
    }
    @Test fun confirmationDoesNotExpandToNewFiles() = runBlocking {
        val sessions = sessions();val first = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        val later = old("new.part")
        val result = StorageFiles.clean(plan,sessions::retired)
        assertEquals(7,result.deletedBytes);assertFalse(first.exists());assertTrue(later.exists())
    }
    @Test fun modifiedSizeIsPreservedAfterConfirmation() = runBlocking {
        val sessions = sessions();val target = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        target.appendBytes(byteArrayOf(1))
        val result = StorageFiles.clean(plan,sessions::retired)
        assertEquals(0,result.deletedBytes);assertEquals(1,result.skipped);assertFalse(result.complete);assertTrue(target.exists())
    }
    @Test fun modifiedTimestampIsPreservedAfterConfirmation() = runBlocking {
        val sessions = sessions();val target = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        assertTrue(target.setLastModified(target.lastModified()+10_000))
        assertEquals(0,StorageFiles.clean(plan,sessions::retired).deletedBytes)
        assertTrue(target.exists())
    }
    @Test fun mismatchedIdentityIsNeverDeleted() = runBlocking {
        val sessions = sessions();val target = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        val forged = plan.copy(entries = plan.entries.map { it.copy(key = "different-key") })
        assertEquals(0,StorageFiles.clean(forged,sessions::retired).deletedBytes);assertTrue(target.exists())
    }
    @Test fun disappearedFilesDoNotInflateReleasedBytes() = runBlocking {
        val sessions = sessions();val target = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired);assertTrue(target.delete())
        val result = StorageFiles.clean(plan,sessions::retired)
        assertEquals(0,result.deletedBytes);assertFalse(result.complete)
    }
    @Test fun reanalysisAndRetriesAreIdempotent() = runBlocking {
        val sessions = sessions();old()
        StorageFiles.clean(StorageFiles.plan(listOf(temp.root),sessions::retired),sessions::retired)
        val result = StorageFiles.clean(StorageFiles.plan(listOf(temp.root),sessions::retired),sessions::retired)
        assertTrue(result.complete);assertEquals(0,result.deletedBytes)
    }
    @Test fun cancellationKeepsCommittedDeletionAndConservesTheRemainder() = runBlocking {
        val sessions = sessions();repeat(4) { old("$it.part") }
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        var last = CacheResult()
        val job = launch {
            StorageFiles.clean(plan,sessions::retired) { last = it;cancel() }
        }
        job.join();assertTrue(job.isCancelled);assertEquals(1,last.deleted);assertEquals(7,last.deletedBytes)
        assertEquals(3,plan.entries.count { File(it.path).exists() })
    }
    @Test fun aPartialPlanRemainsPartialAfterSuccessfulDeletions() = runBlocking {
        val sessions = sessions();old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired).copy(complete = false)
        val result = StorageFiles.clean(plan,sessions::retired)
        assertEquals(7,result.deletedBytes);assertFalse(result.complete)
    }
    @Test fun nonCanonicalCapturedPathsAreRejectedEvenInsideAnAllowedSession() = runBlocking {
        val sessions = sessions();val target = old()
        val plan = StorageFiles.plan(listOf(temp.root),sessions::retired)
        val unnormalized = File(target.parentFile,"../editor/" + target.name).absolutePath
        val forged = plan.copy(entries = plan.entries.map { it.copy(path = unnormalized) })
        assertEquals(0,StorageFiles.clean(forged,sessions::retired).deletedBytes)
        assertTrue(target.isFile)
    }
    @Test fun forgedPlanCannotBypassTheRootAllowlist() = runBlocking {
        val sessions = sessions();val original = file("media/originals/a")
        val plan = StorageFiles.plan(listOf(temp.root)) { true }
        assertEquals(0,StorageFiles.clean(plan,sessions::retired).deletedBytes);assertTrue(original.exists())
    }
    private fun sticker(id: String, audio: Asset? = null) = Sticker(id,"Nombre",StickerType.ANIMATED,
        Asset("visual","hash","originals/v","image/webp",12,512,512,true),false,0,0,audio)
    @Test fun logicalResourceSizeIncludesAudioWithoutChangingVisualType() {
        val sound = Asset("a","sound","originals/a","audio/wav",8,0,0,false)
        val sticker = sticker("one",sound)
        assertEquals(20,stickerBytes(sticker));assertEquals(StickerType.ANIMATED,sticker.type)
    }
    @Test fun identicalVisualWithDifferentAudioHasIndependentLogicalSizes() {
        val first = sticker("one",Asset("a","a","originals/a","audio/wav",8,0,0,false))
        val second = sticker("two",Asset("b","b","originals/b","audio/wav",5,0,0,false))
        assertEquals(37,stickerBytes(first)+stickerBytes(second)) // Physical visual is still stored once.
    }
    @Test fun oneResourceReferencedTwiceCountsOncePerSticker() {
        val sound = sticker("one").asset
        assertEquals(12,stickerBytes(sticker("two",sound)))
    }
}
