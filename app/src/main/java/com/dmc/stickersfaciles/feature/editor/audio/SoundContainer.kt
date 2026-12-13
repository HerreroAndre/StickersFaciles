package com.dmc.stickersfaciles.feature.editor.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Strict single-stream Ogg/Opus structural validation. This does not replace codec decode validation. */
object SoundContainer {
    data class Opus(val durationUs: Long, val channels: Int, val packets: Int)
    fun opus(file: File): Opus = RandomAccessFile(file, "r").use { input ->
        require(input.length() in 1..AudioCapabilities.MAX_INPUT_BYTES)
        var serial = -1L; var sequence = 0L; var packets = 0; var preSkip = 0
        var channels = 0; var granule = -1L; var eos = false
        val packet = ByteArrayOutputStream()
        while (input.filePointer < input.length()) {
            require(!eos)
            val head = ByteArray(27); input.readFully(head)
            require(String(head, 0, 4, Charsets.US_ASCII) == "OggS" && head[4] == 0.toByte())
            fun u32(offset: Int) = ByteBuffer.wrap(head, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            val flags = head[5].toInt() and 255
            require(flags and 248 == 0 && (flags and 1 != 0) == (packet.size() > 0))
            require(if (sequence == 0L) flags and 2 != 0 else flags and 2 == 0)
            if (serial < 0) serial = u32(14)
            require(serial == u32(14) && u32(18) == sequence++)
            val laces = ByteArray(head[26].toInt() and 255); input.readFully(laces)
            val body = ByteArray(laces.sumOf { it.toInt() and 255 }); input.readFully(body)
            val expected = u32(22)
            head.fill(0, 22, 26)
            var crc = 0
            for (bytes in listOf(head, laces, body)) for (b in bytes) {
                crc = crc xor ((b.toInt() and 255) shl 24)
                repeat(8) { crc = if (crc < 0) (crc shl 1) xor 0x04c11db7 else crc shl 1 }
            }
            require((crc.toLong() and 0xffffffffL) == expected)
            var position = 0
            for (lace in laces) {
                val size = lace.toInt() and 255
                require(packet.size() + size <= 65536)
                packet.write(body, position, size); position += size
                if (size < 255) {
                    val bytes = packet.toByteArray(); packet.reset()
                    when (packets) {
                        0 -> {
                            require(bytes.size >= 19 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusHead")
                            require(bytes[8] == 1.toByte() && bytes[18] == 0.toByte())
                            channels = bytes[9].toInt() and 255; require(channels in 1..2)
                            preSkip = (bytes[10].toInt() and 255) or ((bytes[11].toInt() and 255) shl 8)
                        }
                        1 -> {
                            require(bytes.size >= 16 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusTags")
                            val tags = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); tags.position(8)
                            val vendor = tags.int; require(vendor >= 0 && vendor <= tags.remaining() - 4); tags.position(tags.position() + vendor)
                            val comments = tags.int; require(comments in 0..1024)
                            repeat(comments) { require(tags.remaining() >= 4); val length = tags.int; require(length in 0..tags.remaining()); tags.position(tags.position() + length) }
                        }
                        else -> require(bytes.isNotEmpty()) // Real packet validity is checked by decoding.
                    }
                    packets++
                }
            }
            val current = ByteBuffer.wrap(head,6,8).order(ByteOrder.LITTLE_ENDIAN).long
            if (current >= 0) { require(current >= granule); granule = current }
            eos = flags and 4 != 0
            // EOS must carry the final completed packet's granule; never reuse a previous page's duration.
            if (eos) require(current >= 0 && packet.size() == 0 && packets >= 3)
        }
        require(eos && packet.size() == 0 && packets >= 3 && granule > preSkip)
        val samples = granule - preSkip
        // Divide first to avoid overflow for malicious 64-bit granule positions.
        val duration = Math.addExact(Math.multiplyExact(samples / 48000, 1_000_000L), samples % 48000 * 1_000_000 / 48000)
        Opus(duration, channels, packets - 2)
    }

    /** Walk actual ISO-BMFF boxes, not arbitrary byte substrings. Reject every edit list. */
    fun m4a(file: File) = RandomAccessFile(file, "r").use { input ->
        var ftyp = false; var moov = false; var mdat = false
        fun boxes(from: Long, end: Long, depth: Int) {
            require(depth < 12)
            var position = from
            while (position < end) {
                require(end - position >= 8); input.seek(position)
                var size = input.readInt().toLong() and 0xffffffffL
                val type = ByteArray(4); input.readFully(type); val name = String(type, Charsets.US_ASCII)
                var header = 8L
                if (size == 1L) { require(end - position >= 16); size = input.readLong(); header = 16 }
                if (size == 0L) size = end - position
                require(size >= header && size <= end - position)
                require(name != "edts" && name != "elst") { "Edit lists are incompatible" }
                if (depth == 0) { ftyp = ftyp || name == "ftyp"; moov = moov || name == "moov"; mdat = mdat || name == "mdat" }
                if (name in setOf("moov", "trak", "mdia", "minf", "stbl")) boxes(position + header, position + size, depth + 1)
                position += size
            }
        }
        boxes(0, input.length(), 0); require(ftyp && moov && mdat)
        // Audio-only AAC track and actual samples are verified by Android inspector/decoder.
    }
}
