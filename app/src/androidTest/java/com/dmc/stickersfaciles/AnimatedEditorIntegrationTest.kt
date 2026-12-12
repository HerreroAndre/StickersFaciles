package com.dmc.stickersfaciles

import android.content.pm.ProviderInfo
import android.graphics.*
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

/** Prepared only: exercises real Android decoders, rendering, Room and provider, never a WhatsApp client. */
class AnimatedEditorIntegrationTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block:suspend (LibraryDatabase,RoomLibraryRepository,EditorRepository,ExportRepository,File)->Unit)=runBlocking {
        val root=File(context.cacheDir,"animated-editor-"+UUID.randomUUID()).apply { mkdirs() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        try {
            val library=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
            val editor=EditorRepository(DraftFiles(File(root,"drafts")),context.contentResolver,library,File(root,"output"))
            val export=ExportRepository(db,library,ExportFiles(File(root,"exports")))
            block(db,library,editor,export,root)
        } finally { db.close();root.deleteRecursively() }
    }
    private fun source(root:File):File=File(root,"source.webp").apply {
        val bytes=context.assets.open("animation_poc/sample.webp.b64").use { Base64.decode(it.readBytes(),Base64.DEFAULT) }
        writeBytes(bytes)
    }
    @Test fun realAnimatedEditPersistsMetadataAndPhysicalDedupWithIndependentIdentity()=fixture { _,library,editor,_,root ->
        val input=source(root);val original=input.readBytes()
        library.saveTag(null,"Animación");library.savePack(null,"Mixto")
        val before=library.library.first();val tag=before.tags.single().id;val pack=before.packs.single().id
        val p=editor.create(uri=Uri.fromFile(input).toString(),animated=true)
        val id=editor.save(p,"Primero",true,setOf(tag),setOf(pack))
        val second=editor.create(uri=Uri.fromFile(input).toString(),animated=true)
        val id2=editor.save(second,"Segundo",false,emptySet(),emptySet())
        val saved=library.library.first { it.stickers.size==2 }
        val a=saved.stickers.single { it.id==id };val b=saved.stickers.single { it.id==id2 }
        assertNotEquals(id,id2);assertEquals(a.asset.id,b.asset.id)
        assertEquals(StickerType.ANIMATED,a.type);assertEquals("image/webp",a.asset.mime)
        assertEquals(400,a.asset.durationMs);assertEquals(64,a.asset.width);assertTrue(a.favorite)
        assertTrue(saved.labels.any { it.stickerId==id && it.tagId==tag })
        assertTrue(saved.memberships.any { it.stickerId==id && it.packId==pack })
        assertArrayEquals(original,input.readBytes());assertArrayEquals(original,editor.drafts.original(p.id).readBytes())
        assertEquals(p,editor.drafts.load(p.id).first)
    }
    @Test fun previewAndFinalFramesShareLayersGeometryBorderAndTransparency()=fixture { _,_,editor,_,root ->
        val p=editor.create(uri=Uri.fromFile(source(root)).toString(),animated=true).let {
            it.copy(recipe=it.recipe.copy(width=128,height=128,border=.04f,
                layers=listOf(EditLayer(UUID.randomUUID().toString(),LayerKind.TEXT,"Hola",size=.2f))))
        }
        val preview=editor.preview(p,0)
        val info=editor.animationInfo(p)
        val result=editor.animationEngine.process(editor.drafts.original(p.id),info,p.animation!!.selection,
            AnimationTarget.LOCAL,directory=File(root,"rendered"),renderFrame={editor.renderFrame(p,it,false)})
        val output=editor.animationEngine.preview(result.file,editor.animationEngine.inspect(result.file),0,128)
        try {
            assertEquals(preview.width,output.width);assertEquals(preview.height,output.height)
            val a=IntArray(128*128);val b=IntArray(a.size)
            preview.getPixels(a,0,128,0,0,128,128);output.getPixels(b,0,128,0,0,128,128)
            if(android.os.Build.VERSION.SDK_INT>=30) a.indices.forEach { i ->
                assertTrue(kotlin.math.abs(Color.alpha(a[i])-Color.alpha(b[i]))<=2)
                if(Color.alpha(a[i])>10) {
                    assertTrue(kotlin.math.abs(Color.red(a[i])-Color.red(b[i]))<=2)
                    assertTrue(kotlin.math.abs(Color.green(a[i])-Color.green(b[i]))<=2)
                    assertTrue(kotlin.math.abs(Color.blue(a[i])-Color.blue(b[i]))<=2)
                }
            }
            assertEquals(0,Color.alpha(output.getPixel(0,0)))
        } finally { preview.recycle();output.recycle() }
    }
    @Test fun animatedProviderPublishesFlagAndRetainsHistoricalBytes()=fixture { db,library,editor,repo,root ->
        val input=source(root)
        repeat(3) {
            val initial=editor.create(uri=Uri.fromFile(input).toString(),animated=true)
            val p=initial.copy(recipe=initial.recipe.copy(layers=listOf(EditLayer(UUID.randomUUID().toString(),LayerKind.TEXT,it.toString()))))
            editor.save(p,"Animado $it",false,emptySet(),emptySet())
        }
        val stickers=library.library.first { it.stickers.size==3 }.stickers
        val id=repo.prepare(ExportRequest(stickers,"Animados","Editor",stickers.associate { it.id to "😀" },emptyList(),null)) {}.single()
        val first=repo.bundle(id)!!
        assertEquals("ANIMATED",first.pack.kind);assertEquals("ANIMATED",first.snapshot.kind)
        val provider=ProductionStickerProvider(db,repo.files).also { it.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY }) }
        val metadata=Uri.parse("content://${ExportProfile.AUTHORITY}/metadata/${first.pack.externalId}")
        provider.query(metadata,null,null,null,null).use { assertFalse(it.moveToFirst()) }
        repo.publish(id)
        provider.query(metadata,null,null,null,null).use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(it.getColumnIndexOrThrow("animated_sticker_pack"))) }
        val old=first.stickers.first();val oldFile=repo.files.resource(first.snapshot,old.filename);val bytes=oldFile.readBytes()
        val sid=repo.prepareUpdate(id,first.snapshot.id,ExportEdit(first.stickers.reversed().map {
            ExportEditItem(snapshotId=first.snapshot.id,position=it.position,emojis=it.emojis)
        },"Reordenados","Editor",iconSnapshotId=first.snapshot.id)) {}
        repo.publish(id,sid)
        val historical=Uri.parse("content://${ExportProfile.AUTHORITY}/stickers_asset/${first.pack.externalId}/${old.filename}")
        provider.openAssetFile(historical,"r").use { assertEquals(old.bytes,it.length) }
        assertArrayEquals(bytes,oldFile.readBytes());assertEquals(first.pack.externalId,repo.bundle(id)!!.pack.externalId)
    }
    @Test fun longAnimationRequiresExplicitTrimAndMixedIdentityIsRejected()=fixture { _,library,editor,repo,root ->
        val input=source(root)
        val p=editor.create(uri=Uri.fromFile(input).toString(),animated=true)
        editor.save(p,"Animado",false,emptySet(),emptySet())
        val staticFile=File(root,"static.png")
        val bitmap=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
        try { staticFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } } finally { bitmap.recycle() }
        library.import(Uri.fromFile(staticFile).toString())
        val mixed=library.library.first { it.stickers.size==2 }.stickers
        try { repo.prepare(ExportRequest(mixed+mixed.first().copy(id=UUID.randomUUID().toString()),"Mixto","Editor",mixed.associate { it.id to "😀" },emptyList(),null)) {};fail() }
        catch(e:ExportFailure) { assertEquals(ExportIssue.TYPE,e.issue) }
        val info=editor.animationInfo(p)
        val long=File(root,"long.webp")
        val still=AnimatedWebp.standalone(input,AnimatedWebp.inspect(input).frames.first())
        AnimatedWebp.Writer(long,64,64,0,1_000_000).use { it.add(still,6000);it.add(still,6000);it.finish() }
        try { AnimatedExportConverter().convert(long,File(root,"export.webp"));fail() }
        catch(e:ExportFailure) { assertEquals(ExportIssue.DURATION,e.issue) }
        assertEquals(400_000,info.durationUs)
    }
    @Test fun cancelledProcessingKeepsRecoverableDraftAndDoesNotSaveLibrarySticker()=fixture { _,library,editor,_,root ->
        val p=editor.create(uri=Uri.fromFile(source(root)).toString(),animated=true)
        try { editor.save(p,"Cancelado",false,emptySet(),emptySet()) { throw CancellationException() };fail() }
        catch (_:CancellationException) {}
        assertEquals(p,editor.drafts.load(p.id).first)
        assertTrue(editor.drafts.original(p.id).exists())
        assertTrue(File(root,"output").listFiles().orEmpty().none { it.extension=="part" })
        assertTrue(library.library.first().stickers.isEmpty())
    }
    @Test fun opaquePixelsCannotPassBySettingOnlyTheWebpAlphaFlag()=fixture { _,_,_,_,root ->
        val bitmap=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val bytes=java.io.ByteArrayOutputStream()
        try {
            @Suppress("DEPRECATION")
            val format=if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
            assertTrue(bitmap.compress(format,100,bytes))
        } finally { bitmap.recycle() }
        val source=File(root,"opaque.webp")
        AnimatedWebp.Writer(source,512,512,0,1_000_000).use { it.add(bytes.toByteArray(),100);it.add(bytes.toByteArray(),100);it.finish() }
        java.io.RandomAccessFile(source,"rw").use { it.seek(20);it.write(18) }
        val original=source.readBytes()
        val converter=AnimatedExportConverter()
        assertTrue(ExportIssue.TRANSPARENCY in converter.issues(source))
        val target=File(root,"padded.webp")
        converter.convert(source,target)
        assertTrue(converter.issues(target).isEmpty())
        assertArrayEquals(original,source.readBytes())
    }
    @Test fun playbackPauseAndSeekingDiscardAnOldGeneration()=fixture { _,_,editor,_,root ->
        val vm=withContext(Dispatchers.Main) { EditorViewModel(editor,SavedStateHandle()).also { it.create(uri=Uri.fromFile(source(root)).toString(),animated=true) } }
        try {
            withTimeout(15_000) { vm.state.first { it.project!=null && !it.busy && !it.rendering } }
            withContext(Dispatchers.Main) { vm.play() }
            withTimeout(15_000) { vm.state.first { it.playing && it.positionUs>0 } }
            withContext(Dispatchers.Main) { vm.pause();vm.seek(0) }
            withTimeout(15_000) { vm.state.first { !it.playing && !it.rendering && it.positionUs==0L } }
            assertEquals(0,vm.state.value.positionUs)
        } finally {
            val closed=CompletableDeferred<Unit>()
            withContext(Dispatchers.Main) { vm.cancel();vm.close { closed.complete(Unit) } }
            withTimeout(15_000) { closed.await() }
        }
    }
}
