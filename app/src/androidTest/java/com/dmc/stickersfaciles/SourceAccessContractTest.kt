package com.dmc.stickersfaciles

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as Docs
import com.dmc.stickersfaciles.feature.whatsapp.*
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import org.junit.Assert.*
import org.junit.Test

/** Platform URI/intent contracts. Compiling these cases is not device execution. */
class SourceAccessContractTest {
    @Test fun suggestionUsesEncodedStandardDocumentIdOnNonPrimaryVolume() {
        val id = ClientSourceLocations.documentIds(SourceClient.CONSUMER, listOf("ABCD-1234")).first()
        val uri = Docs.buildDocumentUri(ClientSourceLocations.AUTHORITY, id)
        assertEquals(id, Docs.getDocumentId(uri))
        val intent = sourceTreeIntent(uri.toString())
        assertEquals(uri, intent.getParcelableExtra<Uri>(Docs.EXTRA_INITIAL_URI))
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, intent.action)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
    @Test fun ancestorGrantAndEffectiveDirectoryRemainSeparate() {
        val root = Docs.buildTreeDocumentUri(ClientSourceLocations.AUTHORITY, "primary:Android/media")
        val target = Docs.buildDocumentUriUsingTree(root, "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers")
        val normalized = normalizedTree(target.toString())
        assertEquals(root, grantTree(normalized.toString()))
        assertEquals(Docs.getDocumentId(target), effectiveDocumentId(normalized))
        assertEquals(target, normalized)
    }
    @Test fun malformedTreesDoNotWeakenValidation() {
        listOf("file:///storage", "content://fixture/tree/root?x=1", "content://fixture/tree/root#x",
            "content://fixture/tree/root/other/name", "content://fixture/document/root").forEach {
            try { normalizedTree(it); fail(it) } catch (_: IllegalArgumentException) {}
        }
        assertEquals(Uri.parse("content://fixture/tree/root"), normalizedTree("content://fixture/tree/root/document/root"))
    }
    @Test fun punctualImportSuggestsLocationSupportsMultipleAndDoesNotAskForWrite() {
        val initial = Docs.buildDocumentUri(ClientSourceLocations.AUTHORITY, "primary:WhatsApp/Media/WhatsApp Stickers")
        val intent = sourceFilesIntent(initial.toString())
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("image/*", intent.type)
        assertEquals(initial, intent.getParcelableExtra<Uri>(Docs.EXTRA_INITIAL_URI))
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
    @Test fun multipleResultKeepsOrderDeduplicatesAndRejectsRawFileUris() {
        val a = Uri.parse("content://fixture/a"); val b = Uri.parse("content://fixture/b")
        val clip = ClipData.newRawUri("", a).apply { addItem(ClipData.Item(b)); addItem(ClipData.Item("not a document")); addItem(ClipData.Item(Uri.parse("file:///private"))) }
        val data = Intent().setData(a).apply { clipData = clip }
        assertEquals(listOf(a.toString(), b.toString()), selectedSourceFiles(data))
        assertTrue(selectedSourceFiles(null).isEmpty())
    }
}
