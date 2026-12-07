package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.dmc.stickersfaciles.R

data class ClientStatus(val state: PackState = PackState.UNKNOWN, val version: String? = null, val queryError: Boolean = false)

class WhatsAppClientAccess(private val context: Context) {
    private val authority get() = context.packageName + ".poc.stickers"
    @Suppress("DEPRECATION")
    fun query(client: LabClient): ClientStatus {
        val info = try { context.packageManager.getPackageInfo(client.packageName, 0) }
        catch (_: PackageManager.NameNotFoundException) { return ClientStatus(PackState.UNAVAILABLE) }
        catch (_: Exception) { return ClientStatus(queryError = true) }
        if (info.applicationInfo?.enabled != true) return ClientStatus(PackState.UNAVAILABLE, info.versionName)
        return try {
            val uri = Uri.Builder().scheme("content").authority(client.whitelistAuthority)
                .appendPath("is_whitelisted").appendQueryParameter("authority", authority)
                .appendQueryParameter("identifier", PocContract.ID).build()
            val value = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex("result")
                if (column < 0 || !cursor.moveToFirst() || cursor.isNull(column)) null else {
                    val raw = cursor.getString(column)
                    raw?.toIntOrNull()
                }
            }
            ClientStatus(packState(true, value), info.versionName, value !in listOf(0, 1))
        } catch (_: Exception) { ClientStatus(PackState.UNKNOWN, info.versionName, queryError = true) }
    }
    fun addIntent(client: LabClient): Intent =
        Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").setPackage(client.packageName)
            .putExtra("sticker_pack_id", PocContract.ID)
            .putExtra("sticker_pack_authority", authority)
            .putExtra("sticker_pack_name", context.getString(R.string.lab_pack_name))
}
