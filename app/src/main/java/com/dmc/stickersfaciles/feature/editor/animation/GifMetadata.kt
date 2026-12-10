package com.dmc.stickersfaciles.feature.editor.animation

import java.io.File
import java.io.RandomAccessFile

/** Raw timings are independent of a player's minimum-delay heuristics. No pixel LZW data is read here. */
object GifMetadata {
    fun inspect(file: File, checkCancelled: () -> Unit = {}): AnimationInfo = RandomAccessFile(file, "r").use { f ->
        fun skip(n: Long) { require(n >= 0 && n <= f.length() - f.filePointer); f.seek(f.filePointer + n) }
        fun bytes(n: Int) = ByteArray(n).also(f::readFully)
        fun u16() = f.readUnsignedByte() or (f.readUnsignedByte() shl 8)
        fun blocks() { while (true) { checkCancelled(); val n = f.readUnsignedByte(); if (n == 0) break; skip(n.toLong()) } }
        require(bytes(6).toString(Charsets.US_ASCII) in setOf("GIF87a", "GIF89a"))
        val w = u16(); val h = u16()
        if (w < 1 || h < 1 || w.toLong() * h > AnimationCapabilities.MAX_GIF_PIXELS ||
            file.length() > AnimationCapabilities.MAX_GIF_BYTES) throw AnimationFailure(AnimationIssue.RESOURCES)
        val packed = f.readUnsignedByte(); skip(2)
        if (packed and 128 != 0) skip((3 * (2 shl (packed and 7))).toLong())
        val frames = mutableListOf<SourceFrame>()
        var delayUs = 0L; var time = 0L; var alpha = false; var substituted = false; var loops = 1
        while (true) {
            checkCancelled()
            when (f.readUnsignedByte()) {
                0x21 -> when (f.readUnsignedByte()) {
                    0xf9 -> {
                        require(f.readUnsignedByte() == 4)
                        val flags = f.readUnsignedByte(); require((flags shr 2 and 7) <= 3)
                        alpha = alpha || flags and 1 != 0
                        delayUs = u16() * 10_000L; skip(1); require(f.readUnsignedByte() == 0)
                    }
                    0xff -> {
                        val n = f.readUnsignedByte(); val app = bytes(n).toString(Charsets.US_ASCII)
                        if (app in setOf("NETSCAPE2.0", "ANIMEXTS1.0")) {
                            require(f.readUnsignedByte() == 3 && f.readUnsignedByte() == 1)
                            val repeats = u16(); loops = if (repeats == 0) 0 else repeats + 1
                            require(f.readUnsignedByte() == 0)
                        } else blocks()
                    }
                    0x01 -> throw AnimationFailure(AnimationIssue.FORMAT) // Plain-text rendering is outside supported GIF variants.
                    else -> blocks()
                }
                0x2c -> {
                    val x = u16(); val y = u16(); val fw = u16(); val fh = u16()
                    require(fw > 0 && fh > 0 && x.toLong() + fw <= w && y.toLong() + fh <= h)
                    val flags = f.readUnsignedByte()
                    if (flags and 128 != 0) skip((3 * (2 shl (flags and 7))).toLong())
                    require(f.readUnsignedByte() in 2..8); blocks()
                    if (frames.size >= AnimationCapabilities.MAX_TIMESTAMPS) throw AnimationFailure(AnimationIssue.RESOURCES)
                    if (delayUs == 0L) { delayUs = AnimationCapabilities.ZERO_DELAY_FALLBACK_US; substituted = true }
                    frames += SourceFrame(frames.size, time, delayUs); time += delayUs; delayUs = 0
                }
                0x3b -> {
                    require(frames.isNotEmpty() && f.filePointer == f.length())
                    return@use AnimationInfo(AnimationKind.GIF, file.length(), w, h, time, frames,
                        alpha = alpha, loops = loops.coerceAtMost(65535), substitutedZeroDelays = substituted)
                }
                else -> throw AnimationFailure(AnimationIssue.CORRUPT)
            }
        }
        @Suppress("UNREACHABLE_CODE") error("GIF trailer missing")
    }
}
