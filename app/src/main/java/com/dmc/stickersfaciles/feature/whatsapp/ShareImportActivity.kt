package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.MainActivity
import com.dmc.stickersfaciles.StickersFacilesApplication
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import com.dmc.stickersfaciles.ui.theme.StickersFacilesTheme

/** Exported file intake only. No external intent is forwarded or launched. */
class ShareImportActivity : ComponentActivity() {
    private val vm: SharedImportViewModel by viewModels {
        viewModelFactory { initializer { (application as StickersFacilesApplication).let { SharedImportViewModel(SharedImports(it, it.libraryRepository, it.editorRepository,it.sessionCache.directory("shared"))) } } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        receive(intent)
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val repository = (application as StickersFacilesApplication).libraryRepository
            val conflicts by repository.trashConflicts.collectAsStateWithLifecycle(initialValue = emptySet())
            val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri != null) vm.edit(uri.toString()) }
            LaunchedEffect(state.draft) {
                state.draft?.let {
                    (application as StickersFacilesApplication).sharedDraft.value = it
                    startActivity(Intent(this@ShareImportActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    finish()
                }
            }
            val preferences by (application as StickersFacilesApplication).preferencesRepository.preferences
                .collectAsStateWithLifecycle(com.dmc.stickersfaciles.core.settings.AppPreferences())
            val darkTheme = preferences.theme.isDark(androidx.compose.foundation.isSystemInDarkTheme())
            SideEffect {
                val style = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                window.isNavigationBarContrastEnforced = false
            }
            StickersFacilesTheme(darkTheme = darkTheme, dynamicColor = preferences.dynamicColors) {
            if(conflicts.isNotEmpty()) AlertDialog(
                onDismissRequest = repository::dismissTrashConflict,
                title = { Text(stringResource(R.string.trash_title)) },
                text = { Text(stringResource(R.string.trash_import_conflict)) },
                confirmButton = { TextButton(onClick = {
                    repository.dismissTrashConflict()
                    startActivity(Intent(this@ShareImportActivity,MainActivity::class.java)
                        .setAction(com.dmc.stickersfaciles.feature.trash.REVIEW_TRASH_ACTION)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    finish()
                }) { Text(stringResource(R.string.trash_review)) } },
                dismissButton = { TextButton(onClick = repository::dismissTrashConflict) { Text(stringResource(R.string.cancel)) } })
                Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                    LazyColumn(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(stringResource(R.string.share_title), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(R.string.share_count, state.files.size.takeIf { it > 0 } ?: state.total))
                            Text(stringResource(R.string.share_review_notice))
                            Text(stringResource(R.string.share_limit), style = MaterialTheme.typography.bodySmall)
                            if(state.busy) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(state.total > 0) Text(stringResource(R.string.sync_import_progress, state.done, state.total, state.summary?.imported ?: 0,
                                    state.summary?.duplicates ?: 0, state.summary?.failures ?: 0))
                                else Text(stringResource(R.string.sync_busy))
                            }
                            if(state.incoming) TextButton(enabled = !state.busy, onClick = vm::reviewIncoming) { Text(stringResource(R.string.share_review_incoming)) }
                            if(state.failed) Text(stringResource(R.string.share_failed), color = MaterialTheme.colorScheme.error)
                        }
                        items(state.files, key = { "${it.hash}:${it.index}" }) { file ->
                            Card(Modifier.fillMaxWidth()) {
                                val fileLabel = stringResource(R.string.share_item, file.index + 1)
                                Row(Modifier.padding(8.dp)) {
                                    Checkbox(modifier = Modifier.semantics { contentDescription = fileLabel }, checked = file.index in state.selected, onCheckedChange = { vm.select(file.index) }, enabled = !state.busy && file.kind != SharedKind.INVALID)
                                    Column {
                                        Text(stringResource(R.string.share_item, file.index + 1))
                                        var bitmap by remember(file.index) { mutableStateOf<android.graphics.Bitmap?>(null) }
                                        LaunchedEffect(file.index) { bitmap = vm.preview(file) }
                                        bitmap?.let { Image(it.asImageBitmap(), stringResource(R.string.share_item, file.index + 1), Modifier.size(112.dp)) }
                                        Text(stringResource(when(file.kind) {
                                            SharedKind.IMAGE -> if(file.animated) R.string.filter_animated else R.string.filter_static
                                            SharedKind.VIDEO -> R.string.share_video
                                            SharedKind.AUDIO -> R.string.share_audio
                                            SharedKind.INVALID -> R.string.share_invalid
                                        }))
                                    }
                                }
                            }
                        }
                        item {
                            val selected = state.files.filter { it.index in state.selected }
                            val pair = sharedPair(selected.map { it.kind })
                            Button(enabled = !state.busy && selected.isNotEmpty() && selected.all { it.kind == SharedKind.IMAGE }, onClick = vm::save) {
                                Text(stringResource(R.string.share_import))
                            }
                            if(pair || selected.size == 1 && selected.single().kind != SharedKind.INVALID)
                                OutlinedButton(enabled = !state.busy, onClick = {
                                    if(selected.size == 1 && selected.single().kind == SharedKind.AUDIO) image.launch(arrayOf("image/*", "video/mp4")) else vm.edit()
                                }) { Text(stringResource(if(pair) R.string.share_pair else if(selected.singleOrNull()?.kind == SharedKind.AUDIO) R.string.share_choose_visual else R.string.share_edit)) }
                            state.summary?.let { Text(stringResource(R.string.share_done, it.imported, it.duplicates, it.failures)) }
                            Text(stringResource(R.string.share_missing_sound), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { vm.cancel(); finish() }) { Text(stringResource(R.string.cancel)) }
                        }
                    }
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Keep an existing review intact; a fresh standard activity handles another share.
        vm.offer(sharedFiles(this, intent))
    }
    private fun receive(intent: Intent) {
        val files = sharedFiles(this, intent)
        SourceDiagnostics.detail(this, AccessStrategy.SHARED, count = files.size)
        vm.receive(files)
    }
}
