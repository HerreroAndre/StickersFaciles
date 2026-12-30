package com.dmc.stickersfaciles.feature.whatsapp.export

import android.app.Activity
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ExportLauncher(vm: ExportViewModel?) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val validationError=runCatching { r.data?.getStringExtra("validation_error") }.getOrNull()
        vm?.returned(r.resultCode == Activity.RESULT_CANCELED, validationError!=null,
            validationError=validationError,returnCode=r.resultCode)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        if (vm != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.launches.collect { launch ->
                try { launcher.launch(launch.intent);vm.intentLaunched(launch.client) } catch (_: Exception) { vm.returned(false, false, true) }
            }
        }
    }
}

@Composable
fun ExportScreen(padding: PaddingValues, libraryVm: LibraryViewModel?, vm: ExportViewModel?, initial: List<String>, initialName: String, sourcePack: String?, onAddTo: (String, List<String>) -> Unit = { _, _ -> }, onEdit: (String)->Unit = {}) {
    val library = libraryVm?.state?.collectAsStateWithLifecycle()?.value?.library ?: Library()
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: ExportUiState()
    if(state.busy) com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(state.progress.media,
        detail=state.progress.position?.let { stringResource(R.string.processing_item,it) }) { vm?.cancel() }
    var selection by rememberSaveable(sourcePack, initial) { mutableStateOf(initial) }
    var step by rememberSaveable { mutableIntStateOf(1) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    val initialPublisher = stringResource(R.string.app_name)
    var publisher by rememberSaveable { mutableStateOf(initialPublisher) }
    var icons by rememberSaveable { mutableStateOf(listOf<String>()) }
    var emojiEntries by rememberSaveable { mutableStateOf(listOf<String>()) }
    var exclusionsConfirmed by rememberSaveable { mutableStateOf(false) }
    var confirmWithoutSound by rememberSaveable { mutableStateOf(false) }
    var lastMode by rememberSaveable { mutableStateOf(SoundExportMode.INCLUDE.name) }
    val withoutSoundName = stringResource(R.string.sound_copy_name, name).take(128)
    val candidates = ExportProfile.candidates(library, sourcePack)
    val ordered = selection.mapNotNull { id -> candidates.firstOrNull { it.id == id } }
    var chosenType by rememberSaveable { mutableStateOf<String?>(null) }
    val kind=chosenType ?: ordered.firstOrNull { it.type!=StickerType.SOUND }?.type?.name ?: "STATIC"
    val compatible = ordered.filter { ExportProfile.member(kind,it) }
    val excluded = ordered.filter { it !in compatible }
    val parts = if (compatible.size >= ExportProfile.MIN_MEMBERS) ExportProfile.split(compatible) else emptyList()
    fun emoji(id: String) = emojiEntries.firstOrNull { it.startsWith("$id|") }?.substringAfter('|') ?: "😀"
    LaunchedEffect(state.prepared) { if (state.prepared.isNotEmpty()) step = 4 }
    fun prepare(mode: SoundExportMode) {
        lastMode=mode.name
        step = 3
        vm?.prepare(ExportRequest(compatible, if (mode == SoundExportMode.INCLUDE) name else withoutSoundName,
            publisher, compatible.associate { it.id to emoji(it.id) }, icons, sourcePack, mode))
    }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if(compatible.any { it.hasSound }) item { Text(stringResource(R.string.sound_export_pending)) }
        item { Text(stringResource(R.string.export_step, step), style = MaterialTheme.typography.titleLarge) }
        item {
            if (state.issue != null) {
                Text(exportIssueMessage(state.issue, state.failedPosition ?: 0), color = MaterialTheme.colorScheme.error)
                TextButton(enabled = !state.busy, onClick = { if(step==3) prepare(SoundExportMode.valueOf(lastMode)) else vm?.retryCatalog() }) { Text(stringResource(R.string.retry)) }
                compatible.getOrNull((state.failedPosition ?: 0)-1)?.let { failed ->
                    TextButton(enabled=!state.busy,onClick={onEdit(failed.id)}) { Text(stringResource(R.string.export_edit_selection)) }
                }
            }
            if (state.cancelled) Text(stringResource(R.string.export_cancelled))
            if (state.busy) {
                Text(stringResource(R.string.export_progress, state.progress.completed, state.progress.total))
                if (state.progress.total > 0) LinearProgressIndicator(progress = { state.progress.completed.toFloat()/state.progress.total }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { vm?.cancel() }) { Text(stringResource(R.string.cancel)) }
            }
        }
        if (step == 1) {
            item {
                Text(stringResource(R.string.anim_export_selected, ordered.size, compatible.size, excluded.size))
                Row {
                    listOf("STATIC","ANIMATED").forEach { type -> FilterChip(kind==type,{chosenType=type;exclusionsConfirmed=false},label={Text(stringResource(if(type=="ANIMATED") R.string.filter_animated else R.string.filter_static))}) }
                }
                if(ordered.any { it.type==StickerType.STATIC } && ordered.any { it.type==StickerType.ANIMATED }) Text(stringResource(R.string.anim_export_mixed))
                Text(stringResource(if(sourcePack == null) R.string.export_selection_help else R.string.export_pack_selection_help))
                if(sourcePack != null && candidates.isEmpty()) Text(stringResource(R.string.export_pack_empty))
                if (excluded.isNotEmpty()) {
                    Text(excluded.joinToString { it.name })
                    Row { Checkbox(exclusionsConfirmed, { exclusionsConfirmed = it }); Text(stringResource(R.string.anim_export_exclusion)) }
                }
                if (compatible.size < ExportProfile.MIN_MEMBERS) Text(stringResource(R.string.anim_export_minimum))
                if (compatible.size in 1..2) Text(stringResource(R.string.export_small_pack_notice))
                Text(stringResource(R.string.manage_add_existing))
                state.bundles.filter { it.pack.kind==kind }.forEach { b ->
                    val base = b.current?.stickers ?: b.stickers
                    val additions = compatible.filter { s -> base.none { it.sourceStickerId == s.id || (it.sourceHash == s.asset.hash && it.sound?.sourceHash == s.audio?.hash) } }
                    TextButton(enabled = compatible.isNotEmpty() && !state.busy, onClick = { onAddTo(b.pack.id, compatible.map { it.id }) }) {
                        Text(stringResource(R.string.manage_destination, b.name, base.size, maxOf(0, 30-base.size)))
                    }
                    if (base.size + additions.size > 30) Text(stringResource(R.string.manage_overflow))
                }
                Button(enabled = compatible.size >= ExportProfile.MIN_MEMBERS && (excluded.isEmpty() || exclusionsConfirmed) && !state.busy, onClick = { step = 2 }) { Text(stringResource(R.string.export_configure)) }
            }
            items(candidates, key = { it.id }) { s ->
                Row {
                    Checkbox(s.id in selection, { checked ->
                        selection = if (checked) selection + s.id else selection - s.id
                        exclusionsConfirmed = false
                    }, enabled = !state.busy)
                    MediaPreview(s, libraryVm?.repository?.file(s.asset.path), false, Modifier.size(56.dp))
                    Column(Modifier.weight(1f)) { Text(s.name); Text(stringResource(typeLabel(s.type)))
                        if(s.type==StickerType.ANIMATED || s.hasSound) TextButton(enabled=!state.busy,onClick={onEdit(s.id)}) { Text(stringResource(R.string.edit_edit)) }
                    }
                }
            }
        } else if (step == 2 || step == 3) {
            item {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.export_name)) }, enabled = !state.busy, singleLine = true)
                OutlinedTextField(publisher, { publisher = it }, label = { Text(stringResource(R.string.export_publisher)) }, enabled = !state.busy, singleLine = true)
                Text(stringResource(R.string.export_split, parts.size))
                Text(stringResource(R.string.export_icon_help))
                Text(stringResource(R.string.export_quality_notice))
                if(kind=="ANIMATED") Text(stringResource(R.string.anim_export_loop))
            }
            parts.forEachIndexed { index, stickers ->
                item { Text(if (parts.size == 1) name else "$name (${index+1}/${parts.size})", style = MaterialTheme.typography.titleMedium) }
                items(stickers, key = { it.id }) { s ->
                    Column {
                        Row {
                            MediaPreview(s, libraryVm?.repository?.file(s.asset.path), false, Modifier.size(72.dp))
                            Text(s.name, Modifier.weight(1f))
                            RadioButton(s.id == (stickers.firstOrNull { it.id in icons } ?: stickers.first()).id, { icons = icons.filterNot { id -> stickers.any { it.id == id } } + s.id }, enabled = !state.busy)
                        }
                        OutlinedTextField(emoji(s.id), { value ->
                            emojiEntries = emojiEntries.filterNot { it.startsWith("${s.id}|") } + "${s.id}|$value"
                        }, label = { Text(stringResource(R.string.export_emojis)) }, isError = !ExportProfile.emojis(ExportProfile.parseEmojis(emoji(s.id))), enabled = !state.busy)
                    }
                }
            }
            item {
                val valid = parts.isNotEmpty() && parts.allIndexed { index, p ->
                    ExportProfile.metadata("sf_check", if (parts.size == 1) name else "$name (${index+1}/${parts.size})", publisher, p.size).isEmpty()
                } && compatible.all { ExportProfile.emojis(ExportProfile.parseEmojis(emoji(it.id))) }
                Button(enabled = valid && !state.busy && vm != null, onClick = {
                    prepare(SoundExportMode.INCLUDE)
                }) { Text(stringResource(R.string.export_prepare)) }
                if (compatible.any { it.hasSound }) TextButton(enabled = valid && !state.busy && vm != null,
                    onClick = { confirmWithoutSound = true }) { Text(stringResource(R.string.sound_export_copy)) }
                TextButton(enabled = !state.busy, onClick = { step = 1 }) { Text(stringResource(R.string.navigate_back)) }
            }
        } else {
            item {
                Text(stringResource(R.string.export_review_notice))
                TextButton(enabled = !state.busy, onClick = { vm?.clear(); step = 2 }) { Text(stringResource(R.string.export_prepare_another)) }
            }
            items(state.bundles.filter { it.pack.id in state.prepared }, key = { it.pack.id }) { b ->
                ExportCard(b, vm, state.busy, initiallyExpanded = true)
            }
        }
    }
    if (confirmWithoutSound) AlertDialog(onDismissRequest = { confirmWithoutSound = false },
        title = { Text(stringResource(R.string.sound_export_copy)) },
        text = { Text(stringResource(R.string.sound_export_copy_notice)) },
        confirmButton = { TextButton(onClick = { confirmWithoutSound = false; prepare(SoundExportMode.WITHOUT_SOUND_CONFIRMED) }) { Text(stringResource(R.string.export_prepare)) } },
        dismissButton = { TextButton(onClick = { confirmWithoutSound = false }) { Text(stringResource(R.string.cancel)) } })
}
private inline fun <T> List<T>.allIndexed(predicate: (Int, T) -> Boolean) = withIndex().all { predicate(it.index, it.value) }

