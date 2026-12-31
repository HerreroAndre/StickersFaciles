package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.AppSpacing

@Composable
fun LibraryFilters(filter: LibraryFilter, library: Library, onChange: (LibraryFilter) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.library_filters)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                Text(stringResource(R.string.library_visual_type), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    FilterChip(filter.type == null, { onChange(filter.copy(type = null)) }, label = { Text(stringResource(R.string.filter_all)) })
                    listOf(StickerType.STATIC, StickerType.ANIMATED).forEach { type ->
                        FilterChip(filter.type == type, { onChange(filter.copy(type = type)) }, label = { Text(stringResource(typeLabel(type))) })
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(filter.soundOnly, role = Role.Checkbox,
                    onValueChange = { onChange(filter.copy(soundOnly = it)) }).padding(vertical = AppSpacing.small),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(filter.soundOnly, null)
                    Text(stringResource(R.string.library_audio_only))
                }
                Text(stringResource(R.string.tags), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    FilterChip(filter.tagId == null, { onChange(filter.copy(tagId = null)) }, label = { Text(stringResource(R.string.library_all_tags)) })
                    library.tags.forEach { tag -> FilterChip(filter.tagId == tag.id,
                        { onChange(filter.copy(tagId = if (filter.tagId == tag.id) null else tag.id)) }, label = { Text(tag.name) }) }
                }
                Text(stringResource(R.string.nav_packs), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    FilterChip(filter.packId == null, { onChange(filter.copy(packId = null)) }, label = { Text(stringResource(R.string.library_all_packs)) })
                    library.packs.forEach { pack -> FilterChip(filter.packId == pack.id,
                        { onChange(filter.copy(packId = if (filter.packId == pack.id) null else pack.id)) }, label = { Text(pack.name) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = { TextButton(onClick = { onChange(LibraryFilter()) }) { Text(stringResource(R.string.library_clear_filters)) } })
}
