package com.dmc.stickersfaciles.feature.editor.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Strict single-stream Ogg/Opus structural validation. This does not replace codec decode validation. */
object SoundContainer {
    data class Opus(val durationUs: Long, val channels: Int, val packets: Int)
    enum class OpusCheck { INPUT, HEADER, FLAGS, STREAM, SEQUENCE, PACKET_SIZE, CHECKSUM, OPUS_HEAD, OPUS_TAGS, PACKET, GRANULE, EOS }
    class OpusFailure(val check: OpusCheck, val page: Long) : IllegalArgumentException(check.name)
    fun opus(file: File): Opus = readOpus(file)

    /** Only for a newly encoded, exclusively owned temporary after codec EOS and muxer release.
     * Two passes: validate every source page before changing headers; never repair imports/snapshots.
     * RFC7845 granules count decoded 48kHz samples, with pre-skip and final PCM trimming.
     */
    internal fun finishNativeOpus(file: File, pcmSamples: Long, checkpoint: () -> Unit = {}): Opus {
        require(pcmSamples in 1..AudioCapabilities.RATE * 30L)
        require(file.length() in 1..AudioCapabilities.LOCAL_MAX_BYTES)
        readOpus(file, pcmSamples, checkpoint = checkpoint)
        readOpus(file, pcmSamples, rewrite = true, checkpoint = checkpoint)
        return opus(file)
    }
    private fun readOpus(file: File, nativeSamples: Long? = null, rewrite: Boolean = false,
        checkpoint: () -> Unit = {}): Opus = RandomAccessFile(file, if(rewrite) "rw" else "r").use { input ->
        var serial = -1L; var sequence = 0L; var packets = 0; var preSkip = 0
        fun verify(condition: Boolean, check: OpusCheck) { if (!condition) throw OpusFailure(check, maxOf(0, sequence - 1)) }
        verify(input.length() in 1..AudioCapabilities.MAX_INPUT_BYTES, OpusCheck.INPUT)
        var channels = 0; var granule = -1L; var eos = false
        var decodedSamples = 0L
        val packet = ByteArrayOutputStream()
        while (input.filePointer < input.length()) {
            checkpoint()
            val pageOffset = input.filePointer
            val beforePage = decodedSamples
            var completedOnPage = 0
            verify(!eos, OpusCheck.EOS)
            val head = ByteArray(27); input.readFully(head)
            verify(String(head, 0, 4, Charsets.US_ASCII) == "OggS" && head[4] == 0.toByte(), OpusCheck.HEADER)
            fun u32(offset: Int) = ByteBuffer.wrap(head, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            val flags = head[5].toInt() and 255
            verify(flags and 248 == 0 && (flags and 1 != 0) == (packet.size() > 0), OpusCheck.FLAGS)
            verify(if (sequence == 0L) flags and 2 != 0 else flags and 2 == 0, OpusCheck.FLAGS)
            if (serial < 0) serial = u32(14)
            verify(serial == u32(14), OpusCheck.STREAM)
            verify(u32(18) == sequence++, OpusCheck.SEQUENCE)
            val laces = ByteArray(head[26].toInt() and 255); input.readFully(laces)
            val body = ByteArray(laces.sumOf { it.toInt() and 255 }); input.readFully(body)
            val expected = u32(22)
            head.fill(0, 22, 26)
            val crc = checksum(head, laces, body)
            verify((crc.toLong() and 0xffffffffL) == expected, OpusCheck.CHECKSUM)
            var position = 0
            for (lace in laces) {
                val size = lace.toInt() and 255
                verify(packet.size() + size <= 65536, OpusCheck.PACKET_SIZE)
                packet.write(body, position, size); position += size
                if (size < 255) {
                    val bytes = packet.toByteArray(); packet.reset()
                    when (packets) {
                        0 -> {
                            verify(bytes.size >= 19 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusHead", OpusCheck.OPUS_HEAD)
                            verify(bytes[8] == 1.toByte() && bytes[18] == 0.toByte(), OpusCheck.OPUS_HEAD)
                            channels = bytes[9].toInt() and 255; verify(channels in 1..2, OpusCheck.OPUS_HEAD)
                            preSkip = (bytes[10].toInt() and 255) or ((bytes[11].toInt() and 255) shl 8)
                        }
                        1 -> {
                            verify(bytes.size >= 16 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusTags", OpusCheck.OPUS_TAGS)
                            val tags = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); tags.position(8)
                            val vendor = tags.int; verify(vendor >= 0 && vendor <= tags.remaining() - 4, OpusCheck.OPUS_TAGS); tags.position(tags.position() + vendor)
                            val comments = tags.int; verify(comments in 0..1024, OpusCheck.OPUS_TAGS)
                            repeat(comments) { verify(tags.remaining() >= 4, OpusCheck.OPUS_TAGS); val length = tags.int; verify(length in 0..tags.remaining(), OpusCheck.OPUS_TAGS); tags.position(tags.position() + length) }
                        }
                        else -> {
                            verify(bytes.isNotEmpty(), OpusCheck.PACKET) // Full codec validation follows.
                            if(nativeSamples != null) decodedSamples += packetSamples(bytes)
                        }
                    }
                    packets++; completedOnPage++
                }
            }
            val current = ByteBuffer.wrap(head,6,8).order(ByteOrder.LITTLE_ENDIAN).long
            if (current >= 0) { verify(current >= granule, OpusCheck.GRANULE); granule = current }
            eos = flags and 4 != 0
            // EOS must carry the final completed packet's granule; never reuse a previous page's duration.
            if (eos) verify(current >= 0 && packet.size() == 0 && packets >= 3, OpusCheck.EOS)
            if(nativeSamples != null) {
                val last = input.filePointer == input.length()
                val end = nativeSamples + preSkip
                if(last) verify(packet.size() == 0 && packets >= 3 && end in beforePage..decodedSamples && end > preSkip, OpusCheck.EOS)
                val normalizedGranule = when {
                    completedOnPage == 0 -> -1
                    packets <= 2 -> 0
                    last -> end
                    else -> decodedSamples
                }
                if(rewrite) {
                    head[5] = (flags or if(last) 4 else 0).toByte()
                    ByteBuffer.wrap(head,6,8).order(ByteOrder.LITTLE_ENDIAN).putLong(normalizedGranule)
                    ByteBuffer.wrap(head,22,4).order(ByteOrder.LITTLE_ENDIAN).putInt(checksum(head,laces,body))
                    val next = input.filePointer
                    input.seek(pageOffset); input.write(head); input.seek(next)
                }
            }
        }
        verify((eos || nativeSamples != null) && packet.size() == 0 && packets >= 3 && (nativeSamples != null || granule > preSkip), OpusCheck.EOS)
        if(rewrite) input.fd.sync()
        val samples = if(nativeSamples != null) nativeSamples else granule - preSkip
        // Divide first to avoid overflow for malicious 64-bit granule positions.
        val duration = Math.addExact(Math.multiplyExact(samples / 48000, 1_000_000L), samples % 48000 * 1_000_000 / 48000)
        Opus(duration, channels, packets - 2)
    }

    private fun checksum(vararg chunks: ByteArray): Int {
        var crc = 0
        for(bytes in chunks) for(b in bytes) {
            crc = crc xor ((b.toInt() and 255) shl 24)
            repeat(8) { crc = if(crc < 0) (crc shl 1) xor 0x04c11db7 else crc shl 1 }
        }
        return crc
    }
    /** RFC6716 TOC duration only; payload correctness still requires a real decoder. */
    private fun packetSamples(packet: ByteArray): Int {
        val toc = packet[0].toInt() and 255
        val frame = when {
            toc and 128 != 0 -> 120 shl ((toc shr 3) and 3)
            toc and 96 == 96 -> if(toc and 8 != 0) 960 else 480
            else -> intArrayOf(480,960,1920,2880)[(toc shr 3) and 3]
        }
        val count = when(toc and 3) {
            0 -> 1
            1,2 -> 2
            else -> { require(packet.size >= 2); packet[1].toInt() and 63 }
        }
        require(count > 0 && frame * count <= 5760)
        return frame * count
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
