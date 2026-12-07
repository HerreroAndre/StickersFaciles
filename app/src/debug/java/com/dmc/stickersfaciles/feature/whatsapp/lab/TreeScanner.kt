package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TreeScanner(private val context: Context) {
    companion object { const val MAX_BYTES = 32L * 1024 * 1024; const val MAX_FILES = 1000; private val scanLock = Mutex() }
    private class TooLarge : IOException()
    suspend fun scan(tree: Uri, previous: List<ScannedFile>, libraryHashes: Set<String>, progress: (Int) -> Unit): ScanReport = withContext(Dispatchers.IO) { scanLock.withLock {
        val resolver = context.contentResolver
        val directory = File(context.noBackupFilesDir, "whatsapp-poc-scan").apply { check(isDirectory || mkdirs()) }
        // Temporales exclusivos del escáner. Nunca tocar originales ni temporales del importador.
        directory.listFiles()?.filter { it.extension == "part" }?.forEach { it.delete() }
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_MIME_TYPE)
        val files = mutableListOf<ScannedFile>()
        val old = previous.associateBy { it.uri }
        val seen = mutableSetOf<String>()
        val visited = mutableSetOf<String>()
        var truncated = false
        val cursor = resolver.query(children, columns, null, null, null) ?: throw IOException("No tree cursor")
        cursor.use {
            while (it.moveToNext()) {
                ensureActive()
                if (it.getString(4) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                if (files.size >= MAX_FILES) { truncated = true; break }
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                if (!visited.add(uri.toString())) continue
                val name = it.getString(1).orEmpty().take(200)
                val size = if (it.isNull(2)) null else it.getLong(2)
                val modified = if (it.isNull(3)) null else it.getLong(3)
                var file = ScannedFile(uri.toString(), name, size, modified, ScanKind.INACCESSIBLE)
                val temporary = File.createTempFile("scan-", ".part", directory)
                try {
                    if (size != null && size > MAX_BYTES) throw TooLarge()
                    val hash = requireNotNull(resolver.openInputStream(uri)).use { source ->
                        var total = 0L
                        val limited = object : FilterInputStream(source) {
                            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                                val count = super.read(buffer, offset, minOf(length.toLong(), MAX_BYTES - total + 1).toInt())
                                if (count > 0) { total += count; if (total > MAX_BYTES) throw TooLarge() }
                                return count
                            }
                        }
                        temporary.outputStream().use { output -> copyAndHash(limited, output) }
                    }
                    try { inspectMedia(temporary) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { file = file.copy(kind = ScanKind.UNSUPPORTED); files += file.copy(change = ScanChange.RETRY); progress(files.size); continue }
                    val after = resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { after ->
                        check(after.moveToFirst())
                        Pair(if (after.isNull(0)) null else after.getLong(0), if (after.isNull(1)) null else after.getLong(1))
                    } ?: throw IOException("No document")
                    val changing = after.first != size || after.second != modified || (size != null && size != temporary.length())
                    file = file.copy(kind = if (changing) ScanKind.CHANGING else if (duplicate(hash, libraryHashes, seen)) ScanKind.DUPLICATE else ScanKind.COMPATIBLE,
                        hash = if (changing) null else hash)
                    if (!changing) seen += hash
                } catch (e: CancellationException) { throw e }
                catch (_: TooLarge) { file = file.copy(kind = ScanKind.TOO_LARGE) }
                catch (_: Exception) { file = file.copy(kind = ScanKind.INACCESSIBLE) }
                finally { temporary.delete() }
                files += file.copy(change = compareScan(old[file.uri], file))
                progress(files.size)
            }
        }
        ScanReport(files, truncated)
    } }
}
