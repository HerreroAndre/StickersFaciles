package com.dmc.stickersfaciles

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Suite preparada para Fase 6. Compilarla no equivale a ejecutarla. */
class LibraryPersistenceTest {
    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var database: LibraryDatabase
    private lateinit var repo: RoomLibraryRepository
    @Before fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        root = File(context.cacheDir, "test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        database = Room.databaseBuilder(context, LibraryDatabase::class.java, File(root, "test.db").path).build()
        repo = RoomLibraryRepository(database, PrivateMediaStore(File(root, "media")), context.contentResolver)
    }
    @After fun cleanup() { database.close(); root.deleteRecursively() }
    private fun png(name: String = "image.png"): File {
        val file = File(root, name)
        val bitmap = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }
    @Test fun importsByContentAndPersistsAcrossReopening() = runBlocking {
        val source = png()
        assertTrue(repo.import(Uri.fromFile(source).toString()))
        val copy = File(root, "different.jpg").apply { source.copyTo(this) }
        assertFalse(repo.import(Uri.fromFile(copy).toString()))
        val sticker = repo.library.first().stickers.single()
        assertEquals(StickerType.STATIC, sticker.type)
        assertEquals("image/png", sticker.asset.mime)
        assertArrayEquals(source.readBytes(), repo.file(sticker.asset.path).readBytes())
        database.close()
        database = Room.databaseBuilder(context, LibraryDatabase::class.java, File(root, "test.db").path).build()
        repo = RoomLibraryRepository(database, PrivateMediaStore(File(root, "media")), context.contentResolver)
        assertEquals(sticker.id, repo.library.first().stickers.single().id)
        assertEquals(0, repo.reconcile())
    }
    @Test fun packOrderReopensWithoutDuplicatesAndLocalDeletionKeepsOriginal() = runBlocking {
        repo.import(Uri.fromFile(png()).toString())
        val original = database.libraryDao().stickers().single().sticker
        database.libraryDao().insertSticker(original.copy(id = "second", name = "Dos"))
        database.libraryDao().insertSticker(original.copy(id = "third", name = "Tres"))
        repo.savePack("known-id", "Nuevo")
        assertTrue(repo.library.first().memberships.isEmpty())
        repo.membership(linkedSetOf(original.id, "second", "third"), "known-id", true)
        repo.membership(setOf("second"), "known-id", true)
        assertEquals(3, repo.library.first().memberships.size)
        repo.move("known-id", original.id, 2)
        val order = com.dmc.stickersfaciles.feature.packs.packMembers(repo.library.first(), "known-id").map { it.id }
        assertEquals(listOf("second", "third", original.id), order)
        database.close()
        database = Room.databaseBuilder(context, LibraryDatabase::class.java, File(root, "test.db").path).build()
        repo = RoomLibraryRepository(database, PrivateMediaStore(File(root, "media")), context.contentResolver)
        assertEquals(order, com.dmc.stickersfaciles.feature.packs.packMembers(repo.library.first(), "known-id").map { it.id })
        repo.deletePack("known-id")
        val final = repo.library.first()
        assertTrue(final.memberships.isEmpty())
        assertEquals(3, final.stickers.size)
        assertTrue(repo.file(final.stickers.first().asset.path).isFile)
    }
    @Test fun favoritesLabelsAndMultiplePacksPreserveStickerAndFile() = runBlocking {
        repo.import(Uri.fromFile(png()).toString())
        val sticker = repo.library.first().stickers.single()
        repo.savePack(null, "Primero"); repo.savePack(null, "Segundo")
        repo.saveTag(null, "Casa")
        var library = repo.library.first()
        library.packs.forEach { repo.membership(setOf(sticker.id), it.id, true) }
        repo.favorite(setOf(sticker.id), true)
        val tag = library.tags.single()
        repo.label(setOf(sticker.id), tag.id, true)
        repo.label(setOf(sticker.id), tag.id, true)
        library = repo.library.first()
        assertEquals(2, library.memberships.size)
        assertEquals(1, library.labels.size)
        assertTrue(library.stickers.single().favorite)
        repo.saveTag(tag.id, "Hogar")
        try { repo.saveTag(null, "  HOGAR "); fail() } catch (_: android.database.sqlite.SQLiteConstraintException) {}
        repo.deleteTag(tag.id)
        repo.deletePack(library.packs.first().id)
        library = repo.library.first()
        assertEquals(1, library.stickers.size)
        assertEquals(1, library.memberships.size)
        assertTrue(library.labels.isEmpty())
        assertTrue(repo.file(sticker.asset.path).exists())
        repo.membership(setOf(sticker.id), library.packs.single().id, false)
        assertTrue(repo.library.first().memberships.isEmpty())
        assertTrue(repo.file(sticker.asset.path).exists())
    }
    @Test fun bulkOrganizationAndRemovingASubsetPreserveOtherRelationsAndBytes() = runBlocking {
        repo.import(Uri.fromFile(png()).toString())
        val original = database.libraryDao().stickers().single().sticker
        database.libraryDao().insertSticker(original.copy(id = "bulk-copy", name = "Segunda"))
        repo.savePack(null, "Grupo"); repo.saveTag(null, "Etiqueta")
        var current = repo.library.first()
        val pack = current.packs.single()
        val tag = current.tags.single()
        val ids = setOf(original.id, "bulk-copy")
        repo.membership(ids, pack.id, true)
        repo.label(ids, tag.id, true)
        repo.membership(setOf("bulk-copy"), pack.id, false)
        repo.label(setOf(original.id), tag.id, false)
        current = repo.library.first()
        assertEquals(ids, current.stickers.map { it.id }.toSet())
        assertEquals(listOf(original.id), current.memberships.map { it.stickerId })
        assertEquals(listOf("bulk-copy"), current.labels.map { it.stickerId })
        assertEquals(1, database.libraryDao().assets().size)
        assertTrue(repo.file(current.stickers.first().asset.path).exists())
        assertTrue(current.stickers.all { it.deletedAt == null })
    }

