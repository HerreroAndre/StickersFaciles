package com.dmc.stickersfaciles.feature.editor

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.audio.*

private fun Context.activity(): Activity? = when(this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
fun soundError(issue:AudioIssue):Int = when(issue) {
    AudioIssue.PERMISSION -> R.string.sound_permission
    AudioIssue.ACCESS -> R.string.sound_error_access
    AudioIssue.NO_AUDIO -> R.string.sound_error_no_audio
    AudioIssue.CODEC, AudioIssue.FORMAT, AudioIssue.CORRUPT -> R.string.sound_error_format
    AudioIssue.DURATION -> R.string.sound_error_duration
    AudioIssue.TOO_LARGE -> R.string.sound_error_size
    AudioIssue.RESOURCES -> R.string.sound_error_resources
    AudioIssue.MICROPHONE -> R.string.sound_error_mic
    AudioIssue.PROCESSING -> R.string.sound_error_processing
}
@Composable
fun SoundGuide() {
    var more by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.sound_guide,(AudioCapabilities.MAX_INPUT_BYTES/1048576).toInt(),
        (AudioCapabilities.MAX_INPUT_BYTES/1_000_000).toInt(),(AudioCapabilities.LOCAL_MAX_US/1_000_000).toInt(),
        (AudioCapabilities.WHATSAPP_MAX_US/1_000_000).toInt(),AudioCapabilities.WHATSAPP_MAX_BYTES))
    TextButton(onClick={more=!more}) { Text(stringResource(R.string.anim_more)) }
    if(more) Text(stringResource(R.string.sound_formats,(AudioCapabilities.LOCAL_MAX_BYTES/1048576).toInt()))
}
@Composable
fun SoundPlaybackControls(p:EditorProject,state:EditorUiState,vm:EditorViewModel) {
    TextButton(enabled=!state.busy && state.soundTool?.busy!=true,onClick=vm::play) {
        Text(stringResource(if(state.playing) R.string.anim_pause else R.string.sound_preview))
    }
    Text(stringResource(R.string.sound_position,state.soundPositionUs/1_000_000.0))
    val length=SoundTimeline.durationUs(p)
    if(length>0) {
        val label=stringResource(R.string.sound_seek)
        var at by remember(state.soundPositionUs) { mutableFloatStateOf(state.soundPositionUs.toFloat()) }
        Slider(at.coerceIn(0f,length.toFloat()),{at=it},valueRange=0f..length.toFloat(),
            enabled=!state.busy,modifier=Modifier.semantics { contentDescription=label },
            onValueChangeFinished={vm.seekSound(at.toLong())})
    }
    Row { Checkbox(state.soundRepeat,vm::repeatSound);Text(stringResource(R.string.sound_repeat)) }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundControls(p:EditorProject,state:EditorUiState,vm:EditorViewModel) {
    val tool=state.soundTool
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var expanded by remember(p.id) { mutableStateOf(p.sound==null) }
    var replacing by remember(p.id) { mutableStateOf(p.sound==null) }
    var precision by rememberSaveable(p.id) { mutableStateOf(false) }
    var synchronization by rememberSaveable(p.id) { mutableStateOf(false) }
    var rationale by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied=!granted
        if(granted && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && state.soundTool!=null) vm.recordSound()
        else if(!granted) vm.permissionDenied()
    }
    val audio=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) { expanded=true;replacing=false;vm.importSound(uri.toString()) }
    }
    val video=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) { expanded=true;replacing=false;vm.importSound(uri.toString()) }
    }
    fun settings() { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+context.packageName))) }
    fun record() {
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) { expanded=true;vm.recordSound() }
        else if(context.activity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it,Manifest.permission.RECORD_AUDIO) }==true) rationale=true
        else if(denied) settings()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    if(rationale) AlertDialog(onDismissRequest={rationale=false},title={Text(stringResource(R.string.sound_record))},
        text={Text(stringResource(R.string.sound_permission_reason))},
        confirmButton={TextButton(onClick={rationale=false;permission.launch(Manifest.permission.RECORD_AUDIO)}) { Text(stringResource(R.string.sound_record)) }},
        dismissButton={TextButton(onClick={rationale=false}) { Text(stringResource(R.string.cancel)) }})
    if(tool==null) {
        TextButton(onClick=vm::openSoundTool) { Text(stringResource(R.string.sound_tool)) }
        return
    }
    val s=tool.candidate
    if(s!=null) {
        Text(stringResource(R.string.sound_fragment,s.selection.startUs/1_000_000.0,s.selection.endUs/1_000_000.0,s.durationUs/1_000_000.0))
        if(s.durationUs>AudioCapabilities.WHATSAPP_MAX_US) Text(stringResource(R.string.sound_wa_duration))
        Row {
            TextButton(enabled=!tool.busy,onClick={vm.listenCandidate()}) { Text(stringResource(if(state.playing) R.string.anim_pause else R.string.sound_listen)) }
            TextButton(enabled=!tool.busy,onClick={expanded=!expanded;if(tool.result==null) vm.prepareSoundPreview()}) { Text(stringResource(R.string.sound_edit)) }
            TextButton(enabled=!tool.busy,onClick={replacing=!replacing}) { Text(stringResource(R.string.sound_replace)) }
            TextButton(enabled=!tool.busy,onClick=vm::removeSound) { Text(stringResource(R.string.sound_remove)) }
        }
    }
    if(s==null || replacing || tool.recording) {
        SoundGuide()
        if(tool.recording) {
            Text(stringResource(R.string.sound_recording,tool.recordedUs/1_000_000.0),Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            Button(onClick=vm::stopRecording) { Text(stringResource(R.string.sound_record_stop)) }
        } else {
            TextButton(enabled=!tool.busy,onClick=::record) { Text(stringResource(R.string.sound_record)) }
            TextButton(enabled=!tool.busy,onClick={vm.pause();audio.launch(AudioCapabilities.inputMimes.filter { it.startsWith("audio/") }.toTypedArray())}) { Text(stringResource(R.string.sound_import)) }
            TextButton(enabled=!tool.busy,onClick={vm.pause();video.launch(arrayOf("video/mp4"))}) { Text(stringResource(R.string.sound_extract)) }
            if(p.mime=="video/mp4") TextButton(enabled=!tool.busy,onClick={replacing=false;expanded=true;vm.importSound(useVideo=true)}) { Text(stringResource(R.string.sound_use_video)) }
        }
    }
    if(tool.reachedMaximum) Text(stringResource(R.string.sound_record_max))
    if(tool.tracks.size>1) tool.tracks.forEach { t ->
        FilterChip(s?.track?.index==t.index,{vm.chooseSoundTrack(t.index)},enabled=!tool.busy,
            label={Text(stringResource(R.string.sound_track,t.index+1,t.durationUs/1_000_000.0))})
    }
    if(expanded && s!=null) {
            val v=s.selection
            var range by remember(v.startUs,v.endUs) { mutableStateOf(v.startUs/1_000_000f..v.endUs/1_000_000f) }
            val label=stringResource(R.string.sound_range)
            RangeSlider(range,{range=it},enabled=!tool.busy,valueRange=0f..s.track.durationUs/1_000_000f,
                modifier=Modifier.semantics { contentDescription=label },
                onValueChangeFinished={
                    val start=(range.start*1_000_000).toLong().coerceIn(0,s.track.durationUs-1)
                    vm.adjustSound(v.copy(startUs=start,endUs=(range.endInclusive*1_000_000).toLong().coerceIn(start+1,s.track.durationUs)))
                })
            TextButton(onClick={precision=!precision}) { Text(stringResource(R.string.sound_numeric)) }
            if(precision) {
            // Numeric alternatives allow exact accessible edits without dragging.
            var start by remember(v.startUs) { mutableStateOf((v.startUs/1_000_000.0).toString()) }
            var end by remember(v.endUs) { mutableStateOf((v.endUs/1_000_000.0).toString()) }
            OutlinedTextField(start,{start=it.take(24)},enabled=!tool.busy,label={Text(stringResource(R.string.sound_start))},singleLine=true)
            OutlinedTextField(end,{end=it.take(24)},enabled=!tool.busy,label={Text(stringResource(R.string.sound_end))},singleLine=true)
            val first=start.replace(',','.').toDoubleOrNull()
            val last=end.replace(',','.').toDoubleOrNull()
            TextButton(enabled=!tool.busy && first!=null && last!=null && first.isFinite() && last.isFinite() && first>=0 && last>first && last<=s.track.durationUs/1_000_000.0,
                onClick={vm.adjustSound(v.copy(startUs=(first!!*1_000_000).toLong(),endUs=(last!!*1_000_000).toLong()))}) { Text(stringResource(R.string.edit_apply)) }
            }
            var gain by remember(v.gain) { mutableFloatStateOf(v.gain) }
            val gainLabel=stringResource(R.string.sound_gain,gain*100.0)
            Text(gainLabel)
            Slider(gain,{gain=it},valueRange=0f..2f,enabled=!tool.busy,
                modifier=Modifier.semantics { contentDescription=gainLabel },onValueChangeFinished={vm.adjustSound(v.copy(gain=gain))})
            Row { Checkbox(v.normalize,{vm.adjustSound(v.copy(normalize=it))},enabled=!tool.busy);Text(stringResource(R.string.sound_normalize)) }
            TextButton(onClick={synchronization=!synchronization}) { Text(stringResource(R.string.sound_sync)) }
            if(synchronization) {
                Text(stringResource(R.string.sound_offset_hint))
                SoundTimeSlider(v.offsetUs,-30f..30f,R.string.sound_offset,!tool.busy) { vm.adjustSound(v.copy(offsetUs=it)) }
                SoundTimeSlider(v.tailUs,0f..30f,R.string.sound_tail,!tool.busy) { vm.adjustSound(v.copy(tailUs=it)) }
            }
    }
    tool.result?.let { result ->
        val color=MaterialTheme.colorScheme.primary
        val wave=stringResource(R.string.sound_wave)
        Canvas(Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription=wave }) {
            result.waveform.forEachIndexed { i,value ->
                val x=size.width*i/result.waveform.size
                drawLine(color,Offset(x,size.height*(1-value)/2),Offset(x,size.height*(1+value)/2),2f)
            }
            val x=size.width*(state.soundPositionUs.toFloat()/result.durationUs).coerceIn(0f,1f)
            drawLine(color,Offset(x,0f),Offset(x,size.height),3f)
        }
    }
    if(tool.busy) {
        val progress=tool.progress
        if(progress!=null && progress.totalUs>0) {
            LinearProgressIndicator(progress={ (progress.completedUs.toFloat()/progress.totalUs).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
            Text(stringResource(R.string.sound_progress,progress.completedUs/1_000_000.0,progress.totalUs/1_000_000.0))
        } else LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(stringResource(R.string.sound_processing))
    }
    state.audioIssue?.let {
        Text(stringResource(soundError(it)),color=MaterialTheme.colorScheme.error)
        if(it==AudioIssue.PERMISSION) TextButton(onClick=::settings) { Text(stringResource(R.string.sound_permission_settings)) }
    }
    Row {
        Button(enabled=s!=null && !tool.busy,onClick=vm::applySound) { Text(stringResource(R.string.edit_apply)) }
        TextButton(onClick=vm::cancelSoundTool) { Text(stringResource(R.string.cancel)) }
    }
}
@Composable
private fun SoundTimeSlider(us:Long,range:ClosedFloatingPointRange<Float>,label:Int,enabled:Boolean,onCommit:(Long)->Unit) {
    var value by remember(us) { mutableFloatStateOf(us/1_000_000f) }
    val description=stringResource(label,value.toDouble())
    Text(description)
    Slider(value,{value=it},enabled=enabled,valueRange=range,modifier=Modifier.semantics { contentDescription=description },
        onValueChangeFinished={onCommit((value*1_000_000).toLong())})
}
