package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExportClientErrorTest {
    @Test fun absentEmptyAndGenericMessagesRemainDistinct() {
        assertEquals(ExportClientError.NOT_PROVIDED,ExportClientErrorClassifier.classify(null))
        assertEquals(ExportClientError.EMPTY,ExportClientErrorClassifier.classify("  "))
        assertEquals(ExportClientError.GENERIC_PACK,ExportClientErrorClassifier.classify("There's a problem with the sticker pack"))
    }
    @Test fun documentedSoundDiagnosticsAreCategorized() {
        val samples=mapOf(
            "a .m4a sticker sound must not contain an edit list" to ExportClientError.SOUND_EDIT_LIST,
            "sticker sound max duration is: 10000 ms" to ExportClientError.SOUND_DURATION,
            "cannot read the duration of the sticker sound" to ExportClientError.SOUND_DURATION,
            "sticker sound should be at most 262144 bytes" to ExportClientError.SOUND_SIZE,
            "a .opus sticker sound should be Opus audio in an Ogg container" to ExportClientError.SOUND_FORMAT,
            "a .m4a sticker sound should be AAC audio in an MP4 (M4A) container" to ExportClientError.SOUND_FORMAT,
            "cannot open sticker sound file" to ExportClientError.SOUND_READ,
            "sticker sound file is empty" to ExportClientError.SOUND_READ
        )
        samples.forEach { (message,expected) -> assertEquals(expected,ExportClientErrorClassifier.classify(message)) }
    }
    @Test fun documentedVisualDiagnosticsAreCategorizedSeparately() {
        assertEquals(ExportClientError.VISUAL_FORMAT,ExportClientErrorClassifier.classify("Error parsing webp image"))
        assertEquals(ExportClientError.VISUAL_SIZE,ExportClientErrorClassifier.classify("animated sticker should be less than 500KB"))
        assertEquals(ExportClientError.VISUAL_DURATION,ExportClientErrorClassifier.classify("animated sticker frame duration limit is 8"))
    }
    @Test fun privateNamesAndUnknownClientCodesAreNotUsedAsErrors() {
        assertEquals(ExportClientError.OTHER,ExportClientErrorClassifier.classify("pack name: a .m4a sticker sound must not contain an edit list"))
        assertEquals(ExportClientError.OTHER,ExportClientErrorClassifier.classify("undocumented_error_code"))
    }
    @Test fun onlyBoundedPrefixIsInspected() {
        assertEquals(ExportClientError.OTHER,ExportClientErrorClassifier.classify("x".repeat(2048)+"cannot open sticker sound file"))
    }
    @Test fun categoryDoesNotEchoPrivateSuffixOrRetainItInLog() {
        val text="cannot open sticker sound file, sticker pack identifier: Nombre privado, sound file: /private/audio.m4a"
        val category=ExportClientErrorClassifier.classify(text)
        val diagnostic=ExportDiagnostic(ExportStage.RETURN,clientError=category,returnCode=0,result=AttemptResult.REJECTED).message()
        assertTrue(diagnostic.contains("SOUND_READ"));assertTrue(diagnostic.contains("returnCode=0"))
        assertFalse(diagnostic.contains("Nombre"));assertFalse(diagnostic.contains("/private"));assertFalse(diagnostic.contains("audio.m4a"))
    }
    @Test fun descriptorSuccessIsDistinguishedFromOpenRequest() {
        val request=ExportDiagnostic(ExportStage.PROVIDER_OPEN,resource=ExportAssetKind.SOUND).message()
        val opened=ExportDiagnostic(ExportStage.PROVIDER_OPENED,member=1,resource=ExportAssetKind.SOUND,
            outputBytes=32641,durationMs=3934,soundFormat=ExportSoundFormat.OGG_OPUS).message()
        assertNotEquals(request,opened);assertTrue(opened.contains("soundFormat=OGG_OPUS"));assertTrue(opened.contains("member=1"))
    }
}
