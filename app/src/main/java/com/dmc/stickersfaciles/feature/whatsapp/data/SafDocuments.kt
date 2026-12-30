package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract as Docs
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*

/** Preserve a granted ancestor and its effective directory without inventing a new grant. */
fun normalizedTree(value: String): Uri {
    val uri = Uri.parse(value)
    require(uri.scheme == "content" && Docs.isTreeUri(uri) && uri.query == null && uri.fragment == null)
    val parts = uri.pathSegments
    require((parts.size == 2 || parts.size == 4 && parts[2] == "document") && parts[0] == "tree")
    val root = Docs.buildTreeDocumentUri(requireNotNull(uri.authority), Docs.getTreeDocumentId(uri))
    return if (parts.size == 4 && parts[3] != Docs.getTreeDocumentId(uri))
        Docs.buildDocumentUriUsingTree(root, parts[3]) else root
}
fun grantTree(value: String): Uri = normalizedTree(value).let {
    Docs.buildTreeDocumentUri(requireNotNull(it.authority), Docs.getTreeDocumentId(it))
}
fun effectiveDocumentId(uri: Uri): String = if (uri.pathSegments.size == 4) Docs.getDocumentId(uri) else Docs.getTreeDocumentId(uri)

class SafDocuments(private val context: Context) : DocumentSource {
    private val resolver get() = context.contentResolver
    override suspend fun recoverTemporaries() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "source-inspections").listFiles()?.filter { it.name.startsWith("read-") && it.extension == "part" }?.forEach { it.delete() }
        Unit
    }
    override suspend fun access(tree: String): FolderInfo = withContext(Dispatchers.IO) {
        val uri = normalizedTree(tree)
        val persisted = resolver.persistedUriPermissions.any {
            it.isReadPermission && runCatching { grantTree(it.uri.toString()) == grantTree(tree) }.getOrDefault(false)
        }
        SourceDiagnostics.record(context, LinkStage.URI_VALIDATED)
        val root = Docs.buildDocumentUriUsingTree(uri, effectiveDocumentId(uri))
        val name = resolver.query(root, arrayOf(Docs.Document.COLUMN_DISPLAY_NAME, Docs.Document.COLUMN_MIME_TYPE), null, null, null)?.use {
            if (!it.moveToFirst()) throw java.io.FileNotFoundException()
            SourceDiagnostics.record(context, LinkStage.ROOT_READ)
            if (it.getString(1) != Docs.Document.MIME_TYPE_DIR) throw SourceAccessFailure(LinkIssue.INVALID_RESULT)
            SourceDiagnostics.record(context, LinkStage.FOLDER_VALIDATED)
            it.getString(0).orEmpty().take(200)
        } ?: throw IOException("Folder unavailable")
        FolderInfo(name, persisted)
    }
    override suspend fun page(tree: String, after: String?, limit: Int): DocumentPage = withContext(Dispatchers.IO) {
        require(limit > 0)
        val uri = normalizedTree(tree)
        val children = Docs.buildChildDocumentsUriUsingTree(uri, effectiveDocumentId(uri))
        val columns = arrayOf(Docs.Document.COLUMN_DOCUMENT_ID, Docs.Document.COLUMN_DISPLAY_NAME, Docs.Document.COLUMN_SIZE, Docs.Document.COLUMN_LAST_MODIFIED, Docs.Document.COLUMN_MIME_TYPE)
        val coroutine = currentCoroutineContext()
        SourceDiagnostics.record(context, LinkStage.ENUMERATING)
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
                temporary.outputStream().use { output -> copyImport(input, output) }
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
        } catch (_: ImportBudgetExceeded) { throw UnsupportedDocument() }
        finally { temporary.delete() }
    }
}
