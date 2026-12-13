package com.dmc.stickersfaciles

import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Native playback lifecycle contract; compiled only, no audible test executed during6B. */
class SoundPlaybackTest {
    @Test fun recorderChecksPermissionBeforeAccessingMicrophone()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        org.junit.Assume.assumeTrue(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
        val root=File(context.cacheDir,"record-denied-"+UUID.randomUUID())
        try {
            try { AudioRecorder(context).record(AudioWorkspace(root)) {};fail("permission") }
            catch(e:AudioFailure) { assertEquals(AudioIssue.PERMISSION,e.issue) }
            assertTrue(root.listFiles().orEmpty().isEmpty())
        } finally { root.deleteRecursively() }
    }
    @Test fun preparationDoesNotAutoPlayAndReleaseIsSafe()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(context.cacheDir,"sound-play-"+UUID.randomUUID()+".wav")
        RandomAccessFile(file,"rw").use { it.setLength(44+48000*2L) }
        PcmAudio.finishWav(file,48000)
        val player=withContext(Dispatchers.Main) { AudioPlayback(context) }
        try {
            val ready=CompletableDeferred<Unit>()
            withContext(Dispatchers.Main) { player.open(file,onReady={ready.complete(Unit)},onError={ready.completeExceptionally(IllegalStateException("native prepare"))}) }
            withTimeout(10_000) { ready.await() }
            withContext(Dispatchers.Main) {
                assertFalse(player.playing)
                player.play();player.pause();assertFalse(player.playing)
                player.stop();player.stop();assertFalse(player.playing);assertEquals(0,player.positionUs)
            }
        } finally { withContext(Dispatchers.Main) { player.close() };file.delete() }
    }
}
