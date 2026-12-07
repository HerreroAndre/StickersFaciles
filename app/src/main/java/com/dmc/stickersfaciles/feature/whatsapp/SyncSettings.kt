package com.dmc.stickersfaciles.feature.whatsapp

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

@Composable
fun SyncToggle(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp)) {
        Text(label, Modifier.weight(1f))
        Switch(value, onCheckedChange = null, enabled = enabled)
    }
}
@Composable
fun SyncSettings(vm: IntegrationViewModel?, allowed: () -> Boolean) {
    val context = LocalContext.current
    val state = vm?.state?.collectAsStateWithLifecycle()?.value ?: IntegrationUiState(loading = false)
    val options = state.data.options
    var expanded by remember { mutableStateOf(false) }
    var explanation by rememberSaveable { mutableStateOf(false) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var authorized by remember { mutableStateOf(allowed()) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        authorized = allowed()
        vm?.permissionChanged()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        authorized = granted && allowed()
        vm?.options(options.copy(notifications = authorized))
    }
    Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.headlineSmall)
    state.data.sources.forEach { source ->
        SyncToggle(stringResource(clientLabel(source.client)), source.automatic, !state.busy && (source.persisted || source.automatic)) { vm?.automatic(source.id, it) }
    }
    Box {
        OutlinedButton(enabled = vm != null && !state.busy, onClick = { expanded = true }) {
            Text(stringResource(R.string.sync_interval) + ": " + stringResource(R.string.sync_minutes, options.intervalMinutes))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            reviewIntervals.forEach { interval ->
                DropdownMenuItem(text = { Text(stringResource(R.string.sync_minutes, interval)) }, onClick = {
                    expanded = false; vm?.options(options.copy(intervalMinutes = interval))
                })
            }
        }
    }
    SyncToggle(stringResource(R.string.sync_on_open), options.reviewOnOpen, vm != null && !state.busy) { vm?.options(options.copy(reviewOnOpen = it)) }
    Text(stringResource(R.string.sync_on_open_detail))
    SyncToggle(stringResource(R.string.sync_notifications), options.notifications, vm != null && !state.busy) { value ->
        authorized = allowed()
        if (value && !authorized) explanation = true else vm?.options(options.copy(notifications = value))
    }
    if (!authorized) {
        Text(stringResource(R.string.sync_permission_denied))
        TextButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { Text(stringResource(R.string.sync_system_notifications)) }
    }
    Text(stringResource(R.string.sync_delay))
    IntegrationFeedback(state, vm)
    if (explanation) AlertDialog(onDismissRequest = { explanation = false }, text = { Text(stringResource(R.string.sync_permission_explanation)) },
        confirmButton = { TextButton(onClick = {
            explanation = false
            val activity = context as? Activity
            val rationale = activity != null && Build.VERSION.SDK_INT >= 33 && ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 33 && (!requested || rationale)) {
                requested = true; permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }) { Text(stringResource(R.string.sync_allow_notifications)) } },
        dismissButton = { TextButton(onClick = { explanation = false }) { Text(stringResource(R.string.cancel)) } })
}
