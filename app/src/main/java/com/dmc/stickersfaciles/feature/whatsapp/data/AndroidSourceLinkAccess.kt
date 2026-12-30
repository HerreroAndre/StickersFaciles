package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import androidx.core.net.toUri
import android.content.pm.PackageManager
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract as Docs
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*

/** Client discovery and bounded navigation under grants. No scan outside the effective sticker folder. */
class AndroidSourceLinkAccess(private val context: Context, private val documents: DocumentSource) : SourceLinkAccess {
    private val resolver get() = context.contentResolver
    override fun diagnostic(client: SourceClient, stage: LinkStage, flags: Int?) =
        SourceDiagnostics.record(context, stage, client, flags)

    override fun failure(client: SourceClient, issue: LinkIssue) = SourceDiagnostics.outcome(context, LinkStage.ERROR, client, issue = issue)

    @Suppress("DEPRECATION")
    override suspend fun installed(client: SourceClient): Boolean = withContext(Dispatchers.IO) {
        val available = try { context.packageManager.getApplicationInfo(ClientSourceLocations.packageName(client), 0).enabled }
        catch (_: PackageManager.NameNotFoundException) { false }
        SourceDiagnostics.client(context, client, available)
        available
    }

    private fun candidates(client: SourceClient): List<String> {
        if (context.packageManager.resolveContentProvider(ClientSourceLocations.AUTHORITY, 0) == null) return emptyList()
        val volumes = context.getSystemService(StorageManager::class.java).storageVolumes
            .filter { it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY }
            .sortedBy { !it.isPrimary }.mapNotNull { if (it.isPrimary) "primary" else it.uuid }
        return ClientSourceLocations.documentIds(client, volumes)
    }

    private suspend fun validate(value: String, report: (LinkStage) -> Unit): String {
        val uri = if (IndexedSources.client(value) != null) value else normalizedTree(value).toString()
        report(LinkStage.URI_VALIDATED)
        report(LinkStage.CHECKING)
        val folder = documents.access(uri)
        report(LinkStage.ROOT_READ)
        report(LinkStage.FOLDER_VALIDATED)
        report(if (folder.persisted) LinkStage.PERSISTED else LinkStage.TEMPORARY)
        report(LinkStage.ENUMERATING)
        documents.page(uri, null, 1) // A valid empty cursor is acceptable; a failing cursor is not.
        return uri
    }

    override suspend fun suggestions(client: SourceClient): List<String> = withContext(Dispatchers.IO) {
        candidates(client).map { Docs.buildDocumentUri(ClientSourceLocations.AUTHORITY, it).toString() }
    }

    override suspend fun locate(client: SourceClient, previous: Source?, report: (LinkStage) -> Unit): LinkLocation = withContext(Dispatchers.IO) {
        report(LinkStage.LOCATING)
        if (previous != null) {
            try {
                val valid = validate(previous.uri, report)
                SourceDiagnostics.detail(context, AccessStrategy.EXISTING, client)
                return@withContext LinkLocation(reusable = valid)
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Preserve the source; request authorization if it cannot be reused. */ }
        }
        val grants = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }
        for (grant in grants) {
            ensureActive()
            if (grant.authority != ClientSourceLocations.AUTHORITY) continue
            try {
                val grantIds = ClientSourceLocations.documentIds(client, listOf(Docs.getTreeDocumentId(grant).substringBefore(':', "")))
                val found = descendant(grant.toString(), grantIds)
                if (found != null) {
                    SourceDiagnostics.detail(context, AccessStrategy.GRANT, client)
                    return@withContext LinkLocation(reusable = validate(found, report))
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Stale grants do not justify reading elsewhere. */ }
        }
        val permission = imageAccess(context)
        if (permission != ImageAccess.NONE) {
            try {
                val indexed = IndexedSources.uri(client)
                documents.access(indexed)
                val page = documents.page(indexed, null, 1)
                if (page.documents.isNotEmpty()) {
                    // Enumeration alone does not prove that bytes can be opened.
                    resolver.openInputStream(page.documents.first().uri.toUri())?.use { it.read() }
                        ?: throw java.io.IOException()
                    return@withContext LinkLocation(reusable = indexed)
                }
                return@withContext LinkLocation(suggestions = suggestions(client), indexed =
                    if (permission == ImageAccess.PARTIAL) IndexedResult.PARTIAL else IndexedResult.EMPTY_OR_UNINDEXED)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { return@withContext LinkLocation(suggestions = suggestions(client), indexed = IndexedResult.UNAVAILABLE) }
        }
        LinkLocation(suggestions = suggestions(client), indexed = IndexedResult.PERMISSION_REQUIRED)
    }

    override suspend fun selected(client: SourceClient, uri: String, report: (LinkStage) -> Unit): String = withContext(Dispatchers.IO) {
        val tree = normalizedTree(uri)
        report(LinkStage.URI_VALIDATED)
        // A selected standard ancestor is navigated only through the known candidate chains.
        val rootId = effectiveDocumentId(tree)
        val ids = ClientSourceLocations.documentIds(client, listOf(rootId.substringBefore(':', "")))
        val isAncestor = tree.authority == ClientSourceLocations.AUTHORITY && ids.any {
            ClientSourceLocations.relativeSegments(rootId, it)?.isNotEmpty() == true
        }
        val selected = if (isAncestor) descendant(tree.toString(), ids)
            ?: throw SourceAccessFailure(LinkIssue.FOLDER_NOT_FOUND) else tree.toString()
        validate(selected, report)
    }

    private suspend fun descendant(value: String, candidates: List<String>): String? {
        val tree = normalizedTree(value)
        val start = effectiveDocumentId(tree)
        for (candidate in candidates) {
            val segments = ClientSourceLocations.relativeSegments(start, candidate) ?: continue
            var current = start
            var found = true
            for (segment in segments) {
                currentCoroutineContext().ensureActive()
                val children = Docs.buildChildDocumentsUriUsingTree(tree, current)
                val next = resolver.query(children, arrayOf(Docs.Document.COLUMN_DOCUMENT_ID, Docs.Document.COLUMN_DISPLAY_NAME,
                    Docs.Document.COLUMN_MIME_TYPE), null, null, null)?.use { rows ->
                    var id: String? = null
                    while (rows.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        if (rows.getString(1) == segment && rows.getString(2) == Docs.Document.MIME_TYPE_DIR) {
                            id = rows.getString(0); break
                        }
                    }
                    id
                }
                if (next == null) { found = false; break }
                current = next
            }
            if (found) return Docs.buildDocumentUriUsingTree(tree, current).toString()
        }
        return null
    }
}
