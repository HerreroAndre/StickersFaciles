package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.audio.AudioResult

/** Datos de AudioResult del motor. Las marcas están en el tiempo del resultado preparado. */
@Composable
internal fun CandidateWaveform(sound: SoundEdit, result: AudioResult, state: EditorUiState) {
    val marks = candidateWaveMarkers(sound, result.durationUs, state)
    val color = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.surfaceContainerLow
    val marker = MaterialTheme.colorScheme.onSurface
    val playhead = MaterialTheme.colorScheme.tertiary
    val label = stringResource(R.string.sound_wave)
    val positionLabel = marks.playhead?.let {
        stringResource(R.string.media_wave_position, state.soundPositionUs.coerceAtMost(result.durationUs) / 1_000_000.0)
    }
    Text(stringResource(R.string.media_wave_result), style = MaterialTheme.typography.bodySmall)
    if (result.waveform.isEmpty()) Text(stringResource(R.string.media_wave_missing))
    else Canvas(Modifier.fillMaxWidth().height(64.dp).testTag("editor_candidate_wave")
        .semantics { contentDescription = label; positionLabel?.let { stateDescription = it } }) {
        drawRect(background)
        drawRect(color.copy(alpha = .10f), Offset(size.width * marks.from, 0f),
            Size(size.width * (marks.to - marks.from).coerceAtLeast(0f), size.height))
        result.waveform.forEachIndexed { i, value ->
            val x = size.width * i / result.waveform.size
            drawLine(color, Offset(x, size.height * (1 - value) / 2), Offset(x, size.height * (1 + value) / 2), 2f)
        }
        listOf(marks.from, marks.to).forEach { x ->
            drawLine(marker, Offset(size.width * x, 0f), Offset(size.width * x, size.height), 2f)
        }
        marks.playhead?.let { x ->
            drawLine(playhead, Offset(size.width * x, 0f), Offset(size.width * x, size.height), 3f)
            drawCircle(playhead, 4.dp.toPx(), Offset(size.width * x, size.height / 2))
        }
    }
}
