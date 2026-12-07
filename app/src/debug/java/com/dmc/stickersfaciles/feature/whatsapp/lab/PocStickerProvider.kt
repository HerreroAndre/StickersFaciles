package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import com.dmc.stickersfaciles.R
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap

class PocStickerProvider : ContentProvider() {
    private val sessions = ConcurrentHashMap<Int, Int>()
    private val store get() = PocPackStore(requireNotNull(context))
    private val authority get() = requireNotNull(context).packageName + ".poc.stickers"
    override fun onCreate() = true // Sin generación, consultas Room ni acceso a la biblioteca.
    private fun path(uri: Uri): String {
        require(uri.scheme == "content" && uri.encodedAuthority == authority && uri.query == null && uri.fragment == null)
        val path = requireNotNull(uri.encodedPath)
        PocContract.route(path)
        return path
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        require(selection == null && selectionArgs == null && sortOrder == null)
        val route = path(uri)
        require(!route.startsWith("/stickers_asset/"))
        val metadata = route.startsWith("/metadata")
        val version = if (metadata) store.current().also { sessions[Binder.getCallingUid()] = it }
            else sessions[Binder.getCallingUid()] ?: store.current()
        val columns = if (metadata) arrayOf(
            "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
            "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
            "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website",
            "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack"
        ) else arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text")
        val selected = projection?.toList() ?: columns.toList()
        require(selected.all { it in columns })
        val cursor = MatrixCursor(selected.toTypedArray())
        if (version != 0) {
            if (metadata) {
                val values = listOf(PocContract.ID, requireNotNull(context).getString(R.string.lab_pack_name),
                    requireNotNull(context).getString(R.string.lab_publisher), PocContract.icon(version),
                    "", "", "", "", "", "", version.toString(), 0, 0)
                cursor.addRow(selected.map { values[columns.indexOf(it)] })
            } else PocContract.names(version).forEachIndexed { index, name ->
                val values = listOf(name, "🔷", requireNotNull(context).getString(R.string.lab_art_description, index + 1, version))
                cursor.addRow(selected.map { values[columns.indexOf(it)] })
            }
        }
        cursor.setNotificationUri(requireNotNull(context).contentResolver, uri)
        return cursor
    }
    override fun getType(uri: Uri): String {
        val route = path(uri)
        return when {
            route == "/metadata" -> "vnd.android.cursor.dir/vnd.$authority.metadata"
            route.startsWith("/metadata/") -> "vnd.android.cursor.item/vnd.$authority.metadata"
            route.startsWith("/stickers/") -> "vnd.android.cursor.dir/vnd.$authority.stickers"
            route.endsWith(".png") -> "image/png"
            else -> "image/webp"
        }
    }
    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        val descriptor = openFile(uri, mode)
        return AssetFileDescriptor(descriptor, 0, descriptor.statSize)
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        require(mode == "r") { "Read only" }
        require(path(uri).startsWith("/stickers_asset/"))
        if (store.current() == 0) throw FileNotFoundException("Experimental pack is not prepared")
        val file = store.file(requireNotNull(uri.lastPathSegment))
        if (!file.isFile) throw FileNotFoundException("Experimental asset unavailable")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException("Read only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
}
