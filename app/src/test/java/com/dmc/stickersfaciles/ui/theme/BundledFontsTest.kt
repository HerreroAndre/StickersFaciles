package com.dmc.stickersfaciles.ui.theme

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verificación host del artefacto real; no acredita rasterización en Android. */
class BundledFontsTest {
    @Test fun manropeHasPinnedIdentityAndRealWeights() {
        val font = font("manrope_variable.ttf", 164700,
            "3ae11c49db0455a3cc33e37d380f20fdb8c7f8b41dc07625c177e3d87a9d6ae6")
        assertTrue((names(font, 1) + names(font, 16)).contains("Manrope"))
        assertEquals(mapOf("wght" to (200f to 800f)), axes(font))
        assertTrue(names(font, 13).any { it.contains("Open Font License") })
    }

    @Test fun robotoHasPinnedIdentityWeightsAndWidth() {
        val font = font("roboto_variable.ttf", 488584,
            "d7598e12c5dbef095ff8272cfc55da0250bd07fbdecbac8a530b9b277872a134")
        assertTrue(names(font, 1).contains("Roboto"))
        assertEquals(mapOf("wght" to (100f to 900f), "wdth" to (75f to 100f)), axes(font))
        assertTrue(names(font, 13).any { it.contains("Open Font License") })
    }

    @Test fun completeLicensesAndProvenanceAreBundled() {
        val directory = File("src/main/assets/licenses")
        listOf("OFL-MANROPE.txt" to "Manrope", "OFL-ROBOTO.txt" to "Roboto").forEach { (file, family) ->
            val text = File(directory, file).readText()
            assertTrue(text.startsWith("Copyright "))
            assertTrue(text.contains("The $family Project Authors"))
            assertTrue(text.contains("SIL OPEN FONT LICENSE Version 1.1"))
            assertTrue(text.contains("PERMISSION & CONDITIONS"))
            assertTrue(text.contains("TERMINATION"))
            assertTrue(text.contains("OTHER DEALINGS IN THE FONT SOFTWARE."))
        }
        val notice = File(directory, "FONTS-NOTICE.txt").readText()
        assertTrue(notice.contains("d50d12f162efc7bde4ce60f64b03949c56c9f317"))
        assertTrue(notice.contains("3ae11c49db0455a3cc33e37d380f20fdb8c7f8b41dc07625c177e3d87a9d6ae6"))
        assertTrue(notice.contains("d7598e12c5dbef095ff8272cfc55da0250bd07fbdecbac8a530b9b277872a134"))
    }

    private fun font(name: String, length: Int, hash: String): ByteBuffer {
        val bytes = File("src/main/res/font", name).readBytes()
        assertEquals(length, bytes.size)
        assertEquals(hash, MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) })
        return ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN).also {
            assertEquals(0x00010000, it.getInt(0))
            // Las dos fuentes conservan tablas de contornos, caracteres y métricas reales.
            listOf("head", "name", "fvar", "cmap", "glyf", "hmtx").forEach { tag -> table(it, tag) }
        }
    }

    private fun u16(buffer: ByteBuffer, offset: Int) = buffer.getShort(offset).toInt() and 0xffff

    private fun table(font: ByteBuffer, tag: String): ByteBuffer {
        val count = u16(font, 4)
        require(12L + count * 16L <= font.limit())
        for (index in 0 until count) {
            val record = 12 + index * 16
            val actual = (0..3).map { font.get(record + it).toInt().toChar() }.joinToString("")
            if (actual == tag) {
                val offset = font.getInt(record + 8)
                val length = font.getInt(record + 12)
                require(offset >= 0 && length > 0 && offset.toLong() + length <= font.limit())
                return font.duplicate().order(ByteOrder.BIG_ENDIAN).apply {
                    position(offset); limit(offset + length)
                }.slice().order(ByteOrder.BIG_ENDIAN)
            }
        }
        error("Missing TrueType table $tag")
    }

    private fun names(font: ByteBuffer, id: Int): Set<String> {
        val table = table(font, "name")
        val strings = u16(table, 4)
        return (0 until u16(table, 2)).mapNotNull { index ->
            val record = 6 + index * 12
            if (u16(table, record + 6) != id) return@mapNotNull null
            val platform = u16(table, record)
            val length = u16(table, record + 8)
            val offset = strings + u16(table, record + 10)
            val bytes = ByteArray(length)
            table.duplicate().apply { position(offset); get(bytes) }
            String(bytes, if (platform == 0 || platform == 3) Charsets.UTF_16BE else Charsets.ISO_8859_1)
        }.toSet()
    }

    private fun axes(font: ByteBuffer): Map<String, Pair<Float, Float>> {
        val table = table(font, "fvar")
        val start = u16(table, 4)
        val count = u16(table, 8)
        val size = u16(table, 10)
        require(size >= 20 && start.toLong() + count.toLong() * size <= table.limit())
        return (0 until count).associate { index ->
            val axis = start + index * size
            val tag = (0..3).map { table.get(axis + it).toInt().toChar() }.joinToString("")
            tag to (table.getInt(axis + 4) / 65536f to table.getInt(axis + 12) / 65536f)
        }
    }
}
