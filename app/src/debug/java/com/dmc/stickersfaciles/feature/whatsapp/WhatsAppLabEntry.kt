package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Intent
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.whatsapp.lab.WhatsAppLabActivity

@Composable
fun WhatsAppLabEntry() {
    val context = LocalContext.current
    OutlinedButton(onClick = { context.startActivity(Intent(context, WhatsAppLabActivity::class.java)) }) {
        Text(stringResource(R.string.lab_title))
    }
}
