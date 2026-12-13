package com.dmc.stickersfaciles.feature.editor.audio

import java.io.File
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.RandomAccessFile
import org.junit.Assert.*
import org.junit.Test

class AudioLogicTest {
    private fun selection(start:Long=0,end:Long=1_000_000,offset:Long=0,tail:Long=0,gain:Float=1f) =
        AudioSelection(start,end,offset,tail,gain)
    private fun bad(block:()->Unit) { try { block(); fail("Expected rejection") } catch(_:IllegalArgumentException) {} }
    private fun issue(expected:AudioIssue,block:()->Unit) { try { block(); fail("Expected audio error") } catch(e:AudioFailure) { assertEquals(expected,e.issue) } }
    @Test fun maliciousDurationCannotOverflow() { issue(AudioIssue.DURATION) { selection(end=Long.MAX_VALUE,offset=1).plan(Long.MAX_VALUE,AudioTarget.LOCAL) } }
    @Test fun sourceLongerThanWhatsAppCanBeTrimmed() { assertEquals(10_000_000L,selection(end=10_000_000).plan(300_000_000,AudioTarget.WHATSAPP).durationUs) }
    @Test fun localBudgetIsIndependent() { assertEquals(30_000_000L,selection(end=30_000_000).plan(60_000_000,AudioTarget.LOCAL).durationUs) }
    @Test fun cropPreservesSourcePositions() { val p=selection(2_000_000,5_000_000).plan(10_000_000,AudioTarget.LOCAL); assertEquals(2_000_000L,p.fromUs); assertEquals(3_000_000L,p.durationUs) }
    @Test fun positiveOffsetIsSilence() { val p=selection(offset=500_000).plan(2_000_000,AudioTarget.LOCAL); assertEquals(500_000L,p.leadUs); assertEquals(1_500_000L,p.durationUs) }
    @Test fun negativeOffsetExplicitlyCrops() { val p=selection(offset=-200_000).plan(2_000_000,AudioTarget.LOCAL); assertEquals(200_000L,p.fromUs); assertEquals(800_000L,p.durationUs) }
    @Test fun trailingSilenceCounts() { assertEquals(1_500_000L,selection(tail=500_000).plan(2_000_000,AudioTarget.LOCAL).durationUs) }
    @Test fun silenceCannotExceedOfficialDuration() { issue(AudioIssue.DURATION) { selection(end=10_000_000,tail=1).plan(20_000_000,AudioTarget.WHATSAPP) } }
    @Test fun localExcessRejected() { issue(AudioIssue.DURATION) { selection(end=30_000_001).plan(40_000_000,AudioTarget.LOCAL) } }
    @Test fun invertedSelectionRejected() { bad { selection(2,1).plan(10,AudioTarget.LOCAL) } }
    @Test fun emptySelectionRejected() { bad { selection(1,1).plan(10,AudioTarget.LOCAL) } }
    @Test fun negativeSelectionRejected() { bad { selection(-1,1).plan(10,AudioTarget.LOCAL) } }
    @Test fun outsideSourceRejected() { bad { selection(end=11).plan(10,AudioTarget.LOCAL) } }
    @Test fun offsetCannotDiscardEverything() { bad { selection(offset=-1_000_000).plan(2_000_000,AudioTarget.LOCAL) } }
    @Test fun nonFiniteGainRejected() { bad { selection(gain=Float.NaN).plan(2_000_000,AudioTarget.LOCAL) } }
    @Test fun gainRangeRejected() { bad { selection(gain=3f).plan(2_000_000,AudioTarget.LOCAL) } }
    @Test fun negativeTailRejected() { bad { selection(tail=-1).plan(2_000_000,AudioTarget.LOCAL) } }
    @Test fun integerRoundingDoesNotAccumulate() { assertEquals(1_440_000L,PcmAudio.sampleAt(30_000_000,48000)); assertEquals(44100L,PcmAudio.sampleAt(1_000_001,44100)) }
    @Test fun stereoDownmixAveragesChannels() { assertArrayEquals(shortArrayOf(0,200),PcmAudio.mono(shortArrayOf(-100,100,100,300),2)) }
    @Test fun monoIsUnchanged() { assertArrayEquals(shortArrayOf(1,-2),PcmAudio.mono(shortArrayOf(1,-2),1)) }
    @Test fun malformedChannelBlockRejected() { bad { PcmAudio.mono(shortArrayOf(1),2) } }
    @Test fun positiveClippingIsBounded() { assertEquals(32767.toShort(),PcmAudio.gain(30000,2f)) }
    @Test fun negativeClippingIsBounded() { assertEquals((-32768).toShort(),PcmAudio.gain((-30000).toShort(),2f)) }
    @Test fun volumeReduction() { assertEquals(500.toShort(),PcmAudio.gain(1000,0.5f)) }
    @Test fun silentInputNormalizationIsFinite() { assertTrue(PcmAudio.normalizedGain(0,1f,true).isFinite()) }
    @Test fun requestedGainIsProtectedFromClipping() { assertTrue(PcmAudio.normalizedGain(30000,2f,false)*30000<=32767f) }
    @Test fun minimumShortHasCorrectPeak() { assertEquals(32768,PcmAudio.peak(shortArrayOf(Short.MIN_VALUE))) }
    @Test fun normalizationUsesPeakTarget() { assertEquals(29204f/10000,PcmAudio.normalizedGain(10000,1f,true),0.001f) }
    @Test fun waveformUsesRealSamplesAndBoundedPoints() { val w=AudioWaveform(4,2);w.append(shortArrayOf(0,16384));w.append(shortArrayOf(-32768,0));assertEquals(listOf(0.5f,1f),w.values()) }
    @Test fun waveformIsIndependentOfBlockPartition() {
        val a=AudioWaveform(6,3); val b=AudioWaveform(6,3); val samples=shortArrayOf(10,20,30,40,50,60)
        a.append(samples); b.append(samples.copyOfRange(0,1));b.append(samples.copyOfRange(1,6));assertEquals(a.values(),b.values())
    }
    @Test fun waveformIgnoresExtraSamples() { val w=AudioWaveform(1,1);w.append(shortArrayOf(0,32767));assertEquals(listOf(0f),w.values()) }
    @Test fun officialByteAndTimeBoundaries() { SoundProfile.validate("tone.opus",1_000_000,10_000_000) }
    @Test fun oneExtraByteRejected() { issue(AudioIssue.TOO_LARGE) { SoundProfile.validate("tone.opus",1_000_001,1_000_000) } }
    @Test fun oneExtraMicrosecondRejected() { issue(AudioIssue.DURATION) { SoundProfile.validate("tone.m4a",100,10_000_001) } }
    @Test fun namesRejectTraversalAndEncoding() { listOf("../tone.opus","a..opus","%2f.opus","a/b.opus","x\\a.opus","x.mp3","a".repeat(124)+".opus").forEach { assertFalse(it,SoundProfile.safeName(it)) } }
    @Test fun namesAllowExactBoundary() { assertTrue(SoundProfile.safeName("a".repeat(123)+".opus")) }
    @Test fun wavFinalizationDoesNotModifySamples() {
        val f=File.createTempFile("pcm-", ".wav")
        try { RandomAccessFile(f,"rw").use { it.setLength(48);it.seek(44);it.write(byteArrayOf(1,2,3,4)) };PcmAudio.finishWav(f,2)
            RandomAccessFile(f,"r").use { assertEquals("RIFF",String(ByteArray(4).also(it::readFully)));it.seek(44);assertEquals(0x01020304,it.readInt()) }
        } finally { f.delete() }
    }
    @Test fun wavRejectsIncompleteResources() { val f=File.createTempFile("pcm-", ".wav");try { bad { PcmAudio.finishWav(f,2) } } finally { f.delete() } }
    private fun box(name:String,payload:ByteArray=byteArrayOf()):ByteArray {
        val out=ByteArrayOutputStream();DataOutputStream(out).use { it.writeInt(payload.size+8);it.writeBytes(name);it.write(payload) };return out.toByteArray()
    }
    private fun temporary(bytes:ByteArray,block:(File)->Unit) { val f=File.createTempFile("sound-", ".m4a");try { f.writeBytes(bytes);block(f) } finally { f.delete() } }
    @Test fun mp4StructureAcceptedButDoesNotClaimDecode() { temporary(box("ftyp")+box("moov")+box("mdat")) { SoundContainer.m4a(it) } }
    @Test fun mp4EditListRejected() { temporary(box("ftyp")+box("moov",box("trak",box("edts",box("elst"))))+box("mdat")) { bad { SoundContainer.m4a(it) } } }
    @Test fun mp4PayloadSubstringIsNotAnEditList() { temporary(box("ftyp")+box("moov")+box("mdat","edts elst".toByteArray())) { SoundContainer.m4a(it) } }
    @Test fun mp4MissingMovieRejected() { temporary(box("ftyp")+box("mdat")) { bad { SoundContainer.m4a(it) } } }
    @Test fun mp4CorruptBoxRejected() { temporary(byteArrayOf(0,0,0,50,102,116,121,112)) { bad { SoundContainer.m4a(it) } } }
    @Test fun oggRandomBytesRejected() { temporary(ByteArray(100)) { bad { SoundContainer.opus(it) } } }
    @Test fun sourceBudgetsDoNotEqualExportBudgets() { assertTrue(AudioCapabilities.MAX_INPUT_BYTES>AudioCapabilities.WHATSAPP_MAX_BYTES); assertTrue(AudioCapabilities.LOCAL_MAX_US>AudioCapabilities.WHATSAPP_MAX_US) }
}
