package com.dmc.stickersfaciles.feature.whatsapp.export.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.dmc.stickersfaciles.StickersFacilesApplication
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportDiagnostic
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportStage
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportSoundFormat
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportIssue
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportAssetKind
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportProfile
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.SoundExportAvailability
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.SoundExportPolicy
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class ProductionStickerProvider(private val injectedDatabase: com.dmc.stickersfaciles.core.library.data.LibraryDatabase? = null, private val injectedFiles: ExportFiles? = null) : ContentProvider() {
    private val app get() = requireNotNull(context).applicationContext as StickersFacilesApplication
    private val database get() = injectedDatabase ?: app.database
    private val files get() = injectedFiles ?: app.exportRepository.files
    override fun onCreate() = true // No Room, reconciliation, decoding or conversion during process startup.
    private fun route(uri: Uri): List<String> {
        require(uri.scheme == "content" && uri.encodedAuthority == ExportProfile.AUTHORITY && uri.encodedQuery == null && uri.encodedFragment == null)
        return ExportProfile.route(requireNotNull(uri.encodedPath))
    }
    private fun published() = runBlocking(Dispatchers.IO) {
        database.exportDao().published().filter { b ->
            if (!SoundExportAvailability.canPublish(b.hasSound)) return@filter false
            if (b.pack.kind != b.snapshot.kind || b.snapshot.kind !in listOf("STATIC","ANIMATED")) return@filter false
            val icon = files.resource(b.snapshot, b.snapshot.icon)
            b.snapshot.iconBytes in 1..ExportProfile.ICON_BYTES && icon.isFile && icon.length() == b.snapshot.iconBytes &&
                b.stickers.all { s -> files.resource(b.snapshot, s.filename).let { file -> file.isFile && file.length() == s.bytes } && (s.sound?.let { sound -> SoundExportPolicy.metadata(sound.name,sound.mime,sound.bytes,sound.durationUs,sound.hash,historical=true) && files.resource(b.snapshot,sound.name).let { it.isFile && it.length()==sound.bytes } } ?: true) }
        }
    }
    private fun bundle(id: String) = published().firstOrNull { it.pack.externalId == id } ?: throw FileNotFoundException("Published pack unavailable")
    private fun historical(id: String, filename: String) = runBlocking(Dispatchers.IO) {
        val b=database.exportDao().historical(id, filename) ?: throw FileNotFoundException("Published resource unavailable")
        if(!SoundExportAvailability.canPublish(b.hasSound) || b.pack.kind != b.snapshot.kind || b.snapshot.kind !in listOf("STATIC","ANIMATED")) throw FileNotFoundException("Publication unavailable")
        b.stickers.firstNotNullOfOrNull { it.sound?.takeIf { s -> s.name == filename } }?.let {
            if (!SoundExportPolicy.metadata(it.name,it.mime,it.bytes,it.durationUs,it.hash,historical=true)) throw FileNotFoundException("Invalid sound metadata")
        }
        b
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.PROVIDER_QUERY))
        require(selection == null && selectionArgs == null && sortOrder == null)
        val path = route(uri)
        require(path[0] != "stickers_asset")
        val metadata = path[0] == "metadata"
        val columns = if (metadata) METADATA else STICKERS
        val chosen = projection?.toList() ?: columns.toList()
        require(chosen.isNotEmpty() && chosen.distinct().size == chosen.size && chosen.all { it in columns })
        val cursor = MatrixCursor(chosen.toTypedArray())
        val bundles = published().filter { path.size == 1 || it.pack.externalId == path[1] }
        for (b in bundles) {
            ExportDiagnostics.record(ExportDiagnostic(if(metadata) ExportStage.PROVIDER_METADATA else ExportStage.PROVIDER_STICKERS,animated=b.animated,sound=b.hasSound,valid=b.stickers.size))
            if (metadata) {
                val row = listOf(b.pack.externalId, b.name, b.publisher, b.snapshot.icon,
                    "", "", "", "", "", "", b.snapshot.version.toString(), 0, if (b.animated) 1 else 0)
                cursor.addRow(chosen.map { row[columns.indexOf(it)] })
            } else for (s in b.stickers) {
                val row = listOf(s.filename, s.emojis, s.accessibility, s.sound?.name)
                cursor.addRow(chosen.map { row[columns.indexOf(it)] })
            }
        }
        ExportDiagnostics.record(ExportDiagnostic(if(metadata) ExportStage.PROVIDER_METADATA else ExportStage.PROVIDER_STICKERS,valid=cursor.count))
        return cursor
    }
    override fun getType(uri: Uri): String {
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.PROVIDER_TYPE))
        val path = route(uri)
        return when (path[0]) {
            "metadata" -> {
                if (path.size > 1) bundle(path[1])
                "vnd.android.cursor.${if (path.size == 1) "dir" else "item"}/vnd.${ExportProfile.AUTHORITY}.metadata"
            }
            "stickers" -> { bundle(path[1]); "vnd.android.cursor.dir/vnd.${ExportProfile.AUTHORITY}.stickers" }
            else -> {
                val b = historical(path[1], path[2])
                require(path[2] == b.snapshot.icon || b.stickers.any { it.filename == path[2] || it.sound?.name == path[2] })
                if (path[2] == b.snapshot.icon) "image/png" else b.stickers.firstNotNullOfOrNull { it.sound?.takeIf { s -> s.name==path[2] } }?.mime ?: "image/webp"
            }
        }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        require(mode == "r")
        val path = route(uri)
        require(path[0] == "stickers_asset")
        val b = historical(path[1], path[2])
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.PROVIDER_OPEN,animated=b.animated,sound=b.hasSound))
        val name = path[2]
        val s = b.stickers.firstOrNull { it.filename == name }
        val sound = b.stickers.firstNotNullOfOrNull { it.sound?.takeIf { s -> s.name==name } }
        val bytes = sound?.bytes ?: if (name == b.snapshot.icon) b.snapshot.iconBytes else s?.bytes ?: throw FileNotFoundException("Unregistered resource")
        val hash = sound?.hash ?: if (name == b.snapshot.icon) b.snapshot.iconHash else requireNotNull(s).hash
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.PROVIDER_OPEN,animated=b.animated,outputBytes=bytes,resource=if(sound!=null) ExportAssetKind.SOUND else if(name==b.snapshot.icon) ExportAssetKind.ICON else ExportAssetKind.VISUAL))
        val resource=if(sound!=null) ExportAssetKind.SOUND else if(name==b.snapshot.icon) ExportAssetKind.ICON else ExportAssetKind.VISUAL
        val member=b.stickers.firstOrNull { it.filename==name || it.sound?.name==name }?.position?.plus(1)
        // Same integrity/allowlist checks as before. Descriptor success is distinct from a client's full read.
        try {
            if (!runBlocking(Dispatchers.IO) { files.intact(b.snapshot, name, bytes, hash) })
                throw FileNotFoundException("Resource integrity failure")
            val descriptor=ParcelFileDescriptor.open(files.resource(b.snapshot, name), ParcelFileDescriptor.MODE_READ_ONLY)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.PROVIDER_OPENED,animated=b.animated,
                member=member,outputBytes=bytes,resource=resource,durationMs=sound?.durationUs?.div(1000),
                soundFormat=when(sound?.mime) { "audio/ogg"->ExportSoundFormat.OGG_OPUS; "audio/mp4"->ExportSoundFormat.AAC_MP4; else->null }))
            return descriptor
        } catch(e:Exception) {
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.FAILURE,member=member,resource=resource,issue=ExportIssue.INTEGRITY))
            throw e
        }
    }
    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        val descriptor = openFile(uri, mode)
        return AssetFileDescriptor(descriptor, 0, descriptor.statSize)
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException("Read only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")

    companion object {
        val METADATA = arrayOf("sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
            "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email", "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website", "image_data_version",
            "whatsapp_will_not_cache_stickers", "animated_sticker_pack")
        val STICKERS = arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text", "sticker_sound_file_name")
    }
}
