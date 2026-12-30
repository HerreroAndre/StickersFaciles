package com.dmc.stickersfaciles.feature.editor.animation

import java.io.File
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

/** Existing own fixture independently checked with libwebp. Container tests do not decode Android pixels. */
class AnimatedContainerAuditTest {
    private val encoded=Base64.getDecoder().decode("UklGRj4BAABXRUJQVlA4WAoAAAASAAAAPwAAPwAAQU5JTQYAAAAAAAAAAABBTk1GVgAAAAAAAAAAAD8AAD8AACgAAAJWUDhMPQAAAC8/wA8QFzAU8z8UAoKi50wP+AiKIkmN0IskBJw6t/YJJK+I/pNN2tiMvUQGWJebNqMQYxDjEFPQh71MMQEAQU5NRlYAAAAAAAAAAAA/AAA/AAB4AAACVlA4TD0AAAAvP8APEBcw/0MxFAKCoudMD/gIiiJJjdCLJAScOrf2CSSviP6TTdrYjL1ERpibdjlTENMQoxBj0Ie9zDABAEFOTUZWAAAAAAAAAAAAPwAAPwAA8AAAAlZQOEw9AAAALz/ADxAXMBRDMf8CgqLnTA/4CIoiSY3QiyQEnDq39gkkr4j+k03a2Iy9RIaYdrkpYxDjEFMQ09CHvUwwAQA=")
    private fun <T> file(bytes:ByteArray,block:(File)->T):T {
        val f=File.createTempFile("container-audit-",".webp")
        try { f.writeBytes(bytes);return block(f) } finally { f.delete() }
    }
    private fun rejected(change:(ByteArray)->Unit) {
        val b=encoded.copyOf();change(b)
        file(b) { f -> assertThrows(java.io.IOException::class.java) { AnimatedWebp.inspect(f) } }
    }
    @Test fun reservedVp8xFlagRejected()=rejected { it[20]=(it[20].toInt() or 1).toByte() }
    @Test fun reservedVp8xBytesRejected()=rejected { it[21]=1 }
    @Test fun missingAnimChunkRejected()=rejected { it[30]='X'.code.toByte() }
    @Test fun incorrectRiffSizeRejected()=rejected { it[4]=(it[4]-1).toByte() }
    @Test fun wrongPayloadDimensionsRejected()=rejected { it[77]=62 }
    @Test fun reservedFrameFlagsRejected()=rejected { it[67]=4 }
    @Test fun chunksAndPaddingRoundTripPreserveVariableTiming()=file(encoded) { source ->
        val info=AnimatedWebp.inspect(source)
        file(byteArrayOf()) { output ->
            AnimatedWebp.Writer(output,64,64,0,512000).use { writer ->
                info.frames.forEach { writer.add(AnimatedWebp.standalone(source,it),it.durationMs) };writer.finish()
            }
            val checked=AnimatedWebp.inspect(output)
            assertEquals(listOf(40,120,240),checked.frames.map { it.durationMs })
            assertEquals(400,checked.durationMs());assertEquals(3,checked.frames.size);assertTrue(checked.alpha)
            assertTrue(checked.frames.all { it.flags==2 && it.x==0 && it.y==0 })
        }
    }
    @Test fun payloadSignatureIsNotAcceptedFromFilenameAlone()=rejected { it[68]='X'.code.toByte() }
}
