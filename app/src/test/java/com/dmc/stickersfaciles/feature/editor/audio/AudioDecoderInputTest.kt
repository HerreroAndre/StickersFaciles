package com.dmc.stickersfaciles.feature.editor.audio

import android.media.MediaExtractor
import org.junit.Assert.*
import org.junit.Test

class AudioDecoderInputTest {
    @Test fun endOfInputDoesNotReadSentinelFlags() {
        assertFalse(AudioDecoder.hasReadableSample(-1) { error("No current sample at EOS") })
    }

    @Test fun exhaustedInputIsNotMistakenForEncryptedData() {
        assertFalse(AudioDecoder.hasReadableSample(-1) { -1 })
    }

    @Test fun clearAndSyncSamplesAreAccepted() {
        assertTrue(AudioDecoder.hasReadableSample(1024) { 0 })
        assertTrue(AudioDecoder.hasReadableSample(1024) { MediaExtractor.SAMPLE_FLAG_SYNC })
        assertTrue(AudioDecoder.hasReadableSample(0) { 0 })
    }

    @Test fun encryptedSamplesRemainRejected() {
        listOf(MediaExtractor.SAMPLE_FLAG_ENCRYPTED,
            MediaExtractor.SAMPLE_FLAG_ENCRYPTED or MediaExtractor.SAMPLE_FLAG_SYNC).forEach { flags ->
            try {
                AudioDecoder.hasReadableSample(1024) { flags }
                fail("Encrypted input must not be sent to a clear decoder")
            } catch (e: AudioFailure) { assertEquals(AudioIssue.FORMAT, e.issue) }
        }
    }
}
