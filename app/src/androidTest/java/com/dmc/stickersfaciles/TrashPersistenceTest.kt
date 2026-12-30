package com.dmc.stickersfaciles

import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*

class TrashPersistenceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var root: File
    private lateinit var db: LibraryDatabase
    private lateinit var store: PrivateMediaStore
    private lateinit var repo: RoomLibraryRepository
    private lateinit var source: File
    private var now = 1000L
    private fun repository(cold: Boolean = false, reason: RetentionReason = RetentionReason.FREE) =
        RoomLibraryRepository(db,store,context.contentResolver,clock = { now },coldCleanup = cold,retention = { reason })
    @Before fun setup() {
        root = File(context.cacheDir,"trash-test-" + UUID.randomUUID()).apply { mkdirs() }
        db = Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        store = PrivateMediaStore(File(root,"media"));repo = repository()
        source = File(root,"source.png")
        val bitmap = Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
        source.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) };bitmap.recycle()
    }
    @After fun cleanup() { db.close();root.deleteRecursively() }
    private suspend fun imported(): Sticker {
        repo.import(Uri.fromFile(source).toString())
        return repo.library.first().stickers.single()
    }
    @Test fun trashAndRestoreRetainIdentityFavoriteNameAndRelations() = runBlocking {
        val s = imported()
        repo.renameSticker(s.id,"Nombre");repo.favorite(setOf(s.id),true)
        repo.saveTag("tag","Etiqueta");repo.savePack("pack","Paquete")
        repo.label(setOf(s.id),"tag",true);repo.membership(setOf(s.id),"pack",true)
        val token = repo.moveToTrash(setOf(s.id))
        assertTrue(repo.library.first().stickers.isEmpty())
        assertTrue(repo.library.first().memberships.isEmpty())
        assertEquals(now,repo.trash.first().single().deletedAt)
        assertTrue(repo.file(s.asset.path).isFile)
        assertEquals(setOf(s.id),repo.restoreTrash(setOf(s.id),token).changed)
        val restored = repo.library.first()
        assertEquals(s.id,restored.stickers.single().id);assertEquals("Nombre",restored.stickers.single().name)
        assertTrue(restored.stickers.single().favorite);assertEquals(1,restored.labels.size);assertEquals(1,restored.memberships.size)
    }
    @Test fun removedPackAndTagAreNotRecreatedOnRestore() = runBlocking {
        val s = imported();repo.saveTag("tag","Etiqueta");repo.savePack("pack","Paquete")
        repo.label(setOf(s.id),"tag",true);repo.membership(setOf(s.id),"pack",true)
        repo.moveToTrash(setOf(s.id));repo.deletePack("pack");repo.deleteTag("tag")
        repo.restoreTrash(setOf(s.id))
        assertTrue(repo.library.first().packs.isEmpty());assertTrue(repo.library.first().tags.isEmpty())
        assertTrue(repo.library.first().memberships.isEmpty());assertTrue(repo.library.first().labels.isEmpty())
    }
    @Test fun reimportOffersExplicitRecoveryAndDoesNotRestoreOrDuplicateBytes() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        val outcome = repo.importDetailed(Uri.fromFile(source).toString())
        assertFalse(outcome.created);assertEquals(setOf(s.id),outcome.trashedIds)
        assertTrue(repo.library.first().stickers.isEmpty());assertEquals(1,db.libraryDao().assets().size)
        assertEquals(setOf(s.id),repo.trashConflicts.first())
    }
    @Test fun staleUndoCannotRestoreANewerDeletion() = runBlocking {
        val s = imported();val old = repo.moveToTrash(setOf(s.id))
        repo.restoreTrash(setOf(s.id));val latest = repo.moveToTrash(setOf(s.id))
        assertNotEquals(old,latest)
        assertTrue(repo.restoreTrash(setOf(s.id),old).changed.isEmpty())
        assertEquals(1,repo.trash.first().size)
    }
    @Test fun warmDeleteDefersBytesAndColdStartReclaimsOnlyUnreferencedMarkedMedia() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id));repo.deleteTrash(setOf(s.id))
        assertTrue(repo.trash.first().isEmpty());assertTrue(repo.file(s.asset.path).exists())
        assertNotNull(db.libraryDao().assets().single().pendingDeleteAt)
        val cold = repository(cold = true)
        cold.library.first()
        assertFalse(cold.file(s.asset.path).exists());assertTrue(db.libraryDao().assets().isEmpty())
        cold.maintainTrash();assertTrue(cold.library.first().stickers.isEmpty())
        assertTrue(source.exists())
    }
    @Test fun sharedVisualWithDifferentAudioKeepsBothOriginalAndOtherSound() = runBlocking {
        imported()
        val audio = File(root,"voice.wav")
        val pcm = ByteArray(9600)
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray());putInt(36+pcm.size);put("WAVEfmt ".toByteArray());putInt(16)
            putShort(1);putShort(1);putInt(48000);putInt(96000);putShort(2);putShort(16);put("data".toByteArray());putInt(pcm.size)
        }.array()
        audio.outputStream().use { it.write(header);it.write(pcm) }
        val firstId = UUID.randomUUID().toString()
        repo.saveEditedWithAudio(source,audio,firstId,"Sonido uno",false,emptySet(),emptySet())
        pcm[0] = 1
        audio.outputStream().use { it.write(header);it.write(pcm) }
        val secondId = UUID.randomUUID().toString()
        repo.saveEditedWithAudio(source,audio,secondId,"Sonido dos",false,emptySet(),emptySet())
        val before = repo.library.first().stickers
        val first = before.first { it.id == firstId }
        val secondBefore = before.first { it.id == secondId }
        assertEquals(first.asset.hash,secondBefore.asset.hash)
        assertNotEquals(first.audio!!.hash,secondBefore.audio!!.hash)
        val removed = before.filter { it.id != secondId }.map { it.id }.toSet()
        repo.moveToTrash(removed);repo.deleteTrash(removed)
        repository(true).library.first()
        val second = repo.library.first().stickers.single()
        assertEquals(secondId,second.id);assertNotNull(second.audio)
        assertTrue(repo.file(second.asset.path).isFile);assertTrue(repo.file(second.audio!!.path).isFile)
    }
    @Test fun draftAndUnknownRecoveryPreventColdReclamation() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id));repo.deleteTrash(setOf(s.id))
        repository(true,RetentionReason.DRAFT).library.first()
        assertTrue(repo.file(s.asset.path).exists())
        assertEquals("DRAFT",db.libraryDao().assets().single().pendingDeleteReason)
        repository(true,RetentionReason.RECOVERY_OR_UNKNOWN).library.first()
        assertTrue(repo.file(s.asset.path).exists())
    }
    @Test fun missingAndCorruptFilesDoNotFakeRestoreOrLoseMetadata() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        repo.file(s.asset.path).writeText("corrupt")
        assertEquals(setOf(s.id),repo.restoreTrash(setOf(s.id)).failed)
        assertEquals(s.id,repo.trash.first().single().id)
        repo.file(s.asset.path).delete()
        assertEquals(setOf(s.id),repo.restoreTrash(setOf(s.id)).failed)
        repo.importDetailed(Uri.fromFile(source).toString())
        assertEquals(setOf(s.id),repo.restoreTrash(setOf(s.id)).changed)
    }
    @Test fun expiryRespectsClockBoundaryAndKeepsDamagedRecoveryMetadata() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        now += TrashPolicy.RETENTION_MS - 1
        repo.maintainTrash();assertEquals(1,repo.trash.first().size)
        now++
        assertEquals(setOf(s.id),repo.maintainTrash().changed)
        assertTrue(repo.trash.first().isEmpty())
        assertTrue(repo.maintainTrash().changed.isEmpty())
    }
    @Test fun automaticExpiryRetainsCorruptRowsForRepair() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id));repo.file(s.asset.path).delete()
        now += TrashPolicy.RETENTION_MS
        assertEquals(setOf(s.id),repo.maintainTrash().failed);assertEquals(1,repo.trash.first().size)
    }
    @Test fun interruptionAfterUnlinkBeforeRowRemovalIsRecoverable() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id));repo.deleteTrash(setOf(s.id))
        repo.file(s.asset.path).delete() // Controlled crash-window fixture; never user data.
        repository(true).library.first()
        assertTrue(db.libraryDao().assets().isEmpty())
        val result = repo.importDetailed(Uri.fromFile(source).toString())
        assertTrue(result.created);assertEquals(1,repo.library.first().stickers.size)
    }
    @Test fun concurrentRestoreAndDeletionCommitOnlyOneOutcome() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        val start = CompletableDeferred<Unit>()
        val restored = async(Dispatchers.Default) { start.await();repo.restoreTrash(setOf(s.id)) }
        val deleted = async(Dispatchers.Default) { start.await();repo.deleteTrash(setOf(s.id)) }
        start.complete(Unit)
        val r = restored.await();val d = deleted.await()
        assertEquals(1,r.changed.size + d.changed.size)
        val active = repo.library.first().stickers
        if(r.changed.isNotEmpty()) assertEquals(s.id,active.single().id) else assertTrue(active.isEmpty())
        assertTrue(repo.trash.first().isEmpty())
        assertTrue(repo.file(s.asset.path).isFile) // Warm sessions never unlink shared handles.
    }
    @Test fun concurrentReimportAndDeletionNeverLeaveAnActiveRowWithoutItsBytes() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        val start = CompletableDeferred<Unit>()
        val imported = async(Dispatchers.Default) { start.await();repo.importDetailed(Uri.fromFile(source).toString()) }
        val deleted = async(Dispatchers.Default) { start.await();repo.deleteTrash(setOf(s.id)) }
        start.complete(Unit)
        val result = imported.await();deleted.await()
        val active = repo.library.first().stickers
        if(result.created) assertEquals(1,active.size) else assertEquals(setOf(s.id),result.trashedIds)
        active.forEach { assertTrue(repo.file(it.asset.path).isFile) }
        assertTrue(source.isFile)
    }
    @Test fun historicalSnapshotReferencesPreventOriginalReclamation() = runBlocking {
        val s = imported()
        val exports = db.exportDao()
        exports.insert(com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportPack(
            "pack","external",null,"Nombre","Editor",now,null))
        exports.insert(com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportSnapshot(
            "snapshot","pack",1,"tray.png","0".repeat(64),4,now,"PUBLISHED"))
        exports.insert(listOf(com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportSticker(
            "snapshot",0,s.id,"sticker.webp","1".repeat(64),10,512,512,"","",100,sourceHash = s.asset.hash)))
        val historical = exports.stickers("snapshot")
        repo.moveToTrash(setOf(s.id));repo.deleteTrash(setOf(s.id))
        repository(true).library.first()
        assertTrue(repo.file(s.asset.path).isFile)
        assertEquals("SNAPSHOT",db.libraryDao().assets().single().pendingDeleteReason)
        assertEquals(historical,exports.stickers("snapshot"))
        assertEquals("PUBLISHED",exports.snapshotById("snapshot")!!.state)
        val unknownAudio = historical.single().copy(position = 1,filename = "another.webp",sourceHash = "2".repeat(64),
            sound = com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportSound(
                "sound.ogg","3".repeat(64),10,"audio/ogg",1000,null))
        exports.insert(listOf(unknownAudio))
        assertTrue(db.libraryDao().snapshotReferences("9".repeat(64))) // Unknown historical sound provenance retains conservatively.
    }
    @Test fun staleExportSelectionCannotPrepareATrashedSticker() = runBlocking {
        val s = imported();repo.moveToTrash(setOf(s.id))
        val exports = com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportRepository(
            db,repo,com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportFiles(File(root,"exports")))
        try {
            exports.prepare(com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportRequest(
                listOf(s),"Paquete","Editor",mapOf(s.id to "😀"),emptyList(),null)) {}
            fail("Expected stale selection conflict")
        } catch(e: com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportFailure) {
            assertEquals(com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportIssue.CONFLICT,e.issue)
        }
        assertTrue(db.exportDao().packs().isEmpty())
        assertTrue(repo.file(s.asset.path).isFile)
    }
    @Test fun bulkDeletionAndRestorationAreIdempotent() = runBlocking {
        val s = imported()
        val other = UUID.randomUUID().toString()
        repo.saveEdited(source,other,"Copia",false,emptySet(),emptySet())
        val ids = setOf(s.id,other)
        repo.moveToTrash(ids);repo.moveToTrash(ids)
        assertEquals(2,repo.trash.first().size)
        repo.restoreTrash(ids);repo.restoreTrash(ids)
        assertEquals(2,repo.library.first().stickers.size)
        repo.moveToTrash(ids);repo.deleteTrash(ids);repo.deleteTrash(ids)
        assertTrue(repo.trash.first().isEmpty())
    }
}
