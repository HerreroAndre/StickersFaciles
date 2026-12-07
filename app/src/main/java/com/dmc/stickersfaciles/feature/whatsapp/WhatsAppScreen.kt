package com.dmc.stickersfaciles.feature.whatsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.ScreenContent

@Composable
fun WhatsAppScreen(padding: PaddingValues) {
    ScreenContent(padding) {
        WhatsAppLabEntry()
        Text(stringResource(R.string.no_linked_folders), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.whatsapp_intro))
        InfoCard(stringResource(R.string.manual_import_title), stringResource(R.string.manual_import_description),
            stringResource(R.string.select_files_pending))
        InfoCard(stringResource(R.string.whatsapp_consumer), stringResource(R.string.client_folder_pending),
            stringResource(R.string.link_folder_pending))
        InfoCard(stringResource(R.string.whatsapp_business), stringResource(R.string.client_folder_pending),
            stringResource(R.string.link_folder_pending))
        InfoCard(stringResource(R.string.automatic_import_title), stringResource(R.string.automatic_import_description))
        Text(stringResource(R.string.automatic_import_pending), style = MaterialTheme.typography.labelLarge)
        InfoCard(stringResource(R.string.exported_packs_title), stringResource(R.string.exported_packs_description))
    }
}

@Composable
private fun InfoCard(title: String, description: String, action: String? = null) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.large),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(description)
            if (action != null) {
                OutlinedButton(onClick = {}, enabled = false) { Text(action) }
            }
        }
    }
}
