package com.dmc.stickersfaciles.feature.editor

import android.app.Application
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.editor.animation.lab.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimationLabEntry() {
    var open by remember { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext as Application
    val vm: AnimationLabViewModel = viewModel(key = "animation-poc", factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AnimationLabViewModel(app) as T
    })
    val state = vm.state.collectAsStateWithLifecycle().value
    var advanced by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) playing = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { playing = false; vm.load(it) }
    }
    DisposableEffect(vm) { onDispose { vm.reset() } }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.animlab_open)) }
    if (open) {
        val result = state.result
        val drawable by produceState<AnimatedImageDrawable?>(null, result?.file, playing) {
            value = if (playing && result != null) withContext(Dispatchers.Default) {
                try { ImageDecoder.decodeDrawable(ImageDecoder.createSource(result.file)) as? AnimatedImageDrawable } catch (_: Exception) { null }
            } else null
        }
        DisposableEffect(drawable) { onDispose { drawable?.stop() } }
        AlertDialog(onDismissRequest = { playing = false; vm.reset(); open = false },
            title = { Text(stringResource(R.string.animlab_title)) },
            text = {
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.animlab_guide))
                    Text(stringResource(R.string.animlab_limits,
                        (AnimationCapabilities.MAX_INPUT_BYTES / 1024 / 1024).toInt(),
                        (AnimationCapabilities.MAX_GIF_BYTES / 1024 / 1024).toInt(),
                        (AnimationCapabilities.LOCAL_MAX_DURATION_MS / 1000).toInt(),
                        AnimationCapabilities.LOCAL_MAX_SIDE, (AnimationCapabilities.LOCAL_MAX_BYTES / 1024 / 1024).toInt(),
                        (AnimationCapabilities.WHATSAPP_MAX_DURATION_MS / 1000).toInt(),
                        (AnimationCapabilities.WHATSAPP_MAX_BYTES / 1024).toInt()))
                    TextButton(onClick = { advanced = !advanced }) { Text(stringResource(R.string.animlab_details)) }
                    if (advanced) {
                        Text(stringResource(R.string.animlab_source_limits, AnimationCapabilities.MAX_VIDEO_PIXELS / 1_000_000.0, AnimationCapabilities.MAX_GIF_PIXELS / 1_000_000.0))
                        Text(stringResource(R.string.animlab_advanced))
                    }
                    Button(enabled = !state.busy, onClick = { picker.launch(AnimationCapabilities.inputMimes.toTypedArray()) }) { Text(stringResource(R.string.animlab_choose)) }
                    TextButton(enabled = !state.busy, onClick = { playing = false; vm.load(example = "gif") }) { Text(stringResource(R.string.animlab_example_gif)) }
                    TextButton(enabled = !state.busy, onClick = { playing = false; vm.load(example = "webp") }) { Text(stringResource(R.string.animlab_example_webp)) }
                    if (state.busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.animlab_processing))
                        state.progress?.let { Text(stringResource(R.string.animlab_progress, it.attempt, it.completed, it.total)) }
                        TextButton(onClick = vm::cancel) { Text(stringResource(R.string.cancel)) }
                    }
                    state.info?.let { info ->
                        Text(stringResource(R.string.animlab_meta, info.kind.name, info.width, info.height,
                            info.durationUs / 1_000_000.0, info.frames.size, info.bytes / 1048576.0))
                        if (info.audio) Text(stringResource(R.string.animlab_audio))
                        if (info.substitutedZeroDelays) Text(stringResource(R.string.animlab_timing, (AnimationCapabilities.ZERO_DELAY_FALLBACK_US / 1000).toInt()))
                        Box(Modifier.fillMaxWidth().height(160.dp)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val step = 12.dp.toPx()
                                for (y in 0..(size.height / step).toInt()) for (x in 0..(size.width / step).toInt())
                                    drawRect(if ((x+y)%2 == 0) Color.LightGray else Color.White, Offset(x*step,y*step), Size(step,step))
                            }
                            if (playing && drawable != null) AndroidView(factory = { ImageView(it) },
                                modifier = Modifier.fillMaxSize(), update = { view -> view.setImageDrawable(drawable); drawable?.start() })
                            else state.preview?.let { Image(it.asImageBitmap(), stringResource(R.string.animlab_preview), Modifier.fillMaxSize()) }
                        }
                        state.selection?.let { selection ->
                            var range by remember(selection.startUs, selection.endUs) {
                                mutableStateOf((selection.startUs / 1_000_000f)..(selection.endUs / 1_000_000f))
                            }
                            Text(stringResource(R.string.animlab_range, range.start.toDouble(), range.endInclusive.toDouble()))
                            val rangeDescription = stringResource(R.string.animlab_range_accessibility)
                            RangeSlider(range, { range = it }, enabled = !state.busy,
                                modifier = Modifier.semantics { contentDescription = rangeDescription },
                                valueRange = 0f..(info.durationUs / 1_000_000f),
                                onValueChangeFinished = {
                                    playing = false
                                    vm.select((range.start * 1_000_000).toLong(), minOf(info.durationUs, (range.endInclusive * 1_000_000).toLong()), selection.speedPermille)
                                })
                            Text(stringResource(R.string.animlab_speed))
                            Row {
                                listOf(500 to R.string.animlab_speed_half, 1000 to R.string.animlab_speed_normal, 2000 to R.string.animlab_speed_double).forEach { (speed, label) ->
                                    FilterChip(selection.speedPermille == speed, {
                                        playing = false; vm.select(selection.startUs, selection.endUs, speed)
                                    }, enabled = !state.busy, label = { Text(stringResource(label)) })
                                }
                            }
                            TextButton(enabled = !state.busy && selection.endUs > selection.startUs, onClick = { playing = false; vm.thumbnail(selection.startUs) }) { Text(stringResource(R.string.animlab_thumbnail)) }
                        }
                        Button(enabled = !state.busy, onClick = { playing = false; vm.process(AnimationTarget.LOCAL) }) { Text(stringResource(R.string.animlab_local)) }
                        TextButton(enabled = !state.busy, onClick = { playing = false; vm.process(AnimationTarget.WHATSAPP) }) { Text(stringResource(R.string.animlab_whatsapp)) }
                    }
                    result?.let {
                        Text(stringResource(R.string.animlab_result, it.info.frames.size, it.info.durationMs(), it.file.length() / 1024.0))
                        if (it.reducedFrames) Text(stringResource(R.string.animlab_reduced))
                        TextButton(enabled = !state.busy, onClick = { playing = !playing }) { Text(stringResource(if (playing) R.string.animlab_pause else R.string.animlab_play)) }
                    }
                    state.elapsedMs?.let { Text(stringResource(R.string.animlab_time, it)) }
                    state.error?.let { Text(stringResource(animationError(it)), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(onClick = { playing = false; vm.reset(); open = false }) { Text(stringResource(R.string.close)) } })
    }
}
private fun animationError(issue: AnimationIssue) = when (issue) {
    AnimationIssue.INACCESSIBLE -> R.string.animlab_error_access
    AnimationIssue.CORRUPT -> R.string.animlab_error_corrupt
    AnimationIssue.FORMAT -> R.string.animlab_error_format
    AnimationIssue.CODEC -> R.string.animlab_error_codec
    AnimationIssue.DURATION -> R.string.animlab_error_duration
    AnimationIssue.RESOURCES -> R.string.animlab_error_resources
    AnimationIssue.TOO_LARGE -> R.string.animlab_error_size
    AnimationIssue.SHORTEN_SELECTION -> R.string.animlab_error_shorten
}
