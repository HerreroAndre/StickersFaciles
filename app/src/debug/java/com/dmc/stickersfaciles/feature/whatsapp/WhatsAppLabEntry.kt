package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Intent
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.whatsapp.lab.WhatsAppLabActivity

/** Evitar que producción libere una concesión todavía usada por el laboratorio. Solo IO. */
fun experimentalUsesTree(context: android.content.Context, uri: String): Boolean {
    val config = android.util.AtomicFile(java.io.File(context.noBackupFilesDir, "whatsapp-poc-folders.properties"))
    return try { config.openRead().use { input -> java.util.Properties().apply { load(input) }.values.any { runCatching { com.dmc.stickersfaciles.feature.whatsapp.data.grantTree(it.toString()) == com.dmc.stickersfaciles.feature.whatsapp.data.grantTree(uri) }.getOrDefault(false) } } }
    catch (_: java.io.FileNotFoundException) { false }
}

@Composable
fun WhatsAppLabEntry() {
    val context = LocalContext.current
    OutlinedButton(onClick = { context.startActivity(Intent(context, WhatsAppLabActivity::class.java)) }) {
        Text(stringResource(R.string.lab_title))
    }
}
