package com.dmc.stickersfaciles

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

/** Solo compilada; usa archivos/Room temporales, no exporta ni publica en clientes. */
class EditorSaveIntegrationTest {
    private fun fixture(block: suspend (EditorRepository, RoomLibraryRepository, File) -> Unit) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, "save-integration-" + UUID.randomUUID()).apply { mkdirs() }
        val db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        val library = RoomLibraryRepository(db, PrivateMediaStore(File(root, "media")), context.contentResolver)
        val editor = EditorRepository(DraftFiles(File(root, "drafts")), context.contentResolver, library, File(root, "output"))
        val source = File(root, "source.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        try { source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } } finally { bitmap.recycle() }
        try { block(editor, library, source) } finally { db.close(); root.deleteRecursively() }
    }
    @Test fun confirmedSaveCreatesAllRelationsAndPreservesOriginal() = fixture { editor, library, source ->
        val original = source.readBytes()
        val pack1 = UUID.randomUUID().toString(); val pack2 = UUID.randomUUID().toString(); val tag = UUID.randomUUID().toString()
        library.savePack(pack1, "Uno"); library.savePack(pack2, "Dos"); library.saveTag(tag, "Etiqueta")
        val p = editor.create(Uri.fromFile(source).toString())
        val id = editor.save(p, "Guardado", true, setOf(tag), setOf(pack1, pack2)) {}
        val saved = library.library.first { l -> l.stickers.any { it.id == id } }
        assertEquals(1, saved.stickers.count { it.id == id })
        assertTrue(saved.stickers.single { it.id == id }.favorite)
        assertEquals(setOf(pack1, pack2), saved.memberships.filter { it.stickerId == id }.map { it.packId }.toSet())
        assertEquals(setOf(tag), saved.labels.filter { it.stickerId == id }.map { it.tagId }.toSet())
        assertArrayEquals(original, source.readBytes())
        assertArrayEquals(original, editor.drafts.original(p.id).readBytes())
        assertEquals(p.recipe, editor.drafts.load(p.id).first.recipe)
    }
    @Test fun repeatedViewModelSaveHandsOffOneConfirmedIdentity() = fixture { editor, library, source ->
        val p = editor.create(Uri.fromFile(source).toString())
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor, SavedStateHandle(mapOf("draft" to p.id))) }
        try {
            withTimeout(15_000) { vm.state.first { it.project != null && !it.busy && !it.rendering } }
            val handoffs = mutableListOf<EditorSaveReceipt>()
            val form = EditorSaveForm("Resultado")
            withContext(Dispatchers.Main) {
                repeat(3) { vm.saveAndLeave(form, EditorSaveDestination.EXPORT) { handoffs += it } }
            }
            withTimeout(15_000) { vm.state.first { it.project == null && !it.busy } }
            assertEquals(1, handoffs.size)
            val local = library.library.first()
            assertTrue(local.stickers.any { it.id == handoffs.single().stickerId })
            assertEquals(1, local.stickers.size)
            assertEquals(EditorSaveDestination.EXPORT, handoffs.single().destination)
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin() } }
    }
    @Test fun failedSaveDoesNotNavigateAndRetryKeepsProjectAndOriginal() = fixture { editor, library, source ->
        val p = editor.create(Uri.fromFile(source).toString())
        val original = editor.drafts.original(p.id).readBytes()
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor, SavedStateHandle(mapOf("draft" to p.id))) }
        try {
            withTimeout(15_000) { vm.state.first { it.project != null && !it.busy && !it.rendering } }
            var handoffs = 0
            withContext(Dispatchers.Main) {
                vm.saveAndLeave(EditorSaveForm("Resultado", tags = setOf(UUID.randomUUID().toString())),
                    EditorSaveDestination.EXPORT) { handoffs++ }
            }
            withTimeout(15_000) { vm.state.first { it.error && !it.busy } }
            assertEquals(0, handoffs); assertNotNull(vm.state.value.project); assertNull(vm.state.value.saveReceipt)
            assertTrue(library.library.first().stickers.isEmpty())
            assertArrayEquals(original, editor.drafts.original(p.id).readBytes())
            withContext(Dispatchers.Main) {
                vm.saveAndLeave(EditorSaveForm("Resultado"), EditorSaveDestination.LIBRARY) { handoffs++ }
            }
            withTimeout(15_000) { vm.state.first { it.project == null && !it.busy } }
            assertEquals(1, handoffs); assertEquals(1, library.library.first().stickers.size)
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin() } }
    }
    @Test fun busyWizardAfterCommitRetainsReceiptAndRetryOnlyCompletesHandoff() = fixture { editor, library, source ->
        val p = editor.create(Uri.fromFile(source).toString())
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor, SavedStateHandle(mapOf("draft" to p.id))) }
        try {
            withTimeout(15_000) { vm.state.first { it.project != null && !it.busy && !it.rendering } }
            var ready = false
            val handoffs = mutableListOf<EditorSaveReceipt>()
            withContext(Dispatchers.Main) {
                vm.saveAndLeave(EditorSaveForm("Confirmado"), EditorSaveDestination.EXPORT,
                    canContinue = { ready }) { handoffs += it }
            }
            withTimeout(15_000) { vm.state.first { it.saveReceipt != null && !it.busy } }
            val receipt = vm.state.value.saveReceipt!!
            assertTrue(handoffs.isEmpty()); assertNotNull(vm.state.value.project)
            assertTrue(library.library.first().stickers.any { it.id == receipt.stickerId })
            withContext(Dispatchers.Main) {
                ready = true
                vm.saveAndLeave(EditorSaveForm("Ignorado"), EditorSaveDestination.LIBRARY,
                    canContinue = { ready }) { handoffs += it }
            }
            withTimeout(15_000) { vm.state.first { it.project == null && !it.busy } }
            assertEquals(listOf(receipt), handoffs)
            assertEquals(EditorSaveDestination.EXPORT, handoffs.single().destination)
            assertEquals("Confirmado", library.library.first().stickers.single().name)
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin() } }
    }
    @Test fun draftConfirmationTracksOnlySuccessfullyWrittenRevision() = fixture { editor, _, source ->
        val p = editor.create(Uri.fromFile(source).toString())
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor, SavedStateHandle(mapOf("draft" to p.id))) }
        try {
            withTimeout(15_000) { vm.state.first { it.project != null && !it.busy && !it.rendering } }
            withContext(Dispatchers.Main) {
                assertNull(vm.state.value.draftSaved)
                assertTrue(vm.flush())
                assertTrue(vm.state.value.draftSaved!!.matches(vm.state.value.project))
                vm.rename("Cambio")
                assertFalse(vm.state.value.draftSaved!!.matches(vm.state.value.project))
                assertTrue(vm.flush())
                assertTrue(vm.state.value.draftSaved!!.matches(vm.state.value.project))
            }
            assertEquals("Cambio", editor.drafts.load(p.id).first.name)
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin() } }
    }
    @Test fun editingStoredStickerSavesNewIdentityWithoutReplacingOriginal() = fixture { editor, library, source ->
        val first = editor.create(Uri.fromFile(source).toString())
        val originalId = editor.save(first, "Original", false, emptySet(), emptySet()) {}
        val copy = editor.create(stickerId = originalId)
        val copyId = editor.save(copy, "Copia", false, emptySet(), emptySet()) {}
        assertNotEquals(originalId, copyId)
        val local = library.library.first()
        assertEquals(setOf(originalId, copyId), local.stickers.map { it.id }.toSet())
        assertEquals("Original", local.stickers.single { it.id == originalId }.name)
        assertEquals("Copia", local.stickers.single { it.id == copyId }.name)
    }
}
