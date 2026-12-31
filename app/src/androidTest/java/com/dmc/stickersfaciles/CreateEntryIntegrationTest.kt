package com.dmc.stickersfaciles

import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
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

/** Fixtures propios, decodificadores Android reales: solo compilada en8D.2. */
class CreateEntryIntegrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(block: suspend (EditorRepository, RoomLibraryRepository, File) -> Unit) = runBlocking {
        val root = File(context.cacheDir, "create-entry-" + UUID.randomUUID()).apply { mkdirs() }
        val db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        try {
            val library = RoomLibraryRepository(db, PrivateMediaStore(File(root, "media")), context.contentResolver)
            val editor = EditorRepository(DraftFiles(File(root, "drafts")), context.contentResolver, library, File(root, "output"))
            block(editor, library, root)
        } finally { db.close(); root.deleteRecursively() }
    }
    @Test fun renamedPngUsesStaticEditorWithoutAutomaticallyOpeningSound() = fixture { editor, _, root ->
        val source = File(root, "wrong.gif")
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try { source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        finally { bitmap.recycle() }
        val original = source.readBytes()
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor) }
        try {
            withContext(Dispatchers.Main) { vm.createFromFile(Uri.fromFile(source).toString()) }
            val state = withTimeout(15_000) { vm.state.first { it.project != null && !it.busy } }
            assertNull(state.project!!.animation); assertNull(state.soundTool); assertNull(state.project.sound)
            assertEquals("image/png", state.project.mime)
            assertArrayEquals(original, source.readBytes())
            assertArrayEquals(original, editor.drafts.original(state.project.id).readBytes())
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.cancel() } }
    }
    @Test fun animatedWebpWithWrongExtensionStillUsesAnimation() = fixture { editor, _, root ->
        val source = File(root, "wrong.png")
        source.writeBytes(context.assets.open("animation_poc/sample.webp.b64").use { Base64.decode(it.readBytes(), Base64.DEFAULT) })
        val original = source.readBytes()
        val project = editor.createForSound(Uri.fromFile(source).toString())
        assertNotNull(project.animation)
        assertEquals("image/webp", project.mime)
        assertArrayEquals(original, source.readBytes())
        assertArrayEquals(original, editor.drafts.original(project.id).readBytes())
    }
    @Test fun invalidVisualFileReportsErrorAndPreservesSource() = fixture { editor, _, root ->
        val source = File(root, "invalid.mp4").apply { writeBytes(ByteArray(32) { 7 }) }
        val original = source.readBytes()
        val vm = withContext(Dispatchers.Main) { EditorViewModel(editor) }
        try {
            withContext(Dispatchers.Main) { vm.createFromFile(Uri.fromFile(source).toString()) }
            val state = withTimeout(15_000) { vm.state.first { it.error && !it.busy } }
            assertNull(state.project); assertNull(state.soundTool)
            assertArrayEquals(original, source.readBytes())
        } finally { withContext(Dispatchers.Main) { vm.viewModelScope.cancel() } }
    }
}
