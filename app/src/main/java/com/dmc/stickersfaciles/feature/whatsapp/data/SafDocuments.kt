package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract as Docs
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.io.File
import java.io.IOException
import java.util.TreeMap
import kotlinx.coroutines.*

fun normalizedTree(value: String): Uri {
    val uri = Uri.parse(value)
    require(uri.scheme == "content" && Docs.isTreeUri(uri) && uri.query == null && uri.fragment == null)
    return Docs.buildTreeDocumentUri(requireNotNull(uri.authority), Docs.getTreeDocumentId(uri))
}
class SafDocuments(private val context: Context) : DocumentSource {
    private val resolver get() = context.contentResolver
    override suspend fun recoverTemporaries() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "source-inspections").listFiles()?.filter { it.name.startsWith("read-") && it.extension == "part" }?.forEach { it.delete() }
        Unit
    }
    override suspend fun access(tree: String): FolderInfo = withContext(Dispatchers.IO) {
        val uri = normalizedTree(tree)
        val persisted = resolver.persistedUriPermissions.any { Docs.isTreeUri(it.uri) && normalizedTree(it.uri.toString()) == uri && it.isReadPermission }
        val root = Docs.buildDocumentUriUsingTree(uri, Docs.getTreeDocumentId(uri))
        val name = resolver.query(root, arrayOf(Docs.Document.COLUMN_DISPLAY_NAME, Docs.Document.COLUMN_MIME_TYPE), null, null, null)?.use {
            check(it.moveToFirst() && it.getString(1) == Docs.Document.MIME_TYPE_DIR)
            it.getString(0).orEmpty().take(200)
        } ?: throw IOException("Folder unavailable")
        FolderInfo(name, persisted)
    }
    override suspend fun page(tree: String, after: String?, limit: Int): DocumentPage = withContext(Dispatchers.IO) {
        require(limit > 0)
        val uri = normalizedTree(tree)
        val children = Docs.buildChildDocumentsUriUsingTree(uri, Docs.getTreeDocumentId(uri))
        val columns = arrayOf(Docs.Document.COLUMN_DOCUMENT_ID, Docs.Document.COLUMN_DISPLAY_NAME, Docs.Document.COLUMN_SIZE, Docs.Document.COLUMN_LAST_MODIFIED, Docs.Document.COLUMN_MIME_TYPE)
        val coroutine = currentCoroutineContext()
        val cursor = resolver.query(children, columns, null, null, null) ?: throw IOException("Enumeration unavailable")
        cursor.use {
            selectDocumentPage(sequence {
                while (it.moveToNext()) {
                    coroutine.ensureActive()
                    val id = it.getString(0) ?: continue
                    if (it.getString(4) == Docs.Document.MIME_TYPE_DIR) continue
                    yield(DocumentInfo(id, Docs.buildDocumentUriUsingTree(uri, id).toString(), it.getString(1).orEmpty().take(200),
                        if (it.isNull(2)) null else it.getLong(2), if (it.isNull(3)) null else it.getLong(3)))
                }
            }, after, limit)
        }
    }
    override suspend fun inspect(document: DocumentInfo): DocumentInspection = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "source-inspections").apply { check(isDirectory || mkdirs()) }
        val temporary = File.createTempFile("read-", ".part", directory)
        try {
            val uri = Uri.parse(document.uri)
            val hash = requireNotNull(resolver.openInputStream(uri)).use { input ->
                temporary.outputStream().use { output -> copyAndHash(input, output) }
            }
            val after = resolver.query(uri, arrayOf(Docs.Document.COLUMN_SIZE, Docs.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use {
                check(it.moveToFirst())
                Pair(if (it.isNull(0)) null else it.getLong(0), if (it.isNull(1)) null else it.getLong(1))
            } ?: throw IOException("Document unavailable")
            if (after.first != document.bytes || after.second != document.modified || (document.bytes != null && document.bytes != temporary.length())) throw ChangingDocument()
            val media = try { inspectMedia(temporary) }
            catch (e: CancellationException) { throw e }
            catch (e: IOException) { throw UnsupportedDocument() }
            catch (e: IllegalArgumentException) { throw UnsupportedDocument() }
            catch (e: IllegalStateException) { throw UnsupportedDocument() }
            ensureActive()
            DocumentInspection(hash, media.mime, media.animated, temporary.length())
        } finally { temporary.delete() }
    }
}