@Composable
fun OwnExports(vm: ExportViewModel?, onOpen: () -> Unit, onManage: () -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: ExportUiState()
    Text(stringResource(R.string.export_own), style = MaterialTheme.typography.titleLarge)
    TextButton(onClick = onManage, enabled = vm != null) { Text(stringResource(R.string.manage_title)) }
    TextButton(onClick = onOpen, enabled = vm != null) { Text(stringResource(R.string.export_new)) }
    if (state.issue != null) Text(exportIssueMessage(state.issue, state.failedPosition ?: 0), color = MaterialTheme.colorScheme.error)
    val used = state.bundles.count { it.pack.publishedSnapshot != null && it.pack.retiredAt == null }
    Text(stringResource(R.string.manage_slots, used, ExportProfile.MAX_PUBLISHED - used))
}
@Composable
fun ExportCard(b: ExportBundle, vm: ExportViewModel?, busy: Boolean, initiallyExpanded: Boolean = false) {
    var expanded by rememberSaveable(b.pack.id) { mutableStateOf(initiallyExpanded) }
    var confirm by rememberSaveable(b.pack.id) { mutableStateOf<String?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(b.name, style = MaterialTheme.typography.titleMedium)
            if(b.hasSound) Text(stringResource(R.string.sound_export_pending))
            Text(stringResource(if(b.animated) R.string.filter_animated else R.string.filter_static))
            Text(stringResource(R.string.export_card, b.stickers.size, b.publisher))
            Text(stringResource(when(b.snapshot.state) { "PUBLISHED" -> R.string.export_published; "BROKEN" -> R.string.export_broken; else -> R.string.export_prepared }))
            Row {
                ExportImage(vm?.repository?.files?.resource(b.snapshot, b.snapshot.icon), Modifier.size(64.dp))
                b.stickers.take(3).forEach { ExportImage(vm?.repository?.files?.resource(b.snapshot, it.filename), Modifier.size(64.dp)) }
            }
            if (b.stickers.any { it.quality >= 0 }) Text(stringResource(R.string.export_lossy, b.stickers.filter { it.quality >= 0 }.minOf { it.quality }))
            Text(stringResource(R.string.export_quality_notice))
            TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.export_view_content)) }
            if (expanded) b.stickers.forEachIndexed { i, s ->
                Row {
                    ExportImage(vm?.repository?.files?.resource(b.snapshot, s.filename), Modifier.size(48.dp))
                    Text(stringResource(R.string.export_item, i+1, s.emojis, s.bytes), Modifier.weight(1f))
                }
            }
            if (b.hasSound) SoundlessExportCopy(b, vm, busy)
            ExportClient.entries.forEach { client ->
                val observation = b.observations.firstOrNull { it.client == client.name }
                val label = stringResource(if (client == ExportClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business)
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(stateLabel(observation?.knownState)))
                observation?.let {
                    Text(stringResource(resultLabel(it.result)))
                    Text(stringResource(R.string.export_client_version, it.clientVersion ?: stringResource(R.string.export_version_unknown)))
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.observed)))
                }
                if (b.hasSound) SoundClientNotice(vm, client)
                val available = vm?.available(client) == true
                TextButton(enabled = !busy && SoundExportAvailability.canPublish(b.hasSound) && b.snapshot.state != "BROKEN" && available, onClick = { ExportDiagnostics.record(ExportDiagnostic(ExportStage.ADD_CONFIRMATION,animated=b.animated,sound=b.hasSound,selected=b.stickers.size,client=client));confirm = client.name }) { Text(stringResource(R.string.export_to_client, label)) }
                if (!available) Text(stringResource(R.string.export_unavailable))
                TextButton(enabled = !busy && b.snapshot.state == "PUBLISHED", onClick = { vm?.refresh(b.pack.id, client) }) { Text(stringResource(R.string.export_query)) }
            }
        }
    }
    if (confirm != null) AlertDialog(onDismissRequest = { confirm = null }, title = { Text(stringResource(R.string.export_confirm)) },
        text = { Text(stringResource(R.string.export_publish_notice)) }, confirmButton = { TextButton(onClick = {
            val client = ExportClient.valueOf(requireNotNull(confirm)); confirm = null; vm?.send(b.pack.id, client, b.snapshot.id)
        }) { Text(stringResource(R.string.export_confirm)) } }, dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } })
}
@Composable
fun ExportImage(file: File?, modifier: Modifier) {
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file?.absolutePath) {
        value = withContext(Dispatchers.IO) {
            try {
                if (file == null) null else ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val scale = minOf(1.0, 128.0 / maxOf(info.size.width, info.size.height))
                    decoder.setTargetSize(maxOf(1,(info.size.width*scale).toInt()), maxOf(1,(info.size.height*scale).toInt()))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }
    image?.let { Image(it, stringResource(R.string.export_preview), modifier) }
}
@Composable
fun SoundClientNotice(vm: ExportViewModel?, client: ExportClient) {
    if (!SoundExportAvailability.physicalCompatibilityVerified) Text(stringResource(
        if (vm?.soundClientStatus(client) == SoundClientStatus.OLDER_VERSION) R.string.sound_client_old else R.string.sound_client_unverified))
    Text(stringResource(R.string.sound_client_version, vm?.clientVersion(client) ?: stringResource(R.string.export_version_unknown)))
    if (client == ExportClient.BUSINESS) Text(stringResource(R.string.sound_client_business))
}

@Composable
fun SoundlessExportCopy(b: ExportBundle, vm: ExportViewModel?, busy: Boolean) {
    var confirm by rememberSaveable(b.snapshot.id) { mutableStateOf(false) }
    val name = stringResource(R.string.sound_copy_name, b.name).take(128)
    TextButton(enabled = !busy && vm != null, onClick = { confirm = true }) { Text(stringResource(R.string.sound_export_copy)) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.sound_export_copy)) }, text = { Text(stringResource(R.string.sound_export_copy_notice)) },
        confirmButton = { TextButton(onClick = { confirm = false; vm?.prepareWithoutSound(b.pack.id, b.snapshot.id, name) }) { Text(stringResource(R.string.export_prepare)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } })
}

