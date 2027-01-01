package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.ui.*

/** Una superficie principal; las posiciones siempre vienen del VM/reproductor existente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorPlaybackControls(
    project: EditorProject, state: EditorUiState, enabled: Boolean, timelineExpanded: Boolean,
    onPlay: () -> Unit, onSeek: (Long) -> Unit, onRepeat: (Boolean) -> Unit, onTimeline: () -> Unit,
) {
    val media = editorMediaPresentation(project, state)
    if (!media.temporal) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.testTag("editor_main_playback")) {
        Column(Modifier.padding(horizontal = AppSpacing.medium)) {
            Text(stringResource(R.string.media_sticker), style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                IconButton(enabled = enabled, onClick = onPlay, modifier = Modifier.testTag("editor_main_play")) {
                    Icon(if(media.preparing) AppIcons.Close else if(media.playing) EditorStudioIcons.Pause else AppIcons.Motion, stringResource(when {
                        media.preparing -> R.string.media_preparing
                        media.playing -> R.string.media_pause
                        else -> R.string.media_play
                    }))
                }
                Text(if(media.preparing) stringResource(R.string.media_preparing_state)
                    else if (media.positionUs == null) stringResource(R.string.media_candidate_position)
                    else stringResource(R.string.media_position, media.positionUs / 1_000_000.0, media.durationUs / 1_000_000.0),
                    style = MaterialTheme.typography.labelSmall)
                if (project.animation != null) IconButton(
                    enabled = !state.busy && state.soundTool == null && enabled,
                    onClick = onTimeline, modifier = Modifier.testTag("editor_timeline_toggle"),
                ) { Icon(AppIcons.Back, stringResource(if (timelineExpanded) R.string.media_collapse_timeline else R.string.media_expand_timeline), Modifier.rotate(if(timelineExpanded) 90f else 270f)) }
                EditorRepeatControl(project,state,enabled && state.soundTool==null,onRepeat)
            }
            if (media.positionUs == null) Text(stringResource(R.string.media_cycle_duration, media.durationUs / 1_000_000.0),
                style = MaterialTheme.typography.labelSmall)
            if (media.durationUs > 0) {
                var at by remember(project.id, media.positionUs) { mutableFloatStateOf((media.positionUs ?: 0).toFloat()) }
                val description = stringResource(R.string.media_seek)
                Slider(at.coerceIn(0f, media.durationUs.toFloat()), { at = it },
                    valueRange = 0f..media.durationUs.toFloat(),
                    enabled = enabled && media.positionUs != null && !media.preparing,
                    onValueChangeFinished = { onSeek(at.toLong()) },
                    modifier = Modifier.heightIn(min = AppDimensions.minimumTouchTarget)
                        .testTag("editor_main_seek").semantics { contentDescription = description })
            }
        }
    }
}

@Composable
internal fun EditorRepeatControl(project: EditorProject, state: EditorUiState, enabled: Boolean, onRepeat: (Boolean) -> Unit) {
    val media = editorMediaPresentation(project, state)
    Row(Modifier.heightIn(min = AppDimensions.minimumTouchTarget)
        .toggleable(media.repeat, enabled = enabled, role = Role.Checkbox, onValueChange = onRepeat),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(media.repeat, null, enabled = enabled)
        Text(stringResource(R.string.media_repeat), style = MaterialTheme.typography.labelSmall)
    }
}
