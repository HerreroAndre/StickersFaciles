package com.dmc.stickersfaciles.feature.whatsapp.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import android.provider.MediaStore
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import com.dmc.stickersfaciles.feature.editor.audio.AudioWorkspace
import java.io.File
import kotlinx.coroutines.*

fun imageAccess(context: Context): ImageAccess {
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    return indexedImageAccess(Build.VERSION.SDK_INT,
        Build.VERSION.SDK_INT < 33 && granted(Manifest.permission.READ_EXTERNAL_STORAGE),
        Build.VERSION.SDK_INT >= 33 && granted(Manifest.permission.READ_MEDIA_IMAGES),
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
}
fun imagePermissions(): Array<String> = indexedImagePermissions(Build.VERSION.SDK_INT).toTypedArray()

/** Exact client paths only. No DATA column, filesystem traversal or inference of missing .nomedia files. */
class IndexedDocuments(private val context: Context) : DocumentSource {
    private val resolver get() = context.contentResolver
    override suspend fun access(tree: String): FolderInfo {
        requireNotNull(IndexedSources.client(tree))
        val access = imageAccess(context)
        if (access == ImageAccess.NONE) throw SecurityException()
        return FolderInfo(context.getString(R.string.source_indexed_name), access == ImageAccess.FULL)
    }
    override suspend fun page(tree: String, after: String?, limit: Int): DocumentPage = withContext(Dispatchers.IO) {
        val client = requireNotNull(IndexedSources.client(tree))
        access(tree)
        val paths = IndexedSources.paths(client)
        // Fixed SQL shape; paths are bound arguments, never caller supplied SQL.
        val selection = paths.joinToString(" OR ", prefix = "(", postfix = ")") { "relative_path = ?" }
        val columns = arrayOf("_id", "_display_name", "_size", "date_modified", "relative_path")
        val selected = java.util.TreeMap<String, DocumentInfo>()
        for (volume in MediaStore.getExternalVolumeNames(context).sorted()) {
            ensureActive()
            val collection = MediaStore.Images.Media.getContentUri(volume)
            val rows = resolver.query(collection, columns, selection, paths.toTypedArray(), null) ?: throw java.io.IOException()
            rows.use {
                while (it.moveToNext()) {
                    ensureActive()
                    if (!IndexedSources.acceptsPath(client, it.getString(4))) continue
                    val id = volume + ":" + it.getLong(0)
                    if (after != null && id <= after) continue
                    val uri = ContentUris.withAppendedId(collection, it.getLong(0)).toString()
                    selected[id] = DocumentInfo(id, uri, it.getString(1).orEmpty().take(200), if(it.isNull(2)) null else it.getLong(2),
                        if(it.isNull(3)) null else it.getLong(3) * 1000)
                    if (selected.size > limit + 1) selected.pollLastEntry()
                }
            }
        }
        SourceDiagnostics.detail(context, AccessStrategy.MEDIASTORE, client, selected.size, imageAccess(context) == ImageAccess.PARTIAL)
        DocumentPage(selected.values.take(limit), selected.size > limit)
    }
    override suspend fun inspect(document: DocumentInfo): DocumentInspection = withContext(Dispatchers.IO) {
        val uri = document.uri.toUri()
        require(uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY && uri.query == null && uri.fragment == null)
        val workspace = AudioWorkspace(File(context.cacheDir, "indexed-inspections"))
        val (file, hash) = workspace.import { resolver.openInputStream(uri) }
        try {
            val changed = resolver.query(uri, arrayOf("_size", "date_modified"), null, null, null)?.use {
                if (!it.moveToFirst()) true else
                    (document.bytes != null && !it.isNull(0) && document.bytes != it.getLong(0)) ||
                    (document.modified != null && !it.isNull(1) && document.modified != it.getLong(1) * 1000)
            } ?: true
            if (changed || document.bytes != null && document.bytes != file.length()) throw ChangingDocument()
            val media = try { inspectMedia(file) } catch (_: Exception) { throw UnsupportedDocument() }
            DocumentInspection(hash, media.mime, media.animated, file.length())
        } finally { file.delete() }
    }
}

class AccessibleDocuments(context: Context) : DocumentSource {
    private val saf = SafDocuments(context)
    val indexed = IndexedDocuments(context)
    private fun source(uri: String): DocumentSource = if (IndexedSources.client(uri) != null) indexed else saf
    override suspend fun recoverTemporaries() = saf.recoverTemporaries()
    override suspend fun access(tree: String) = source(tree).access(tree)
    override suspend fun page(tree: String, after: String?, limit: Int) = source(tree).page(tree, after, limit)
    override suspend fun inspect(document: DocumentInfo) =
        if (document.uri.toUri().authority == MediaStore.AUTHORITY) indexed.inspect(document) else saf.inspect(document)
}
