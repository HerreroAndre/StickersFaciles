package com.dmc.stickersfaciles

import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.graphics.*
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class ExportPersistenceProviderTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block: suspend (LibraryDatabase, RoomLibraryRepository, ExportRepository, File) -> Unit) = runBlocking {
        val root=File(context.cacheDir,"exports-test-"+UUID.randomUUID()).also { it.mkdir() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        try {
            val library=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
            val repo=ExportRepository(db,library,ExportFiles(File(root,"exports")))
            for (i in 0..2) {
                val source=File(root,"source-$i.png")
                val b=Bitmap.createBitmap(80+i*10,40,Bitmap.Config.ARGB_8888)
                Canvas(b).drawColor(listOf(Color.RED,Color.GREEN,Color.BLUE)[i])
                source.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }; b.recycle()
                library.import(Uri.fromFile(source).toString())
            }
            block(db,library,repo,root)
        } finally { db.close(); root.deleteRecursively() }
    }
    private suspend fun prepare(library: RoomLibraryRepository, repo: ExportRepository): String {
        val stickers=library.library.first().stickers
        return repo.prepare(ExportRequest(stickers,"Paquete","Stickers Faciles",stickers.associate { it.id to "😀" },listOf(stickers.first().id),null)) {}.single()
    }
    private fun provider(db: LibraryDatabase, repo: ExportRepository): ProductionStickerProvider =
        ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY; exported=true }) }
    private fun uri(path:String)=Uri.parse("content://${ExportProfile.AUTHORITY}/$path")
    @Test fun preparedIsPrivateAndPublicationIsCompleteWithStableIdentity() = fixture { db,library,repo,_ ->
        val id=prepare(library,repo)
        val b=requireNotNull(repo.bundle(id))
        assertEquals("PREPARED",b.snapshot.state); assertNull(b.pack.publishedSnapshot)
        val p=provider(db,repo)
        p.query(uri("metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        assertThrows(java.io.FileNotFoundException::class.java) { p.openFile(uri("stickers_asset/${b.pack.externalId}/${b.stickers.first().filename}"),"r") }
        repo.publish(id)
        repo.publish(id)
        val published=requireNotNull(repo.bundle(id))
        assertEquals(b.pack.externalId,published.pack.externalId); assertEquals(b.snapshot.id,published.pack.publishedSnapshot)
        p.query(uri("metadata/${b.pack.externalId}"),null,null,null,null).use {
            assertEquals(ProductionStickerProvider.METADATA.toList(),it.columnNames.toList())
            assertTrue(it.moveToFirst()); assertEquals("1",it.getString(it.getColumnIndexOrThrow("image_data_version")))
        }
        p.query(uri("stickers/${b.pack.externalId}"),null,null,null,null).use {
            assertEquals(ProductionStickerProvider.STICKERS.toList(),it.columnNames.toList()); assertEquals(3,it.count)
        }
        val asset=uri("stickers_asset/${b.pack.externalId}/${b.stickers.first().filename}")
        assertEquals("image/webp",p.getType(asset))
        p.openAssetFile(asset,"r").use { assertEquals(b.stickers.first().bytes,it.length) }
    }
    @Test fun localChangesAndIndependentSnapshotsDoNotModifyPublishedBytes() = fixture { _,library,repo,_ ->
        val id=prepare(library,repo); repo.publish(id)
        val old=requireNotNull(repo.bundle(id))
        val bytes=repo.files.resource(old.snapshot,old.stickers.first().filename).readBytes()
        val s=library.library.first().stickers.first()
        library.renameSticker(s.id,"Otro nombre")
        library.savePack(null,"Paquete local")
        val local=library.library.first().packs.first()
        library.membership(setOf(s.id),local.id,true); library.deletePack(local.id)
        val second=prepare(library,repo)
        assertNotEquals(old.pack.externalId,repo.bundle(second)?.pack?.externalId)
        assertArrayEquals(bytes,repo.files.resource(old.snapshot,old.stickers.first().filename).readBytes())
        assertTrue(repo.integrity(old)); assertEquals("PUBLISHED",repo.bundle(id)?.snapshot?.state)
    }
    @Test fun providerRejectsUnknownTraversalQueriesAndEveryWriteMode() = fixture { db,library,repo,_ ->
        val id=prepare(library,repo); repo.publish(id)
        val b=requireNotNull(repo.bundle(id)); val p=provider(db,repo)
        for (path in listOf("metadata?x=y","metadata#frag","metadata/%2e%2e","stickers_asset/${b.pack.externalId}/../x","stickers_asset/${b.pack.externalId}/%252e%252e","originals/x")) {
            assertThrows(IllegalArgumentException::class.java) { p.query(uri(path),null,null,null,null) }
        }
        assertThrows(IllegalArgumentException::class.java) { p.query(Uri.parse("content://wrong/metadata"),null,null,null,null) }
        assertThrows(IllegalArgumentException::class.java) { p.query(uri("metadata"),arrayOf("path"),null,null,null) }
        assertThrows(IllegalArgumentException::class.java) { p.query(uri("metadata"),null,"1=1",null,null) }
        assertThrows(IllegalArgumentException::class.java) { p.query(uri("metadata"),null,null,emptyArray(),null) }
        assertThrows(IllegalArgumentException::class.java) { p.query(uri("metadata"),null,null,null,"id") }
        val asset=uri("stickers_asset/${b.pack.externalId}/${b.stickers.first().filename}")
        for (mode in listOf("w","rw","wa","rwt","wt")) assertThrows(IllegalArgumentException::class.java) { p.openFile(asset,mode) }
        assertThrows(UnsupportedOperationException::class.java) { p.insert(uri("metadata"),ContentValues()) }
        assertThrows(UnsupportedOperationException::class.java) { p.update(uri("metadata"),null,null,null) }
        assertThrows(UnsupportedOperationException::class.java) { p.delete(uri("metadata"),null,null) }
        assertThrows(java.io.FileNotFoundException::class.java) { p.openFile(uri("stickers_asset/unknown/${b.stickers.first().filename}"),"r") }
    }
    @Test fun incompleteAndCorruptResourcesFailClosedAndReconciliationPreservesRecovery() = fixture { db,library,repo,root ->
        val id=prepare(library,repo); repo.publish(id)
        val b=requireNotNull(repo.bundle(id)); val target=repo.files.resource(b.snapshot,b.stickers.first().filename)
        target.writeBytes(ByteArray(target.length().toInt()) { 0 })
        assertFalse(repo.integrity(b))
        val p=provider(db,repo)
        assertThrows(java.io.FileNotFoundException::class.java) { p.openFile(uri("stickers_asset/${b.pack.externalId}/${b.stickers.first().filename}"),"r") }
        val interrupted=repo.files.temporary(); File(interrupted,"partial").writeText("unfinished")
        val reopened=ExportRepository(db,library,ExportFiles(File(root,"exports")))
        reopened.initialize()
        assertEquals("BROKEN",reopened.bundle(id)?.snapshot?.state)
        p.query(uri("metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        assertFalse(interrupted.exists())
        assertTrue(File(root,"exports/recovery").listFiles().orEmpty().isNotEmpty())
        assertTrue(target.exists()) // Corrupt published resource retained for diagnosis, no destructive purge.
    }
    @Test fun cancellationDoesNotPublishAnyPartialPackAndRetainsPreviousSnapshot() = fixture { db,library,repo,_ ->
        val id=prepare(library,repo); repo.publish(id)
        val stickers=library.library.first().stickers
        val worker=CoroutineScope(currentCoroutineContext()).launch {
            val owner=currentCoroutineContext().job
            repo.prepare(ExportRequest(stickers,"Otro","Editor",stickers.associate { it.id to "😀" },emptyList(),null)) {
                if (it.completed == 1) owner.cancel()
            }
        }
        worker.join()
        assertTrue(worker.isCancelled)
        assertEquals(1,db.exportDao().packs().size)
        assertTrue(repo.integrity(requireNotNull(repo.bundle(id))))
    }
    @Test fun clientObservationsRemainIndependentAndLaunchIsUnknown() = fixture { db,library,repo,_ ->
        val id=prepare(library,repo)
        repo.observe(id,ExportClient.CONSUMER,OwnPackState.ADDED,AttemptResult.QUERIED)
        repo.observe(id,ExportClient.BUSINESS,OwnPackState.UNKNOWN,AttemptResult.PENDING,true)
        val rows=db.exportDao().observations(id)
        assertEquals("ADDED",rows.single { it.client=="CONSUMER" }.knownState)
        assertEquals("UNKNOWN",rows.single { it.client=="BUSINESS" }.knownState)
        repo.observe(id,ExportClient.BUSINESS,OwnPackState.NOT_ADDED,AttemptResult.REJECTED)
        assertEquals("ADDED",db.exportDao().observations(id).single { it.client=="CONSUMER" }.knownState)
    }
    @Test fun productionManifestIsReadOnlyAndDistinctFromLab() {
        @Suppress("DEPRECATION")
        val info=context.packageManager.resolveContentProvider(ExportProfile.AUTHORITY,0)!!
        assertEquals("com.whatsapp.sticker.READ",info.readPermission)
        assertEquals(context.packageName+".permission.EXPORT_WRITE",info.writePermission)
        assertTrue(info.exported); assertTrue(info.enabled); assertFalse(info.grantUriPermissions)
        assertFalse(info.name.contains(".lab."))
    }
}
