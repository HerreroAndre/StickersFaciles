package com.dmc.stickersfaciles.feature.editor

import android.Manifest
import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.editor.audio.lab.*
import com.dmc.stickersfaciles.feature.whatsapp.lab.LabClient
import com.dmc.stickersfaciles.feature.whatsapp.lab.PackState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioLabEntry() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick={open=true}) { Text(stringResource(R.string.audiopoc_open)) }
    if(!open) return
    val app = LocalContext.current.applicationContext as Application
    val vm: AudioLabViewModel = viewModel(key="audio-poc",factory=object: ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T:ViewModel> create(modelClass:Class<T>):T = AudioLabViewModel(app) as T
    })
    val state = vm.state.collectAsStateWithLifecycle().value
    val playback = remember { AudioPlayback(app) }
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0) }
    var details by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle,vm,playback) {
        val observer = LifecycleEventObserver { _,event ->
            if(event == Lifecycle.Event.ON_STOP) { playback.stop(); playing=false; ready=false; vm.stopRecording() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); playback.close(); vm.cancel() }
    }
    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(state.result?.file) {
        ready=false; playing=false; playback.stop()
        state.result?.let { playback.open(it.file,onReady={ready=true},onError={ready=false}) }
    }
    LaunchedEffect(playing) {
        while(playing) {
            position=playback.positionUs
            if(!playback.playing) playing=false
            delay(50)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri!=null) vm.load(uri) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) vm.record() else vm.permissionDenied()
    }
    val external = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.returned(it.resultCode,!it.data?.getStringExtra("validation_error").isNullOrBlank())
    }
    AlertDialog(onDismissRequest={vm.cancel();playback.stop();open=false},title={Text(stringResource(R.string.audiopoc_open))},
        text={
            Column(Modifier.heightIn(max=580.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.audiopoc_guide))
                Text(stringResource(R.string.audiopoc_limits,(AudioCapabilities.MAX_INPUT_BYTES/1048576).toInt(),
                    (AudioCapabilities.MAX_INPUT_BYTES/1_000_000).toInt(),(AudioCapabilities.LOCAL_MAX_US/1_000_000).toInt(),
                    (AudioCapabilities.WHATSAPP_MAX_US/1_000_000).toInt(),AudioCapabilities.WHATSAPP_MAX_BYTES.toInt()))
                TextButton(onClick={details=!details}) { Text(stringResource(R.string.audiopoc_details)) }
                if(details) Text(stringResource(R.string.audiopoc_technical,(AudioCapabilities.LOCAL_MAX_BYTES/1048576).toInt(),
                    (AudioCapabilities.RECOMMENDED_BYTES/1000).toInt(),AudioCapabilities.MAX_CHANNELS,AudioCapabilities.MAX_INPUT_RATE/1000))
                Button(enabled=!state.busy,onClick={playback.stop();ready=false;playing=false;picker.launch(AudioCapabilities.inputMimes)}) { Text(stringResource(R.string.audiopoc_choose)) }
                if(state.recording) {
                    Text(stringResource(R.string.audiopoc_recording,state.recordedUs/1_000_000.0))
                    Button(onClick=vm::stopRecording) { Text(stringResource(R.string.audiopoc_stop_record)) }
                } else TextButton(enabled=!state.busy,onClick={playback.stop();playing=false;ready=false;permission.launch(Manifest.permission.RECORD_AUDIO)}) { Text(stringResource(R.string.audiopoc_record)) }
                if(state.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.audiopoc_working))
                    state.progress?.let { Text(stringResource(R.string.audiopoc_progress,it.completedUs/1_000_000.0,it.totalUs/1_000_000.0)) }
                    TextButton(onClick=vm::cancel) { Text(stringResource(R.string.audiopoc_cancel)) }
                }
                state.info?.let { info ->
                    if(info.hasVideo) Text(stringResource(R.string.audiopoc_video))
                    info.tracks.forEach { track ->
                        if(info.tracks.size>1) FilterChip(state.track==track.index,{playback.stop();vm.chooseTrack(track.index)},
                            enabled=!state.busy,label={Text(stringResource(R.string.audiopoc_track,track.index+1,track.durationUs/1_000_000.0))})
                        else Text(stringResource(R.string.audiopoc_track,track.index+1,track.durationUs/1_000_000.0))
                    }
                    val track = info.tracks.single { it.index==state.track }
                    state.selection?.let { selection ->
                        var range by remember(selection.startUs,selection.endUs) { mutableStateOf(selection.startUs/1_000_000f..selection.endUs/1_000_000f) }
                        Text(stringResource(R.string.audiopoc_selection,range.start.toDouble(),range.endInclusive.toDouble()))
                        val rangeLabel=stringResource(R.string.audiopoc_range)
                        RangeSlider(range,{range=it},enabled=!state.busy,valueRange=0f..(track.durationUs/1_000_000f),
                            modifier=Modifier.semantics { contentDescription=rangeLabel },
                            onValueChangeFinished={
                                playback.stop();ready=false;playing=false
                                val from=(range.start*1_000_000).toLong().coerceIn(0,track.durationUs-1)
                                val to=(range.endInclusive*1_000_000).toLong().coerceIn(from+1,track.durationUs)
                                vm.select(selection.copy(startUs=from,endUs=to))
                            })
                        var gain by remember(selection.gain) { mutableFloatStateOf(selection.gain) }
                        val gainLabel=stringResource(R.string.audiopoc_gain,gain*100.0)
                        Text(gainLabel)
                        Slider(gain,{gain=it},enabled=!state.busy,valueRange=0f..2f,
                            modifier=Modifier.semantics { contentDescription=gainLabel },
                            onValueChangeFinished={playback.stop();ready=false;playing=false;vm.select(selection.copy(gain=gain))})
                        Row { Checkbox(selection.normalize,{vm.select(selection.copy(normalize=it))},enabled=!state.busy); Text(stringResource(R.string.audiopoc_normalize)) }
                        if(details) {
                            var offset by remember(selection.offsetUs) { mutableFloatStateOf(selection.offsetUs/1_000_000f) }
                            Text(stringResource(R.string.audiopoc_offset,offset.toDouble()))
                            val offsetLabel=stringResource(R.string.audiopoc_offset_accessibility)
                            Slider(offset,{offset=it},enabled=!state.busy,valueRange=-2f..2f,
                                modifier=Modifier.semantics { contentDescription=offsetLabel },
                                onValueChangeFinished={playback.stop();ready=false;playing=false;vm.select(selection.copy(offsetUs=(offset*1_000_000).toLong()))})
                        }
                        TextButton(enabled=!state.busy,onClick={playback.stop();playing=false;vm.process()}) { Text(stringResource(R.string.audiopoc_preview)) }
                        Button(enabled=!state.busy,onClick={playback.stop();playing=false;vm.process(SoundEncoding.OPUS)}) { Text(stringResource(R.string.audiopoc_encode)) }
                        if(details) TextButton(enabled=!state.busy,onClick={playback.stop();playing=false;vm.process(SoundEncoding.AAC)}) { Text(stringResource(R.string.audiopoc_m4a)) }
                    }
                }
                state.result?.let { result ->
                    Text(stringResource(R.string.audiopoc_result,result.durationUs/1_000_000.0,result.file.length()))
                    val waveLabel=stringResource(R.string.audiopoc_wave)
                    Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription=waveLabel }) {
                        result.waveform.forEachIndexed { i,value ->
                            val x=size.width*i/result.waveform.size
                            drawLine(Color(0xff268477),Offset(x,size.height*(1-value)/2),Offset(x,size.height*(1+value)/2),2f)
                        }
                    }
                    TextButton(enabled=!state.busy,onClick={
                        if(playing) { playback.pause();playing=false }
                        else if(ready) { playback.play();playing=playback.playing }
                        else playback.open(result.file,onReady={ready=true;playback.play();playing=playback.playing})
                    }) { Text(stringResource(if(playing) R.string.audiopoc_pause else R.string.audiopoc_play)) }
                    Text(stringResource(R.string.audiopoc_position,position/1_000_000.0))
                    val seekLabel=stringResource(R.string.audiopoc_seek)
                    Slider(position.toFloat().coerceIn(0f,result.durationUs.toFloat()),{position=it.toLong();playback.seek(position)},
                        enabled=ready&&!state.busy,valueRange=0f..result.durationUs.toFloat(),
                        modifier=Modifier.semantics { contentDescription=seekLabel })
                }
                Text(stringResource(R.string.audiopoc_fixture_notice))
                Button(enabled=!state.busy,onClick={playback.stop();playing=false;vm.prepare()}) { Text(stringResource(R.string.audiopoc_prepare)) }
                if(state.prepared) Text(stringResource(if(state.aac) R.string.audiopoc_ready_aac else R.string.audiopoc_ready_opus))
                Text(stringResource(R.string.audiopoc_client_notice))
                TextButton(enabled=!state.busy,onClick=vm::refresh) { Text(stringResource(R.string.audiopoc_refresh)) }
                if(state.pending!=null) {
                    Text(stringResource(R.string.audiopoc_pending))
                    TextButton(onClick=vm::forgetPending) { Text(stringResource(R.string.audiopoc_pending_clear)) }
                }
                SoundPocStore.ids.forEachIndexed { index,id ->
                    Text(stringResource(if(index==1) R.string.audiopoc_pack_animated else R.string.audiopoc_pack_static),style=MaterialTheme.typography.titleSmall)
                    LabClient.entries.forEach { client ->
                        val label=stringResource(if(client==LabClient.CONSUMER) R.string.audiopoc_consumer else R.string.audiopoc_business)
                        Text(label)
                        val key=client.name+":"+id
                        state.observations[key]?.let { observation ->
                            val status=stringResource(when(observation.state) {
                                PackState.ADDED->R.string.audiopoc_added
                                PackState.NOT_ADDED->R.string.audiopoc_not_added
                                PackState.UNAVAILABLE->R.string.audiopoc_absent
                                PackState.UNKNOWN->R.string.audiopoc_unknown
                            })
                            Text(stringResource(R.string.audiopoc_observation,status,observation.clientVersion?:stringResource(R.string.audiopoc_unknown),
                                java.text.DateFormat.getDateTimeInstance().format(java.util.Date(observation.at))))
                        }
                        TextButton(enabled=state.prepared&&!state.busy&&state.pending==null&&state.observations[key]?.state!=PackState.UNAVAILABLE,
                            onClick={vm.launch(client,id) { external.launch(it) }}) { Text(stringResource(R.string.audiopoc_add,label)) }
                        state.outcomes[key]?.let { Text(stringResource(when(it) {
                            0->R.string.audiopoc_return_unknown;1->R.string.audiopoc_return_cancel;2->R.string.audiopoc_return_rejected
                            else->R.string.audiopoc_return_failed
                        })) }
                    }
                }
                if(state.cancelled) Text(stringResource(R.string.audiopoc_cancelled))
                state.error?.let { Text(stringResource(audioMessage(it)),color=MaterialTheme.colorScheme.error) }
            }
        },confirmButton={TextButton(onClick={vm.cancel();playback.stop();open=false}) { Text(stringResource(R.string.close)) }})
}
private fun audioMessage(issue:AudioIssue)=when(issue) {
    AudioIssue.ACCESS->R.string.audiopoc_error_access;AudioIssue.FORMAT->R.string.audiopoc_error_format
    AudioIssue.CORRUPT->R.string.audiopoc_error_corrupt;AudioIssue.CODEC->R.string.audiopoc_error_codec
    AudioIssue.NO_AUDIO->R.string.audiopoc_error_no_audio;AudioIssue.DURATION->R.string.audiopoc_error_duration
    AudioIssue.TOO_LARGE->R.string.audiopoc_error_size;AudioIssue.RESOURCES->R.string.audiopoc_error_resources
    AudioIssue.MICROPHONE->R.string.audiopoc_error_mic;AudioIssue.PERMISSION->R.string.audiopoc_error_permission
    AudioIssue.PROCESSING->R.string.audiopoc_error_processing
}
