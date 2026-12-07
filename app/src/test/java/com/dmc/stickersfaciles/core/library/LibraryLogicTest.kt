package com.dmc.stickersfaciles.core.library

import com.dmc.stickersfaciles.core.library.data.PrivateMediaStore
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryLogicTest {
    @get:Rule val temporary = TemporaryFolder()
    private val asset = Asset("a", "hash", "originals/hash", "image/png", 3, 1, 1, false)
    private val static = Sticker("s", "Gato", StickerType.STATIC, asset, true, 1, 1)
    private val animated = static.copy(id = "m", name = "Perro", type = StickerType.ANIMATED, favorite = false)
    private val library = Library(listOf(static, animated), listOf(Pack("p", "Viajes", 1, 1)), listOf(Tag("t", "Casa")), listOf(Membership("p", "m", 0)), listOf(Label("s", "t")))

    @Test fun namesUseSourceOrContentIdentity() {
        assertEquals("Foto", stickerName(" Foto.png", "abcdef123"))
        assertEquals("Sticker abcdef12", stickerName(null, "abcdef123"))
        assertEquals("Sticker abcdef12", stickerName("  .png", "abcdef123"))
        assertEquals(120, stickerName("a".repeat(200) + ".png", "x").length)
    }
    @Test fun normalizationIgnoresCaseCompatibilityAndRepeatedWhitespace() {
        assertEquals(normalize("  CASA   feliz "), normalize("ＣＡＳＡ feliz"))
        assertNotEquals(normalize("café"), normalize("cafe"))
    }
    @Test fun filtersComposeAndSearchIncludesTagsAndPacks() {
        assertEquals(listOf(static), LibraryFilter(query = " CASA ").apply(library))
        assertEquals(listOf(animated), LibraryFilter(query = "viajes").apply(library))
        assertEquals(listOf(static), LibraryFilter(favorites = true, tagId = "t").apply(library))
        assertTrue(LibraryFilter(type = StickerType.SOUND).apply(library).isEmpty())
        assertTrue(LibraryFilter(packId = "p", favorites = true).apply(library).isEmpty())
        assertEquals(listOf(animated), LibraryFilter(type = StickerType.ANIMATED).apply(library))
    }
    @Test fun hashUsesExactBytesAndBoundedReads() = runTest {
        val output = ByteArrayOutputStream()
        val bytes = "abc".toByteArray()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", copyAndHash(ByteArrayInputStream(bytes), output))
        assertArrayEquals(bytes, output.toByteArray())
        val bounded = object : ByteArrayInputStream(ByteArray(200_000)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                assertTrue(length <= 64 * 1024)
                return super.read(buffer, offset, length)
            }
        }
        assertEquals(64, copyAndHash(bounded, ByteArrayOutputStream()).length)
    }
    @Test fun hashPropagatesReadAndWriteFailures() = runTest {
        val broken = object : java.io.InputStream() { override fun read(): Int = throw IOException("read") }
        try { copyAndHash(broken, ByteArrayOutputStream()); fail() } catch (_: IOException) {}
        val output = object : java.io.OutputStream() { override fun write(value: Int) { throw IOException("space") } }
        try { copyAndHash(ByteArrayInputStream(byteArrayOf(1)), output); fail() } catch (_: IOException) {}
    }
    @Test fun cancelledCopyDoesNotPublishAnything() = runTest {
        var written = 0
        val job = launch {
            val current = currentCoroutineContext().job
            val output = object : java.io.OutputStream() {
                override fun write(value: Int) { written++; current.cancel() }
                override fun write(buffer: ByteArray, offset: Int, length: Int) { written += length; current.cancel() }
            }
            copyAndHash(ByteArrayInputStream(ByteArray(200_000)), output)
            fail("Copy must observe cancellation before the next chunk")
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(64 * 1024, written)
    }
    @Test fun publishingSameContentReusesUncommittedOriginal() = runTest {
        val root = temporary.newFolder()
        val store = PrivateMediaStore(root)
        val first = store.temporary()
        val hash = store.stage(ByteArrayInputStream("abc".toByteArray()), first)
        val path = store.publish(first, hash)
        val second = store.temporary()
        store.stage(ByteArrayInputStream("abc".toByteArray()), second)
        assertEquals(path, store.publish(second, hash))
        assertEquals(1, File(root, "originals").listFiles()!!.size)
        assertTrue(File(root, "recovery").listFiles()!!.isEmpty())
    }
    @Test fun storageRejectsTraversalAndQuarantinesOnlyUnreferencedOriginals() = runTest {
        val root = temporary.newFolder()
        val store = PrivateMediaStore(root)
        listOf("../outside", "/absolute", "originals/../secret", "originals//bad").forEach {
            try { store.file(it); fail(it) } catch (_: IllegalArgumentException) {}
        }
        val staged = store.temporary()
        val hash = store.stage(ByteArrayInputStream("abc".toByteArray()), staged)
        val path = store.publish(staged, hash)
        assertEquals(0, store.reconcile(setOf(path)))
        assertTrue(store.file(path).isFile)
        assertEquals(1, store.reconcile(setOf(path, "originals/missing")))
        store.reconcile(emptySet())
        assertFalse(store.file(path).exists())
        assertTrue(File(root, "recovery").listFiles()!!.isNotEmpty())
    }
}
