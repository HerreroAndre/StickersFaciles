package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.experimental.*

@Composable
fun EditorBackgroundExtras(vm: EditorViewModel) {
    com.dmc.stickersfaciles.feature.editor.segmentation.BackgroundRemovalControls(vm)
    val project=vm.state.collectAsStateWithLifecycle().value.project
    var experiment by remember(project?.id) { mutableStateOf(false) }
    if(project?.animation==null) {
        TextButton(onClick={experiment=!experiment}) { Text(stringResource(R.string.background_debug)) }
        if(experiment) BackgroundExperimentControls(vm)
    }
}
@Composable
private fun BackgroundExperimentControls(vm: EditorViewModel) {
    val context = LocalContext.current.applicationContext
    val editorState = vm.state.collectAsStateWithLifecycle().value
    val id = editorState.project?.id ?: return
    val experiment: BackgroundExperimentViewModel = viewModel(key = "background-" + id,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                BackgroundExperimentViewModel(vm, U2NetCpu(context)) as T
        })
    val state = experiment.state.collectAsStateWithLifecycle().value
    var opened by remember(id) { mutableStateOf(false) }
    var compare by remember { mutableStateOf(false) }
    DisposableEffect(experiment) { onDispose { experiment.cancel() } }
    Button(enabled = !editorState.busy, onClick = { opened = true; compare = false }) {
        Text(stringResource(R.string.seg_open))
    }
    if (opened) AlertDialog(
        onDismissRequest = { experiment.cancel(); opened = false },
        title = { Text(stringResource(R.string.seg_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.seg_info))
                when {
                    state.running -> { CircularProgressIndicator(); Text(stringResource(R.string.seg_processing)) }
                    state.failed -> Text(stringResource(R.string.seg_failed), color = MaterialTheme.colorScheme.error)
                    state.preview != null -> {
                        Box(Modifier.fillMaxWidth().height(230.dp)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val step = 16.dp.toPx()
                                for (y in 0..(size.height / step).toInt()) for (x in 0..(size.width / step).toInt())
                                    drawRect(if ((x + y) % 2 == 0) Color.LightGray else Color.White,
                                        Offset(x * step, y * step), Size(step, step))
                            }
                            val bitmap = if (compare) state.original else state.preview
                            bitmap?.let { Image(it.asImageBitmap(), stringResource(R.string.seg_preview), Modifier.fillMaxSize()) }
                        }
                        Row { Checkbox(compare, { compare = it }); Text(stringResource(R.string.seg_original)) }
                        Text(stringResource(R.string.seg_diagnostics), style = MaterialTheme.typography.labelMedium)
                        Text(state.diagnostics, style = MaterialTheme.typography.bodySmall)
                    }
                    else -> Text(stringResource(R.string.seg_confirm))
                }
            }
        },
        confirmButton = {
            if (!state.running) Button(onClick = {
                if (state.preview != null) { if (experiment.apply()) opened = false }
                else { compare = false; experiment.start() }
            }) { Text(stringResource(if (state.preview != null) R.string.edit_apply else R.string.seg_start)) }
        },
        dismissButton = { TextButton(onClick = { experiment.cancel(); opened = false }) { Text(stringResource(R.string.cancel)) } }
    )
}
