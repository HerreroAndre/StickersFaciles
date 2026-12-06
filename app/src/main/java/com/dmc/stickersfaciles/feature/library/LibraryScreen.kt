package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.EmptyState
import com.dmc.stickersfaciles.core.ui.ScreenContent

@Composable
fun LibraryScreen(
    padding: PaddingValues,
    onCreate: () -> Unit,
    onImport: () -> Unit,
) {
    var selectedFilter by rememberSaveable { mutableStateOf(R.string.filter_all) }
    ScreenContent(padding) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            listOf(R.string.filter_all, R.string.filter_static, R.string.filter_animated, R.string.filter_sound).forEach { label ->
                FilterChip(
                    selected = selectedFilter == label,
                    onClick = { selectedFilter = label },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
        ) {
            OutlinedButton(onClick = {}, enabled = false) {
                Icon(AppIcons.Search, contentDescription = null)
                Text(stringResource(R.string.search_pending), Modifier.padding(start = AppSpacing.small))
            }
            OutlinedButton(onClick = {}, enabled = false) {
                Icon(AppIcons.Favorite, contentDescription = null)
                Text(stringResource(R.string.favorites_pending), Modifier.padding(start = AppSpacing.small))
            }
        }
        EmptyState(
            icon = AppIcons.Library,
            title = stringResource(if (selectedFilter == R.string.filter_all) R.string.library_empty_title else R.string.library_filter_empty),
            description = stringResource(if (selectedFilter == R.string.filter_all) R.string.library_empty_description else R.string.library_filter_description),
        ) {
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.create_sticker))
            }
            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.go_to_import))
            }
        }
        Text(stringResource(R.string.phase1_notice), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
