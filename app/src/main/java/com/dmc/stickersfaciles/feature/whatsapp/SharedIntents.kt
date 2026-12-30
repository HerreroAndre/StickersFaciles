package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.net.toUri
import android.os.Process
import androidx.core.content.IntentCompat
import com.dmc.stickersfaciles.feature.whatsapp.domain.SharedImportPolicy

/** Read file URIs only. Never execute or forward nested intents, text, links, flags or destinations. */
fun sharedFiles(context: Context, intent: Intent): List<String> = try {
    require(SharedImportPolicy.acceptsAction(intent.action))
    require(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    val values = mutableListOf<String>()
    intent.clipData?.let { clip ->
        require(clip.itemCount in 1..SharedImportPolicy.MAX_FILES)
        repeat(clip.itemCount) {
            val item = clip.getItemAt(it)
            require(item.intent == null)
            item.uri?.toString()?.let(values::add)
        }
    }
    if (intent.action == Intent.ACTION_SEND) {
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.toString()?.let(values::add)
    } else {
        IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
            require(it.size <= SharedImportPolicy.MAX_FILES)
            values.addAll(it.map(Uri::toString))
        }
    }
    // ClipData and EXTRA_STREAM commonly refer to the same files.
    val selected = SharedImportPolicy.selection(values.distinct(), context.packageName)
    require(selected.all { context.checkUriPermission(it.toUri(), Process.myPid(), Process.myUid(),
        Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED })
    selected
} catch (_: Exception) {
    com.dmc.stickersfaciles.feature.whatsapp.data.SourceDiagnostics.record(context, com.dmc.stickersfaciles.feature.whatsapp.domain.LinkStage.ERROR)
    emptyList()
}
