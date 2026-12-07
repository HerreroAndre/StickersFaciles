package com.dmc.stickersfaciles.feature.whatsapp.export.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ExportClients(private val context: Context) {
    @Suppress("DEPRECATION")
    fun available(client: ExportClient): Boolean = try {
        context.packageManager.getApplicationInfo(client.packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) { false }
    @Suppress("DEPRECATION")
    fun version(client: ExportClient): String? = try { context.packageManager.getPackageInfo(client.packageName, 0).versionName } catch (_: Exception) { null }
    fun intent(pack: ExportPack, client: ExportClient) =
        Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").setPackage(client.packageName)
            .putExtra("sticker_pack_id", pack.externalId)
            .putExtra("sticker_pack_authority", ExportProfile.AUTHORITY)
            .putExtra("sticker_pack_name", pack.name)
    suspend fun query(pack: ExportPack, client: ExportClient): OwnPackState = withContext(Dispatchers.IO) {
        try {
            if (!available(client)) return@withContext OwnPackState.UNAVAILABLE
            if (context.packageManager.resolveContentProvider(client.packageName + ".provider.sticker_whitelist_check", 0) == null)
                return@withContext OwnPackState.UNKNOWN
            val uri = Uri.Builder().scheme("content").authority(client.packageName + ".provider.sticker_whitelist_check")
                .appendPath("is_whitelisted").appendQueryParameter("authority", ExportProfile.AUTHORITY)
                .appendQueryParameter("identifier", pack.externalId).build()
            val raw = context.contentResolver.query(uri, null, null, null, null)?.use {
                val col = it.getColumnIndex("result")
                if (col < 0 || !it.moveToFirst() || it.isNull(col)) null else it.getString(col)?.toIntOrNull()
            }
            ExportProfile.observed(true, raw)
        } catch (_: Exception) { OwnPackState.UNKNOWN }
    }
    fun resolves(pack: ExportPack, client: ExportClient) = intent(pack, client).resolveActivity(context.packageManager) != null
}
