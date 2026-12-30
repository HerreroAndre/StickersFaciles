package com.dmc.stickersfaciles

import android.content.pm.ProviderInfo
import android.graphics.*
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

/** Prepared, not executed by the agent. Real Android codecs/Room/provider; no WhatsApp or ML calls. */
class ThreeAnimatedExportTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block:suspend (LibraryDatabase,RoomLibraryRepository,ExportRepository,File)->Unit)=runBlocking {
        val root=File(context.cacheDir,"three-export-"+UUID.randomUUID()).apply { mkdirs() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        try {
            val lib=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
            block(db,lib,ExportRepository(db,lib,ExportFiles(File(root,"exports"))),root)
        } finally { db.close();root.deleteRecursively() }
    }
    private fun source(root:File,index:Int,long:Boolean=false):File {
        val file=File(root,"own-$index.webp")
        AnimatedWebp.Writer(file,96,64,0,1_000_000).use { writer ->
            repeat(3) { frame ->
                val bitmap=Bitmap.createBitmap(96,64,Bitmap.Config.ARGB_8888)
                try {
                    // Entirely opaque conventional animation: converter must add alpha margins without segmentation.
                    bitmap.eraseColor(Color.rgb(40+index*60,40+frame*60,100))
                    val bytes=ByteArrayOutputStream()
                    val format=if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                    check(bitmap.compress(format,100,bytes))
                    writer.add(bytes.toByteArray(),if(long) 4000 else listOf(8,120,272)[frame])
                } finally { bitmap.recycle() }
            }
            writer.finish()
        }
        return file
    }
    @Test fun exactlyThreeOpaqueAnimationsPreparePublishAndReadThroughProvider()=fixture { db,lib,repo,root ->
        val inputs=List(3) { source(root,it) };val hashes=inputs.map { it.readBytes().contentHashCode() }
        inputs.forEach { assertTrue(lib.import(Uri.fromFile(it).toString())) }
        val members=lib.library.first().stickers
        assertEquals(3,members.size)
        val id=repo.prepare(ExportRequest(members,"Animados","Prueba",members.associate { it.id to "😀" },emptyList(),null)) {}.single()
        val b=requireNotNull(repo.bundle(id));assertTrue(b.animated);assertEquals(3,b.stickers.size)
        assertTrue(repo.validate(b).isEmpty());assertNull(b.pack.publishedSnapshot)
        val provider=ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY }) }
        val metadata=Uri.parse("content://"+ExportProfile.AUTHORITY+"/metadata/"+b.pack.externalId)
        provider.query(metadata,null,null,null,null).use { assertEquals(0,it.count) }
        val firstUri=Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+b.stickers.first().filename)
        assertThrows(FileNotFoundException::class.java) { provider.openFile(firstUri,"r") }
        repo.publish(id)
        provider.query(metadata,null,null,null,null).use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(it.getColumnIndexOrThrow("animated_sticker_pack"))) }
        val stickersUri=Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers/"+b.pack.externalId)
        provider.query(stickersUri,null,null,null,null).use { c ->
            assertEquals(3,c.count)
            while(c.moveToNext()) assertTrue(c.isNull(c.getColumnIndexOrThrow("sticker_sound_file_name")))
        }
        for(row in b.stickers) {
            val uri=Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+row.filename)
            assertEquals("image/webp",provider.getType(uri))
            val bytes=provider.openFile(uri,"r").use { p -> android.os.ParcelFileDescriptor.AutoCloseInputStream(p).use { it.readBytes() } }
            assertEquals(row.bytes,bytes.size.toLong());assertArrayEquals(repo.files.resource(b.snapshot,row.filename).readBytes(),bytes)
            val info=AnimatedWebp.inspect(repo.files.resource(b.snapshot,row.filename))
            assertEquals(512,info.width);assertEquals(512,info.height);assertEquals(400,info.durationMs())
            assertTrue(info.alpha);assertTrue(info.frames.all { it.durationMs>=8 })
            assertThrows(IllegalArgumentException::class.java) { provider.openFile(uri,"rw") }
        }
        val iconUri=Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+b.snapshot.icon)
        assertEquals("image/png",provider.getType(iconUri))
        provider.openFile(iconUri,"r").use { descriptor ->
            val bytes=android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
            val icon=BitmapFactory.decodeByteArray(bytes,0,bytes.size)
            try { assertEquals(96,icon.width);assertEquals(96,icon.height);assertTrue(bytes.size<=51200) } finally { icon.recycle() }
        }
        assertEquals(hashes,inputs.map { it.readBytes().contentHashCode() })
    }
    @Test fun singleAnimationCanBePreparedAndPublishedWithoutPadding()=fixture { db,lib,repo,root ->
        val input=source(root,0)
        val originalHash=repo.files.hash(input)
        assertTrue(lib.import(Uri.fromFile(input).toString()))
        val members=lib.library.first().stickers
        val id=repo.prepare(ExportRequest(members,"Un sticker","Prueba",members.associate { it.id to "😀" },emptyList(),null)) {}.single()
        val b=requireNotNull(repo.bundle(id))
        assertEquals(1,b.stickers.size);assertTrue(repo.validate(b).isEmpty())
        repo.publish(id)
        val provider=ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY }) }
        provider.query(Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers/"+b.pack.externalId),null,null,null,null).use { assertEquals(1,it.count) }
        assertEquals(originalHash,repo.files.hash(input))
        // This does not launch WhatsApp or establish client acceptance of fewer than three stickers.
    }
    @Test fun incompatibleSecondMemberIsIdentifiedWithoutPublishingPartialPack()=fixture { db,lib,repo,root ->
        List(3) { source(root,it,it==1) }.forEach { lib.import(Uri.fromFile(it).toString()) }
        val byLong=lib.library.first().stickers.sortedBy { it.asset.durationMs }
        val ordered=listOf(byLong[0],byLong.last(),byLong[1])
        try { repo.prepare(ExportRequest(ordered,"Prueba","Prueba",ordered.associate { it.id to "😀" },emptyList(),null)) {};fail() }
        catch(e:ExportFailure) { assertEquals(ExportIssue.DURATION,e.issue);assertEquals(2,e.position) }
        assertTrue(db.exportDao().packs().isEmpty());assertEquals(3,lib.library.first().stickers.size)
    }
    @Test fun cancellationPreservesAllOriginalsAndLeavesNoPublishedPack()=fixture { db,lib,repo,root ->
        val inputs=List(3) { source(root,it) };inputs.forEach { lib.import(Uri.fromFile(it).toString()) }
        val members=lib.library.first().stickers
        try { repo.prepare(ExportRequest(members,"Prueba","Prueba",members.associate { it.id to "😀" },emptyList(),null)) { throw CancellationException() };fail() }
        catch(_:CancellationException) { assertTrue(db.exportDao().published().isEmpty());assertTrue(inputs.all { it.isFile }) }
    }
}
