package com.dmc.stickersfaciles.core.library

import com.dmc.stickersfaciles.core.library.data.animationDuration
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AnimationTimingTest {
    @get:Rule val temporary = TemporaryFolder()
    private val header = byteArrayOf(71,73,70,56,57,97,1,0,1,0,-128,0,0,0,0,0,-1,-1,-1)
    private fun frame(delay: Int) = byteArrayOf(33,-7,4,0,delay.toByte(),0,0,0,44,0,0,0,0,1,0,1,0,0,2,2,68,1,0)
    private fun file(bytes: ByteArray): File = temporary.newFile().apply { writeBytes(bytes) }
    private fun le(value: Int) = byteArrayOf(value.toByte(), (value shr 8).toByte(), (value shr 16).toByte(), (value shr 24).toByte())
    private fun chunk(kind: String, data: ByteArray) = kind.toByteArray() + le(data.size) + data + if (data.size % 2 == 0) byteArrayOf() else byteArrayOf(0)
    @Test fun gifDurationAddsFrameDelaysAndStaticIsUnknown() {
        assertEquals(300L, animationDuration(file(header + frame(10) + frame(20) + byteArrayOf(59)), "image/gif"))
        assertNull(animationDuration(file(header + frame(10) + byteArrayOf(59)), "image/gif"))
    }
    @Test fun gifRejectsTruncatedSubBlocksAndMissingTrailer() {
        listOf(header + frame(10), header + frame(10).dropLast(3).toByteArray(), header + byteArrayOf(0)).forEach {
            try { animationDuration(file(it), "image/gif"); fail() } catch (_: Exception) {}
        }
    }
    @Test fun webpUses24BitDurationAndSkipsOtherChunks() {
        val payload = chunk("VP8X", ByteArray(10)) + chunk("ANMF", ByteArray(12) + byteArrayOf(100,0,0,0)) + chunk("ANMF", ByteArray(12) + byteArrayOf(0,1,0,0))
        val bytes = "RIFF".toByteArray() + le(payload.size + 4) + "WEBP".toByteArray() + payload
        assertEquals(356L, animationDuration(file(bytes), "image/webp"))
        try { animationDuration(file(bytes.dropLast(1).toByteArray()), "image/webp"); fail() } catch (_: Exception) {}
    }
    @Test fun unsupportedTimingDoesNotInventDuration() {
        assertNull(animationDuration(file(byteArrayOf(1)), "image/jpeg"))
    }
}
