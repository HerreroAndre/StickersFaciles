package com.dmc.stickersfaciles

import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Real Android decoding/encoding tests, prepared for 6C; compilation is not execution. */
class AudioEngineTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(directory:File):File {
        val file=File(directory,"source.wav")
        val count=AudioCapabilities.RATE*2L
        RandomAccessFile(file,"rw").use { out ->
            out.setLength(44);out.seek(44)
            for(i in 0 until count) {
                val value=(kotlin.math.sin(i*2*Math.PI*440/AudioCapabilities.RATE)*8000).toInt()
                out.write(value and 255);out.write((value shr 8) and 255)
            }
        }
        PcmAudio.finishWav(file,count);return file
    }
    private fun workspace()=AudioWorkspace(File(context.cacheDir,"audio-test-"+UUID.randomUUID()))
    @Test fun realWavCropVolumeSilenceAndOriginalIntegrity()= runBlocking {
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory);val hash=AudioEngine.hash(source)
            val info=AudioInspector().inspect(source);assertEquals("audio/raw",info.tracks.single().mime)
            val result=AudioEngine().process(source,0,AudioSelection(250_000,1_250_000,250_000,gain=0.5f),AudioTarget.LOCAL,workspace)
            assertEquals(1_250_000L,result.durationUs);assertEquals(hash,AudioEngine.hash(source))
            assertEquals(AudioCapabilities.WAVE_POINTS,result.waveform.size);assertTrue(result.waveform.max()>0f)
            RandomAccessFile(result.file,"r").use { it.seek(44);assertEquals(0,it.readUnsignedByte());assertEquals(0,it.readUnsignedByte()) }
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun realOpusEncodingContainerAndFullDecode()= runBlocking {
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory)
            val result=AudioEngine().process(source,0,AudioSelection(0,1_000_000),AudioTarget.WHATSAPP,workspace,SoundEncoding.OPUS)
            assertTrue(SoundContainer.opus(result.file).packets>1)
            assertTrue(result.file.length()<=AudioCapabilities.WHATSAPP_MAX_BYTES)
            AudioEngine().validate(result.file,SoundEncoding.OPUS,AudioTarget.WHATSAPP,1_000_000)
            Unit
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun nativeOpusFractionalEndingsKeepPcmDurationAndOriginal()=runBlocking {
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory);val original=AudioEngine.hash(source)
            for(end in listOf(17_000L,1_927_229L,1_999_999L)) {
                val result=AudioEngine().process(source,0,AudioSelection(0,end),AudioTarget.WHATSAPP,workspace,SoundEncoding.OPUS)
                val expected=PcmAudio.sampleAt(end,AudioCapabilities.RATE)*1_000_000/AudioCapabilities.RATE
                assertEquals(expected,result.durationUs)
                assertEquals(expected,SoundContainer.opus(result.file).durationUs)
                AudioEngine().validate(result.file,SoundEncoding.OPUS,AudioTarget.WHATSAPP,expected)
                assertEquals(original,AudioEngine.hash(source))
            }
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun realAacEncodeDecodeAndEditListEvaluation()= runBlocking {
        assumeTrue(AudioEncoder().available(SoundEncoding.AAC))
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory)
            val encoded=File(workspace.directory,"native.m4a")
            AudioEncoder().encode(source,encoded,SoundEncoding.AAC,64000)
            val info=AudioInspector().inspect(encoded)
            assertFalse(info.hasVideo)
            val track=info.tracks.single()
            assertEquals("audio/mp4a-latm",track.mime)
            var decoded=0L
            AudioDecoder().decode(encoded,track,0,track.durationUs) { block,_,_ -> decoded+=block.size }
            assertTrue("AAC must actually decode",decoded>0)
            val structure=runCatching { SoundContainer.m4a(encoded) }
            if(structure.isSuccess) {
                val reader=android.media.MediaMetadataRetriever()
                val metadataMs=try {
                    reader.setDataSource(encoded.absolutePath)
                    reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                } finally { reader.release() }
                assertTrue(SoundProfile.aacMetadataDurationMs(metadataMs)>0)
                AudioEngine().validate(encoded,SoundEncoding.AAC,AudioTarget.WHATSAPP,2_000_000)
            } else {
                // A native M4A can decode yet be ineligible for WhatsApp because of edit lists.
                assertEquals("Edit lists are incompatible",structure.exceptionOrNull()?.message)
                try { AudioEngine().validate(encoded,SoundEncoding.AAC,AudioTarget.WHATSAPP);fail("edit list") }
                catch(e:AudioFailure) { assertEquals(AudioIssue.FORMAT,e.issue);assertEquals("Edit lists are incompatible",e.cause?.message) }
            }
            Unit
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun waveformCanBeSkippedWithoutChangingSoundOrOriginal()=runBlocking {
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory);val original=AudioEngine.hash(source)
            val engine=AudioEngine()
            val a=engine.process(source,0,AudioSelection(0,1_000_000),AudioTarget.LOCAL,workspace)
            val b=engine.process(source,0,AudioSelection(0,1_000_000),AudioTarget.LOCAL,workspace,waveformRequired=false)
            assertTrue(a.waveform.isNotEmpty());assertTrue(b.waveform.isEmpty())
            assertEquals(a.durationUs,b.durationUs);assertArrayEquals(a.file.readBytes(),b.file.readBytes())
            assertEquals(original,AudioEngine.hash(source))
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun volumeAdjustmentStillWorksWithoutWaveform()=runBlocking {
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory);val engine=AudioEngine()
            val a=engine.process(source,0,AudioSelection(0,1_000_000),AudioTarget.LOCAL,workspace,waveformRequired=false)
            val b=engine.process(source,0,AudioSelection(0,1_000_000,gain=0.5f),AudioTarget.LOCAL,workspace,waveformRequired=false)
            RandomAccessFile(a.file,"r").use { full ->
                RandomAccessFile(b.file,"r").use { half ->
                    full.seek(44);half.seek(44)
                    repeat(1024) {
                        val sample=java.lang.Short.reverseBytes(full.readShort())
                        assertEquals(PcmAudio.gain(sample,0.5f),java.lang.Short.reverseBytes(half.readShort()))
                    }
                }
            }
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun cancelledImportLeavesNoPartialCopy()= runBlocking {
        val workspace=workspace()
        try {
            val input=object:java.io.InputStream() {
                override fun read():Int=0
                override fun read(bytes:ByteArray,offset:Int,length:Int):Int { throw CancellationException("test") }
            }
            try { workspace.import { input };fail("cancelled") } catch(_:CancellationException) {}
            assertTrue(workspace.directory.listFiles().orEmpty().isEmpty())
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun trackInspectionRejectsCorruptBytes() {
        val workspace=workspace()
        try {
            val corrupt=File(workspace.directory,"fake.mp3").apply { writeText("not audio") }
            try { AudioInspector().inspect(corrupt);fail("corrupt") } catch(_:AudioFailure) {}
        } finally { workspace.directory.deleteRecursively() }
    }
    @Test fun cancelledProcessingNeverChangesSource()= runBlocking {
        val workspace=workspace()
        try {
            val source=fixture(workspace.directory);val hash=AudioEngine.hash(source)
            try {
                AudioEngine().process(source,0,AudioSelection(0,1_000_000),AudioTarget.LOCAL,workspace) {
                    throw CancellationException("Cancel during actual native decode")
                }
                fail("Cancellation must not publish")
            } catch(_:CancellationException) {}
            assertEquals(hash,AudioEngine.hash(source));assertEquals(1,workspace.directory.listFiles().orEmpty().size)
        } finally { workspace.directory.deleteRecursively() }
    }
}
