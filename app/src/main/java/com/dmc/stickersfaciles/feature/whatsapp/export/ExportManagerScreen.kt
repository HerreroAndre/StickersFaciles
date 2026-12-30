package com.dmc.stickersfaciles.feature.whatsapp.export

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import com.dmc.stickersfaciles.feature.library.MediaPreview
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import kotlinx.coroutines.flow.first

private fun ExportBundle.damaged() = history.any { it.snapshot.integrity == "BROKEN" } || (pack.publishedSnapshot != null && current == null)
private fun ExportBundle.prepared() = history.any { it.snapshot.publishedAt == null && it.snapshot.state == "PREPARED" }
private fun ExportBundle.active() = pack.publishedSnapshot != null && pack.retiredAt == null

@Composable
fun ExportManagerScreen(padding: PaddingValues, vm: ExportViewModel?, libraryVm: LibraryViewModel?,
    initialPack: String? = null, incomingIds: List<String> = emptyList(), onLocal: (String) -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: ExportUiState()
    val library = libraryVm?.state?.collectAsStateWithLifecycle()?.value?.library ?: Library()
    if(state.busy) com.dmc.stickersfaciles.core.ui.MediaProcessingDialog(state.progress.media,
        detail=state.progress.position?.let { stringResource(R.string.processing_item,it) }) { vm?.cancel() }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable(initialPack) { mutableStateOf(initialPack) }
    LaunchedEffect(state.preparedCopy, state.bundles) {
        state.preparedCopy?.takeIf { id -> state.bundles.any { it.pack.id == id } }?.let { selected = it; vm?.acknowledgeCopy() }
    }
    LaunchedEffect(library, state.bundles.map { it.snapshot.id }) { if (selected == null) vm?.compareAll() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(selected, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm?.state?.first { !it.busy }
            selected?.let { vm?.review(it) }
        }
    }
    BackHandler(selected != null) { selected = null }
    val bundle = state.bundles.firstOrNull { it.pack.id == selected }
    if (bundle != null) {
        ExportDetail(padding, bundle, library, libraryVm, vm, state, incomingIds, { selected = null }, onLocal)
        return
    }
    val used = state.bundles.count { it.active() }
    val changes: (ExportBundle) -> Boolean = { b -> state.differences[b.pack.id]?.pending == true ||
        (b.pack.publishedSnapshot != null && b.snapshot.id != b.pack.publishedSnapshot) }
    val visible = state.bundles.filter { b ->
        (b.name.contains(query, true) || b.pack.name.contains(query, true)) && when (filter) {
            1 -> b.prepared(); 2 -> b.active(); 3 -> changes(b); 4 -> b.pack.retiredAt != null; 5 -> b.damaged(); else -> true
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.manage_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.manage_slots, used, ExportProfile.MAX_PUBLISHED-used))
            Text(stringResource(R.string.manage_summary, state.bundles.count { it.prepared() }, used,
                state.bundles.count { changes(it) }, state.bundles.count { it.pack.retiredAt != null }, state.bundles.count { it.damaged() }))
            OutlinedTextField(query,{query=it},label={Text(stringResource(R.string.manage_search))},modifier=Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf(R.string.manage_all,R.string.manage_prepared,R.string.manage_published,R.string.manage_changes,R.string.manage_retired,R.string.manage_broken).forEachIndexed { i,label ->
                    FilterChip(filter==i,{filter=i},label={Text(stringResource(label))})
                }
            }
            TextButton(enabled=!state.busy,onClick={vm?.compareAll()}) { Text(stringResource(R.string.manage_compare)) }
            ExportFeedback(state,vm)
        }
        items(visible,key={it.pack.id}) { b ->
            Card(onClick={selected=b.pack.id},modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        ExportImage(vm?.repository?.files?.resource(b.snapshot,b.snapshot.icon),Modifier.size(64.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(if(b.animated) R.string.filter_animated else R.string.filter_static))
                Text(b.name,style=MaterialTheme.typography.titleMedium)
                            if(b.hasSound) Text(stringResource(R.string.sound_badge))
                            Text(stringResource(R.string.manage_version,b.snapshot.version,b.stickers.size))
                            Text(stringResource(if (b.pack.retiredAt!=null) R.string.manage_retired else if(b.active()) R.string.manage_published else R.string.manage_prepared))
                            if(changes(b)) Text(stringResource(R.string.manage_changes))
                            if(b.damaged()) Text(stringResource(R.string.manage_broken))
                        }
                    }
                    Text(if(b.current==null) stringResource(R.string.manage_no_current) else stringResource(R.string.manage_current,requireNotNull(b.current).snapshot.version))
                    Text(stringResource(R.string.manage_updated,date(b.pack.modified.takeIf { it>0 } ?: b.pack.created)))
                    ExportClient.entries.forEach { client ->
                        Text(stringResource(if(client==ExportClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business))
                        Text(stringResource(stateLabel(b.observations.firstOrNull { it.client==client.name }?.knownState)))
                    }
                }
            }
        }
    }
}
@Composable
private fun ExportFeedback(state: ExportUiState, vm: ExportViewModel?) {
    if(state.busy) {
        if(state.progress.total>0) {
            Text(stringResource(R.string.export_progress,state.progress.completed,state.progress.total))
            LinearProgressIndicator(progress={state.progress.completed.toFloat()/state.progress.total},modifier=Modifier.fillMaxWidth())
        } else LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick={vm?.cancel()}) { Text(stringResource(R.string.cancel)) }
    }
    if(state.issue!=null) {
        Text(exportIssueMessage(state.issue,state.failedPosition?:0),color=MaterialTheme.colorScheme.error)
        TextButton(enabled=!state.busy,onClick={vm?.retryCatalog()}) { Text(stringResource(R.string.retry)) }
    }
    if(state.cancelled) Text(stringResource(R.string.manage_cancelled))
}
private fun token(snapshot: String, position: Int) = "S|$snapshot|$position"
private fun editItem(value: String, emojis: String): ExportEditItem {
    val parts=value.split('|')
    return if(parts[0]=="L") ExportEditItem(libraryId=parts[1],emojis=emojis)
        else ExportEditItem(snapshotId=parts[1],position=parts[2].toInt(),emojis=emojis)
}
private fun date(time: Long): String = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))

