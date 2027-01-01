package com.dmc.stickersfaciles

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

/** Compilada, no ejecutada. Audio de fixture silencioso; no accede al micrófono. */
class EditorMediaCoordinationTest {
    private fun fixture(block:suspend (EditorViewModel,EditorRepository,File)->Unit)=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val root=File(context.cacheDir,"media-coordinate-"+UUID.randomUUID()).apply { mkdirs() }
        val db=Room.inMemoryDatabaseBuilder(context,LibraryDatabase::class.java).build()
        val library=RoomLibraryRepository(db,PrivateMediaStore(File(root,"media")),context.contentResolver)
        val editor=EditorRepository(DraftFiles(File(root,"drafts")),context.contentResolver,library,File(root,"output"))
        val visual=File(root,"visual.png")
        val bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        try { visual.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } } finally { bitmap.recycle() }
        val p=editor.create(Uri.fromFile(visual).toString())
        val foreground=ActivityScenario.launch(ComponentActivity::class.java)
        val player=withContext(Dispatchers.Main) { AudioPlayback(context) }
        val vm=withContext(Dispatchers.Main) { EditorViewModel(editor,SavedStateHandle(mapOf("draft" to p.id)),player) }
        try {
            withTimeout(10_000) { vm.state.first { it.project!=null && !it.busy && !it.rendering } }
            block(vm,editor,root)
        } finally {
            withContext(Dispatchers.Main) { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin();player.close() }
            foreground.close();db.close();root.deleteRecursively()
        }
    }
    private fun silence(root:File)=File(root,"silence.wav").apply {
        RandomAccessFile(this,"rw").use { it.setLength(44+48000*2L*4) }
        PcmAudio.finishWav(this,48000)
    }
    private suspend fun candidate(vm:EditorViewModel,root:File) {
        withContext(Dispatchers.Main) { vm.openSoundTool();vm.importSound(Uri.fromFile(silence(root)).toString()) }
        withTimeout(10_000) { vm.state.first { it.soundTool?.candidate!=null && it.soundTool.busy==false } }
    }
    @Test fun mainAndCandidateUseOneCoordinatorAndExplicitPauseKeepsProvisional()=fixture { vm,_,root ->
        candidate(vm,root)
        withContext(Dispatchers.Main) { vm.applySound() }
        val applied=vm.state.value.project!!
        withContext(Dispatchers.Main) { vm.openSoundTool();vm.prepareSoundPreview() }
        withTimeout(10_000) { vm.state.first { it.soundTool?.result!=null && it.soundTool.busy==false } }
        withContext(Dispatchers.Main) { vm.listenCandidate() }
        withTimeout(10_000) { vm.state.first { it.playbackTarget==EditorPlaybackTarget.CANDIDATE && it.playing } }
        withContext(Dispatchers.Main) { vm.play() }
        withTimeout(10_000) { vm.state.first { it.playbackTarget==EditorPlaybackTarget.STICKER && it.playing } }
        withContext(Dispatchers.Main) { vm.listenCandidate() }
        withTimeout(10_000) { vm.state.first { it.playbackTarget==EditorPlaybackTarget.CANDIDATE && it.playing } }
        withContext(Dispatchers.Main) { vm.pause() }
        assertFalse(vm.state.value.playing);assertFalse(vm.state.value.playbackPreparing)
        assertNotNull(vm.state.value.soundTool?.candidate)
        assertEquals(applied,vm.state.value.project)
    }
    @Test fun candidateCancelPreservesRecipeAndApplyCreatesOneUndoableChange()=fixture { vm,editor,root ->
        val before=vm.state.value.project!!
        candidate(vm,root)
        withContext(Dispatchers.Main) { vm.cancelSoundTool() }
        assertEquals(before,vm.state.value.project);assertFalse(vm.state.value.canUndo)
        candidate(vm,root)
        val selected=vm.state.value.soundTool!!.candidate
        withContext(Dispatchers.Main) { vm.applySound() }
        assertEquals(selected,vm.state.value.project!!.sound);assertTrue(vm.state.value.canUndo)
        withContext(Dispatchers.Main) { vm.undo() }
        assertNull(vm.state.value.project!!.sound)
        withContext(Dispatchers.Main) { vm.redo();vm.persistOnStop() }
        assertEquals(selected,vm.state.value.project!!.sound)
        assertNull(vm.state.value.soundTool)
        assertFalse(vm.state.value.playing)
        withContext(Dispatchers.Main) { vm.flush() }
        assertEquals(selected,editor.drafts.load(before.id).first.sound)
    }
    @Test fun stoppingDuringPreparationNeverRestoresPlaybackOrAppliesCandidate()=fixture { vm,_,root ->
        candidate(vm,root)
        val before=vm.state.value.project!!
        withContext(Dispatchers.Main) { vm.listenCandidate();vm.persistOnStop() }
        delay(200)
        assertFalse(vm.state.value.playing);assertFalse(vm.state.value.playbackPreparing)
        assertNull(vm.state.value.soundTool)
        assertEquals(before,vm.state.value.project)
    }
}
