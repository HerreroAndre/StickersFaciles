package com.dmc.stickersfaciles.feature.editor.audio.lab

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor

/** Debug-only authority, fixtures only, no link to Room, drafts or imported audio. */
class SoundPocProvider : ContentProvider() {
    private val authority get() = requireNotNull(context).packageName+".poc.sounds"
    private val store get() = SoundPocStore(requireNotNull(context))
    override fun onCreate() = true
    private fun path(uri: Uri): String {
        require(uri.scheme == "content" && uri.encodedAuthority == authority && uri.query == null && uri.fragment == null)
        val path = requireNotNull(uri.encodedPath); SoundPocStore.route(path); return path
    }
    override fun query(uri: Uri,projection: Array<out String>?,selection: String?,selectionArgs: Array<out String>?,sortOrder: String?): Cursor {
        require(selection == null && selectionArgs == null && sortOrder == null)
        val path = path(uri); require(!path.startsWith("/stickers_asset/"))
        val metadata = path.startsWith("/metadata")
        val columns = if(metadata) arrayOf("sticker_pack_identifier","sticker_pack_name","sticker_pack_publisher",
            "sticker_pack_icon","android_play_store_link","ios_app_download_link","sticker_pack_publisher_email",
            "sticker_pack_publisher_website","sticker_pack_privacy_policy_website","sticker_pack_license_agreement_website",
            "image_data_version","whatsapp_will_not_cache_stickers","animated_sticker_pack")
            else arrayOf("sticker_file_name","sticker_emoji","sticker_accessibility_text","sticker_sound_file_name")
        val selected = projection?.toList() ?: columns.toList(); require(selected.distinct().size == selected.size && selected.all { it in columns })
        val cursor = MatrixCursor(selected.toTypedArray())
        val snapshot = store.current() ?: return cursor
        for((index,id) in SoundPocStore.ids.withIndex()) {
            if(path != "/metadata" && path.substringAfterLast('/') != id) continue
            val animated = index == 1
            if(metadata) {
                val values = listOf(id,requireNotNull(context).getString(if(animated) com.dmc.stickersfaciles.R.string.audiopoc_pack_animated else com.dmc.stickersfaciles.R.string.audiopoc_pack_static),
                    "Stickers Faciles","i_${snapshot.getProperty("token")}.png","","","","","","",
                    snapshot.getProperty("version"),0,index)
                cursor.addRow(selected.map { values[columns.indexOf(it)] })
            } else store.names(snapshot,animated).forEachIndexed { member,name ->
                val values = listOf(name,"🎵","",store.sound(snapshot,member))
                cursor.addRow(selected.map { values[columns.indexOf(it)] })
            }
        }
        return cursor
    }
    override fun getType(uri: Uri): String {
        val route = path(uri)
        if(route.startsWith("/stickers_asset/")) store.resource(uri.pathSegments[1],uri.pathSegments[2])
        return when {
            route == "/metadata" -> "vnd.android.cursor.dir/vnd.$authority.metadata"
            route.startsWith("/metadata/") -> "vnd.android.cursor.item/vnd.$authority.metadata"
            route.startsWith("/stickers/") -> "vnd.android.cursor.dir/vnd.$authority.stickers"
            route.endsWith(".opus") -> "audio/ogg"
            route.endsWith(".m4a") -> "audio/mp4"
            route.endsWith(".png") -> "image/png"
            else -> "image/webp"
        }
    }
    override fun openFile(uri: Uri,mode: String): ParcelFileDescriptor {
        require(mode == "r"); val route = path(uri); require(route.startsWith("/stickers_asset/"))
        val segments = uri.pathSegments
        return ParcelFileDescriptor.open(store.resource(segments[1],segments[2]),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun openAssetFile(uri: Uri,mode: String) = openFile(uri,mode).let { AssetFileDescriptor(it,0,it.statSize) }
    override fun insert(uri: Uri,values: ContentValues?): Uri = throw UnsupportedOperationException("Read only")
    override fun update(uri: Uri,values: ContentValues?,selection: String?,selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
    override fun delete(uri: Uri,selection: String?,selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read only")
}
