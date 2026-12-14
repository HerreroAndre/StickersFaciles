package com.dmc.stickersfaciles.feature.editor.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Sequential decode to bounded blocks; timestamps are relative to the selected audio track's first sample. */
class AudioDecoder {
    suspend fun decode(file: File, track: AudioTrackInfo, fromUs: Long, toUs: Long,
        diagnostic: (String) -> Unit = {}, consume: suspend (ShortArray, Long, Int) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path); extractor.selectTrack(track.index)
            extractor.seekTo(track.startUs + fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var rate = track.rate; var channels = track.channels; var pcm = AudioFormat.ENCODING_PCM_16BIT
            val format = extractor.getTrackFormat(track.index)
            if (track.mime == "audio/raw") {
                if(format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT)
                    throw AudioFailure(AudioIssue.CODEC)
                val data = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    data.clear(); val size = extractor.readSampleData(data, 0)
                    if (!hasReadableSample(size) { extractor.sampleFlags }) break
                    val time = extractor.sampleTime - track.startUs
                    data.position(0); data.limit(size)
                    if (time >= toUs) break
                    val samples = ShortArray(size / 2); data.asShortBuffer().get(samples)
                    consume(PcmAudio.mono(samples, channels), time, rate)
                    extractor.advance()
                }
                return
            }
            val active = MediaCodec.createDecoderByType(track.mime); codec = active
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            active.configure(format, null, null, 0); active.start()
            var inputDone = false; var outputDone = false; var idle = 0
            val info = MediaCodec.BufferInfo()
            var firstInputUs: Long? = null; var lastInputUs: Long? = null; var inputSamples = 0L
            var firstOutputUs: Long? = null; var outputEndUs: Long? = null; var outputFrames = 0L
            var outputEos = false
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                var moved = false
                if (!inputDone) {
                    val index = active.dequeueInputBuffer(10000)
                    if (index >= 0) {
                        val buffer = requireNotNull(active.getInputBuffer(index))
                        val time = extractor.sampleTime
                        val size = if (time < 0 || time > track.startUs + toUs + 1_000_000) -1 else extractor.readSampleData(buffer,0)
                        if (!hasReadableSample(size) { extractor.sampleFlags }) { active.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else {
                            if (firstInputUs == null) firstInputUs = time
                            lastInputUs = time; inputSamples++
                            active.queueInputBuffer(index,0,size,time,0); extractor.advance()
                        }
                        moved = true
                    }
                }
                val index = active.dequeueOutputBuffer(info, 10000)
                when {
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = active.outputFormat; rate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcm = if (out.containsKey(MediaFormat.KEY_PCM_ENCODING)) out.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                        require(rate in AudioCapabilities.MIN_INPUT_RATE..AudioCapabilities.MAX_INPUT_RATE && channels in 1..AudioCapabilities.MAX_CHANNELS &&
                            pcm in setOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_FLOAT))
                        diagnostic("decode outputFormat rate=$rate channels=$channels pcm=$pcm")
                        moved = true
                    }
                    index >= 0 -> {
                        try {
                            val buffer = requireNotNull(active.getOutputBuffer(index)).order(ByteOrder.LITTLE_ENDIAN)
                            buffer.position(info.offset); buffer.limit(info.offset + info.size)
                            val bytesPerSample = if (pcm == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            require(info.size % (bytesPerSample * channels) == 0)
                            val blockFrames = info.size / bytesPerSample / channels
                            if (blockFrames > 0) {
                                if (firstOutputUs == null) firstOutputUs = info.presentationTimeUs
                                outputEndUs = maxOf(outputEndUs ?: Long.MIN_VALUE, info.presentationTimeUs + blockFrames * 1_000_000L / rate)
                                outputFrames += blockFrames
                            }
                            var frames = 0
                            while (buffer.remaining() >= bytesPerSample * channels) {
                                val count = minOf(AudioCapabilities.BLOCK_SAMPLES, buffer.remaining() / bytesPerSample / channels)
                                val samples = ShortArray(count)
                                repeat(count) { f ->
                                    var sum = 0L
                                    repeat(channels) {
                                        val value = if (pcm == AudioFormat.ENCODING_PCM_FLOAT) {
                                            val v = buffer.float; require(v.isFinite()); (v.coerceIn(-1f,1f) * 32767).toInt()
                                        } else buffer.short.toInt()
                                        sum += value
                                    }
                                    samples[f] = (sum / channels).toShort()
                                }
                                val time = info.presentationTimeUs - track.startUs + frames * 1_000_000L / rate
                                if (time < toUs) consume(samples, time, rate)
                                frames += count
                            }
                            outputEos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            outputDone = outputEos || info.presentationTimeUs - track.startUs >= toUs
                        } finally { active.releaseOutputBuffer(index, false) }
                        moved = true
                    }
                }
                idle = if (moved) 0 else idle + 1
                if (idle > 500) throw AudioFailure(AudioIssue.CODEC)
            }
            diagnostic("decode inputFirstUs=$firstInputUs inputLastUs=$lastInputUs inputPackets=$inputSamples inputEos=$inputDone outputFirstUs=$firstOutputUs outputEndUs=$outputEndUs outputFrames=$outputFrames outputEos=$outputEos")
        } finally { try { codec?.release() } finally { extractor.release() } }
    }
    companion object {
        /** At EOS there is no current sample: never interpret its sentinel flags as encryption. */
        internal fun hasReadableSample(size: Int, flags: () -> Int): Boolean {
            if (size < 0) return false
            if (flags() and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) throw AudioFailure(AudioIssue.FORMAT)
            return true
        }
    }
}
