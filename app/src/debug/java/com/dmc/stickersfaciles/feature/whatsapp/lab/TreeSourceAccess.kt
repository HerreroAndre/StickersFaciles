package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.AtomicFile
import java.io.File
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FolderAccess(val uri: String? = null, val name: String? = null, val readable: Boolean = false, val persisted: Boolean = false)

class TreeSourceAccess(private val context: Context) {
    private val resolver get() = context.contentResolver
    private fun trace(client: LabClient, stage: com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage) {
        com.dmc.stickersfaciles.feature.whatsapp.data.SourceDiagnostics.record(context, stage,
            com.dmc.stickersfaciles.feature.whatsapp.domain.SourceClient.valueOf(client.name), experimental = true)
    }
    private val config get() = AtomicFile(File(context.noBackupFilesDir, "whatsapp-poc-folders.properties"))
    private val lock = Any()
    private fun read(): Properties = synchronized(lock) {
        Properties().apply { try { config.openRead().use(::load) } catch (_: java.io.FileNotFoundException) {} }
    }
    private fun save(values: Properties) = synchronized(lock) {
        val output = config.startWrite()
        try { values.store(output, null); config.finishWrite(output) }
        catch (e: Exception) { config.failWrite(output); throw e }
    }
    suspend fun access(client: LabClient): FolderAccess = withContext(Dispatchers.IO) {
        val value = read().getProperty(client.name) ?: return@withContext FolderAccess()
        val uri = Uri.parse(value)
        var persisted = false
        try {
            persisted = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            val document = DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
            val name = resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                check(it.moveToFirst()); it.getString(0)
            } ?: error("No folder")
            trace(client, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.ROOT_READ)
            trace(client, if (persisted) com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.PERSISTED
                else com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.TEMPORARY)
            FolderAccess(value, name, true, persisted)
        } catch (_: Exception) {
            trace(client, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.ERROR)
            FolderAccess(value, readable = false, persisted = persisted)
        }
    }
    suspend fun link(client: LabClient, uri: Uri, flags: Int): FolderAccess = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" && DocumentsContract.isTreeUri(uri))
        require(flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        trace(client, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.URI_VALIDATED)
        val alreadyPersisted = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        if (flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
            try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: SecurityException) { /* Acceso temporal, comprobado y mostrado abajo. */ }
        }
        val values = read()
        val old = values.getProperty(client.name)
        values.setProperty(client.name, uri.toString())
        try { save(values); trace(client, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.SOURCE_SAVED) }
        catch (e: Exception) {
            if (!alreadyPersisted) release(uri)
            throw e
        }
        if (old != null && old != uri.toString() && old !in values.values) release(Uri.parse(old))
        access(client)
    }
    suspend fun unlink(client: LabClient) = withContext(Dispatchers.IO) {
        val values = read()
        val old = values.remove(client.name) as? String
        save(values)
        // No liberar la concesión compartida por el otro cliente ni una concesión de escritura ajena.
        if (old != null && old !in values.values) release(Uri.parse(old))
    }
    private suspend fun release(uri: Uri) {
        val app = context.applicationContext as com.dmc.stickersfaciles.StickersFacilesApplication
        if (app.database.syncDao().sources().any { com.dmc.stickersfaciles.feature.whatsapp.domain.IndexedSources.client(it.uri) == null && com.dmc.stickersfaciles.feature.whatsapp.data.grantTree(it.uri) == com.dmc.stickersfaciles.feature.whatsapp.data.grantTree(uri.toString()) }) return
        try { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        catch (_: SecurityException) {}
    }
}
