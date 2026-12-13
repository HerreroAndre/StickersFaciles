package com.dmc.stickersfaciles.feature.editor.audio

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.roundToInt

object PcmAudio {
    fun sampleAt(us: Long, rate: Int): Long { require(us >= 0 && rate in 8000..192000); return us / 1_000_000 * rate + us % 1_000_000 * rate / 1_000_000 }
    fun mono(samples: ShortArray, channels: Int): ShortArray {
        require(channels in 1..8 && samples.size % channels == 0)
        return ShortArray(samples.size / channels) { frame ->
            (0 until channels).sumOf { samples[frame * channels + it].toLong() }.div(channels).toInt().toShort()
        }
    }
    fun gain(sample: Short, multiplier: Float): Short {
        require(multiplier.isFinite() && multiplier >= 0)
        return (sample * multiplier).roundToInt().coerceIn(-32768, 32767).toShort()
    }
    fun normalizedGain(peak: Int, requested: Float, normalize: Boolean): Float {
        require(peak in 0..32768 && requested.isFinite() && requested in 0f..2f)
        // Peak normalization (-1dBFS), not a claim of EBU/R128 loudness normalization.
        val desired = if (normalize && peak > 0) 29204f / peak * requested else requested
        return if (peak == 0) desired else minOf(desired, 32767f / peak)
    }
    fun peak(samples: ShortArray) = samples.maxOfOrNull { abs(it.toInt()) } ?: 0

    /** PCM16 LE, 48k mono; header finalized only after all samples have been written. */
    fun finishWav(file: File, samples: Long) {
        require(samples in 1..sampleAt(AudioCapabilities.LOCAL_MAX_US, AudioCapabilities.RATE))
        RandomAccessFile(file, "rw").use { out ->
            require(out.length() == 44 + samples * 2)
            fun le(value: Long, count: Int) { repeat(count) { out.write((value ushr (it * 8)).toInt() and 255) } }
            out.seek(0); out.writeBytes("RIFF"); le(36 + samples * 2, 4); out.writeBytes("WAVEfmt ")
            le(16,4); le(1,2); le(1,2); le(AudioCapabilities.RATE.toLong(),4); le(AudioCapabilities.RATE * 2L,4)
            le(2,2); le(16,2); out.writeBytes("data"); le(samples * 2,4); out.fd.sync()
        }
    }
}
/** At most 256 real sample maxima, independent of input length. */
class AudioWaveform(private val samples: Long, private val count: Int = AudioCapabilities.WAVE_POINTS) {
    private val peaks = FloatArray(count)
    private var position = 0L
    init { require(samples > 0 && count in 1..1024) }
    fun append(block: ShortArray) {
        block.forEach { value ->
            if (position < samples) {
                val index = (position * count / samples).toInt().coerceAtMost(count - 1)
                peaks[index] = maxOf(peaks[index], abs(value.toInt()) / 32768f)
            }
            position++
        }
    }
    fun values() = peaks.toList()
}