    @Test fun orderingAndLogicalIdentityDoNotDuplicateMedia() = runBlocking {
        repo.import(Uri.fromFile(png()).toString())
        val dao = database.libraryDao()
        val original = dao.stickers().single().sticker
        dao.insertSticker(original.copy(id = "logical-copy", name = "Copia"))
        repo.savePack(null, "Orden")
        val pack = repo.library.first().packs.single()
        repo.membership(setOf(original.id, "logical-copy"), pack.id, true)
        repo.membership(setOf(original.id), pack.id, true)
        repo.move(pack.id, "logical-copy", -1)
        val library = repo.library.first()
        assertEquals("logical-copy", library.memberships.minBy { it.position }.stickerId)
        assertEquals(2, library.memberships.size)
        assertEquals(1, dao.assets().size)
        assertEquals(2, library.stickers.size)
    }
    @Test fun invalidFilesNeverCreateReferencesAndOrphansAreRecoverable() = runBlocking {
        val invalid = File(root, "bad.png").apply { writeText("not an image") }
        try { repo.import(Uri.fromFile(invalid).toString()); fail() } catch (_: Exception) {}
        assertTrue(repo.library.first().stickers.isEmpty())
        val media = PrivateMediaStore(File(root, "media"))
        val staged = media.temporary()
        val hash = png().inputStream().use { media.stage(it, staged) }
        val path = media.publish(staged, hash)
        assertEquals(0, repo.reconcile())
        assertFalse(media.file(path).exists())
        assertTrue(File(root, "media/recovery").listFiles()!!.isNotEmpty())
        assertTrue(repo.import(Uri.fromFile(png("another.png")).toString()))
        assertEquals(1, repo.library.first().stickers.size)
    }
    @Test fun detectsUnavailableFilesAndReimportRepairsSameIdentity() = runBlocking {
        val input = png()
        repo.import(Uri.fromFile(input).toString())
        val sticker = repo.library.first().stickers.single()
        repo.file(sticker.asset.path).delete()
        assertEquals(1, repo.reconcile())
        assertFalse(repo.import(Uri.fromFile(input).toString()))
        assertEquals(sticker.id, repo.library.first().stickers.single().id)
        assertEquals(0, repo.reconcile())
    }
    @Test fun editedCopiesShareIdenticalBytesButPreserveLogicalOriginalAndMetadata() = runBlocking {
        val source = png()
        val before = source.readBytes()
        repo.import(Uri.fromFile(source).toString())
        val original = repo.library.first().stickers.single()
        repo.savePack(null, "Ediciones"); repo.saveTag(null, "Creado")
        val library = repo.library.first()
        val pack = library.packs.single().id; val tag = library.tags.single().id
        val id = java.util.UUID.randomUUID().toString()
        assertEquals(id, repo.saveEdited(source, id, "Copia editada", true, setOf(tag), setOf(pack)))
        repo.saveEdited(source, id, "Copia editada", true, setOf(tag), setOf(pack))
        val saved = repo.library.first()
        assertEquals(2, saved.stickers.size); assertEquals(1, database.libraryDao().assets().size)
        assertEquals(original, saved.stickers.first { it.id == original.id })
        assertTrue(saved.stickers.first { it.id == id }.favorite)
        assertEquals(setOf(id), saved.memberships.map { it.stickerId }.toSet())
        assertEquals(setOf(id), saved.labels.map { it.stickerId }.toSet())
        assertArrayEquals(before, repo.file(original.asset.path).readBytes())
    }
    @Test fun missingSaveMetadataRollsBackNewLogicalEntity() = runBlocking {
        val source = png(); repo.import(Uri.fromFile(source).toString())
        val original = repo.library.first().stickers.single()
        try {
            repo.saveEdited(source, java.util.UUID.randomUUID().toString(), "Copia", false, setOf("missing-tag"), emptySet())
            fail()
        } catch (_: IllegalArgumentException) {}
        assertEquals(listOf(original), repo.library.first().stickers)
        assertTrue(repo.file(original.asset.path).isFile)
    }
    @Test fun decoderRejectsSpoofedContentAndClassifiesAnimatedGif() {
        val png = png("spoof.gif")
        assertFalse(inspectMedia(png).animated)
        assertEquals("image/png", inspectMedia(png).mime)
        // GIF propio de 1 × 1, dos imágenes con Graphic Control Extension.
        val header = byteArrayOf(71,73,70,56,57,97,1,0,1,0,-128,0,0,0,0,0,-1,-1,-1)
        val frame = byteArrayOf(33,-7,4,0,10,0,0,0,44,0,0,0,0,1,0,1,0,0,2,2,68,1,0)
        val gif = File(root, "motion.bin").apply { writeBytes(header + frame + frame + byteArrayOf(59)) }
        val info = inspectMedia(gif)
        assertEquals("image/gif", info.mime)
        assertTrue(info.animated)
        val corrupt = File(root, "corrupt.png").apply { writeBytes(byteArrayOf(-119,80,78,71,13,10,26,10)) }
        try { inspectMedia(corrupt); fail() } catch (_: Exception) {}
    }
}
