package com.dmc.stickersfaciles.feature.editor.audio

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile

class AudioInspector {
    fun inspect(file: File): AudioInfo {
        if (!file.isFile || !file.canRead()) throw AudioFailure(AudioIssue.ACCESS)
        if (file.length() !in 1..AudioCapabilities.MAX_INPUT_BYTES) throw AudioFailure(AudioIssue.TOO_LARGE)
        try {
            RandomAccessFile(file, "r").use {
                val header = ByteArray(minOf(16L, file.length()).toInt()); it.readFully(header)
                val text = String(header, Charsets.ISO_8859_1)
                require(text.startsWith("RIFF") || text.startsWith("OggS") || text.startsWith("ID3") ||
                    (header.size > 7 && text.substring(4,8) == "ftyp") ||
                    (header.size >= 2 && header[0].toInt() and 255 == 255 && header[1].toInt() and 224 == 224))
            }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.path)
                require(extractor.trackCount <= AudioCapabilities.MAX_TRACKS)
                var video = false
                val tracks = buildList {
                    repeat(extractor.trackCount) { index ->
                        val format = extractor.getTrackFormat(index)
                        val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                        video = video || mime.startsWith("video/")
                        if (mime.startsWith("audio/")) {
                            if (mime !in AudioCapabilities.decoderMimes) throw AudioFailure(AudioIssue.CODEC)
                            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            val duration = format.getLong(MediaFormat.KEY_DURATION)
                            require(rate in AudioCapabilities.MIN_INPUT_RATE..AudioCapabilities.MAX_INPUT_RATE && channels in 1..AudioCapabilities.MAX_CHANNELS && duration > 0)
                            if (mime != "audio/raw" && MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) == null)
                                throw AudioFailure(AudioIssue.CODEC)
                            extractor.selectTrack(index)
                            val start = maxOf(0, extractor.sampleTime)
                            extractor.unselectTrack(index)
                            add(AudioTrackInfo(index, mime, rate, channels, duration, start,
                                if (format.containsKey(MediaFormat.KEY_LANGUAGE)) format.getString(MediaFormat.KEY_LANGUAGE) else null))
                        }
                    }
                }
                if (tracks.isEmpty()) throw AudioFailure(AudioIssue.NO_AUDIO)
                return AudioInfo(file.length(), tracks, video)
            } finally { extractor.release() }
        } catch (e: AudioFailure) { throw e }
        catch (e: java.io.IOException) { throw AudioFailure(AudioIssue.ACCESS, e) }
        catch (e: Exception) { throw AudioFailure(AudioIssue.CORRUPT, e) }
    }
}
