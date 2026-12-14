package com.dmc.stickersfaciles.feature.editor.audio

import com.dmc.stickersfaciles.feature.editor.SoundEdit
import org.junit.Assert.*
import org.junit.Test

class AudioTrackTimingTest {
    private val reported = 3_865_520L
    private val first = 128_208L
    private val tail = listOf(3_801_541L, 3_822_874L, 3_844_208L)
    private fun duration(pts: List<Long> = tail, end: Boolean = true, start: Long = first) =
        AudioTrackTiming.relativeDurationUs(reported, start, pts, 48_000, end)

    @Test fun screenRecordingEndpointBecomesRelativeSpan() {
        assertEquals(3_737_312L, duration())
        assertEquals(179_390L, PcmAudio.sampleAt(duration(), 48_000))
    }

    @Test fun sharedVideoAddsInitialSilenceExactlyOnce() {
        val track = AudioTrackInfo(0, "audio/mp4a-latm", 48_000, 2, duration(), first, null)
        val sound = SoundEdit.initial("a".repeat(64), 100, track, fromVideo = true)
        assertEquals(first, sound.selection.offsetUs)
        assertEquals(3_737_312L, sound.selection.endUs)
        assertEquals(reported, sound.durationUs)
        // The observed decoded endpoint from the device now covers the selected content.
        assertTrue(179_392L >= PcmAudio.sampleAt(sound.selection.endUs, 48_000))
    }

    @Test fun alreadyRelativeMetadataDoesNotLoseItsOrigin() {
        assertEquals(reported, duration(tail.map { it + first }))
    }

    @Test fun zeroOriginRemainsUnchanged() {
        assertEquals(reported, duration(start = 0))
    }

    @Test fun truncatedTailCannotNormalizeTheDuration() {
        assertEquals(reported, duration(tail.map { it - 100_000 }))
    }

    @Test fun incompleteProbeCannotNormalizeTheDuration() {
        assertEquals(reported, duration(end = false))
        assertEquals(reported, duration(tail.takeLast(2)))
    }

    @Test fun irregularOrReversedCadenceRemainsUnchanged() {
        assertEquals(reported, duration(listOf(3_700_000, 3_822_874, 3_844_208)))
        assertEquals(reported, duration(tail.reversed()))
    }

    @Test fun invalidOrOverflowingEndpointIsNotSubtracted() {
        assertEquals(reported, duration(start = reported + 1))
        assertEquals(Long.MAX_VALUE, AudioTrackTiming.relativeDurationUs(
            Long.MAX_VALUE, 1, listOf(Long.MAX_VALUE - 4, Long.MAX_VALUE - 2, Long.MAX_VALUE), 48_000, true))
    }
}
