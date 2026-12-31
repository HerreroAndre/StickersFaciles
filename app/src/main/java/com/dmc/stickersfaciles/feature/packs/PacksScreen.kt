package com.dmc.stickersfaciles.feature.packs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.*
import com.dmc.stickersfaciles.feature.library.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PacksScreen(padding: PaddingValues, vm: LibraryViewModel? = null,
    onExport: (List<String>, String, String?) -> Unit = { _, _, _ -> },
    initialPackId: String? = null, onOpenDetail: (String) -> Unit = {}) {
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: LibraryUiState(loading = false)
    val busy = vm?.packBusy?.collectAsStateWithLifecycle()?.value ?: false
    val library = state.library
    var activeId by rememberSaveable(initialPackId) { mutableStateOf(initialPackId) }
    var query by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pack?>(null) }
    var deleting by remember { mutableStateOf<Pack?>(null) }
    var menuPack by remember { mutableStateOf<String?>(null) }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var selecting by rememberSaveable(activeId) { mutableStateOf(false) }
    var selected by rememberSaveable(activeId) { mutableStateOf(listOf<String>()) }
    var reordering by rememberSaveable(activeId) { mutableStateOf(false) }
    val active = library.packs.firstOrNull { it.id == activeId }
    val members = remember(library, activeId) { packMembers(library, activeId.orEmpty()) }
    val ids = members.map { it.id }.toSet()
    val selection = selected.toSet().intersect(ids)
    fun back() {
        when {
            selecting -> { selecting = false; selected = emptyList() }
            reordering -> reordering = false
            else -> activeId = null
        }
    }
    BackHandler(activeId != null) { back() }
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = { Text(active?.name ?: stringResource(R.string.nav_packs),
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) },
            navigationIcon = { if (activeId != null) IconButton(onClick = { back() }) {
                Icon(AppIcons.Back, stringResource(R.string.navigate_back))
            } },
            actions = {
                if (active == null) TextButton(enabled = vm != null && !busy && !state.loading,
                    onClick = { creating = true }) { Text(stringResource(R.string.create_pack)) }
                else if (!selecting && !reordering) {
                    Box {
                        IconButton(enabled = !busy, onClick = { menuPack = active.id }) {
                            Icon(AppIcons.More, stringResource(R.string.pack_actions, active.name))
                        }
                        PackMenu(menuPack == active.id, { menuPack = null },
                            onRename = { editing = active }, onManage = { picker = "manage" },
                            onReorder = { reordering = true }, onSelect = { selecting = true },
                            onDelete = { deleting = active }, canReorder = members.size > 1)
                    }
                }
            },
        )
        if (state.loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.error) ErrorMessage(stringResource(R.string.library_error), { vm?.retry() })
        if (active == null && activeId != null && !state.loading) {
            EmptyState(AppIcons.Packs, stringResource(R.string.pack_unavailable), stringResource(R.string.packs_library_notice)) {
                TextButton(onClick = { activeId = null }) { Text(stringResource(R.string.navigate_back)) }
            }
        } else if (active == null) {
            val visible = library.packs.filter { normalize(it.name).contains(normalize(query)) }
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = AppDimensions.screenMargin)) {
                val columns = libraryGridColumns(2, maxWidth.value, LocalDensity.current.fontScale)
                LazyVerticalGrid(GridCells.Fixed(columns), horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
                    contentPadding = PaddingValues(bottom = AppSpacing.medium)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TextField(query, { query = it }, modifier = Modifier.fillMaxWidth().testTag("packs_search"),
                            label = { Text(stringResource(R.string.pack_search)) }, singleLine = true,
                            leadingIcon = { Icon(AppIcons.Search, null) })
                    }
                    if (visible.isEmpty() && !state.loading) item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(AppIcons.Packs,
                            stringResource(if (library.packs.isEmpty()) R.string.packs_empty_title else R.string.pack_no_results),
                            stringResource(if (library.packs.isEmpty()) R.string.packs_empty_description else R.string.pack_search_hint)) {
                            if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text(stringResource(R.string.pack_clear_search)) }
                        }
                    }
                    items(visible, key = { it.id }) { pack ->
                        val cover = remember(library, pack.id) { packCover(library, pack.id) }
                        Card(onClick = { activeId = pack.id }, modifier = Modifier.testTag("pack_" + pack.id),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            PackCover(cover, vm, Modifier.fillMaxWidth().aspectRatio(1f))
                            Row(Modifier.padding(start = AppSpacing.compact), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(pack.name, style = MaterialTheme.typography.titleMedium)
                                    PackCount(packMembers(library, pack.id).size)
                                }
                                Box {
                                    IconButton(enabled = !busy, onClick = { menuPack = pack.id }) {
                                        Icon(AppIcons.More, stringResource(R.string.pack_actions, pack.name))
                                    }
                                    DropdownMenu(menuPack == pack.id, { menuPack = null }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.edit_open)) },
                                            onClick = { menuPack = null; activeId = pack.id })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) },
                                            onClick = { menuPack = null; editing = pack })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.manage_content)) },
                                            onClick = { menuPack = null; activeId = pack.id; picker = "manage" })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.export_action)) },
                                            enabled = packMembers(library, pack.id).isNotEmpty(),
                                            onClick = { menuPack = null; onExport(packMembers(library, pack.id).map { it.id }, pack.name, pack.id) })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.pack_delete), color = MaterialTheme.colorScheme.error) },
                                            onClick = { menuPack = null; deleting = pack })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize().padding(horizontal = AppDimensions.screenMargin)) {
                PackMemberGrid(active.id, members, vm, selecting, selection, reordering, busy,
                    onClick = { id ->
                        if (selecting) selected = StickerSelection(true, selection).toggle(id).ids.toList()
                        else if (!reordering && !busy) onOpenDetail(id)
                    },
                    onSelect = { id -> if (!reordering && !busy) { selecting = true; selected = listOf(id) } }) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                        if (selecting) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                                Text(stringResource(R.string.pack_selected, selection.size), Modifier.align(Alignment.CenterVertically))
                                TextButton(onClick = { selected = if (selection == ids) emptyList() else ids.toList() }) {
                                    Text(stringResource(R.string.pack_select_all))
                                }
                                TextButton(onClick = { selecting = false; selected = emptyList() }) { Text(stringResource(R.string.close)) }
                                TextButton(enabled = selection.isNotEmpty() && !busy, onClick = {
                                    vm?.packAction { membership(selection, active.id, false) }
                                }) { Text(stringResource(R.string.remove_from_pack)) }
                                TextButton(enabled = selection.isNotEmpty() && !busy, onClick = {
                                    onExport(members.filter { it.id in selection }.map { it.id }, active.name, active.id)
                                }) { Text(stringResource(R.string.export_action)) }
                                TextButton(enabled = selection.isNotEmpty() && !busy, onClick = { vm?.trash(selection) }) {
                                    Text(stringResource(R.string.pack_trash))
                                }
                            }
                        } else if (reordering) {
                            Text(stringResource(R.string.pack_reorder_help), style = MaterialTheme.typography.bodyMedium)
                            TextButton(enabled = !busy, onClick = { reordering = false }) { Text(stringResource(R.string.pack_finish_order)) }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
                                PackCover(members.take(4), vm, Modifier.size(AppDimensions.minimumTouchTarget * 2))
                                Column(Modifier.weight(1f)) {
                                    PackCount(members.size)
                                    Text(stringResource(R.string.pack_local), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                                Button(enabled = !busy && vm != null, onClick = { picker = "add" }) { Text(stringResource(R.string.pack_add)) }
                                OutlinedButton(enabled = members.isNotEmpty() && !busy, onClick = {
                                    onExport(members.map { it.id }, active.name, active.id)
                                }) { Text(stringResource(R.string.export_action)) }
                            }
                        }
                        if (members.isEmpty()) EmptyState(AppIcons.Packs, stringResource(R.string.pack_no_stickers),
                            stringResource(R.string.pack_empty_hint))
                    }
                }
            }
        }
    }
    if (creating || editing != null) NameDialog(stringResource(R.string.pack_name), editing?.name.orEmpty(),
        { creating = false; editing = null }) { name ->
        val old = editing
        if (old == null) vm?.createPack(name) { activeId = it }
        else vm?.packAction { savePack(old.id, name) }
    }
    deleting?.let { pack ->
        ConfirmDelete(pack.name, stringResource(R.string.delete_pack_notice), { deleting = null }) {
            vm?.packAction(onComplete = { if (it && activeId == pack.id) activeId = null }) { deletePack(pack.id) }
        }
    }
    if (picker != null && active != null) {
        val adding = picker == "add"
        val eligible = library.stickers.filter { it.deletedAt == null }.map { it.id }.toSet()
        StickerPickerDialog(library, vm, StickerPickerMode.MULTIPLE,
            initialIds = if (adding) emptySet() else ids,
            allowedIds = if (adding) eligible - ids else eligible,
            allowEmpty = !adding,
            title = stringResource(if (adding) R.string.pack_add else R.string.manage_content),
            explanation = stringResource(if (adding) R.string.pack_add_notice else R.string.pack_manage_notice),
            onDismiss = { picker = null }, onConfirm = { chosen ->
                val change = packMembershipChange(ids, chosen, eligible, adding)
                vm?.packAction {
                    if (change.remove.isNotEmpty()) membership(change.remove, active.id, false)
                    if (change.add.isNotEmpty()) membership(change.add, active.id, true)
                }
                picker = null
            })
    }
}

