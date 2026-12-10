package com.dmc.stickersfaciles.feature.editor.animation

import android.media.*
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.*

class AnimationInspector {
    suspend fun inspect(file: File): AnimationInfo = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        try {
            if (!file.isFile || !file.canRead()) throw AnimationFailure(AnimationIssue.INACCESSIBLE)
            if (file.length() < 12) throw AnimationFailure(AnimationIssue.CORRUPT)
            if (file.length() > AnimationCapabilities.MAX_INPUT_BYTES) throw AnimationFailure(AnimationIssue.RESOURCES)
            val header = ByteArray(12).also { file.inputStream().use { input -> java.io.DataInputStream(input).readFully(it) } }
            val text = header.toString(Charsets.ISO_8859_1)
            when {
                text.startsWith("GIF87a") || text.startsWith("GIF89a") -> GifMetadata.inspect(file) { context.ensureActive() }
                text.startsWith("RIFF") && text.substring(8) == "WEBP" -> {
                    val info = AnimatedWebp.inspect(file)
                    if (info.frames.size < 2 || info.advancedMetadata) throw AnimationFailure(AnimationIssue.FORMAT)
                    var time = 0L; var replaced = false
                    val frames = info.frames.mapIndexed { i, f ->
                        val duration = if (f.durationMs > 0) f.durationMs * 1000L else {
                            replaced = true; AnimationCapabilities.ZERO_DELAY_FALLBACK_US
                        }
                        SourceFrame(i, time, duration).also { time += duration }
                    }
                    AnimationInfo(AnimationKind.WEBP, file.length(), info.width, info.height, time, frames,
                        alpha = info.alpha, loops = info.loopCount, substitutedZeroDelays = replaced)
                }
                text.substring(4, 8) == "ftyp" -> video(file) { context.ensureActive() }
                else -> throw AnimationFailure(AnimationIssue.FORMAT)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: AnimationFailure) { throw e }
        catch (e: OutOfMemoryError) { throw AnimationFailure(AnimationIssue.RESOURCES, e) }
        catch (e: SecurityException) { throw AnimationFailure(AnimationIssue.INACCESSIBLE, e) }
        catch (e: Exception) { throw AnimationFailure(AnimationIssue.CORRUPT, e) }
    }
    private fun video(file: File, checkCancelled: () -> Unit): AnimationInfo {
        RandomAccessFile(file, "r").use { f ->
            val boxSize = f.readInt().toLong() and 0xffffffffL; require(boxSize in 16..file.length())
            f.seek(8); val brand = ByteArray(4).also(f::readFully).toString(Charsets.US_ASCII)
            if (!(brand.startsWith("iso") || brand in setOf("mp41", "mp42", "avc1", "M4V ", "MSNV"))) throw AnimationFailure(AnimationIssue.FORMAT)
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val tracks = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }
            val index = tracks.indexOfFirst { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            if (index < 0) throw AnimationFailure(AnimationIssue.CODEC)
            val format = tracks[index]
            val codec = format.getString(MediaFormat.KEY_MIME) ?: throw AnimationFailure(AnimationIssue.CODEC)
            if (MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) == null) throw AnimationFailure(AnimationIssue.CODEC)
            if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER) &&
                format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) in setOf(MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG))
                throw AnimationFailure(AnimationIssue.CODEC) // No unverified HDR-to-SDR conversion.
            val w = format.getInteger(MediaFormat.KEY_WIDTH); val h = format.getInteger(MediaFormat.KEY_HEIGHT)
            if (w !in 1..8192 || h !in 1..8192 || w.toLong() * h > AnimationCapabilities.MAX_VIDEO_PIXELS) throw AnimationFailure(AnimationIssue.RESOURCES)
            val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (duration <= 0) throw AnimationFailure(AnimationIssue.DURATION)
            extractor.selectTrack(index)
            val timestamps = ArrayList<Long>()
            while (extractor.sampleTime >= 0) {
                checkCancelled()
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) throw AnimationFailure(AnimationIssue.CODEC)
                if (timestamps.size >= AnimationCapabilities.MAX_TIMESTAMPS) throw AnimationFailure(AnimationIssue.RESOURCES)
                timestamps += extractor.sampleTime
                if (!extractor.advance()) break
            }
            val sorted = timestamps.distinct().sorted()
            if (sorted.size < 2 || sorted.first() < 0) throw AnimationFailure(AnimationIssue.DURATION)
            val offset = sorted.first()
            val times = sorted.map { it - offset }
            if (times.last() >= duration) throw AnimationFailure(AnimationIssue.DURATION)
            val frames = times.mapIndexed { i, t -> SourceFrame(i, t, (times.getOrNull(i + 1) ?: duration) - t) }
            val orientation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
            if (orientation !in setOf(0, 90, 180, 270)) throw AnimationFailure(AnimationIssue.FORMAT)
            return AnimationInfo(AnimationKind.MP4, file.length(), w, h, duration, frames, orientation,
                false, tracks.any { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }, codec = codec, videoOffsetUs = offset)
        } finally { extractor.release() }
    }
}
