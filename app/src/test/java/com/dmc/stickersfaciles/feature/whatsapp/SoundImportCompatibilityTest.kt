package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Contract boundaries and orchestration only; no Android/WhatsApp execution. */
class SoundImportCompatibilityTest {
    @Test fun observedAacDurationIsWithinOfficialMetadataLimit() { assertEquals(3861L,SoundProfile.aacMetadataDurationMs(3861)) }
    @Test fun exactTenSecondsIsValidMetadata() { assertEquals(10000L,SoundProfile.aacMetadataDurationMs(10000)) }
    @Test fun absentMetadataCannotPassOnDecoderSuccessAlone() {
        assertEquals(AudioIssue.CORRUPT,assertThrows(AudioFailure::class.java) { SoundProfile.aacMetadataDurationMs(null) }.issue)
    }
    @Test fun zeroAndNegativeMetadataAreRejected() {
        for(n in listOf(0L,-1L)) assertEquals(AudioIssue.CORRUPT,assertThrows(AudioFailure::class.java) { SoundProfile.aacMetadataDurationMs(n) }.issue)
    }
    @Test fun ExcessAndMaliciousMetadataCannotOverflowIntoValidDuration() {
        for(n in listOf(10001L,Long.MAX_VALUE)) assertEquals(AudioIssue.DURATION,assertThrows(AudioFailure::class.java) { SoundProfile.aacMetadataDurationMs(n) }.issue)
    }
    @Test fun fallbackReportsActualOpusFailureThenTriesAac()=runBlocking {
        val attempts=mutableListOf<SoundEncoding>();val failures=mutableListOf<Pair<SoundEncoding,AudioIssue>>()
        val result=SoundExportPolicy.encode(onFailure={ encoding,issue -> failures+=encoding to issue }) { encoding ->
            attempts+=encoding
            if(encoding==SoundEncoding.OPUS) throw AudioFailure(AudioIssue.PROCESSING)
            encoding
        }
        assertEquals(listOf(SoundEncoding.OPUS,SoundEncoding.AAC),attempts)
        assertEquals(listOf(SoundEncoding.OPUS to AudioIssue.PROCESSING),failures);assertEquals(SoundEncoding.AAC,result)
    }
    @Test fun cancelledOpusAttemptDoesNotLogFalseFailureOrTryAac()=runBlocking {
        var failures=0;var attempts=0
        try { SoundExportPolicy.encode<Unit>(onFailure={ _,_->failures++ }) { attempts++;throw CancellationException() };fail() }
        catch(_:CancellationException) { assertEquals(0,failures);assertEquals(1,attempts) }
    }
    @Test fun resourceFailureIsReportedAndStopsWithoutFallback()=runBlocking {
        var failures=0;var attempts=0
        try { SoundExportPolicy.encode<Unit>(onFailure={ _,_->failures++ }) { attempts++;throw AudioFailure(AudioIssue.RESOURCES) };fail() }
        catch(e:ExportFailure) { assertEquals(ExportIssue.STORAGE,e.issue);assertEquals(1,failures);assertEquals(1,attempts) }
    }
    @Test fun successfulOpusDoesNotReportFallback()=runBlocking {
        var failures=0
        val result=SoundExportPolicy.encode(onFailure={ _,_->failures++ }) { it }
        assertEquals(SoundEncoding.OPUS,result);assertEquals(0,failures)
    }
    @Test fun diagnosticContainsOnlyTypedCodecAndFailure() {
        val message=ExportDiagnostic(ExportStage.SOUND_ATTEMPT_FAILED,soundFormat=ExportSoundFormat.OGG_OPUS,audioIssue=AudioIssue.CODEC).message()
        assertTrue(message.contains("audioIssue=CODEC"));assertTrue(message.contains("soundFormat=OGG_OPUS"))
        assertFalse(message.contains("content://"));assertFalse(message.contains("exception message"))
    }
}
