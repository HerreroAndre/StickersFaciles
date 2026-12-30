package com.dmc.stickersfaciles

import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.whatsapp.*
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test

/** Controlled in-process provider contracts. Not a physical WhatsApp/SAF test. */
class SharedImportIntegrationTest {
    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var folder: File
    private lateinit var database: LibraryDatabase
    private lateinit var library: RoomLibraryRepository
    private lateinit var editor: EditorRepository
    private lateinit var imports: SharedImports
    private lateinit var context: Context
    private var readable = true
    private val files = mutableMapOf<String, File>()
    private val visual = Uri.parse("content://shared.fixture/visual")
    private val audio = Uri.parse("content://shared.fixture/audio")
    private val bad = Uri.parse("content://shared.fixture/bad")
    private inner class Provider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val file = files[uri.lastPathSegment] ?: throw java.io.FileNotFoundException()
            val cols = projection ?: arrayOf("_display_name", "_size")
            return MatrixCursor(cols).apply { addRow(cols.map { if(it == "_size") file.length() else "Fixture" }.toTypedArray<Any>()) }
        }
        override fun getType(uri: Uri) = "image/jpeg" // Deliberately wrong: classification must use bytes.
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            check(mode == "r")
            return ParcelFileDescriptor.open(files[uri.lastPathSegment] ?: throw java.io.FileNotFoundException(), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri = throw SecurityException()
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw SecurityException()
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw SecurityException()
    }
    @Before fun setup() {
        folder = File(target.cacheDir, "share-test-" + java.util.UUID.randomUUID()).apply { mkdirs() }
        val image = File(folder,"visual")
        val bitmap = Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888)
        image.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }; bitmap.recycle()
        files["visual"] = image
        files["bad"] = File(folder,"bad").apply { writeBytes(byteArrayOf(1,2,3,4)) }
        val samples = ByteArray(4_800)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36+samples.size); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(1); putInt(48_000); putInt(96_000); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(samples.size)
        }.array()
        files["audio"] = File(folder,"audio").apply { outputStream().use { it.write(header); it.write(samples) } }
        val provider = Provider()
        provider.attachInfo(target, ProviderInfo().apply { authority = "shared.fixture"; exported = false })
        val wrapped = ContentResolver.wrap(provider)
        context = object : ContextWrapper(target) {
            override fun getContentResolver() = wrapped
            override fun checkUriPermission(uri: Uri, pid: Int, uid: Int, modeFlags: Int) =
                if(readable && uri.authority == "shared.fixture") PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        }
        database = Room.inMemoryDatabaseBuilder(target, LibraryDatabase::class.java).build()
        library = RoomLibraryRepository(database, PrivateMediaStore(File(folder,"library")), wrapped)
        editor = EditorRepository(DraftFiles(File(folder,"drafts")), wrapped, library, File(folder,"editor"))
        imports = SharedImports(context, library, editor)
    }
    @After fun cleanup() { imports.dispose(); database.close(); folder.deleteRecursively() }
    private fun send(uri: Uri = visual) = Intent(Intent.ACTION_SEND).setType("image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    @Test fun shareRequiresReadGrantAndValidAction() {
        assertEquals(listOf(visual.toString()), sharedFiles(context, send()))
        readable = false
        assertTrue(sharedFiles(context,send()).isEmpty())
        readable = true
        assertTrue(sharedFiles(context,send().setAction(Intent.ACTION_VIEW)).isEmpty())
        assertTrue(sharedFiles(context,send().setFlags(0)).isEmpty())
    }
    @Test fun multipleClipAndStreamDeduplicateAndKeepOrder() {
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(visual,audio))
            .apply { clipData = ClipData.newRawUri("",visual).apply { addItem(ClipData.Item(audio)) } }
        assertEquals(listOf(visual.toString(),audio.toString()), sharedFiles(context,intent))
    }
    @Test fun nestedIntentsPrivateUrisAndLinksAreRejected() {
        assertTrue(sharedFiles(context,send().apply { clipData = ClipData.newIntent("",Intent(Intent.ACTION_VIEW)) }).isEmpty())
        assertTrue(sharedFiles(context,send(Uri.parse("file:///private"))).isEmpty())
        assertTrue(sharedFiles(context,send(Uri.parse("https://example.com"))).isEmpty())
        assertTrue(sharedFiles(context,send(Uri.parse("content://" + target.packageName + ".stickers/private"))).isEmpty())
    }
    @Test fun stagingDoesNotImportAndIgnoresSenderMime() = runBlocking {
        val result = imports.receive(listOf(visual.toString(),bad.toString())) {}
        assertEquals(SharedKind.IMAGE,result[0].kind)
        assertEquals(SharedKind.INVALID,result[1].kind)
        assertTrue(library.library.first().stickers.isEmpty())
        assertEquals("image/png",inspectMedia(result[0].file!!).mime)
        assertNotNull(imports.preview(result[0]))
    }
    @Test fun explicitImportDeduplicatesOriginalBytesAndKeepsSource() = runBlocking {
        val original = files.getValue("visual").readBytes()
        val file = imports.receive(listOf(visual.toString())) {}.single()
        assertTrue(imports.import(file).created)
        assertFalse(imports.import(file).created)
        val sticker = library.library.first().stickers.single()
        assertFalse(sticker.hasSound)
        assertArrayEquals(original,library.file(sticker.asset.path).readBytes())
        assertArrayEquals(original,files.getValue("visual").readBytes())
    }
    @Test fun audioAssociationRequiresExplicitEditorAction() = runBlocking {
        val result = imports.receive(listOf(visual.toString(),audio.toString())) {}
        assertEquals(listOf(SharedKind.IMAGE,SharedKind.AUDIO),result.map { it.kind })
        assertTrue(library.library.first().stickers.isEmpty())
        val id = imports.editor(result[0],null,result[1])
        val project = editor.drafts.load(id).first
        assertNotNull(project.sound)
        assertNull(project.animation)
        assertTrue(library.library.first().stickers.isEmpty())
    }
    @Test fun separatelyChosenVisualStillRequiresAuthorizedContentUri() = runBlocking {
        val sound = imports.receive(listOf(audio.toString())) {}.single()
        val id = imports.editor(null,visual.toString(),sound)
        assertNotNull(editor.drafts.load(id).first.sound)
        readable = false
        try { imports.editor(null,visual.toString(),sound); fail() } catch (_: SecurityException) {}
        assertTrue(library.library.first().stickers.isEmpty())
    }
    @Test fun rawOrPrivateVisualChoiceCannotUseTheAppsOwnAccess() = runBlocking {
        val sound = imports.receive(listOf(audio.toString())) {}.single()
        listOf("file:///private", "content://" + target.packageName + ".private/image").forEach {
            try { imports.editor(null,it,sound); fail() } catch (_: IllegalArgumentException) {}
        }
        assertTrue(editor.drafts.list().isEmpty())
        assertTrue(library.library.first().stickers.isEmpty())
    }
    @Test fun visualDraftDoesNotGuessSoundFromAnotherFile() = runBlocking {
        val result = imports.receive(listOf(visual.toString(),audio.toString())) {}
        val id = imports.editor(result[0],null,null)
        assertNull(editor.drafts.load(id).first.sound)
    }
    @Test fun cancelledStagingDoesNotWriteLibraryOrChangeSource() = runBlocking {
        val original = files.getValue("visual").readBytes()
        val task = launch { imports.receive(listOf(visual.toString(),audio.toString())) { cancel() } }
        task.join()
        assertTrue(task.isCancelled)
        assertTrue(library.library.first().stickers.isEmpty())
        assertArrayEquals(original,files.getValue("visual").readBytes())
    }
}
