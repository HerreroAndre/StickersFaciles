package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

/** Fixed enums and numeric flags only. Never log URI, document IDs, names or exception messages. */
object SourceDiagnostics {
    fun client(context: Context, client: SourceClient, available: Boolean) {
        if(context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            Log.d("StickerAccess", "client=${client.name} detected=$available")
    }
    fun outcome(context: Context, stage: LinkStage, client: SourceClient, count: Int = 0, duplicates: Int = 0, issue: LinkIssue? = null) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            Log.d("StickerAccess", "stage=${stage.name} client=${client.name} count=$count duplicates=$duplicates issue=${issue?.name ?: "none"}")
    }
    fun detail(context: Context, strategy: AccessStrategy, client: SourceClient? = null, count: Int = 0, partial: Boolean = false) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            Log.d("StickerAccess", "strategy=${strategy.name} client=${client?.name ?: "none"} count=$count partial=$partial")
    }
    fun record(context: Context, stage: LinkStage, client: SourceClient? = null, flags: Int? = null, experimental: Boolean = false) {
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d("StickerAccess", "origin=${if (experimental) "experiment" else "production"} client=${client?.name ?: "none"} stage=${stage.name} flags=${flags ?: 0}")
        }
    }
}
