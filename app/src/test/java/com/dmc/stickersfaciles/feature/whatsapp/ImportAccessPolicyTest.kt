package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ImportAccessPolicyTest {
    private val own = "com.dmc.stickersfaciles"
    @Test fun api29RequiresOnlyLegacyImagesPermission() {
        assertEquals(listOf("android.permission.READ_EXTERNAL_STORAGE"),indexedImagePermissions(29))
        assertEquals(ImageAccess.NONE,indexedImageAccess(29,false,true,true))
        assertEquals(ImageAccess.FULL,indexedImageAccess(29,true,false,false))
    }
    @Test fun api33DoesNotMistakeLegacyPermissionForMediaAccess() {
        assertEquals(listOf("android.permission.READ_MEDIA_IMAGES"),indexedImagePermissions(33))
        assertEquals(ImageAccess.NONE,indexedImageAccess(33,true,false,true))
        assertEquals(ImageAccess.FULL,indexedImageAccess(33,false,true,false))
    }
    @Test fun api34SelectedIsPartialAndFullPermissionTakesPriority() {
        assertEquals(ImageAccess.PARTIAL,indexedImageAccess(34,false,false,true))
        assertEquals(ImageAccess.FULL,indexedImageAccess(34,false,true,true))
        assertEquals(ImageAccess.NONE,indexedImageAccess(34,true,false,false))
    }
    @Test fun imageSearchNeverRequestsAudioVideoWriteOrAllFilesPermissions() {
        (29..40).forEach { api ->
            val permissions = indexedImagePermissions(api)
            assertTrue(permissions.none { "WRITE" in it || "AUDIO" in it || "VIDEO" in it || "MANAGE" in it })
        }
        assertTrue("android.permission.READ_MEDIA_VISUAL_USER_SELECTED" in indexedImagePermissions(34))
    }
    @Test fun descriptorsKeepConsumerAndBusinessIndependent() {
        assertNotEquals(IndexedSources.uri(SourceClient.CONSUMER), IndexedSources.uri(SourceClient.BUSINESS))
        SourceClient.entries.forEach { assertEquals(it, IndexedSources.client(IndexedSources.uri(it))) }
    }
    @Test fun arbitraryMediaUriIsNotAnIndexedSource() {
        listOf("content://media/external/images/media", "content://media/external/images/media?sticker_source=CONSUMER&x=1",
            IndexedSources.uri(SourceClient.CONSUMER) + "#x").forEach { assertNull(IndexedSources.client(it)) }
    }
    @Test fun pathsAreExactNotStorageWidePrefixes() {
        val path = IndexedSources.paths(SourceClient.CONSUMER).first()
        assertTrue(IndexedSources.acceptsPath(SourceClient.CONSUMER, path))
        listOf(path + "Other/", path.dropLast(1), "DCIM/", null).forEach { assertFalse(IndexedSources.acceptsPath(SourceClient.CONSUMER, it)) }
    }
    @Test fun consumerPathsDoNotSelectBusinessImages() {
        IndexedSources.paths(SourceClient.BUSINESS).forEach { assertFalse(IndexedSources.acceptsPath(SourceClient.CONSUMER, it)) }
    }
    @Test fun partialIndexedAccessCannotScheduleAutomaticWork() {
        val source = Source("id", SourceClient.CONSUMER, IndexedSources.uri(SourceClient.CONSUMER), "", AccessState.TEMPORARY, false, true, 0, null, null, null)
        assertFalse(shouldSchedule(source))
        assertFalse(shouldScanOnOpen(source, SyncOptions(), Long.MAX_VALUE))
    }
    @Test fun indexedFullAccessStillNeedsExplicitAutomaticChoice() {
        val source = Source("id", SourceClient.CONSUMER, IndexedSources.uri(SourceClient.CONSUMER), "", AccessState.READY, true, false, 0, null, null, null)
        assertFalse(shouldSchedule(source))
        assertTrue(shouldSchedule(source.copy(automatic = true)))
    }
    @Test fun onlySendAndMultipleAreAccepted() {
        assertTrue(SharedImportPolicy.acceptsAction("android.intent.action.SEND"))
        assertTrue(SharedImportPolicy.acceptsAction("android.intent.action.SEND_MULTIPLE"))
        listOf(null, "android.intent.action.VIEW", "android.intent.action.EDIT").forEach { assertFalse(SharedImportPolicy.acceptsAction(it)) }
    }
    @Test fun rawFilesLinksAndMalformedUrisAreRejected() {
        listOf("file:///private", "https://example.com/sticker", "content:///file", "content://", "not a uri").forEach {
            assertFalse(SharedImportPolicy.acceptsUri(it, own))
        }
    }
    @Test fun ownProvidersAndEncodedAliasesAreRejected() {
        listOf("content://$own/private", "content://$own.stickers/stickers_asset/a/b",
            "content://COM.DMC.STICKERSFACILES.private/a", "content://user%40com.dmc.stickersfaciles/a",
            "content://%63om.dmc.stickersfaciles.private/a").forEach { assertFalse(SharedImportPolicy.acceptsUri(it, own)) }
    }
    @Test fun userInfoAndFragmentCannotChangeUriMeaning() {
        listOf("content://user@fixture/file", "content://fixture/file#other").forEach { assertFalse(SharedImportPolicy.acceptsUri(it, own)) }
    }
    @Test fun legitimateProviderDocumentsRetainTheirQuery() {
        assertTrue(SharedImportPolicy.acceptsUri("content://fixture/documents/a%3Ab?token=opaque", own))
    }
    @Test fun repeatedClipAndStreamKeepFirstOrder() {
        assertEquals(listOf("content://fixture/b", "content://fixture/a"),
            SharedImportPolicy.selection(listOf("content://fixture/b", "content://fixture/a", "content://fixture/b"), own))
    }
    @Test fun emptyShareIsRejected() { assertThrows(IllegalArgumentException::class.java) { SharedImportPolicy.selection(emptyList(), own) } }
    @Test fun oversizedBatchDoesNotSilentlyDropMembers() {
        assertThrows(IllegalArgumentException::class.java) { SharedImportPolicy.selection((0..30).map { "content://fixture/$it" }, own) }
    }
    @Test fun mixedUnauthorizedUrisRejectTheBatch() {
        assertThrows(IllegalArgumentException::class.java) { SharedImportPolicy.selection(listOf("content://fixture/a", "file:///x"), own) }
    }
    @Test fun sizeBoundariesDoNotOverflow() {
        assertTrue(SharedImportPolicy.fits(SharedImportPolicy.MAX_FILE_BYTES, SharedImportPolicy.MAX_FILE_BYTES))
        assertFalse(SharedImportPolicy.fits(SharedImportPolicy.MAX_FILE_BYTES + 1, 0))
        assertFalse(SharedImportPolicy.fits(1, SharedImportPolicy.MAX_BATCH_BYTES))
        assertFalse(SharedImportPolicy.fits(Long.MAX_VALUE, Long.MAX_VALUE))
        assertFalse(SharedImportPolicy.fits(0, 0))
    }
    @Test fun exactlyOneVisualAndAudioCanBePairedExplicitly() {
        assertTrue(sharedPair(listOf(SharedKind.IMAGE, SharedKind.AUDIO)))
        assertTrue(sharedPair(listOf(SharedKind.AUDIO, SharedKind.VIDEO)))
    }
    @Test fun ambiguousAudioAssociationsAreNotGuessed() {
        listOf(listOf(SharedKind.AUDIO), listOf(SharedKind.IMAGE, SharedKind.IMAGE, SharedKind.AUDIO),
            listOf(SharedKind.IMAGE, SharedKind.AUDIO, SharedKind.AUDIO), listOf(SharedKind.INVALID, SharedKind.AUDIO)).forEach { assertFalse(sharedPair(it)) }
    }
    @Test fun boundedCopyPreservesHashAndBytes() = runTest {
        val bytes = ByteArray(100_000) { (it % 251).toByte() }
        val output = ByteArrayOutputStream()
        val hash = copyImport(ByteArrayInputStream(bytes), output, bytes.size.toLong())
        assertArrayEquals(bytes, output.toByteArray())
        assertEquals(64, hash.length)
        assertEquals(hash, copyImport(ByteArrayInputStream(bytes), ByteArrayOutputStream(), bytes.size.toLong()))
    }
    @Test fun falseMetadataCannotBypassCopyBudget() = runTest {
        val output = ByteArrayOutputStream()
        try { copyImport(ByteArrayInputStream(ByteArray(65_537)), output, 65_536); fail() }
        catch (_: ImportBudgetExceeded) { assertTrue(output.size() <= 65_536) }
    }
    @Test fun cancelledCopyDoesNotPublishLaterBlocks() = runTest {
        val output = ByteArrayOutputStream()
        val job = launch {
            val ownJob = currentCoroutineContext()[Job]!!
            val input = object : ByteArrayInputStream(ByteArray(128_000)) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    val read = super.read(buffer, offset, length)
                    ownJob.cancel()
                    return read
                }
            }
            copyImport(input, output)
            fail("cancelled work completed")
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(65_536, output.size())
    }
}
