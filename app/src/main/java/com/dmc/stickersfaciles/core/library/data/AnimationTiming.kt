package com.dmc.stickersfaciles.core.library.data

import java.io.File
import java.io.RandomAccessFile

/** Duración codificada, sin materializar fotogramas ni modificar retardos de reproducción. */
fun animationDuration(file: File, mime: String): Long? = RandomAccessFile(file, "r").use { input ->
    fun skip(count: Long) {
        require(count >= 0 && count <= input.length() - input.filePointer)
        input.seek(input.filePointer + count)
    }
    fun bytes(count: Int): ByteArray = ByteArray(count).also(input::readFully)
    fun uint16(): Int = input.readUnsignedByte() or (input.readUnsignedByte() shl 8)
    fun uint24(): Int = uint16() or (input.readUnsignedByte() shl 16)
    fun uint32(): Long = uint16().toLong() or (uint16().toLong() shl 16)
    fun subBlocks() {
        while (true) {
            val size = input.readUnsignedByte()
            if (size == 0) return
            skip(size.toLong())
        }
    }
    when (mime) {
        "image/gif" -> {
            require(String(bytes(6), Charsets.US_ASCII) in setOf("GIF87a", "GIF89a"))
            skip(4)
            val packed = input.readUnsignedByte()
            skip(2)
            if (packed and 128 != 0) skip((3 * (2 shl (packed and 7))).toLong())
            var delay = 0
            var duration = 0L
            var frames = 0
            while (true) {
                when (input.readUnsignedByte()) {
                    0x21 -> {
                        if (input.readUnsignedByte() == 0xF9) {
                            require(input.readUnsignedByte() == 4)
                            skip(1)
                            delay = uint16() * 10
                            skip(1)
                            require(input.readUnsignedByte() == 0)
                        } else subBlocks()
                    }
                    0x2C -> {
                        skip(8)
                        val local = input.readUnsignedByte()
                        if (local and 128 != 0) skip((3 * (2 shl (local and 7))).toLong())
                        require(input.readUnsignedByte() in 2..8)
                        subBlocks()
                        frames++
                        duration += delay
                        delay = 0
                    }
                    0x3B -> {
                        require(frames > 0)
                        return@use if (frames > 1) duration else null
                    }
                    else -> error("Invalid GIF block")
                }
            }
            @Suppress("UNREACHABLE_CODE") null
        }
        "image/webp" -> {
            require(String(bytes(4), Charsets.US_ASCII) == "RIFF")
            val end = uint32() + 8
            require(end <= input.length())
            require(String(bytes(4), Charsets.US_ASCII) == "WEBP")
            var duration = 0L
            var frames = 0
            while (input.filePointer < end) {
                require(end - input.filePointer >= 8)
                val kind = String(bytes(4), Charsets.US_ASCII)
                val size = uint32()
                val next = input.filePointer + size + (size and 1)
                require(next <= end)
                if (kind == "ANMF") {
                    require(size >= 16)
                    skip(12)
                    duration += uint24()
                    frames++
                }
                input.seek(next)
            }
            if (frames > 0) duration else null
        }
        else -> null
    }
}
