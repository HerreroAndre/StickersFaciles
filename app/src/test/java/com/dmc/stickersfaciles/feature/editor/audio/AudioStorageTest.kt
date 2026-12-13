package com.dmc.stickersfaciles.feature.editor.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AudioStorageTest {
    private fun root()=java.nio.file.Files.createTempDirectory("audio-storage-").toFile()
    @Test fun privateCopyHashesActualBytesAndPreservesOriginal()=runBlocking {
        val root=root()
        try {
            val source=File(root,"original").apply { writeBytes(ByteArray(70000) { (it%251).toByte() }) }
            val before=source.readBytes();val workspace=AudioWorkspace(File(root,"work"))
            val (copy,hash)=workspace.import { source.inputStream() }
            assertArrayEquals(before,source.readBytes());assertArrayEquals(before,copy.readBytes())
            assertEquals(AudioEngine.hash(source),hash);assertNotEquals(source,copy)
        } finally { root.deleteRecursively() }
    }
    @Test fun cancellationDeletesOnlyItsOwnTemporaryCopy()=runBlocking {
        val root=root()
        try {
            val workspace=AudioWorkspace(root);val unrelated=File(root,"keep").apply { writeText("keep") }
            try {
                workspace.import { object:java.io.InputStream() {
                    override fun read()=0
                    override fun read(bytes:ByteArray,offset:Int,length:Int):Int=throw CancellationException("cancel test")
                } }; fail("cancelled")
            } catch(_:CancellationException) {}
            assertEquals(listOf(unrelated.name),root.listFiles()!!.map { it.name });assertEquals("keep",unrelated.readText())
        } finally { root.deleteRecursively() }
    }
    @Test fun emptySourceIsNotPublished()=runBlocking {
        val root=root()
        try {
            try { AudioWorkspace(root).import { byteArrayOf().inputStream() };fail("empty") } catch(e:AudioFailure) { assertEquals(AudioIssue.CORRUPT,e.issue) }
            assertTrue(root.listFiles()!!.isEmpty())
        } finally { root.deleteRecursively() }
    }
    // Deliberately synthetic STRUCTURAL pages. These tests do not claim real Opus encoding or decoding.
    private fun page(packet:ByteArray,sequence:Int,flags:Int,granule:Long):ByteArray {
        val head=ByteBuffer.allocate(28+packet.size).order(ByteOrder.LITTLE_ENDIAN)
        head.put("OggS".toByteArray());head.put(0);head.put(flags.toByte());head.putLong(granule);head.putInt(123);head.putInt(sequence);head.putInt(0)
        head.put(1);head.put(packet.size.toByte());head.put(packet)
        val bytes=head.array()
        var crc=0
        bytes.forEach { b->crc=crc xor ((b.toInt() and 255) shl 24);repeat(8) { crc=if(crc<0) (crc shl 1) xor 0x04c11db7 else crc shl 1 } }
        ByteBuffer.wrap(bytes,22,4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc);return bytes
    }
    private fun ogg(finalGranule:Long=48312):ByteArray {
        val head=ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".toByteArray()).put(1).put(1).putShort(312).putInt(48000).putShort(0).put(0).array()
        val tags=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).put("OpusTags".toByteArray()).putInt(0).putInt(0).array()
        return page(head,0,2,0)+page(tags,1,0,0)+page(byteArrayOf(0x78,0),2,4,finalGranule)
    }
    private fun testFile(bytes:ByteArray,block:(File)->Unit) { val f=File.createTempFile("ogg-structural-", ".opus");try { f.writeBytes(bytes);block(f) } finally { f.delete() } }
    @Test fun structuralGranuleSubtractsPreskip() { testFile(ogg()) { assertEquals(1_000_000L,SoundContainer.opus(it).durationUs) } }
    @Test fun endOfStreamRequiresItsOwnGranule() { testFile(ogg(-1)) { try { SoundContainer.opus(it);fail("missing final granule") } catch(_:IllegalArgumentException) {} } }
    @Test fun maliciousGranuleCannotOverflowIntoShortDuration() { testFile(ogg(Long.MAX_VALUE)) { try { SoundContainer.opus(it);fail("duration overflow") } catch(_:ArithmeticException) {} } }
    @Test fun corruptedChecksumRejected() { val bytes=ogg();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();testFile(bytes) { try { SoundContainer.opus(it);fail("crc") } catch(_:IllegalArgumentException) {} } }
    @Test fun chainedOrTrailingDataRejected() { testFile(ogg()+ogg()) { try { SoundContainer.opus(it);fail("chained") } catch(_:IllegalArgumentException) {} } }
    @Test fun missingEndOfStreamRejected() {
        val bytes=ogg();testFile(bytes.copyOfRange(0,bytes.size-30)) { try { SoundContainer.opus(it);fail("truncated") } catch(_:Exception) {} }
    }
}
