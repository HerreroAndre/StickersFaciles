package com.dmc.stickersfaciles

import android.content.pm.ProviderInfo
import android.graphics.*
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class ExportVersioningTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block:suspend CoroutineScope.(LibraryDatabase,RoomLibraryRepository,ExportRepository,ProductionStickerProvider,File)->Unit)=runBlocking {
        val root=File(context.cacheDir,"versions-"+UUID.randomUUID()).also { it.mkdir() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        try {
            val library=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
            repeat(4) { i->
                val source=File(root,"$i.png");val bitmap=Bitmap.createBitmap(70+i*10,50,Bitmap.Config.ARGB_8888)
                Canvas(bitmap).drawColor(listOf(Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW)[i])
                source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                library.import(Uri.fromFile(source).toString())
            }
            val repo=ExportRepository(db,library,ExportFiles(File(root,"exports")))
            val p=ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY;exported=true }) }
            block(db,library,repo,p,root)
        } finally { db.close();root.deleteRecursively() }
    }
    private suspend fun initial(lib:RoomLibraryRepository,repo:ExportRepository):ExportBundle {
        val s=lib.library.first().stickers.take(3)
        val id=repo.prepare(ExportRequest(s,"Inicial","Editor",s.associate { it.id to "😀" },emptyList(),null)) {}.single()
        repo.publish(id);return requireNotNull(repo.bundle(id))
    }
    private fun edit(b:ExportBundle,items:List<ExportSticker> = b.stickers,name:String="Modificado") =
        ExportEdit(items.map { ExportEditItem(snapshotId=it.snapshotId,position=it.position,emojis=it.emojis) },name,"Otro editor",iconSnapshotId=b.snapshot.id)
    private fun uri(path:String)=Uri.parse("content://${ExportProfile.AUTHORITY}/$path")
    @Test fun newPreparationPreservesIdentityAndFrozenMetadataUntilConfirmed()=fixture { _,lib,repo,p,_->
        val old=initial(lib,repo)
        val sid=repo.prepareUpdate(old.pack.id,old.snapshot.id,edit(old)) {}
        assertEquals(old.pack.externalId,repo.bundle(old.pack.id)?.pack?.externalId)
        p.query(uri("metadata/${old.pack.externalId}"),null,null,null,null).use {
            assertTrue(it.moveToFirst());assertEquals("Inicial",it.getString(it.getColumnIndexOrThrow("sticker_pack_name")))
            assertEquals("1",it.getString(it.getColumnIndexOrThrow("image_data_version")))
        }
        val candidate=requireNotNull(repo.bundle(old.pack.id))
        val privateName=candidate.stickers.first().filename
        assertThrows(java.io.FileNotFoundException::class.java) { p.openFile(uri("stickers_asset/${old.pack.externalId}/$privateName"),"r") }
        repo.publish(old.pack.id,sid)
        p.query(uri("metadata/${old.pack.externalId}"),null,null,null,null).use {
            assertTrue(it.moveToFirst());assertEquals("Modificado",it.getString(it.getColumnIndexOrThrow("sticker_pack_name")))
            assertEquals("2",it.getString(it.getColumnIndexOrThrow("image_data_version")))
        }
        val v1=repo.bundle(old.pack.id)!!.history.single { it.snapshot.version==1 }
        assertEquals("Inicial",v1.snapshot.name);assertEquals("Editor",v1.snapshot.publisher)
    }
    @Test fun historicalUrisRemainImmutableAcrossUpdateAndProviderRecreation()=fixture { db,lib,repo,p,_->
        val old=initial(lib,repo);val first=old.stickers.first()
        val oldUri=uri("stickers_asset/${old.pack.externalId}/${first.filename}")
        val bytes=repo.files.resource(old.snapshot,first.filename).readBytes()
        val sid=repo.prepareUpdate(old.pack.id,old.snapshot.id,edit(old,old.stickers.reversed())) {}
        repo.publish(old.pack.id,sid)
        p.openAssetFile(oldUri,"r").use { assertEquals(first.bytes,it.length) }
        val recreated=ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY }) }
        recreated.openAssetFile(oldUri,"r").use { assertEquals(first.bytes,it.length) }
        assertArrayEquals(bytes,repo.files.resource(old.snapshot,first.filename).readBytes())
        p.query(uri("stickers/${old.pack.externalId}"),null,null,null,null).use {
            assertTrue(it.moveToFirst());assertNotEquals(first.filename,it.getString(0))
        }
    }
    @Test fun restoringHistoryCopiesItsIconAndCreatesHigherVersion()=fixture { _,lib,repo,_,_->
        val old=initial(lib,repo);val sid=repo.prepareUpdate(old.pack.id,old.snapshot.id,edit(old)) {}
        repo.publish(old.pack.id,sid)
        val restored=repo.restore(old.pack.id,old.snapshot.id) {}
        val b=repo.bundle(old.pack.id)!!
        assertEquals(3,b.snapshot.version);assertEquals("Inicial",b.snapshot.name)
        assertEquals(old.snapshot.iconHash,b.snapshot.iconHash)
        assertNotEquals(old.snapshot.icon,b.snapshot.icon)
        repo.publish(old.pack.id,restored)
        assertEquals(restored,repo.bundle(old.pack.id)?.pack?.publishedSnapshot)
        assertEquals(listOf(3,2,1),repo.bundle(old.pack.id)!!.history.map { it.snapshot.version })
    }
    @Test fun addsRemovesAndReordersWithoutAffectingLibraryOrOriginalFiles()=fixture { _,lib,repo,_,_->
        val old=initial(lib,repo);val libraryBefore=lib.library.first()
        val extra=libraryBefore.stickers.first { s->old.stickers.none { it.sourceStickerId==s.id } }
        val entries=edit(old).items+ExportEditItem(libraryId=extra.id)
        val added=repo.prepareUpdate(old.pack.id,old.snapshot.id,edit(old).copy(items=entries)) {}
        val b=repo.bundle(old.pack.id)!!;assertEquals(4,b.stickers.size)
        repo.publish(old.pack.id,added)
        val next=repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b,b.stickers.drop(1).reversed())) {}
        assertEquals(3,repo.bundle(old.pack.id)?.stickers?.size)
        repo.publish(b.pack.id,next)
        assertEquals(libraryBefore,lib.library.first())
        assertTrue(libraryBefore.stickers.all { lib.file(it.asset.path).isFile })
        assertEquals(3,repo.bundle(old.pack.id)!!.history.size)
    }
    @Test fun rejectsInsufficientOversizeAndDuplicateUpdates()=fixture { _,lib,repo,_,_->
        val b=initial(lib,repo)
        for(n in listOf(0,1,2,31)) {
            try { repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b).copy(items=List(n) { edit(b).items.first() })) {};fail("Expected count") }
            catch(e:ExportFailure) { assertEquals(ExportIssue.COUNT,e.issue) }
        }
        try { repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b).copy(items=List(3) { edit(b).items.first() })) {};fail("Expected duplicate") }
        catch(e:ExportFailure) { assertEquals(ExportIssue.DUPLICATE,e.issue) }
        assertEquals(b.snapshot.id,repo.bundle(b.pack.id)?.pack?.publishedSnapshot)
    }
    @Test fun cancelledPreparationAndStaleConcurrentEditorLeaveCurrentIntact()=fixture { _,lib,repo,_,_->
        val b=initial(lib,repo)
        val job=launch {
            val owner=currentCoroutineContext().job
            repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b)) { if(it.completed==1) owner.cancel() }
        }
        job.join();assertTrue(job.isCancelled)
        assertEquals(1,repo.bundle(b.pack.id)!!.history.size)
        val first=async { runCatching { repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b)) {} } }
        val second=async { runCatching { repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b)) {} } }
        val outcomes=listOf(first.await(),second.await())
        assertEquals(1,outcomes.count { it.isSuccess })
        assertEquals(ExportIssue.CONFLICT,(outcomes.single { it.isFailure }.exceptionOrNull() as ExportFailure).issue)
        assertEquals(b.snapshot.id,repo.bundle(b.pack.id)?.pack?.publishedSnapshot)
    }
    @Test fun withdrawalFreesSlotButPreservesHistoricalReadsAndReactivationIdentity()=fixture { _,lib,repo,p,_->
        val b=initial(lib,repo);repo.retire(b.pack.id)
        assertNotNull(repo.bundle(b.pack.id)?.pack?.retiredAt)
        p.query(uri("metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        p.openAssetFile(uri("stickers_asset/${b.pack.externalId}/${b.stickers.first().filename}"),"r").close()
        repo.publish(b.pack.id,b.snapshot.id)
        assertNull(repo.bundle(b.pack.id)?.pack?.retiredAt)
        assertEquals(b.pack.externalId,repo.bundle(b.pack.id)?.pack?.externalId)
    }
    @Test fun publicationLimitDoesNotBlockUpdatingAlreadyActivePack()=fixture { _,lib,repo,_,_->
        val first=initial(lib,repo)
        repeat(9) { initial(lib,repo) }
        val stickers=lib.library.first().stickers.take(3)
        val eleventh=repo.prepare(ExportRequest(stickers,"Once","Editor",stickers.associate { it.id to "😀" },emptyList(),null)) {}.single()
        try { repo.publish(eleventh);fail("Expected limit") } catch(e:ExportFailure) { assertEquals(ExportIssue.PUBLICATION_LIMIT,e.issue) }
        val sid=repo.prepareUpdate(first.pack.id,first.snapshot.id,edit(first)) {}
        repo.publish(first.pack.id,sid)
        repo.retire(first.pack.id);repo.publish(eleventh)
        try { repo.publish(first.pack.id,sid);fail("Expected occupied slot") } catch(e:ExportFailure) { assertEquals(ExportIssue.PUBLICATION_LIMIT,e.issue) }
    }
    @Test fun corruptVersionCanBeRebuiltWithoutOverwritingExposedBytes()=fixture { _,lib,repo,p,_->
        val b=initial(lib,repo);val file=repo.files.resource(b.snapshot,b.stickers.first().filename)
        val corrupted=ByteArray(file.length().toInt());file.writeBytes(corrupted)
        repo.revalidate(b.pack.id);assertEquals("BROKEN",repo.bundle(b.pack.id)?.snapshot?.integrity)
        p.query(uri("metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        val repair=edit(b).copy(items=b.stickers.map { ExportEditItem(libraryId=it.sourceStickerId,emojis=it.emojis) },iconSnapshotId=null)
        val sid=repo.prepareUpdate(b.pack.id,b.snapshot.id,repair) {};repo.publish(b.pack.id,sid)
        assertArrayEquals(corrupted,file.readBytes());assertEquals(2,repo.bundle(b.pack.id)?.snapshot?.version)
    }
    @Test fun reconciliationAfterReopenPreservesEveryReferencedHistoricalDirectory()=fixture { db,lib,repo,_,root->
        val b=initial(lib,repo)
        val sid=repo.prepareUpdate(b.pack.id,b.snapshot.id,edit(b)) {}
        repo.publish(b.pack.id,sid)
        val reopened=ExportRepository(db,lib,ExportFiles(File(root,"exports")))
        reopened.initialize()
        val history=reopened.bundle(b.pack.id)!!.history
        assertEquals(2,history.size)
        for(v in history) {
            assertTrue(reopened.files.directory(v.snapshot.id).isDirectory)
            assertTrue(reopened.integrity(ExportBundle(b.pack,v.snapshot,v.stickers)))
        }
    }
    @Test fun observationQueriesNeverOverwritePendingAttemptOrInventLoadedVersion()=fixture { db,lib,repo,_,_->
        val b=initial(lib,repo)
        repo.observe(b.pack.id,ExportClient.CONSUMER,OwnPackState.UNKNOWN,AttemptResult.PENDING,true,"1.0",1)
        repo.observe(b.pack.id,ExportClient.CONSUMER,OwnPackState.ADDED,AttemptResult.QUERIED,clientVersion="1.1")
        repo.observe(b.pack.id,ExportClient.BUSINESS,OwnPackState.NOT_ADDED,AttemptResult.REJECTED,true,"2.0",1)
        val a=db.exportDao().observations(b.pack.id).single { it.client=="CONSUMER" }
        assertEquals("PENDING",a.result);assertEquals("ADDED",a.knownState);assertEquals(1,a.attemptedVersion)
        assertNull(a.attemptFinished)
        assertEquals("NOT_ADDED",db.exportDao().observations(b.pack.id).single { it.client=="BUSINESS" }.knownState)
    }
}