@Composable
private fun ExportDetail(padding: PaddingValues,b: ExportBundle,library: Library,libraryVm: LibraryViewModel?,vm: ExportViewModel?,
    state: ExportUiState,incoming: List<String>,onBack:()->Unit,onLocal:(String)->Unit) {
    var viewing by rememberSaveable(b.pack.id) { mutableStateOf(b.pack.publishedSnapshot ?: b.snapshot.id) }
    var editing by rememberSaveable(b.pack.id) { mutableStateOf(false) }
    var consumed by rememberSaveable(b.pack.id) { mutableStateOf(false) }
    var entries by rememberSaveable(b.pack.id) { mutableStateOf(emptyList<String>()) }
    var emojiEntries by rememberSaveable(b.pack.id) { mutableStateOf(emptyList<String>()) }
    var name by rememberSaveable(b.pack.id) { mutableStateOf(b.name) }
    var publisher by rememberSaveable(b.pack.id) { mutableStateOf(b.publisher) }
    var iconToken by rememberSaveable(b.pack.id) { mutableStateOf<String?>(null) }
    var baseId by rememberSaveable(b.pack.id) { mutableStateOf(b.snapshot.id) }
    var expected by rememberSaveable(b.pack.id) { mutableStateOf(b.snapshot.id) }
    var adopting by rememberSaveable(b.pack.id) { mutableStateOf(false) }
    var dialog by rememberSaveable(b.pack.id) { mutableStateOf<String?>(null) }
    var skipped by rememberSaveable(b.pack.id) { mutableIntStateOf(0) }
    val viewed=b.history.firstOrNull { it.snapshot.id==viewing } ?: ExportVersion(b.snapshot,b.stickers)
    val effectiveName=viewed.snapshot.name.ifEmpty { b.pack.name }
    val effectivePublisher=viewed.snapshot.publisher.ifEmpty { b.pack.publisher }
    var submitted by rememberSaveable(b.pack.id) { mutableStateOf(false) }
    LaunchedEffect(b.snapshot.id,state.busy) {
        if(submitted && !state.busy && b.snapshot.id!=expected) { editing=false; viewing=b.snapshot.id; submitted=false }
    }
    fun emoji(value:String)=emojiEntries.firstOrNull { it.startsWith("$value=") }?.substringAfter('=') ?: "😀"
    fun begin(version: ExportVersion, additions: List<String> = emptyList()) {
        expected=b.snapshot.id; baseId=version.snapshot.id
        name=version.snapshot.name.ifEmpty { b.pack.name }; publisher=version.snapshot.publisher.ifEmpty { b.pack.publisher }
        entries=version.stickers.map { token(version.snapshot.id,it.position) }
        emojiEntries=version.stickers.map { token(version.snapshot.id,it.position)+"="+it.emojis }
        val ids=version.stickers.mapNotNull { it.sourceStickerId }.toMutableSet()
        val hashes=version.stickers.mapNotNull { it.baselineHash ?: it.sourceHash }.toMutableSet()
        skipped=0
        additions.forEach { id ->
            val s=library.stickers.firstOrNull { it.id==id }
            if(s!=null && ids.add(id) && hashes.add(s.contentHash)) entries=entries+"L|$id" else skipped++
        }
        iconToken=null; adopting=false; editing=true; submitted=false
    }
    LaunchedEffect(incoming,b.pack.id) {
        if(incoming.isNotEmpty() && !consumed) { consumed=true; begin(ExportVersion(b.snapshot,b.stickers),incoming) }
    }
    val diff=state.differences[b.pack.id]
    val local=library.packs.firstOrNull { it.id==b.pack.sourcePackId }
    val selectedItems=entries.map { value -> editItem(value,emoji(value)) }
    val valid=entries.size in ExportProfile.MIN_MEMBERS..30 && ExportProfile.text(name) && ExportProfile.text(publisher) &&
        selectedItems.all { item -> ExportProfile.emojis(ExportProfile.parseEmojis(item.emojis)) && (item.libraryId == null || library.stickers.any { it.id == item.libraryId && ExportProfile.member(b.pack.kind,it) }) }
    BackHandler(editing) { if(!state.busy) editing=false }
    LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(enabled=!state.busy,onClick=onBack) { Text(stringResource(R.string.navigate_back)) }
            Text(effectiveName,style=MaterialTheme.typography.titleLarge)
            Text(stringResource(if(viewed.snapshot.kind=="ANIMATED") R.string.filter_animated else R.string.filter_static))
            Text(stringResource(R.string.manage_version,viewed.snapshot.version,viewed.stickers.size))
            Text(if(b.current==null) stringResource(R.string.manage_no_current) else stringResource(R.string.manage_current,requireNotNull(b.current).snapshot.version))
            Text(stringResource(R.string.manage_external_notice))
            ExportFeedback(state,vm)
        }
        if(editing) {
            item {
                Text(stringResource(R.string.manage_edit_notice))
                Text(stringResource(R.string.manage_proposal,ExportManagement.nextVersion(b.history.map { it.snapshot.version })))
                Text(stringResource(R.string.manage_edit_count,entries.size))
                if(entries.size>30) Text(stringResource(R.string.manage_overflow),color=MaterialTheme.colorScheme.error)
                if(entries.size<ExportProfile.MIN_MEMBERS) Text(stringResource(R.string.export_insufficient))
                if(entries.size in 1..2) Text(stringResource(R.string.export_small_pack_notice))
                if(skipped>0) Text(stringResource(R.string.manage_duplicates_skipped,skipped))
                OutlinedTextField(name,{name=it},enabled=!state.busy,label={Text(stringResource(R.string.export_name))})
                OutlinedTextField(publisher,{publisher=it},enabled=!state.busy,label={Text(stringResource(R.string.export_publisher))})
                TextButton(enabled=!state.busy,onClick={iconToken=null}) { Text(stringResource(R.string.manage_keep_icon)) }
                val base=b.history.first { it.snapshot.id==baseId }
                val originalTokens=base.stickers.map { token(base.snapshot.id,it.position) }
                Text(stringResource(R.string.manage_change_preview,entries.count { it !in originalTokens },originalTokens.count { it !in entries },
                    stringResource(if(entries.filter { it in originalTokens }!=originalTokens.filter { it in entries }) R.string.manage_yes else R.string.manage_no),
                    stringResource(if(name!=base.snapshot.name || publisher!=base.snapshot.publisher || iconToken!=null || base.stickers.any { emoji(token(base.snapshot.id,it.position))!=it.emojis }) R.string.manage_yes else R.string.manage_no)))
                if(adopting) Text(stringResource(R.string.manage_adopt_notice))
            }
            items(entries,key={it}) { entry ->
                val item=editItem(entry,emoji(entry))
                val original=library.stickers.firstOrNull { it.id==item.libraryId }
                val version=b.history.firstOrNull { it.snapshot.id==item.snapshotId }
                val row=version?.stickers?.firstOrNull { it.position==item.position }
                Column {
                    Row {
                        if(original!=null) MediaPreview(original,libraryVm?.repository?.file(original.asset.path),false,Modifier.size(64.dp))
                        else if(row!=null && version!=null) ExportImage(vm?.repository?.files?.resource(version.snapshot,row.filename),Modifier.size(64.dp))
                        Text(stringResource(R.string.manage_item,entries.indexOf(entry)+1,original?.name ?: row?.accessibility.orEmpty()),Modifier.weight(1f))
                    }
                    if(item.libraryId!=null && original==null) Text(stringResource(R.string.export_error_integrity,entries.indexOf(entry)+1),color=MaterialTheme.colorScheme.error)
                    if(original!=null && !ExportProfile.member(b.pack.kind,original)) Text(stringResource(R.string.export_error_type,entries.indexOf(entry)+1),color=MaterialTheme.colorScheme.error)
                    TextButton(enabled=!state.busy,onClick={iconToken=entry}) { Text(stringResource(R.string.manage_choose_icon)) }
                    OutlinedTextField(emoji(entry),{value->emojiEntries=emojiEntries.filterNot { it.startsWith("$entry=") }+"$entry=$value"},
                        enabled=!state.busy,label={Text(stringResource(R.string.export_emojis))},
                        isError=!ExportProfile.emojis(ExportProfile.parseEmojis(emoji(entry))))
                    Row {
                        val i=entries.indexOf(entry)
                        TextButton(enabled=!state.busy && i>0,onClick={
                            entries=entries.toMutableList().apply { add(i-1,removeAt(i)) }
                        }) { Text(stringResource(R.string.move_up)) }
                        TextButton(enabled=!state.busy && i<entries.lastIndex,onClick={
                            entries=entries.toMutableList().apply { add(i+1,removeAt(i)) }
                        }) { Text(stringResource(R.string.move_down)) }
                        TextButton(enabled=!state.busy,onClick={entries=entries-entry; if(iconToken==entry) iconToken=null}) { Text(stringResource(R.string.manage_remove)) }
                    }
                }
            }
            item { Text(stringResource(R.string.manage_library),style=MaterialTheme.typography.titleMedium) }
            items(library.stickers.filter { ExportProfile.member(b.pack.kind,it) },key={"library-"+it.id}) { s ->
                val represented=selectedItems.any { item ->
                    item.libraryId==s.id || b.history.firstOrNull { it.snapshot.id==item.snapshotId }?.stickers?.firstOrNull { it.position==item.position }?.let { it.sourceStickerId==s.id || (it.baselineHash ?: it.sourceHash)==s.contentHash }==true
                }
                TextButton(enabled=!state.busy && !represented,onClick={entries=entries+"L|${s.id}"}) { Text(s.name) }
            }
            item {
                Button(enabled=valid && !state.busy,onClick={
                    submitted=true
                    vm?.prepareUpdate(b.pack.id,expected,ExportEdit(selectedItems,name,publisher,
                        maxOf(0,entries.indexOf(iconToken)),adopting,if(iconToken==null) baseId else null))
                }) { Text(stringResource(R.string.export_prepare)) }
                TextButton(enabled=!state.busy,onClick={editing=false}) { Text(stringResource(R.string.manage_cancel_edit)) }
                TextButton(enabled=!state.busy,onClick={vm?.review(b.pack.id,true)}) { Text(stringResource(R.string.manage_retire)) }
            }
        } else {
            item {
                Text(effectivePublisher)
                Text(stringResource(R.string.manage_generated,date(viewed.snapshot.generated)))
                viewed.snapshot.publishedAt?.let { Text(stringResource(R.string.manage_published_date,if(it==0L) stringResource(R.string.manage_date_unknown) else date(it))) }
                Text(stringResource(R.string.manage_integrity,stringResource(when(viewed.snapshot.integrity) {
                    "VALID"->R.string.manage_valid; "BROKEN"->R.string.manage_invalid; else->R.string.manage_unchecked
                })))
                ExportImage(vm?.repository?.files?.resource(viewed.snapshot,viewed.snapshot.icon),Modifier.size(96.dp))
                TextButton(enabled=!state.busy,onClick={begin(viewed)}) { Text(stringResource(R.string.manage_edit)) }
                if(viewed.stickers.any { it.sound!=null }) {
                    Text(stringResource(R.string.sound_export_pending))
                    SoundlessExportCopy(ExportBundle(b.pack, viewed.snapshot, viewed.stickers), vm, state.busy)
                }
                TextButton(enabled=!state.busy && SoundExportAvailability.canPublish(viewed.stickers.any { it.sound!=null }),onClick={dialog="publish"}) { Text(stringResource(if(b.pack.retiredAt!=null) R.string.manage_republish else R.string.manage_publish)) }
                TextButton(enabled=!state.busy,onClick={vm?.review(b.pack.id)}) { Text(stringResource(R.string.manage_refresh)) }
                TextButton(enabled=!state.busy,onClick={vm?.revalidate(b.pack.id)}) { Text(stringResource(R.string.manage_revalidate)) }
                TextButton(enabled=!state.busy && viewed.stickers.all { row -> library.stickers.any { it.id == row.sourceStickerId } },onClick={
                    begin(viewed)
                    entries=viewed.stickers.map { "L|"+it.sourceStickerId.orEmpty() }
                    emojiEntries=entries.zip(viewed.stickers).map { (t,s)->"$t=${s.emojis}" }
                    iconToken=entries.firstOrNull()
                }) { Text(stringResource(R.string.manage_rebuild)) }
                Text(stringResource(R.string.manage_repair_notice))
                TextButton(enabled=!state.busy && viewed.snapshot.integrity=="VALID",onClick={dialog="restore"}) { Text(stringResource(R.string.manage_restore)) }
                if(b.pack.retiredAt==null) TextButton(enabled=!state.busy,onClick={vm?.review(b.pack.id,true)}) { Text(stringResource(R.string.manage_retire)) }
            }
            items(viewed.stickers,key={it.filename}) { row ->
                Row {
                    ExportImage(vm?.repository?.files?.resource(viewed.snapshot,row.filename),Modifier.size(64.dp))
                    Text(stringResource(R.string.export_item,row.position+1,row.emojis,row.bytes))
            if(row.sound!=null) Text(stringResource(R.string.sound_badge))
                }
            }
            item {
                if(b.pack.sourcePackId==null) Text(stringResource(R.string.manage_independent))
                else if(local==null) Text(stringResource(R.string.manage_origin_gone))
                else {
                    TextButton(onClick={onLocal(local.id)}) { Text(stringResource(R.string.manage_origin)) }
                    TextButton(enabled=!state.busy,onClick={dialog="adopt"}) { Text(stringResource(R.string.manage_adopt_origin)) }
                }
                diff?.let { d ->
                    if(d.originMissing && b.pack.sourcePackId!=null) Text(stringResource(R.string.manage_origin_gone))
                    Text(stringResource(R.string.manage_origin_diff,d.added.size,d.removed.size,d.content.size,d.renamed.size,d.incompatible.size,d.missing.size))
                    Text(stringResource(R.string.manage_origin_order,stringResource(if(d.reordered || d.originRenamed) R.string.manage_yes else R.string.manage_no)))
                    if(d.outsideSelection>0) Text(stringResource(R.string.manage_origin_subset,d.outsideSelection))
                    if(d.baselineUnknown) Text(stringResource(R.string.manage_origin_unknown))
                }
                Text(stringResource(R.string.manage_history),style=MaterialTheme.typography.titleMedium)
            }
            items(b.history,key={it.snapshot.id}) { v ->
                TextButton(onClick={viewing=v.snapshot.id}) { Text(stringResource(R.string.manage_view_version,v.snapshot.version)) }
                Text(stringResource(R.string.manage_generated,date(v.snapshot.generated)))
                v.snapshot.publishedAt?.let { Text(stringResource(R.string.manage_published_date,if(it==0L) stringResource(R.string.manage_date_unknown) else date(it))) }
                Text(stringResource(if(v.snapshot.integrity=="BROKEN") R.string.manage_broken else if(v.snapshot.publishedAt==null) R.string.manage_prepared else R.string.manage_published))
            }
            item {
                if(viewing!=b.snapshot.id) TextButton(onClick={viewing=b.snapshot.id}) { Text(stringResource(R.string.manage_latest)) }
                ExternalObservations(b,vm,state.busy)
            }
        }
    }
    val retirement=state.retirementReady==b.pack.id
    if(dialog!=null || retirement) {
        val action=if(retirement) "retire" else dialog.orEmpty()
        val message=when(action) { "retire"->R.string.manage_retire_notice; "restore"->R.string.manage_restore_notice; "adopt"->R.string.manage_adopt_notice; else->R.string.manage_publish_notice }
        AlertDialog(onDismissRequest={dialog=null;vm?.cancelRetirement()},title={Text(stringResource(R.string.export_confirm))},
            text={Text(stringResource(message))},confirmButton={TextButton(onClick={
                when(action) {
                    "retire"->vm?.retire(b.pack.id)
                    "restore"->{ expected=b.snapshot.id; submitted=true; vm?.restore(b.pack.id,viewed.snapshot.id) }
                    "publish"->vm?.publish(b.pack.id,viewed.snapshot.id)
                    "adopt"-> {
                        begin(viewed); adopting=true
                        entries=library.memberships.filter { it.packId==b.pack.sourcePackId }.sortedBy { it.position }.map { "L|"+it.stickerId }
                        iconToken=entries.firstOrNull()
                    }
                }
                dialog=null
            }) { Text(stringResource(R.string.save)) }},dismissButton={TextButton(onClick={dialog=null;vm?.cancelRetirement()}) { Text(stringResource(R.string.cancel)) }})
    }
}
@Composable
private fun ExternalObservations(b:ExportBundle,vm:ExportViewModel?,busy:Boolean) {
    var requested by rememberSaveable(b.pack.id) { mutableStateOf<String?>(null) }
    ExportClient.entries.forEach { client ->
        val o=b.observations.firstOrNull { it.client==client.name }
        Text(stringResource(if(client==ExportClient.CONSUMER) R.string.whatsapp_consumer else R.string.whatsapp_business),style=MaterialTheme.typography.titleMedium)
        Text(stringResource(stateLabel(o?.knownState)))
        if(o!=null) {
            Text(stringResource(resultLabel(o.result)))
            Text(stringResource(R.string.manage_attempt_version,o.attemptedVersion?.toString()?:stringResource(R.string.export_version_unknown)))
            o.lastAttempt?.let { Text(stringResource(R.string.manage_attempt_date,date(it))) }
            Text(stringResource(R.string.manage_observed_date,date(o.observed)))
            Text(stringResource(R.string.export_client_version,o.clientVersion?:stringResource(R.string.export_version_unknown)))
        }
        if (b.current?.stickers?.any { it.sound != null } ?: b.hasSound) SoundClientNotice(vm, client)
        if(ExportManagement.stale(o?.observed,System.currentTimeMillis())) Text(stringResource(R.string.manage_old_observation))
        TextButton(enabled=!busy,onClick={vm?.refresh(b.pack.id,client)}) { Text(stringResource(R.string.export_query)) }
        TextButton(enabled=!busy && SoundExportAvailability.canPublish(b.current?.stickers?.any { it.sound!=null } ?: b.hasSound) && b.pack.publishedSnapshot!=null && b.pack.retiredAt==null && vm?.available(client)==true,onClick={ExportDiagnostics.record(ExportDiagnostic(ExportStage.ADD_CONFIRMATION,animated=b.animated,sound=b.hasSound,selected=b.stickers.size,client=client));requested=client.name}) { Text(stringResource(R.string.manage_retry)) }
        if(vm?.available(client)!=true) Text(stringResource(R.string.export_unavailable))
    }
    if(requested!=null) AlertDialog(onDismissRequest={requested=null},title={Text(stringResource(R.string.manage_retry))},
        text={Text(stringResource(R.string.manage_external_notice))},
        confirmButton={TextButton(onClick={val c=ExportClient.valueOf(requireNotNull(requested));requested=null;vm?.send(b.pack.id,c,b.pack.publishedSnapshot)}) { Text(stringResource(R.string.save)) }},
        dismissButton={TextButton(onClick={requested=null}) { Text(stringResource(R.string.cancel)) }})
}
