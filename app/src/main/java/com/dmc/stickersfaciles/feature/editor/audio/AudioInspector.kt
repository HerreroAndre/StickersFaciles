package com.dmc.stickersfaciles.feature.editor.audio

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile

class AudioInspector(private val diagnostic: (String) -> Unit = {}) {
    fun inspect(file: File): AudioInfo {
        if (!file.isFile || !file.canRead()) throw AudioFailure(AudioIssue.ACCESS)
        if (file.length() !in 1..AudioCapabilities.MAX_INPUT_BYTES) throw AudioFailure(AudioIssue.TOO_LARGE)
        var stage = "header"
        var mp4 = false
        try {
            RandomAccessFile(file, "r").use {
                val header = ByteArray(minOf(16L, file.length()).toInt()); it.readFully(header)
                val text = String(header, Charsets.ISO_8859_1)
                mp4 = header.size > 7 && text.substring(4,8) == "ftyp"
                require(text.startsWith("RIFF") || text.startsWith("OggS") || text.startsWith("ID3") ||
                    (header.size > 7 && text.substring(4,8) == "ftyp") ||
                    (header.size >= 2 && header[0].toInt() and 255 == 255 && header[1].toInt() and 224 == 224))
            }
            val extractor = MediaExtractor()
            try {
                stage = "extractor"
                extractor.setDataSource(file.path)
                diagnostic("inspect tracks=${extractor.trackCount}")
                require(extractor.trackCount <= AudioCapabilities.MAX_TRACKS)
                var video = false
                val tracks = buildList {
                    repeat(extractor.trackCount) { index ->
                        val format = extractor.getTrackFormat(index)
                        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                        video = video || mime.startsWith("video/")
                        if (mime.startsWith("audio/")) {
                            stage = "track_metadata"
                            diagnostic("inspect track=$index mime=${mime.takeIf { it in AudioCapabilities.decoderMimes } ?: "other"} ratePresent=${format.containsKey(MediaFormat.KEY_SAMPLE_RATE)} channelsPresent=${format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)} durationPresent=${format.containsKey(MediaFormat.KEY_DURATION)}")
                            if (mime !in AudioCapabilities.decoderMimes) throw AudioFailure(AudioIssue.CODEC)
                            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            var duration = format.getLong(MediaFormat.KEY_DURATION)
                            diagnostic("inspect rate=$rate channels=$channels durationUs=$duration")
                            stage = "metadata_validation"
                            require(rate in AudioCapabilities.MIN_INPUT_RATE..AudioCapabilities.MAX_INPUT_RATE && channels in 1..AudioCapabilities.MAX_CHANNELS && duration > 0)
                            stage = "decoder_lookup"
                            val decoderFound = mime == "audio/raw" || MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) != null
                            diagnostic("inspect decoderFound=$decoderFound")
                            if (!decoderFound) throw AudioFailure(AudioIssue.CODEC)
                            stage = "track_timestamps"
                            extractor.selectTrack(index)
                            extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                            val start = maxOf(0, extractor.sampleTime)
                            if (mp4 && mime == "audio/mp4a-latm" && start > 0) {
                                stage = "track_duration"
                                duration = relativeAacDuration(extractor, duration, start, rate)
                            }
                            val delay = if (android.os.Build.VERSION.SDK_INT >= 30 && format.containsKey(MediaFormat.KEY_ENCODER_DELAY)) format.getInteger(MediaFormat.KEY_ENCODER_DELAY) else null
                            val padding = if (android.os.Build.VERSION.SDK_INT >= 30 && format.containsKey(MediaFormat.KEY_ENCODER_PADDING)) format.getInteger(MediaFormat.KEY_ENCODER_PADDING) else null
                            diagnostic("inspect startUs=$start relativeDurationUs=$duration encoderDelaySamples=$delay encoderPaddingSamples=$padding")
                            extractor.unselectTrack(index)
                            add(AudioTrackInfo(index, mime, rate, channels, duration, start,
                                if (format.containsKey(MediaFormat.KEY_LANGUAGE)) format.getString(MediaFormat.KEY_LANGUAGE) else null))
                        }
                    }
                }
                if (tracks.isEmpty()) throw AudioFailure(AudioIssue.NO_AUDIO)
                return AudioInfo(file.length(), tracks, video)
            } finally { extractor.release() }
        } catch (e: AudioFailure) { diagnostic("inspect failure stage=$stage issue=${e.issue}"); throw e }
        catch (e: java.io.IOException) { diagnostic("inspect failure stage=$stage exception=${e.javaClass.simpleName}"); throw AudioFailure(AudioIssue.ACCESS, e) }
        catch (e: Exception) { diagnostic("inspect failure stage=$stage exception=${e.javaClass.simpleName}"); throw AudioFailure(AudioIssue.CORRUPT, e) }
    }

    private fun relativeAacDuration(extractor: MediaExtractor, reportedUs: Long, startUs: Long, rate: Int): Long {
        // Bounded metadata-only tail probe: no full-file scan, payload decoding or modification.
        extractor.seekTo(maxOf(startUs, reportedUs - 250_000), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val tail = ArrayDeque<Long>()
        var reachedEnd = false
        var remaining = 128
        while (remaining-- > 0) {
            val time = extractor.sampleTime
            if (time < 0) { reachedEnd = true; break }
            tail.addLast(time)
            if (tail.size > 3) tail.removeFirst()
            if (!extractor.advance()) { reachedEnd = true; break }
        }
        val duration = AudioTrackTiming.relativeDurationUs(reportedUs, startUs, tail.toList(), rate, reachedEnd)
        diagnostic("inspect tailLastUs=${tail.lastOrNull()} tailReachedEnd=$reachedEnd reportedDurationUs=$reportedUs relativeDurationUs=$duration")
        return duration
    }
}
