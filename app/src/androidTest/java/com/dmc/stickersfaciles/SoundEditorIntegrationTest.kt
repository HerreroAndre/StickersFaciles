package com.dmc.stickersfaciles

import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Real Android decoding/Room/IPC tests: compiled only during6B. Synthetic fixtures only. */
class SoundEditorIntegrationTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block:suspend (LibraryDatabase,RoomLibraryRepository,EditorRepository,ExportRepository,File)->Unit)=runBlocking {
        val root=File(context.cacheDir,"sound-editor-"+UUID.randomUUID()).apply { mkdirs() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        try {
            val library=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
            val editor=EditorRepository(DraftFiles(File(root,"drafts")),context.contentResolver,library,File(root,"output"))
            val export=ExportRepository(db,library,ExportFiles(File(root,"exports")))
            block(db,library,editor,export,root)
        } finally { db.close();root.deleteRecursively() }
    }
    private fun visual(root:File,color:Int=Color.RED):File {
        val f=File(root,"visual-"+color+".png")
        val bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        try { bitmap.eraseColor(color);f.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bitmap.recycle() }
        return f
    }
    private fun audio(root:File):File {
        val f=File(root,"tone.wav")
        RandomAccessFile(f,"rw").use { o ->
            o.setLength(44);o.seek(44)
            repeat(48000) { i -> val v=(kotlin.math.sin(i*2*Math.PI*440/48000)*5000).toInt();o.write(v and 255);o.write(v shr 8 and 255) }
        }
        PcmAudio.finishWav(f,48000);return f
    }
    @Test fun consistentSaveRetriesPhysicalDedupAndRelations()=fixture { db,lib,_,_,root ->
        val v=visual(root);val a=audio(root);val original=AudioEngine.hash(a)
        lib.saveTag(null,"Etiqueta");lib.savePack(null,"Mixto")
        val before=lib.library.first();val tags=before.tags.map { it.id }.toSet();val packs=before.packs.map { it.id }.toSet()
        val id=UUID.randomUUID().toString()
        lib.saveEditedWithAudio(v,a,id,"Primero",true,tags,packs)
        lib.saveEditedWithAudio(v,a,id,"Primero",true,tags,packs)
        lib.saveEditedWithAudio(v,a,UUID.randomUUID().toString(),"Copia",false,emptySet(),emptySet())
        val saved=lib.library.first { it.stickers.size==2 }
        assertEquals(2,db.libraryDao().assets().size)
        assertEquals(1,saved.memberships.size);assertEquals(1,saved.labels.size)
        assertTrue(saved.stickers.single { it.id==id }.favorite)
        assertTrue(saved.stickers.all { it.hasSound && it.type==StickerType.STATIC })
        assertEquals(1,saved.stickers.map { it.audio!!.id }.distinct().size)
        assertEquals(original,AudioEngine.hash(a))
    }
    @Test fun soundLibraryCopyReopensAsSharedDraft()=fixture { _,lib,editor,_,root ->
        val id=UUID.randomUUID().toString()
        lib.saveEditedWithAudio(visual(root),audio(root),id,"Sonoro",false,emptySet(),emptySet())
        val project=editor.create(stickerId=id)
        assertNotNull(project.sound);assertNull(project.animation)
        val reopened=editor.drafts.load(project.id).first
        assertEquals(project,reopened);editor.drafts.verifySound(reopened)
        val saved=editor.save(project,"Copia",false,emptySet(),emptySet())
        assertNotEquals(id,saved);assertTrue(lib.library.first().stickers.single { it.id==saved }.hasSound)
    }
    @Test fun corruptAudioCannotLeaveIncompleteSticker()=fixture { _,lib,_,_,root ->
        val v=visual(root);val hash=AudioEngine.hash(v)
        val corrupt=File(root,"corrupt.wav").apply { writeText("not audio") }
        try { lib.saveEditedWithAudio(v,corrupt,UUID.randomUUID().toString(),"No",false,emptySet(),emptySet());fail() }
        catch(_:AudioFailure) {}
        assertTrue(lib.library.first().stickers.isEmpty());assertEquals(hash,AudioEngine.hash(v))
    }
    @Test fun oldSoundOperationCannotApplyAfterCancel()=fixture { _,_,editor,_,root ->
        val p=editor.create(Uri.fromFile(visual(root)).toString())
        val vm=withContext(Dispatchers.Main) { EditorViewModel(editor,SavedStateHandle()) }
        withContext(Dispatchers.Main) { vm.open(p.id) }
        withTimeout(10_000) { vm.state.first { it.project?.id==p.id && !it.busy } }
        withContext(Dispatchers.Main) {
            vm.openSoundTool();vm.importSound(Uri.fromFile(audio(root)).toString());vm.cancelSoundTool()
        }
        delay(200)
        assertNull(vm.state.value.project?.sound);assertNull(vm.state.value.soundTool)
        withContext(Dispatchers.Main) { vm.cancel() }
    }
    @Test fun privateOrArtificiallyPublishedSoundIsNeverServed()=fixture { db,_,_,repo,root ->
        val id=UUID.randomUUID().toString();val sid=UUID.randomUUID().toString().replace("-","")
        val stage=repo.files.temporary()
        val icon="s_"+sid+"_icon.png";File(stage,icon).writeBytes(byteArrayOf(1))
        val soundName="s_"+sid+"_000.opus";File(stage,soundName).writeBytes(byteArrayOf(2))
        val rows=(0..2).map { index ->
            val name="s_"+sid+"_"+index.toString().padStart(3,'0')+".webp"
            File(stage,name).writeBytes(byteArrayOf((3+index).toByte()))
            ExportSticker(sid,index,null,name,AudioEngine.hash(File(stage,name)),1,512,512,"😀","",100,
                sound=if(index==0) ExportSound(soundName,AudioEngine.hash(File(stage,soundName)),1,"audio/ogg",1_000_000,null) else null)
        }
        val pack=ExportPack(id,"sf_"+id.replace("-",""),null,"Fixture","Editor",1,null)
        val snapshot=ExportSnapshot(sid,id,1,icon,AudioEngine.hash(File(stage,icon)),1,1,"PREPARED","Fixture","Editor",integrity="VALID")
        repo.files.move(stage,sid)
        db.exportDao().insert(pack);db.exportDao().insert(snapshot);db.exportDao().insert(rows)
        try { repo.publish(id);fail("must remain blocked") } catch(e:ExportFailure) { assertEquals(ExportIssue.SOUND_PENDING,e.issue) }
        // Even bypassing the repository in a synthetic DB cannot bypass the provider gate.
        db.exportDao().markPublished(sid,1);db.exportDao().publishVersion(id,sid,"Fixture","Editor",1)
        val provider=ProductionStickerProvider(db,repo.files)
        provider.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY;exported=true })
        provider.query(Uri.parse("content://"+ExportProfile.AUTHORITY+"/metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        try { provider.openFile(Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+pack.externalId+"/"+soundName),"r");fail("sound leak") }
        catch(_:java.io.FileNotFoundException) {}
        assertTrue(File(repo.files.directory(sid),soundName).exists())
    }
    @Test fun nativePreparationIsPrivateAndKeepsOptionalSounds()=fixture { _,lib,_,repo,root ->
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val a=audio(root)
        listOf(Color.RED,Color.BLUE,Color.GREEN).forEachIndexed { index,color ->
            lib.saveEditedWithAudio(visual(root,color),if(index<2) a else null,UUID.randomUUID().toString(),"Figura",false,emptySet(),emptySet())
        }
        val stickers=lib.library.first().stickers
        val id=repo.prepare(ExportRequest(stickers,"Privado","Editor",stickers.associate { it.id to "😀" },emptyList(),null)) {} .single()
        val b=repo.bundle(id)!!
        assertEquals(2,b.stickers.count { it.sound!=null });assertNull(b.pack.publishedSnapshot)
        try { repo.publish(id);fail() } catch(e:ExportFailure) { assertEquals(ExportIssue.SOUND_PENDING,e.issue) }
        assertTrue(stickers.all { lib.file(it.asset.path).exists() })
        val sid=repo.restore(id,b.snapshot.id) {}
        val restored=repo.bundle(id)!!
        assertTrue(restored.snapshot.version>b.snapshot.version);assertEquals(sid,restored.snapshot.id)
        assertEquals(2,restored.stickers.count { it.sound!=null })
    }
}
