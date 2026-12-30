package com.dmc.stickersfaciles.feature.whatsapp.export.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.ExportDiagnostic

object ExportDiagnostics {
    @Volatile private var enabled=false
    fun configure(context:Context) { enabled=context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0 }
    fun record(event:ExportDiagnostic) { if(enabled) Log.d("StickerExport",event.message()) }
    /** Called only by our AudioEngine adapter; these engine messages contain fixed fields/enums/numbers/classes, never exception messages. */
    internal fun audioEngine(message:String) {
        if(enabled && (message.startsWith("process failure ") || message.startsWith("validate AAC metadataDurationMs=") ||
            message.startsWith("validate rejected ") || message.startsWith("validate facts ") ||
            message.startsWith("encode OGG finalized ")))
            Log.d("StickerExport","stage=SOUND_ENGINE "+message.take(300))
    }
}
