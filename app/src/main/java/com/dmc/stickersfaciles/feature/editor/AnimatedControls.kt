package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.AppDimensions
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.animation.*

@Composable
fun AnimatedGuide() {
    var more by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.anim_ready))
    Text(stringResource(R.string.anim_guide,AnimationCapabilities.WHATSAPP_MAX_DURATION_MS/1000,AnimationCapabilities.WHATSAPP_MAX_BYTES,AnimationCapabilities.WHATSAPP_MAX_BYTES/1024))
    TextButton(onClick={more=!more}) { Text(stringResource(R.string.anim_more)) }
    if (more) {
        Text(stringResource(R.string.anim_input_limits,AnimationCapabilities.MAX_INPUT_BYTES/1_000_000.0,AnimationCapabilities.MAX_INPUT_BYTES,
            AnimationCapabilities.MAX_GIF_BYTES/1_000_000.0,AnimationCapabilities.MAX_GIF_BYTES,
            AnimationCapabilities.LOCAL_MAX_DURATION_MS/1000,AnimationCapabilities.LOCAL_MAX_BYTES/1_000_000.0,
            AnimationCapabilities.LOCAL_MAX_BYTES,AnimationCapabilities.LOCAL_MAX_SIDE,AnimationCapabilities.MAX_OUTPUT_FRAMES))
        Text(stringResource(R.string.anim_input_technical,AnimationCapabilities.MAX_VIDEO_PIXELS/1_000_000.0,AnimationCapabilities.MAX_GIF_PIXELS/1_000_000.0,AnimationCapabilities.MAX_TIMESTAMPS))
        Text(stringResource(R.string.anim_variants))
        Text(stringResource(R.string.anim_preview_notice))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimatedTimeline(p:EditorProject,state:EditorUiState,vm:EditorViewModel?,tool:Int,visible:Boolean = true) {
    val a=p.animation ?: return
    val s=a.selection
    var range by rememberSaveable(p.id,s.startUs,s.endUs,stateSaver=MediaRangeSaver) { mutableStateOf((s.startUs/1_000_000f)..(s.endUs/1_000_000f)) }
    var window by rememberSaveable(p.id) { mutableLongStateOf(0) }
    var precise by rememberSaveable(p.id) { mutableStateOf(false) }
    // Se conserva una sola instancia; plegar no vuelve a pedir la misma ventana.
    var requestedWindow by remember(p.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(window,p.id,visible) {
        if(visible && requestedWindow!=window) { vm?.thumbnails(window);requestedWindow=window }
    }
    Column(Modifier.fillMaxWidth().padding(AppSpacing.compact).testTag("editor_timeline_"+tool),verticalArrangement=Arrangement.spacedBy(AppSpacing.small)) {
        Text(stringResource(R.string.media_source_duration,a.durationUs/1_000_000.0),style=MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.anim_selection,s.startUs/1_000_000.0,s.endUs/1_000_000.0,a.resultMs/1000.0))
        Text(stringResource(R.string.media_selection_duration,(s.endUs-s.startUs)/1_000_000.0,a.resultMs/1000.0),style=MaterialTheme.typography.bodySmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            state.thumbnails.forEach { (time,image) ->
                TextButton(onClick={vm?.seek(time)},enabled=!state.busy && state.soundTool==null) {
                    Image(image.asImageBitmap(),stringResource(R.string.anim_thumbnail,time/1_000_000.0),Modifier.size(56.dp))
                }
            }
        }
        if(state.thumbnails.isEmpty()) Text(stringResource(R.string.media_frames_missing),style=MaterialTheme.typography.bodySmall)
        FlowRow {
            TextButton(enabled=window>0 && !state.busy,onClick={window=maxOf(0,window-30_000_000)}) { Text(stringResource(R.string.anim_previous_window)) }
            TextButton(enabled=window+30_000_000<a.durationUs && !state.busy,onClick={window+=30_000_000}) { Text(stringResource(R.string.anim_next_window)) }
        }
        val description=stringResource(R.string.anim_start_end)
        RangeSlider(range,{range=it},valueRange=0f..(a.durationUs/1_000_000f),enabled=!state.busy && state.soundTool==null,
            modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget).testTag("editor_animation_range").semantics { contentDescription=description },
            onValueChangeFinished={vm?.temporal((range.start*1_000_000).toLong(),minOf(a.durationUs,(range.endInclusive*1_000_000).toLong()),s.speedPermille)})
        TextButton(onClick={precise=!precise}) { Text(stringResource(R.string.media_animation_precision)) }
        Column(Modifier.heightIn(max=if(precise) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
            .clipToBounds().then(if(!precise) Modifier.clearAndSetSemantics {} else Modifier)) {
            FlowRow {
                listOf(R.string.anim_start_before to (-100_000L to 0L),R.string.anim_start_after to (100_000L to 0L),
                    R.string.anim_end_before to (0L to -100_000L),R.string.anim_end_after to (0L to 100_000L)).forEach { (label,offset) ->
                    TextButton(enabled=!state.busy && state.soundTool==null,onClick={
                        vm?.temporal((s.startUs+offset.first).coerceIn(0,a.durationUs-1),(s.endUs+offset.second).coerceIn(1,a.durationUs),s.speedPermille)
                    }) { Text(stringResource(label)) }
                }
            }
        }
        Text(stringResource(R.string.anim_speed),style=MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            val labels=androidx.compose.ui.res.stringArrayResource(R.array.anim_speed_labels)
            listOf(500,750,1000,1500,2000).forEachIndexed { index,speed ->
                FilterChip(s.speedPermille==speed,{vm?.temporal(s.startUs,s.endUs,speed)},enabled=!state.busy && state.soundTool==null,
                    label={Text(labels[index])},modifier=Modifier.heightIn(min=AppDimensions.minimumTouchTarget).testTag("editor_speed_"+speed))
            }
        }
        EditorRepeatControl(p,state,!state.busy && state.soundTool==null) {
            if(p.sound!=null) vm?.repeatSound(it) else vm?.temporalLoop(if(it) 0 else 1)
        }
        // Se conserva la repetición de receta animada, independiente del ciclo sonoro de preview.
        if(p.sound!=null) Row {
            Checkbox(s.loops==0,{vm?.temporalLoop(if(it) 0 else 1)},enabled=!state.busy && state.soundTool==null)
            Text(stringResource(R.string.anim_loop))
        }
        if (!a.localCompatible) Text(stringResource(R.string.anim_local_limit,AnimationCapabilities.LOCAL_MAX_DURATION_MS/1000),color=MaterialTheme.colorScheme.error)
        else if (!a.whatsappCompatible) Text(stringResource(R.string.anim_wa_limit,AnimationCapabilities.WHATSAPP_MAX_DURATION_MS/1000))
        if (a.audioOmitted && p.sound==null) Text(stringResource(R.string.anim_audio),style=MaterialTheme.typography.labelSmall)
    }
}

fun animatedError(issue:AnimationIssue) = when(issue) {
    AnimationIssue.INACCESSIBLE->R.string.anim_error_access
    AnimationIssue.CORRUPT->R.string.anim_error_corrupt
    AnimationIssue.FORMAT->R.string.anim_error_format
    AnimationIssue.CODEC->R.string.anim_error_codec
    AnimationIssue.DURATION->R.string.anim_error_duration
    AnimationIssue.RESOURCES->R.string.anim_error_resources
    AnimationIssue.TOO_LARGE,AnimationIssue.SHORTEN_SELECTION->R.string.anim_error_shorten
}
