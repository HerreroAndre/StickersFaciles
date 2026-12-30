package com.dmc.stickersfaciles

import android.net.Uri
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class SyncPersistenceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: LibraryDatabase
    private lateinit var files: File
    private lateinit var documents: Documents
    private lateinit var scanner: SourceScanner
    private lateinit var jobs: Jobs
    private lateinit var repo: RoomSyncRepository
    private class Jobs : SyncJobs {
        val periodic = mutableSetOf<String>()
        val scans = mutableSetOf<String>()
        override suspend fun periodic(source: Source, options: SyncOptions) { if (shouldSchedule(source)) periodic += periodicName(source.id) else periodic -= periodicName(source.id) }
        override suspend fun request(id: String, automatic: Boolean, force: Boolean) { scans += scanName(id) }
        override suspend fun cancel(id: String) { periodic -= periodicName(id); scans -= scanName(id) }
        override suspend fun stopScan(id: String) { scans -= scanName(id) }
    }
    private class Documents : DocumentSource {
        var rows = (0..29).map { DocumentInfo(it.toString().padStart(5, '0'), "content://fixture/$it", "Sticker", 10, 20) }
        var reads = 0
        var blocked: String? = null
        var revoked = false
        var unavailable = false
        var enumerationUnavailable = false
        var persisted = true
        var changing: String? = null
        var unsupported: String? = null
        var hashPrefix = "hash"
        override suspend fun access(tree: String): FolderInfo {
            if (revoked) throw SecurityException()
            if (unavailable) throw java.io.IOException()
            return FolderInfo("Autorizada", persisted)
        }
        override suspend fun page(tree: String, after: String?, limit: Int): DocumentPage {
            if (enumerationUnavailable) throw java.io.IOException()
            return selectDocumentPage(rows.asSequence(), after, limit)
        }
        override suspend fun inspect(document: DocumentInfo): DocumentInspection {
            if (document.id == blocked) awaitCancellation()
            if (document.id == changing) throw ChangingDocument()
            if (document.id == unsupported) throw UnsupportedDocument()
            reads++
            return DocumentInspection(hashPrefix + document.id, "image/webp", false, 10)
        }
    }
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        files = File(context.cacheDir, "sync-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        documents = Documents(); jobs = Jobs()
        scanner = SourceScanner(db, documents, now = { 1000L })
        repo = RoomSyncRepository(context, db, documents, scanner, jobs, RoomLibraryRepository(db, PrivateMediaStore(File(files, "media")), context.contentResolver))
    }
    @After fun cleanup() { db.close(); files.deleteRecursively() }
    private suspend fun source(id: String = "source", client: String = "CONSUMER"): SourceRow =
        SourceRow(id, client, "content://fixture/tree/root", "Fuente", "READY", true, true, 1, 100, null, null).also { db.syncDao().source(it) }

    @Test fun partialScanCheckpointsResumeAndSkipRecentUnchangedBytes() = runBlocking {
        source()
        assertEquals(BatchResult.MORE, scanner.batch("source", false, false))
        assertEquals(25, db.syncDao().candidates().size)
        assertEquals(100L, db.syncDao().source("source")!!.lastComplete)
        assertEquals("00024", db.syncDao().source("source")!!.checkpoint)
        assertEquals(BatchResult.COMPLETE, scanner.batch("source", false, false))
        assertEquals(30, db.syncDao().candidates().size)
        assertNull(db.syncDao().source("source")!!.checkpoint)
        assertEquals(1000L, db.syncDao().source("source")!!.lastComplete)
        val reads = documents.reads
        scanner.batch("source", false, false); scanner.batch("source", false, false)
        assertEquals(reads, documents.reads)
    }
    @Test fun cancellationKeepsCommittedDocumentsAndLastCompleteBaseline() = runBlocking {
        source()
        documents.blocked = "00003"
        val scan = launch { scanner.batch("source", false, true) }
        while (db.syncDao().source("source")!!.checkpoint != "00002") yield()
        scan.cancelAndJoin()
        assertEquals(3, db.syncDao().candidates().size)
        assertEquals(100L, db.syncDao().source("source")!!.lastComplete)
        documents.blocked = null
        scanner.batch("source", false, true)
        scanner.batch("source", false, true)
        assertEquals(30, db.syncDao().candidates().size)
    }
    @Test fun duplicateSourcesAndIgnoredHashesStaySuppressed() = runBlocking {
        documents.rows = documents.rows.take(1)
        source(); source("business", "BUSINESS")
        scanner.batch("source", false, true); scanner.batch("business", false, true)
        assertEquals(1, db.syncDao().candidates().count { it.state == "PENDING" })
        val pending = db.syncDao().candidates().first { it.state == "PENDING" }
        repo.ignore(setOf(pending.id))
        scanner.batch("business", false, true)
        assertTrue(db.syncDao().candidates().all { it.state == "IGNORED" })
        documents.hashPrefix = "changed"
        scanner.batch("source", false, true)
        assertEquals(1, db.syncDao().candidates().count { it.state == "PENDING" })
    }
    @Test fun representativesStayStableUntilTheirSourceIsUnlinked() = runBlocking {
        documents.rows = documents.rows.take(1)
        source(); source("business", "BUSINESS")
        scanner.batch("source", false, true); scanner.batch("business", false, true)
        val selected = db.syncDao().candidates().single { it.state == "PENDING" }
        repo.settle()
        assertEquals(selected.id, db.syncDao().candidates().single { it.state == "PENDING" }.id)
        repo.unlink("source")
        assertEquals("business", db.syncDao().candidates().single { it.state == "PENDING" }.sourceId)
    }
    @Test fun revokedAccessStopsAutomaticWorkAndTransientErrorsCanRetry() = runBlocking {
        source()
        documents.revoked = true
        assertEquals(BatchResult.STOP, scanner.batch("source", true, false))
        assertEquals("REVOKED", db.syncDao().source("source")!!.access)
        assertFalse(shouldSchedule(db.syncDao().source("source")!!.model()))
        documents.revoked = false
        source()
        documents.unavailable = true
        assertEquals(BatchResult.RETRY, scanner.batch("source", false, false))
        assertEquals(100L, db.syncDao().source("source")!!.lastComplete)
    }
    @Test fun automaticCanBeDisabledEvenWhenProviderIsRevoked() = runBlocking {
        source()
        jobs.periodic(db.syncDao().source("source")!!.model(), SyncOptions())
        documents.revoked = true
        repo.automatic("source", false)
        assertFalse(db.syncDao().source("source")!!.automatic)
        assertTrue(jobs.periodic.isEmpty())
    }
    @Test fun unstableAndUnsupportedFilesDoNotDiscardValidBatchMembers() = runBlocking {
        source(); documents.rows = documents.rows.take(3)
        documents.changing = "00000"; documents.unsupported = "00001"
        scanner.batch("source", false, true)
        assertEquals(setOf("RETRY", "UNSUPPORTED", "PENDING"), db.syncDao().candidates().map { it.state }.toSet())
    }
    @Test fun sourceNormalizationSettingsAndJobCancellationPersist() = runBlocking {
        repo.link(SourceClient.CONSUMER, "content://fixture/tree/root", android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val id = db.syncDao().sources().single().id
        assertEquals("content://fixture/tree/root", db.syncDao().source(id)!!.uri)
        repo.automatic(id, true); repo.automatic(id, true)
        assertEquals(setOf(periodicName(id)), jobs.periodic)
        repo.options(SyncOptions(180, false, false))
        assertEquals(180L, db.syncDao().options()!!.intervalMinutes)
        repo.automatic(id, false)
        assertTrue(jobs.periodic.isEmpty()); assertTrue(jobs.scans.isEmpty())
        repo.unlink(id)
        assertTrue(db.syncDao().sources().isEmpty())
    }
    @Test fun selectedImportUsesRealImporterAndUnlinkPreservesLibrary() = runBlocking {
        source()
        val png = File(files, "input.png")
        Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888).let { bitmap ->
            png.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
        }
        val row = CandidateRow("candidate", "source", "doc", Uri.fromFile(png).toString(), "Foto", "image/png", png.length(), 20, "old-hash", 1, 1, "PENDING", false)
        db.syncDao().candidate(row)
        var result = ImportSummary()
        repo.importSelected(setOf(row.id)) { result = it }
        assertEquals(1, result.imported)
        val sticker = db.libraryDao().stickers().single()
        assertEquals("IMPORTED", db.syncDao().candidate(row.id)!!.state)
        assertEquals(sticker.asset.hash, db.syncDao().candidate(row.id)!!.hash)
        assertEquals("IMPORTED", db.syncDao().content(sticker.asset.hash)!!.decision)
        repo.unlink("source")
        assertEquals(1, db.libraryDao().stickers().size)
        assertTrue(File(files, "media/" + sticker.asset.path).exists())
        assertTrue(png.exists())
    }
    @Test fun failedReplacementPreservesPreviousSourceCandidatesAndScheduledWork() = runBlocking {
        source()
        scanner.batch("source", false, true)
        jobs.periodic(db.syncDao().source("source")!!.model(), SyncOptions())
        val previous = db.syncDao().source("source")
        val candidates = db.syncDao().candidates()
        documents.enumerationUnavailable = true
        try { repo.link(SourceClient.CONSUMER, "content://fixture/tree/replacement", android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); fail() }
        catch (_: java.io.IOException) {}
        assertEquals(previous, db.syncDao().source("source"))
        assertEquals(candidates, db.syncDao().candidates())
        assertEquals(setOf(periodicName("source")), jobs.periodic)
    }
    @Test fun temporaryLinkAllowsManualScanButNotAutomaticScheduling() = runBlocking {
        documents.persisted = false
        repo.link(SourceClient.CONSUMER, "content://fixture/tree/root", android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val linked = db.syncDao().sources().single()
        assertEquals("TEMPORARY", linked.access)
        assertFalse(linked.persisted)
        assertFalse(linked.automatic)
        assertTrue(jobs.periodic.isEmpty())
        assertEquals(setOf(scanName(linked.id)), jobs.scans)
        assertEquals(BatchResult.MORE, scanner.batch(linked.id, false, true))
    }
    @Test fun relinkingSameTreeKeepsIdentityAndCandidates() = runBlocking {
        source()
        scanner.batch("source", false, true)
        val candidates = db.syncDao().candidates()
        repo.link(SourceClient.CONSUMER, "content://fixture/tree/root", android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals("source", db.syncDao().sources().single().id)
        assertEquals(candidates, db.syncDao().candidates())
        assertEquals(setOf(scanName("source")), jobs.scans)
    }

    @Test fun indexedSourcesUseSameCandidatesAndRetainIdentityOnRelink() = runBlocking {
        val uri = IndexedSources.uri(SourceClient.CONSUMER)
        repo.link(SourceClient.CONSUMER, uri, 1)
        val initial = db.syncDao().sources().single()
        assertEquals(uri, initial.uri)
        assertEquals(BatchResult.MORE, scanner.batch(initial.id, false, true))
        val candidates = db.syncDao().candidates()
        repo.link(SourceClient.CONSUMER, uri, 1)
        assertEquals(initial.id, db.syncDao().sources().single().id)
        assertEquals(candidates, db.syncDao().candidates())
    }
    @Test fun indexedDescriptorCannotBeLinkedToAnotherClient() = runBlocking {
        source()
        try { repo.link(SourceClient.BUSINESS, IndexedSources.uri(SourceClient.CONSUMER), 1); fail() }
        catch (_: IllegalArgumentException) {}
        assertEquals("source", db.syncDao().sources().single().id)
    }
    @Test fun failedIndexedReplacementPreservesAuthorizedTreeAndCheckpoint() = runBlocking {
        source()
        scanner.batch("source", false, true)
        val before = db.syncDao().source("source")
        val candidates = db.syncDao().candidates()
        documents.enumerationUnavailable = true
        try { repo.link(SourceClient.CONSUMER, IndexedSources.uri(SourceClient.CONSUMER), 1); fail() }
        catch (_: java.io.IOException) {}
        assertEquals(before, db.syncDao().source("source"))
        assertEquals(candidates, db.syncDao().candidates())
    }
    @Test fun partialIndexedAccessDisablesPeriodicButAllowsManualCandidates() = runBlocking {
        documents.persisted = false
        repo.link(SourceClient.CONSUMER, IndexedSources.uri(SourceClient.CONSUMER), 1)
        val source = db.syncDao().sources().single()
        assertFalse(source.persisted)
        assertTrue(jobs.periodic.isEmpty())
        assertEquals(BatchResult.MORE, scanner.batch(source.id, false, true))
        documents.revoked = true
        assertEquals(BatchResult.STOP, scanner.batch(source.id, false, true))
        assertEquals("REVOKED",db.syncDao().source(source.id)!!.access)
        assertEquals(25,db.syncDao().candidates().size)
    }

    @Test fun metadataDoesNotClaimAHashAndTreeNormalizationRejectsNonTreePaths() {
        listOf("file:///private", "content://fixture/not-a-tree", "content://fixture/tree/root?x=1").forEach {
            try { normalizedTree(it); fail() } catch (_: IllegalArgumentException) {}
        }
    }
}
