package com.dmc.stickersfaciles.feature.whatsapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

@Composable
fun CandidatesScreen(padding: PaddingValues, vm: IntegrationViewModel?, images: CandidateImages?, initialSource: String?) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: IntegrationUiState(loading = false)
    var filter by rememberSaveable(initialSource) { mutableStateOf(initialSource) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val visible = state.data.candidates.filter { (filter == null || it.sourceId == filter) && (showAll || it.state == CandidateState.PENDING) }
    val available = visible.filter { it.state == CandidateState.PENDING }.map { it.id }
    val selectedAvailable = selected.intersect(available.toSet())
    LazyVerticalGrid(GridCells.Adaptive(128.dp), Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                IntegrationFeedback(state, vm)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(filter == null, { filter = null; selected = emptyList() }, label = { Text(stringResource(R.string.filter_all)) })
                    state.data.sources.forEach { source -> FilterChip(filter == source.id, { filter = source.id; selected = emptyList() },
                        label = { Text(stringResource(clientLabel(source.client))) }) }
                }
                SyncToggle(stringResource(R.string.sync_show_all_states), showAll, !state.busy) { showAll = it; selected = emptyList() }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !state.busy, onClick = { selected = available }) { Text(stringResource(R.string.sync_select_all)) }
                    TextButton(enabled = !state.busy, onClick = { selected = emptyList() }) { Text(stringResource(R.string.sync_select_none)) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Button(enabled = !state.busy && selectedAvailable.isNotEmpty(), onClick = { vm?.import(selectedAvailable); selected = emptyList() }) { Text(stringResource(R.string.sync_import)) }
                    TextButton(enabled = !state.busy && selectedAvailable.isNotEmpty(), onClick = { vm?.ignore(selectedAvailable); selected = emptyList() }) { Text(stringResource(R.string.sync_ignore)) }
                }
                val p = state.progress
                if (p.total > 0) Text(stringResource(R.string.sync_import_progress, p.done, p.total, p.imported, p.duplicates, p.failures))
                if (visible.isEmpty() && !state.loading) Text(stringResource(R.string.sync_empty))
            }
        }
        items(visible, key = { it.id }) { candidate ->
            val isSelected = candidate.id in selectedAvailable
            val toggle = {
                if (!state.busy && candidate.state == CandidateState.PENDING) selected = if (candidate.id in selected) selected - candidate.id else selected + candidate.id
            }
            Card(Modifier.combinedClickable(onClick = toggle, onLongClick = toggle, onLongClickLabel = stringResource(R.string.select_sticker)).semantics { this.selected = isSelected },
                colors = CardDefaults.cardColors(containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                var bitmap by remember(candidate.id, candidate.hash) { mutableStateOf<android.graphics.Bitmap?>(null) }
                LaunchedEffect(candidate.id, candidate.hash) { bitmap = images?.load(candidate) }
                Box(Modifier.fillMaxWidth().height(112.dp)) {
                    bitmap?.let { Image(it.asImageBitmap(), candidate.name, Modifier.fillMaxSize()) }
                }
                Text(candidate.name, Modifier.padding(horizontal = 8.dp), maxLines = 2)
                Text(stringResource(if (candidate.animated) R.string.filter_animated else R.string.filter_static), style = MaterialTheme.typography.labelSmall)
                Text(stringResource(candidateLabel(candidate.state)), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
fun candidateLabel(state: CandidateState): Int = when (state) {
    CandidateState.PENDING -> R.string.sync_state_pending
    CandidateState.IMPORTED -> R.string.sync_state_imported
    CandidateState.DUPLICATE -> R.string.sync_state_duplicate
    CandidateState.IGNORED -> R.string.sync_state_ignored
    CandidateState.UNSUPPORTED -> R.string.sync_state_unsupported
    CandidateState.INACCESSIBLE -> R.string.sync_state_inaccessible
    CandidateState.RETRY -> R.string.sync_state_retry
}