fun stateLabel(value: String?) = when(value) { "ADDED" -> R.string.export_added; "NOT_ADDED" -> R.string.export_not_added; "UNAVAILABLE" -> R.string.export_unavailable; else -> R.string.export_unknown }
fun resultLabel(value: String) = when(value) {
    "PENDING" -> R.string.export_pending; "REJECTED" -> R.string.export_rejected; "CANCELLED" -> R.string.export_cancelled_external
    "LAUNCH_ERROR" -> R.string.export_launch_error; "INTENT_UNAVAILABLE" -> R.string.export_intent_unavailable; "ALREADY_ADDED" -> R.string.export_added
    "QUERIED" -> R.string.export_queried; else -> R.string.export_returned
}
@Composable
fun exportIssueMessage(issue:ExportIssue,position:Int):String = if(issue==ExportIssue.DURATION)
    stringResource(R.string.anim_export_duration,position,com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.WHATSAPP_MAX_DURATION_MS/1000)
    else stringResource(issueLabel(issue),position)

fun issueLabel(value: ExportIssue) = when(value) {
    ExportIssue.ICON -> R.string.export_error_icon
    ExportIssue.CLIENT_REJECTED -> R.string.export_rejected
    ExportIssue.CLIENT_UNAVAILABLE -> R.string.export_unavailable
    ExportIssue.CLIENT_INTENT -> R.string.export_intent_unavailable
    ExportIssue.FORMAT -> R.string.export_error_format
    ExportIssue.DIMENSIONS -> R.string.export_error_dimensions
    ExportIssue.TRANSPARENCY -> R.string.export_error_transparency
    ExportIssue.SOUND_PENDING -> R.string.sound_export_error
    ExportIssue.SOUND_DURATION -> R.string.sound_export_duration
    ExportIssue.SOUND_SIZE -> R.string.sound_export_size
    ExportIssue.SOUND_ENCODER -> R.string.sound_export_encoder
    ExportIssue.SOUND_FORMAT -> R.string.sound_export_format
    ExportIssue.DURATION -> R.string.anim_export_duration
    ExportIssue.COUNT -> R.string.export_error_count
    ExportIssue.METADATA, ExportIssue.IDENTIFIER, ExportIssue.FILENAME -> R.string.export_error_metadata
    ExportIssue.EMOJI -> R.string.export_error_emoji
    ExportIssue.TYPE -> R.string.export_error_type
    ExportIssue.COMPRESSION, ExportIssue.SIZE -> R.string.export_error_compression
    ExportIssue.PUBLICATION_LIMIT -> R.string.export_error_limit
    ExportIssue.SPACE, ExportIssue.STORAGE -> R.string.export_error_storage
    ExportIssue.CONFLICT -> R.string.manage_conflict
    ExportIssue.DUPLICATE -> R.string.manage_duplicate
    else -> R.string.export_error_integrity
}
