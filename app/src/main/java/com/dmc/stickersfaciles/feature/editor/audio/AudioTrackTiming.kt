package com.dmc.stickersfaciles.feature.editor.audio

/** Convert a verified source-clock endpoint to a span relative to the first audio PTS. */
internal object AudioTrackTiming {
    fun relativeDurationUs(reportedUs: Long, firstUs: Long, tailPts: List<Long>,
        rate: Int, reachedEnd: Boolean): Long {
        require(reportedUs > 0 && firstUs >= 0 && rate in AudioCapabilities.MIN_INPUT_RATE..AudioCapabilities.MAX_INPUT_RATE)
        if (firstUs == 0L || firstUs >= reportedUs || !reachedEnd || tailPts.size != 3) return reportedUs
        val (a, b, c) = tailPts
        if (a < firstUs || b <= a || c <= b) return reportedUs
        val before = b - a
        val last = c - b
        // AAC cadence can alternate by one microsecond when its sample period is rounded.
        if (kotlin.math.abs(last - before) > 1L || c > Long.MAX_VALUE - last) return reportedUs
        val endUs = c + minOf(before, last)
        val oneSampleUs = (1_000_000L + rate - 1) / rate
        // Do not subtract an origin from an already-relative duration or accept a short/truncated tail.
        if (kotlin.math.abs(endUs - reportedUs) > oneSampleUs) return reportedUs
        return reportedUs - firstUs
    }
}
