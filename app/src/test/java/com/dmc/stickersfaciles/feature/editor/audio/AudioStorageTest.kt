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
    private fun ogg(finalGranule:Long=48312, finalFlags:Int=4):ByteArray {
        val head=ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".toByteArray()).put(1).put(1).putShort(312).putInt(48000).putShort(0).put(0).array()
        val tags=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).put("OpusTags".toByteArray()).putInt(0).putInt(0).array()
        return page(head,0,2,0)+page(tags,1,0,0)+page(byteArrayOf(0x78,0),2,finalFlags,finalGranule)
    }
    private fun testFile(bytes:ByteArray,block:(File)->Unit) { val f=File.createTempFile("ogg-structural-", ".opus");try { f.writeBytes(bytes);block(f) } finally { f.delete() } }
    private fun reason(bytes:ByteArray):SoundContainer.OpusFailure {
        var failure:SoundContainer.OpusFailure?=null
        testFile(bytes) {
            failure=assertThrows(SoundContainer.OpusFailure::class.java) { SoundContainer.opus(it) }
        }
        return requireNotNull(failure)
    }
    @Test fun invalidChecksumReportsChecksumWithoutFileData() {
        val bytes=ogg();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        val error=reason(bytes)
        assertEquals(SoundContainer.OpusCheck.CHECKSUM,error.check);assertEquals(2L,error.page)
        assertEquals("CHECKSUM",error.message)
    }
    @Test fun validPagesWithoutEosAreStillRejectedWithSpecificReason() {
        assertEquals(SoundContainer.OpusCheck.EOS,reason(ogg(finalFlags=0)).check)
    }
    @Test fun eosWithoutOwnGranuleIsNotAcceptedForNativeMuxerCompatibility() {
        assertEquals(SoundContainer.OpusCheck.EOS,reason(ogg(-1)).check)
    }
    @Test fun invalidHeaderReportsHeaderBeforeInspectingPayload() {
        val bytes=ogg();bytes[0]=0
        assertEquals(SoundContainer.OpusCheck.HEADER,reason(bytes).check)
    }
    @Test fun trailingStreamReportsEosAndRemainsRejected() {
        assertEquals(SoundContainer.OpusCheck.EOS,reason(ogg()+ogg()).check)
    }
    private fun nativeOgg(packets:List<ByteArray> = List(4) { byteArrayOf(0x78,0) }):ByteArray {
        val header=ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".toByteArray()).put(1).put(1).putShort(312).putInt(48000).putShort(0).put(0).array()
        val tags=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).put("OpusTags".toByteArray()).putInt(0).putInt(0).array()
        var result=page(header,0,2,0)+page(tags,1,0,0)
        packets.forEachIndexed { i,p -> result+=page(p,i+2,0,i*960L) }
        return result
    }
    private fun pages(bytes:ByteArray):List<ByteArray> {
        val result=mutableListOf<ByteArray>();var at=0
        while(at<bytes.size) {
            val segments=bytes[at+26].toInt() and 255
            val body=(0 until segments).sumOf { bytes[at+27+it].toInt() and 255 }
            val end=at+27+segments+body
            result+=bytes.copyOfRange(at,end);at=end
        }
        return result
    }
    @Test fun nativeFinalizationAddsEosAndExactPreskipAdjustedDuration() {
        testFile(nativeOgg()) {
            val result=SoundContainer.finishNativeOpus(it,3000)
            assertEquals(62_500L,result.durationUs);assertEquals(4,result.packets)
            assertEquals(62_500L,SoundContainer.opus(it).durationUs)
            assertEquals(listOf(0L,0L,960L,1920L,2880L,3312L),pages(it.readBytes()).map { p->ByteBuffer.wrap(p,6,8).order(ByteOrder.LITTLE_ENDIAN).long })
        }
    }
    @Test fun finalizationPreservesPacketBytesAndOnlyLastPageEndsStream() {
        val original=nativeOgg()
        testFile(original) {
            SoundContainer.finishNativeOpus(it,3000)
            val before=pages(original);val after=pages(it.readBytes())
            assertEquals(before.size,after.size)
            before.zip(after).forEachIndexed { index,(a,b)->
                assertArrayEquals(a.copyOfRange(27,a.size),b.copyOfRange(27,b.size))
                assertEquals(index==after.lastIndex,b[5].toInt() and 4!=0)
            }
        }
    }
    @Test fun finalizedOutputIsIdempotent() {
        testFile(nativeOgg()) {
            SoundContainer.finishNativeOpus(it,3000);val before=it.readBytes()
            SoundContainer.finishNativeOpus(it,3000);assertArrayEquals(before,it.readBytes())
        }
    }
    @Test fun corruptNativeChecksumIsNeverRepairedOrMutated() {
        val original=nativeOgg().apply { this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte() }
        testFile(original) {
            assertThrows(SoundContainer.OpusFailure::class.java) { SoundContainer.finishNativeOpus(it,3000) }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun incompleteNativePageIsNotFinalized() {
        val original=nativeOgg().dropLast(1).toByteArray()
        testFile(original) {
            assertThrows(java.io.EOFException::class.java) { SoundContainer.finishNativeOpus(it,3000) }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun missingEncodedTailCannotBeHiddenByFinalGranule() {
        val original=nativeOgg()
        testFile(original) {
            assertThrows(SoundContainer.OpusFailure::class.java) { SoundContainer.finishNativeOpus(it,4000) }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun excessiveEncodedTailCannotBeSilentlyRemoved() {
        val original=nativeOgg()
        testFile(original) {
            assertThrows(SoundContainer.OpusFailure::class.java) { SoundContainer.finishNativeOpus(it,1000) }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun cancelledFirstPassDoesNotMutateNativeOutput() {
        val original=nativeOgg()
        testFile(original) {
            var pages=0
            assertThrows(CancellationException::class.java) {
                SoundContainer.finishNativeOpus(it,3000) { if(++pages==3) throw CancellationException() }
            }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun impossibleTocDurationIsRejectedBeforeMutation() {
        val original=nativeOgg(List(4) { byteArrayOf(0x7b,0) })
        testFile(original) {
            assertThrows(IllegalArgumentException::class.java) { SoundContainer.finishNativeOpus(it,3000) }
            assertArrayEquals(original,it.readBytes())
        }
    }
    @Test fun veryShortNativeStreamUsesPayloadCoverageEvenIfOldPtsGranuleIsZero() {
        testFile(nativeOgg(listOf(byteArrayOf(0x78,0)))) {
            assertEquals(2500L,SoundContainer.finishNativeOpus(it,120).durationUs)
            assertEquals(2500L,SoundContainer.opus(it).durationUs)
        }
    }
    @Test fun tocDurationControlsGranulesRatherThanNativePts() {
        testFile(nativeOgg(List(5) { byteArrayOf(0x80.toByte(),0) })) {
            assertEquals(4166L,SoundContainer.finishNativeOpus(it,200).durationUs)
            assertEquals(listOf(0L,0L,120L,240L,360L,480L,512L),pages(it.readBytes()).map { p->ByteBuffer.wrap(p,6,8).order(ByteOrder.LITTLE_ENDIAN).long })
        }
    }
    @Test fun finalizationBudgetsRejectInvalidPcmLength() {
        for(samples in listOf(0L,-1L,1_440_001L,Long.MAX_VALUE)) testFile(nativeOgg()) {
            val before=it.readBytes()
            assertThrows(IllegalArgumentException::class.java) { SoundContainer.finishNativeOpus(it,samples) }
            assertArrayEquals(before,it.readBytes())
        }
    }
    @Test fun structuralGranuleSubtractsPreskip() { testFile(ogg()) { assertEquals(1_000_000L,SoundContainer.opus(it).durationUs) } }
    @Test fun endOfStreamRequiresItsOwnGranule() { testFile(ogg(-1)) { try { SoundContainer.opus(it);fail("missing final granule") } catch(_:IllegalArgumentException) {} } }
    @Test fun maliciousGranuleCannotOverflowIntoShortDuration() { testFile(ogg(Long.MAX_VALUE)) { try { SoundContainer.opus(it);fail("duration overflow") } catch(_:ArithmeticException) {} } }
    @Test fun corruptedChecksumRejected() { val bytes=ogg();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();testFile(bytes) { try { SoundContainer.opus(it);fail("crc") } catch(_:IllegalArgumentException) {} } }
    @Test fun chainedOrTrailingDataRejected() { testFile(ogg()+ogg()) { try { SoundContainer.opus(it);fail("chained") } catch(_:IllegalArgumentException) {} } }
    @Test fun missingEndOfStreamRejected() {
        val bytes=ogg();testFile(bytes.copyOfRange(0,bytes.size-30)) { try { SoundContainer.opus(it);fail("truncated") } catch(_:Exception) {} }
    }
}
