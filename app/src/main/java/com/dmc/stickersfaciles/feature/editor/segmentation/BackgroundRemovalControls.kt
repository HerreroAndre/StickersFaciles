package com.dmc.stickersfaciles.feature.editor.segmentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.dmc.stickersfaciles.core.ui.AppDimensions
import com.dmc.stickersfaciles.core.ui.AppSpacing
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.*

@Composable
fun BackgroundRemovalControls(editor:EditorViewModel) {
    val context=LocalContext.current.applicationContext
    val current=editor.state.collectAsStateWithLifecycle().value
    val project=current.project ?: return
    val removal:BackgroundRemovalViewModel=viewModel(key="remove-background-"+project.id,factory=object:ViewModelProvider.Factory {
        override fun <T:ViewModel> create(modelClass:Class<T>):T =
            requireNotNull(modelClass.cast(BackgroundRemovalViewModel(editor,editor.backgroundProcessor(U2NetCpu(context)))))
    })
    val state=removal.state.collectAsStateWithLifecycle().value
    var opened by remember(project.id) { mutableStateOf(false) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    DisposableEffect(removal,lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP) { removal.cancel();opened=false }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);removal.cancel() }
    }
    Button(enabled=!current.busy && removal.available,onClick={ opened=true;removal.start() },
        modifier=Modifier.fillMaxWidth().heightIn(min=AppDimensions.minimumTouchTarget)) {
        Text(stringResource(R.string.background_remove))
    }
    if(!removal.available) Text(stringResource(R.string.background_unavailable))
    if(opened) AlertDialog(onDismissRequest={removal.cancel();opened=false},
        title={Text(stringResource(R.string.background_remove))},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if(project.animation==null) R.string.background_review else R.string.background_animated_review))
            when {
                state.running -> {
                    val progress=state.progress
                    if(progress==null || progress.completed==0) CircularProgressIndicator()
                    else LinearProgressIndicator(progress={progress.completed.toFloat()/progress.total},modifier=Modifier.fillMaxWidth())
                    Text(if(progress==null) stringResource(R.string.background_preparing)
                        else if(project.animation==null) stringResource(R.string.background_processing_image)
                        else stringResource(R.string.background_progress,progress.completed,progress.total))
                }
                state.issue!=null -> Text(stringResource(backgroundMessage(state.issue)),color=MaterialTheme.colorScheme.error)
                state.ready && current.error -> Text(stringResource(R.string.background_failed),color=MaterialTheme.colorScheme.error)
                state.ready -> {
                    if(current.rendering) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Box(Modifier.fillMaxWidth().height(230.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val step=16.dp.toPx()
                            for(y in 0..(size.height/step).toInt()) for(x in 0..(size.width/step).toInt())
                                drawRect(if((x+y)%2==0) Color.LightGray else Color.White,Offset(x*step,y*step),Size(step,step))
                        }
                        current.preview?.takeIf { !current.rendering }?.let { Image(it.asImageBitmap(),stringResource(R.string.background_preview),Modifier.fillMaxSize()) }
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min=AppDimensions.minimumTouchTarget)
                        .toggleable(state.compare,role=Role.Checkbox,onValueChange=removal::compare)) {
                        Checkbox(state.compare,null)
                        Text(stringResource(R.string.background_compare),Modifier.weight(1f).padding(AppSpacing.small))
                    }
                    if(project.animation!=null || project.sound!=null) TextButton(enabled=!current.rendering,onClick={editor.play()}) {
                        Text(stringResource(if(current.playing) R.string.anim_pause else R.string.sound_preview))
                    }
                }
            }
        }},
        confirmButton={
            if(state.ready && !current.rendering && !current.error) Button(onClick={if(removal.apply()) opened=false}) { Text(stringResource(R.string.edit_apply)) }
            else if(!state.running) TextButton(onClick={removal.start()}) { Text(stringResource(R.string.retry)) }
        },
        dismissButton={TextButton(onClick={removal.cancel();opened=false}) { Text(stringResource(R.string.cancel)) }})
}
fun backgroundMessage(issue:BackgroundIssue?)=when(issue) {
    BackgroundIssue.UNAVAILABLE->R.string.background_unavailable
    BackgroundIssue.MODEL->R.string.background_model
    BackgroundIssue.RESOURCES->R.string.background_resources
    BackgroundIssue.STORAGE->R.string.background_storage
    BackgroundIssue.BUDGET->R.string.background_budget
    BackgroundIssue.STALE->R.string.background_stale
    else->R.string.background_failed
}
