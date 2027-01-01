package com.dmc.stickersfaciles.feature.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.ui.AppDimensions
import com.dmc.stickersfaciles.core.ui.AppSpacing

@Composable
fun NameDialog(title: String, initial: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        OutlinedTextField(value = name, onValueChange = { name = it.take(120) },
            label = { Text(stringResource(R.string.name)) }, singleLine = true)
    }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name); onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
fun OrganizeDialog(ids: Set<String>, library: Library, vm: LibraryViewModel?, onDismiss: () -> Unit) {
    var manageTags by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(if (manageTags) R.string.tags else R.string.organize)) },
        text = {
            if (manageTags) TagManagementContent(library, vm) { manageTags = false }
            else OrganizationContent(ids, library, vm) { manageTags = true }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

@Composable
fun OrganizationContent(ids: Set<String>, library: Library, vm: LibraryViewModel?, onManageTags: () -> Unit) {
    val active = ids.intersect(library.stickers.filter { it.deletedAt == null }.map { it.id }.toSet())
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        Text(stringResource(R.string.library_assignments_applied), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.bulk_assignment_notice), style = MaterialTheme.typography.bodySmall)
        if (active.isEmpty()) Text(stringResource(R.string.library_selected_empty))
        Text(stringResource(R.string.nav_packs), style = MaterialTheme.typography.titleMedium)
        if (library.packs.isEmpty()) Text(stringResource(R.string.library_no_assignments))
        library.packs.forEach { pack ->
            val assigned = library.memberships.filter { it.packId == pack.id }.map { it.stickerId }.toSet()
            AssignmentRow(pack.name, assignmentState(active, assigned), active.isNotEmpty() && vm != null) { checked ->
                vm?.action { membership(active, pack.id, checked) }
            }
        }
        Text(stringResource(R.string.tags), style = MaterialTheme.typography.titleMedium)
        if (library.tags.isEmpty()) Text(stringResource(R.string.library_no_assignments))
        library.tags.forEach { tag ->
            val assigned = library.labels.filter { it.tagId == tag.id }.map { it.stickerId }.toSet()
            AssignmentRow(tag.name, assignmentState(active, assigned), active.isNotEmpty() && vm != null) { checked ->
                vm?.action { label(active, tag.id, checked) }
            }
        }
        TextButton(onClick = onManageTags) { Text(stringResource(R.string.library_manage_tags)) }
    }
}

@Composable
internal fun AssignmentRow(label: String, state: AssignmentState, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val toggle = when (state) {
        AssignmentState.NONE -> ToggleableState.Off
        AssignmentState.SOME -> ToggleableState.Indeterminate
        AssignmentState.ALL -> ToggleableState.On
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
            .triStateToggleable(toggle, enabled = enabled, role = Role.Checkbox,
                onClick = { onChange(state != AssignmentState.ALL) }),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        TriStateCheckbox(toggle, onClick = null, enabled = enabled)
        Text(label, Modifier.weight(1f))
    }
}

@Composable
fun TagsDialog(library: Library, vm: LibraryViewModel?, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.tags)) },
        text = { TagManagementContent(library, vm, onDismiss) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** Lista, formulario y confirmación se sustituyen dentro de la misma superficie, sin diálogos apilados. */
@Composable
internal fun TagManagementContent(library: Library, vm: LibraryViewModel?, onBack: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf("list") }
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        when (mode) {
            "edit" -> {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text(stringResource(R.string.tag_name)) }, singleLine = true)
                TextButton(enabled = name.isNotBlank() && vm != null, onClick = {
                    val target = id; val value = name
                    vm?.action { saveTag(target, value) }; mode = "list"
                }) { Text(stringResource(R.string.save)) }
                TextButton(onClick = { mode = "list" }) { Text(stringResource(R.string.cancel)) }
            }
            "delete" -> {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.delete_tag_notice))
                TextButton(onClick = {
                    val target = id
                    if (target != null) vm?.action { deleteTag(target) }
                    mode = "list"
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { mode = "list" }) { Text(stringResource(R.string.cancel)) }
            }
            else -> {
                TextButton(onClick = onBack) { Text(stringResource(R.string.navigate_back)) }
                Button(onClick = { id = null; name = ""; mode = "edit" }) { Text(stringResource(R.string.create_tag)) }
                library.tags.forEach { tag ->
                    Text(tag.name, style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { id = tag.id; name = tag.name; mode = "edit" }) { Text(stringResource(R.string.rename)) }
                    TextButton(onClick = { id = tag.id; name = tag.name; mode = "delete" }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDelete(name: String, notice: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(name) }, text = { Text(notice) },
        confirmButton = { TextButton(onClick = { onDelete(); onDismiss() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

fun typeLabel(type: StickerType): Int = when (type) {
    StickerType.STATIC -> R.string.filter_static
    StickerType.ANIMATED -> R.string.filter_animated
    StickerType.SOUND -> R.string.filter_sound
}
