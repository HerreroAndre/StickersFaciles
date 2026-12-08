package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

/** Fixed enums and numeric flags only. Never log URI, document IDs, names or exception messages. */
object SourceDiagnostics {
    fun record(context: Context, stage: LinkStage, client: SourceClient? = null, flags: Int? = null, experimental: Boolean = false) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d("StickerAccess", "origin=${if (experimental) "experiment" else "production"} client=${client?.name ?: "none"} stage=${stage.name} flags=${flags ?: 0}")
        }
    }
}
