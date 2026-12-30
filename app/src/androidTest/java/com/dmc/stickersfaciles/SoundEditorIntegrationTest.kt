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
    private fun audio(root:File, amplitude:Int=5000):File {
        val f=File(root,"tone-$amplitude.wav")
        RandomAccessFile(f,"rw").use { o ->
            o.setLength(44);o.seek(44)
            repeat(48000) { i -> val v=(kotlin.math.sin(i*2*Math.PI*440/48000)*amplitude).toInt();o.write(v and 255);o.write(v shr 8 and 255) }
        }
        PcmAudio.finishWav(f,48000);return f
    }
    private fun animated(root:File,color:Int):File {
        val file=File(root,"animated-$color.webp")
        com.dmc.stickersfaciles.feature.editor.animation.AnimatedWebp.Writer(file,64,64,0,1_000_000).use { writer ->
            repeat(2) { phase ->
                val bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
                try {
                    android.graphics.Canvas(bitmap).drawCircle(24f+phase*8,32f,16f,android.graphics.Paint().apply { this.color=color })
                    val bytes=java.io.ByteArrayOutputStream()
                    val format=if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                    assertTrue(bitmap.compress(format,100,bytes))
                    writer.add(bytes.toByteArray(),500)
                } finally { bitmap.recycle() }
            }
            writer.finish()
        }
        return file
    }
    @Test fun animatedAudioChangesAndRemovalCreateVersionsAndRestoreFrozenSound()=fixture { _,lib,_,repo,root ->
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val a=audio(root)
        val visuals=listOf(Color.RED,Color.BLUE,Color.GREEN).map { animated(root,it) }
        visuals.forEachIndexed { index,v ->
            lib.saveEditedWithAudio(v,if(index<2) a else null,UUID.randomUUID().toString(),"Animado",false,emptySet(),emptySet())
        }
        val members=lib.library.first().stickers
        val id=repo.prepare(ExportRequest(members,"Animados","Editor",members.associate { it.id to "😀" },emptyList(),null)) {}.single()
        val first=repo.bundle(id)!!
        assertTrue(first.animated);assertEquals(2,first.stickers.count { it.sound!=null })
        repo.publish(id)
        val old=first.stickers.first { it.sound!=null }
        val original=members.first { it.id==old.sourceStickerId }
        val oldSound=old.sound!!
        val oldHash=AudioEngine.hash(repo.files.resource(first.snapshot,oldSound.name))
        val replacement=UUID.randomUUID().toString()
        lib.saveEditedWithAudio(lib.file(original.asset.path),audio(root,8000),replacement,"Otra voz",false,emptySet(),emptySet())
        fun edits(b:ExportBundle, libraryId:String)=ExportEdit(b.stickers.map { row ->
            if(row.position==old.position) ExportEditItem(libraryId=libraryId,emojis=row.emojis)
            else ExportEditItem(snapshotId=b.snapshot.id,position=row.position,emojis=row.emojis)
        },"Animados","Editor",iconSnapshotId=b.snapshot.id)
        val secondId=repo.prepareUpdate(id,first.snapshot.id,edits(first,replacement)) {}
        val second=repo.bundle(id)!!
        assertEquals(2,second.snapshot.version);assertEquals(first.pack.externalId,second.pack.externalId)
        assertNotEquals(oldSound.hash,second.stickers[old.position].sound!!.hash)
        repo.publish(id,secondId)
        val silent=UUID.randomUUID().toString()
        lib.saveEdited(lib.file(original.asset.path),silent,"Silencioso",false,emptySet(),emptySet())
        val thirdId=repo.prepareUpdate(id,secondId,edits(second,silent)) {}
        val third=repo.bundle(id)!!
        assertNull(third.stickers[old.position].sound);assertEquals(3,third.snapshot.version)
        repo.publish(id,thirdId)
        val restoredId=repo.restore(id,first.snapshot.id) {}
        val restored=repo.bundle(id)!!
        assertEquals(4,restored.snapshot.version);assertEquals(oldSound.hash,restored.stickers[old.position].sound!!.hash)
        repo.publish(id,restoredId)
        assertEquals(oldHash,AudioEngine.hash(repo.files.resource(first.snapshot,oldSound.name)))
        repo.observe(id,ExportClient.CONSUMER,OwnPackState.ADDED,AttemptResult.RETURNED,clientVersion="2.26.48.74")
        repo.observe(id,ExportClient.BUSINESS,OwnPackState.UNKNOWN,AttemptResult.REJECTED,clientVersion="2.26.48.77")
        val observations=repo.bundle(id)!!.observations
        assertEquals("ADDED",observations.first { it.client=="CONSUMER" }.knownState)
        assertEquals("REJECTED",observations.first { it.client=="BUSINESS" }.result)
        assertFalse(SoundExportAvailability.physicalCompatibilityVerified)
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
    @Test fun privateOrMalformedSoundIsNeverPublished()=fixture { db,_,_,repo,root ->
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
        assertTrue(repo.validate(requireNotNull(repo.bundle(id))).any { it.first==0 && it.second==ExportIssue.SOUND_FORMAT })
        try { repo.publish(id);fail("malformed resources") } catch(e:ExportFailure) { assertEquals(ExportIssue.ICON,e.issue) }
        assertNull(repo.bundle(id)!!.pack.publishedSnapshot)
        val provider=ProductionStickerProvider(db,repo.files)
        provider.attachInfo(context,ProviderInfo().apply { authority=ExportProfile.AUTHORITY;exported=true })
        provider.query(Uri.parse("content://"+ExportProfile.AUTHORITY+"/metadata"),null,null,null,null).use { assertEquals(0,it.count) }
        try { provider.openFile(Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+pack.externalId+"/"+soundName),"r");fail("sound leak") }
        catch(_:java.io.FileNotFoundException) {}
        assertTrue(File(repo.files.directory(sid),soundName).exists())
    }
    @Test fun nativePreparationPublicationAndHistoryKeepOptionalSounds()=fixture { db,lib,_,repo,root ->
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val a=audio(root)
        listOf(Color.RED,Color.BLUE,Color.GREEN).forEachIndexed { index,color ->
            lib.saveEditedWithAudio(visual(root,color),if(index<2) a else null,UUID.randomUUID().toString(),"Figura",false,emptySet(),emptySet())
        }
        val stickers=lib.library.first().stickers
        val id=repo.prepare(ExportRequest(stickers,"Privado","Editor",stickers.associate { it.id to "😀" },emptyList(),null)) {} .single()
        val b=repo.bundle(id)!!
        assertEquals(2,b.stickers.count { it.sound!=null });assertNull(b.pack.publishedSnapshot)
        val provider = ProductionStickerProvider(db,repo.files).also {
            it.attachInfo(context, ProviderInfo().apply { authority=ExportProfile.AUTHORITY;exported=true })
        }
        val sound = b.stickers.first { it.sound != null }.sound!!
        val soundUri = Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+sound.name)
        assertThrows(java.io.FileNotFoundException::class.java) { provider.openFile(soundUri,"r") }
        assertThrows(java.io.FileNotFoundException::class.java) { provider.getType(soundUri) }
        repo.publish(id)
        provider.query(Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers/"+b.pack.externalId),null,null,null,null).use {
            assertEquals(3,it.count)
            val column = it.getColumnIndexOrThrow("sticker_sound_file_name")
            var sounds=0;var silent=0
            while(it.moveToNext()) { if(it.isNull(column)) silent++ else sounds++ }
            assertEquals(2,sounds);assertEquals(1,silent)
        }
        assertEquals(sound.mime,provider.getType(soundUri))
        provider.openAssetFile(soundUri,"r").use { assertEquals(sound.bytes,it.length) }
        assertThrows(IllegalArgumentException::class.java) { provider.openFile(soundUri,"w") }
        assertThrows(UnsupportedOperationException::class.java) { provider.delete(soundUri,null,null) }
        val visualCopyId=repo.prepareWithoutSound(id,b.snapshot.id,SoundExportMode.WITHOUT_SOUND_CONFIRMED,"Sin sonido") {}
        val visualCopy=repo.bundle(visualCopyId)!!
        assertNotEquals(b.pack.externalId,visualCopy.pack.externalId);assertFalse(visualCopy.hasSound)
        assertEquals(2,repo.bundle(id)!!.stickers.count { it.sound!=null })
        repo.publish(visualCopyId)
        provider.openAssetFile(soundUri,"r").use { assertEquals(sound.bytes,it.length) }
        assertTrue(stickers.all { lib.file(it.asset.path).exists() })
        val sid=repo.restore(id,b.snapshot.id) {}
        val restored=repo.bundle(id)!!
        assertTrue(restored.snapshot.version>b.snapshot.version);assertEquals(sid,restored.snapshot.id)
        assertEquals(2,restored.stickers.count { it.sound!=null })
        val privateRestored = restored.stickers.first { it.sound != null }.sound!!
        val restoredUri=Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+privateRestored.name)
        assertThrows(java.io.FileNotFoundException::class.java) { provider.openFile(restoredUri,"r") }
        repo.publish(id,sid)
        provider.openAssetFile(restoredUri,"r").use { assertEquals(privateRestored.bytes,it.length) }
        provider.openAssetFile(soundUri,"r").use { assertEquals(sound.bytes,it.length) }
        val originalAudio=stickers.first { it.hasSound }.audio!!
        assertThrows(IllegalArgumentException::class.java) {
            provider.openFile(Uri.parse("content://"+ExportProfile.AUTHORITY+"/stickers_asset/"+b.pack.externalId+"/"+originalAudio.path),"r")
        }
        val storedSound=repo.files.resource(b.snapshot,sound.name)
        val bytes=storedSound.readBytes()
        storedSound.writeBytes(bytes.copyOf().also { it[it.lastIndex]=(it.last().toInt() xor 1).toByte() })
        assertThrows(java.io.FileNotFoundException::class.java) { provider.openFile(soundUri,"r") }
        assertEquals(originalAudio.hash,AudioEngine.hash(lib.file(originalAudio.path)))
    }
}
