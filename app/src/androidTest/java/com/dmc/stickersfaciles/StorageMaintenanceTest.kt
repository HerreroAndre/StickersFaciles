package com.dmc.stickersfaciles

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.core.library.RetentionReason
import com.dmc.stickersfaciles.core.storage.*
import com.dmc.stickersfaciles.feature.storage.StorageRepository
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*

/** Controlled private fixtures only; compiled by the agent, never executed automatically. */
class StorageMaintenanceTest {
    private lateinit var root: File
    private lateinit var context: Context
    private lateinit var db: LibraryDatabase
    private lateinit var lib: RoomLibraryRepository
    private lateinit var sessions: CacheSessions
    private lateinit var storage: StorageRepository
    private lateinit var source: File
    @Before fun setup() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        root = File(target.cacheDir,"storage-test-" + UUID.randomUUID()).apply { mkdirs() }
        context = object : ContextWrapper(target) {
            override fun getDataDir() = root
            override fun getFilesDir() = File(root,"files")
            override fun getNoBackupFilesDir() = File(root,"private")
            override fun getCacheDir() = File(root,"cache")
            override fun getCodeCacheDir() = File(root,"code")
        }
        db = Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        lib = RoomLibraryRepository(db,PrivateMediaStore(File(context.noBackupFilesDir,"media")),context.contentResolver,
            retention = { RetentionReason.FREE })
        sessions = CacheSessions(context.cacheDir)
        storage = StorageRepository(context,db,lib,sessions)
        source = File(root,"fixture.png")
        val bitmap = Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
    }
    @After fun cleanup() { db.close();root.deleteRecursively() }
    private suspend fun imported() = run {
        lib.import(Uri.fromFile(source).toString());lib.library.first().stickers.single()
    }
    @Test fun quickAnalysisDoesNotPretendToCheckContentAndReimportRepairsIt() = runBlocking {
        val s = imported()
        lib.file(s.asset.path).writeBytes(ByteArray(s.asset.bytes.toInt()))
        assertEquals(1,lib.storageAudit(false).states[MediaUse.IN_USE])
        assertEquals(1,lib.storageAudit(true).states[MediaUse.DAMAGED])
        assertEquals(s.id,lib.library.first().stickers.single().id)
        lib.importDetailed(Uri.fromFile(source).toString())
        assertEquals(1,lib.storageAudit(true).states[MediaUse.IN_USE])
        lib.file(s.asset.path).delete()
        assertEquals(1,lib.storageAudit(false).states[MediaUse.MISSING])
        assertEquals(s.id,lib.library.first().stickers.single().id)
        val unregistered = File(context.noBackupFilesDir,"media/originals/nested/" + s.asset.hash)
        unregistered.parentFile!!.mkdirs();source.copyTo(unregistered)
        assertEquals(1,storage.read(false) { _,_ -> }.unknownOriginals)
        assertTrue(unregistered.isFile)
    }
    @Test fun sharedVisualAudioOrderingAndTrashDoNotDoubleCountStoredBytes() = runBlocking {
        val first = imported();val audio = File(root,"sound.wav")
        val pcm = ByteArray(9600)
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray());putInt(36+pcm.size);put("WAVEfmt ".toByteArray());putInt(16)
            putShort(1);putShort(1);putInt(48000);putInt(96000);putShort(2);putShort(16);put("data".toByteArray());putInt(pcm.size)
        }.array()
        audio.outputStream().use { it.write(header);it.write(pcm) }
        val other = UUID.randomUUID().toString()
        lib.saveEditedWithAudio(source,audio,other,"Sonoro",true,emptySet(),emptySet())
        val report = storage.read(false) { _,_ -> }
        assertEquals(first.asset.bytes * 2 + audio.length(),report.media.logicalBytes)
        assertEquals(first.asset.bytes + audio.length(),report.usage.bytes[StorageCategory.LIBRARY])
        assertEquals(other,report.media.largest.first().id)
        lib.moveToTrash(setOf(first.id))
        val after = storage.read(false) { _,_ -> }
        assertEquals(1,after.media.trashCount);assertEquals(report.usage.bytes[StorageCategory.LIBRARY],after.usage.bytes[StorageCategory.LIBRARY])
        assertEquals(first.asset.bytes+audio.length(),after.media.logicalBytes)
    }
    @Test fun cacheGateProtectsActiveReadersAndOnlyConfirmedRetiredFilesAreCleaned() = runBlocking {
        val s = imported()
        LocalImageLoader.load(lib.file(s.asset.path),false,context.resources)
        val active = File(sessions.directory("editor"),"active.part").apply { parentFile!!.mkdirs();writeBytes(ByteArray(5)) }
        val old = File(sessions.root,UUID.randomUUID().toString()+"/shared/review.media").apply { parentFile!!.mkdirs();writeBytes(ByteArray(11)) }
        val draft = File(context.noBackupFilesDir,"editor/discarded/masks/needed.bin").apply { parentFile!!.mkdirs();writeBytes(ByteArray(9)) }
        val entered = CompletableDeferred<Unit>();val release = CompletableDeferred<Unit>()
        val reader = launch { LocalImageLoader.withCacheAccess { entered.complete(Unit);release.await() } }
        entered.await()
        val planning = async { storage.cachePlan() }
        yield();assertFalse(planning.isCompleted)
        release.complete(Unit);reader.join()
        val plan = planning.await()
        assertTrue(plan.entries.isNotEmpty())
        val result = storage.clean(plan) {}
        assertTrue(result.complete);assertEquals(plan.bytes,result.deletedBytes)
        assertFalse(old.exists());assertTrue(active.isFile);assertTrue(draft.isFile);assertTrue(lib.file(s.asset.path).isFile)
        assertEquals(0,storage.clean(storage.cachePlan()) {}.deletedBytes)
    }
    @Test fun historicalSnapshotCorruptionIsReportedAndNeverCleanedOrRewritten() = runBlocking {
        imported()
        val id = "a".repeat(32)
        val folder = File(context.noBackupFilesDir,"exports/snapshots/$id").apply { mkdirs() }
        val iconName = "s_${id}_icon.png"
        val icon = File(folder,iconName).apply { writeBytes(ByteArray(12)) }
        val files = ExportFiles(File(context.noBackupFilesDir,"exports"))
        db.exportDao().insert(ExportPack("p","external",null,"Nombre","Editor",1,id))
        db.exportDao().insert(ExportSnapshot(id,"p",1,iconName,files.hash(icon),12,1,"PUBLISHED"))
        assertEquals(0,storage.read(true) { _,_ -> }.exportProblems)
        icon.writeBytes(ByteArray(12) { 1 })
        assertEquals(1,storage.read(true) { _,_ -> }.exportProblems)
        storage.clean(storage.cachePlan()) {}
        assertTrue(icon.isFile);assertTrue(icon.readBytes().all { it == 1.toByte() })
        assertEquals("PUBLISHED",db.exportDao().snapshotById(id)!!.state)
    }
}