@Composable
private fun PackCount(count: Int) {
    Text(pluralStringResource(R.plurals.pack_member_count, count, count),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun PackCover(stickers: List<Sticker>, vm: LibraryViewModel?, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        if (stickers.isEmpty()) Box(contentAlignment = Alignment.Center) {
            Icon(AppIcons.Packs, stringResource(R.string.pack_empty_cover), Modifier.size(AppDimensions.minimumTouchTarget))
        } else Column(Modifier.padding(AppSpacing.small), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
            val rows = stickers.take(4).chunked(2)
            rows.forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    row.forEach { sticker ->
                        MediaPreview(sticker, vm?.repository?.file(sticker.asset.path), false,
                            Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics {})
                    }
                    if (row.size == 1 && stickers.size > 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PackMenu(expanded: Boolean, onDismiss: () -> Unit, onRename: () -> Unit, onManage: () -> Unit,
    onReorder: () -> Unit, onSelect: () -> Unit, onDelete: () -> Unit, canReorder: Boolean) {
    DropdownMenu(expanded, onDismiss) {
        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { onDismiss(); onRename() })
        DropdownMenuItem(text = { Text(stringResource(R.string.manage_content)) }, onClick = { onDismiss(); onManage() })
        DropdownMenuItem(text = { Text(stringResource(R.string.pack_reorder)) }, enabled = canReorder, onClick = { onDismiss(); onReorder() })
        DropdownMenuItem(text = { Text(stringResource(R.string.select_sticker)) }, onClick = { onDismiss(); onSelect() })
        DropdownMenuItem(text = { Text(stringResource(R.string.pack_delete), color = MaterialTheme.colorScheme.error) }, onClick = { onDismiss(); onDelete() })
    }
}
