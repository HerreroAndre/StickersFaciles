package com.dmc.stickersfaciles.feature.editor.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Native codecs/muxers are discovered at runtime. Owned Ogg output is finalized per RFC7845 after codec EOS. */
class AudioEncoder {
    fun available(encoding: SoundEncoding): Boolean = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        .findEncoderForFormat(format(encoding, if (encoding == SoundEncoding.OPUS) 32000 else 64000)) != null
    private fun format(encoding: SoundEncoding, bitrate: Int) = MediaFormat.createAudioFormat(encoding.mime, AudioCapabilities.RATE,1).apply {
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 8192)
        if (encoding == SoundEncoding.AAC) setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
    }
    suspend fun encode(wav: File, output: File, encoding: SoundEncoding, bitrate: Int, diagnostic: (String) -> Unit = {}) {
        val format = format(encoding,bitrate)
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format) ?: throw AudioFailure(AudioIssue.CODEC)
        val codec = MediaCodec.createByCodecName(name)
        var muxer: MediaMuxer? = null; var started = false
        var pcmSamples = 0L
        try {
            val mux = MediaMuxer(output.path, if (encoding == SoundEncoding.OPUS) MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start()
            RandomAccessFile(wav,"r").use { input ->
                input.seek(44)
                val sampleCount = (input.length()-44)/2
                pcmSamples = sampleCount
                var sent = 0L; var inputDone = false; var done = false; var track = -1; var idle = 0
                val info = MediaCodec.BufferInfo()
                val bytes = ByteArray(8192)
                while (!done) {
                    currentCoroutineContext().ensureActive()
                    var moved = false
                    if (!inputDone) {
                        val index = codec.dequeueInputBuffer(10000)
                        if (index >= 0) {
                            val buffer = requireNotNull(codec.getInputBuffer(index))
                            val count = minOf(bytes.size, buffer.remaining(), ((sampleCount-sent)*2).toInt()) and -2
                            if (count == 0) {
                                codec.queueInputBuffer(index,0,0,sent*1_000_000/AudioCapabilities.RATE,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                input.readFully(bytes,0,count); buffer.put(bytes,0,count)
                                codec.queueInputBuffer(index,0,count,sent*1_000_000/AudioCapabilities.RATE,0); sent += count/2
                            }
                            moved = true
                        }
                    }
                    val index = codec.dequeueOutputBuffer(info,10000)
                    when {
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!started); track = mux.addTrack(codec.outputFormat); mux.start(); started = true; moved = true
                        }
                        index >= 0 -> {
                            try {
                                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                                    check(started)
                                    val buffer = requireNotNull(codec.getOutputBuffer(index)); buffer.position(info.offset); buffer.limit(info.offset+info.size)
                                    mux.writeSampleData(track,buffer,info)
                                }
                                done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            } finally { codec.releaseOutputBuffer(index,false) }
                            moved = true
                        }
                    }
                    idle = if (moved) 0 else idle+1
                    if (idle > 500) throw AudioFailure(AudioIssue.CODEC)
                }
            }
            check(started); mux.stop(); started = false
        } finally {
            try { codec.release() } finally {
                try { if (started) runCatching { muxer?.stop() } } finally { muxer?.release() }
            }
        }
        if(encoding == SoundEncoding.OPUS) {
            // Codecs were fully drained, muxer and descriptor released; only this new temporary is owned here.
            val context = currentCoroutineContext()
            val result = SoundContainer.finishNativeOpus(output, pcmSamples) { context.ensureActive() }
            diagnostic("encode OGG finalized samples=$pcmSamples durationUs=${result.durationUs} packets=${result.packets}")
        }
    }
}
