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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.AppDimensions
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundControls(p:EditorProject,state:EditorUiState,vm:EditorViewModel,showActions:Boolean = true) {
    val tool=state.soundTool
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var expanded by rememberSaveable(p.id) { mutableStateOf(p.sound==null) }
    var replacing by rememberSaveable(p.id) { mutableStateOf(p.sound==null) }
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
    Text(stringResource(R.string.media_candidate),style=MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.media_candidate_hint),style=MaterialTheme.typography.bodySmall)
    if(s!=null) {
        Text(stringResource(R.string.sound_track,s.track.index+1,s.track.durationUs/1_000_000.0),style=MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.sound_fragment,s.selection.startUs/1_000_000.0,s.selection.endUs/1_000_000.0,s.durationUs/1_000_000.0))
        if(s.durationUs>AudioCapabilities.WHATSAPP_MAX_US) Text(stringResource(R.string.sound_wa_duration))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(AppSpacing.small)) {
            TextButton(enabled=!tool.busy && !state.busy,onClick=vm::listenCandidate,modifier=Modifier.testTag("editor_candidate_play")) {
                Text(stringResource(if(state.playbackTarget==EditorPlaybackTarget.CANDIDATE && state.playbackPreparing)
                    R.string.media_candidate_preparing else if(state.playbackTarget==EditorPlaybackTarget.CANDIDATE && state.playing)
                    R.string.media_pause_candidate else R.string.media_listen_candidate))
            }
            TextButton(enabled=!tool.busy,onClick={expanded=!expanded}) {
                Text(stringResource(if(expanded) R.string.media_audio_hide_details else R.string.media_audio_details))
            }
            TextButton(enabled=!tool.busy,onClick={replacing=!replacing}) { Text(stringResource(R.string.sound_replace)) }
            TextButton(enabled=!tool.busy,onClick=vm::removeSound) { Text(stringResource(R.string.sound_remove)) }
        }
        if(tool.result==null) TextButton(enabled=!tool.busy,onClick=vm::prepareSoundPreview) { Text(stringResource(R.string.sound_edit)) }
    }
    if(s==null || replacing || tool.recording) {
        if(tool.recording) {
            Text(stringResource(R.string.sound_recording,tool.recordedUs/1_000_000.0),Modifier.semantics { liveRegion=LiveRegionMode.Polite })
            Text(stringResource(R.string.media_record_limit,AudioCapabilities.LOCAL_MAX_US/1_000_000),style=MaterialTheme.typography.labelSmall)
            if(showActions) Button(onClick=vm::stopRecording) { Text(stringResource(R.string.sound_record_stop)) }
        } else {
            FlowRow(horizontalArrangement=Arrangement.spacedBy(AppSpacing.small)) {
                Button(enabled=!tool.busy,onClick=::record) { Text(stringResource(R.string.sound_record)) }
                OutlinedButton(enabled=!tool.busy,onClick={vm.pause();audio.launch(AudioCapabilities.inputMimes.filter { it.startsWith("audio/") }.toTypedArray())}) { Text(stringResource(R.string.sound_import)) }
                TextButton(enabled=!tool.busy,onClick={vm.pause();video.launch(arrayOf("video/mp4"))}) { Text(stringResource(R.string.sound_extract)) }
                if(p.mime=="video/mp4") TextButton(enabled=!tool.busy,onClick={replacing=false;expanded=true;vm.importSound(useVideo=true)}) { Text(stringResource(R.string.sound_use_video)) }
            }
            SoundGuide()
        }
    }
    if(tool.reachedMaximum) Text(stringResource(R.string.sound_record_max))
    if(tool.tracks.size>1) tool.tracks.forEach { t ->
        FilterChip(s?.track?.index==t.index,{vm.chooseSoundTrack(t.index)},enabled=!tool.busy,
            label={Text(stringResource(R.string.sound_track,t.index+1,t.durationUs/1_000_000.0))},
            modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget))
    }
    if(s!=null) key(p.id,s.hash,s.track.index) {
        Column(Modifier.heightIn(max=if(expanded) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
            .clipToBounds().then(if(!expanded) Modifier.clearAndSetSemantics {} else Modifier)) {
            val v=s.selection
            var range by rememberSaveable(v.startUs,v.endUs,stateSaver=MediaRangeSaver) { mutableStateOf(v.startUs/1_000_000f..v.endUs/1_000_000f) }
            val label=stringResource(R.string.sound_range)
            RangeSlider(range,{range=it},enabled=!tool.busy,valueRange=0f..s.track.durationUs/1_000_000f,
                modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget).testTag("editor_candidate_range").semantics { contentDescription=label },
                onValueChangeFinished={
                    val start=(range.start*1_000_000).toLong().coerceIn(0,s.track.durationUs-1)
                    vm.adjustSound(v.copy(startUs=start,endUs=(range.endInclusive*1_000_000).toLong().coerceIn(start+1,s.track.durationUs)))
                })
            TextButton(onClick={precision=!precision}) { Text(stringResource(R.string.sound_numeric)) }
            Column(Modifier.heightIn(max=if(precision) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
                .clipToBounds().then(if(!precision) Modifier.clearAndSetSemantics {} else Modifier)) {
                var start by rememberSaveable(v.startUs) { mutableStateOf((v.startUs/1_000_000.0).toString()) }
                var end by rememberSaveable(v.endUs) { mutableStateOf((v.endUs/1_000_000.0).toString()) }
                OutlinedTextField(start,{start=it.take(24)},enabled=!tool.busy,label={Text(stringResource(R.string.sound_start))},singleLine=true)
                OutlinedTextField(end,{end=it.take(24)},enabled=!tool.busy,label={Text(stringResource(R.string.sound_end))},singleLine=true)
                val first=start.replace(',','.').toDoubleOrNull()
                val last=end.replace(',','.').toDoubleOrNull()
                TextButton(enabled=!tool.busy && first!=null && last!=null && first.isFinite() && last.isFinite() && first>=0 && last>first && last<=s.track.durationUs/1_000_000.0,
                    onClick={vm.adjustSound(v.copy(startUs=(first!!*1_000_000).toLong(),endUs=(last!!*1_000_000).toLong()))}) { Text(stringResource(R.string.edit_apply)) }
            }
            var gain by rememberSaveable(v.gain) { mutableFloatStateOf(v.gain) }
            val gainLabel=stringResource(R.string.sound_gain,gain*100.0)
            Text(gainLabel)
            Slider(gain,{gain=it},valueRange=0f..2f,enabled=!tool.busy,
                modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget).semantics { contentDescription=gainLabel },
                onValueChangeFinished={vm.adjustSound(v.copy(gain=gain))})
            Row(Modifier.fillMaxWidth().heightIn(min=AppDimensions.minimumTouchTarget)
                .toggleable(v.normalize,enabled=!tool.busy,role=Role.Checkbox,onValueChange={vm.adjustSound(v.copy(normalize=it))})) {
                Checkbox(v.normalize,null,enabled=!tool.busy);Text(stringResource(R.string.sound_normalize))
            }
            TextButton(onClick={synchronization=!synchronization}) {
                Text(stringResource(if(synchronization) R.string.media_audio_hide_advanced else R.string.media_audio_advanced))
            }
            Column(Modifier.heightIn(max=if(synchronization) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
                .clipToBounds().then(if(!synchronization) Modifier.clearAndSetSemantics {} else Modifier)) {
                Text(stringResource(R.string.sound_offset_hint))
                SoundTimeSlider(v.offsetUs,-30f..30f,R.string.sound_offset,!tool.busy) { vm.adjustSound(v.copy(offsetUs=it)) }
                SoundTimeSlider(v.tailUs,0f..30f,R.string.sound_tail,!tool.busy) { vm.adjustSound(v.copy(tailUs=it)) }
            }
        }
        tool.result?.let { CandidateWaveform(s,it,state) } ?: Text(stringResource(R.string.media_wave_missing))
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
    if(showActions) SoundDecisionControls(state,vm::applySound,vm::cancelSoundTool,vm::stopRecording)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SoundDecisionControls(state:EditorUiState,onApply:()->Unit,onCancel:()->Unit,onStop:()->Unit) {
    val tool=state.soundTool ?: return
    FlowRow(Modifier.padding(horizontal=AppSpacing.medium),horizontalArrangement=Arrangement.spacedBy(AppSpacing.small)) {
        if(tool.recording) Button(onClick=onStop,modifier=Modifier.testTag("editor_record_stop")) { Text(stringResource(R.string.sound_record_stop)) }
        else Button(enabled=tool.candidate!=null && !tool.busy && !state.busy,onClick=onApply,
            modifier=Modifier.testTag("editor_sound_apply")) { Text(stringResource(R.string.edit_apply)) }
        TextButton(onClick=onCancel,modifier=Modifier.testTag("editor_sound_cancel")) { Text(stringResource(R.string.cancel)) }
    }
}
@Composable
private fun SoundTimeSlider(us:Long,range:ClosedFloatingPointRange<Float>,label:Int,enabled:Boolean,onCommit:(Long)->Unit) {
    var value by rememberSaveable(us) { mutableFloatStateOf(us/1_000_000f) }
    val description=stringResource(label,value.toDouble())
    Text(description)
    Slider(value,{value=it},enabled=enabled,valueRange=range,modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget).semantics { contentDescription=description },
        onValueChangeFinished={onCommit((value*1_000_000).toLong())})
}
