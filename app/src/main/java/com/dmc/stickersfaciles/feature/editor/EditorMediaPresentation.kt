package com.dmc.stickersfaciles.feature.editor

/** Identifica qué contenido publica las posiciones del coordinador existente. No es un reloj. */
enum class EditorPlaybackTarget { STICKER, CANDIDATE }

data class EditorMediaPresentation(
    val temporal: Boolean,
    val durationUs: Long,
    val positionUs: Long?,
    val playing: Boolean,
    val preparing: Boolean,
    val repeat: Boolean,
)

fun editorMediaPresentation(project: EditorProject, state: EditorUiState): EditorMediaPresentation {
    val sound = project.sound != null
    val duration = SoundTimeline.durationUs(project)
    val position = if (state.playbackTarget == EditorPlaybackTarget.CANDIDATE || state.playbackPreparing) null
        else if (sound) state.soundPositionUs.coerceIn(0, duration)
        else project.animation?.let { a ->
            ((state.positionUs - a.selection.startUs).coerceAtLeast(0) / a.selection.speedPermille * 1000 +
                (state.positionUs - a.selection.startUs).coerceAtLeast(0) % a.selection.speedPermille * 1000 / a.selection.speedPermille)
                .coerceIn(0, duration)
        } ?: 0L
    return EditorMediaPresentation(project.animation != null || sound, duration, position,
        state.playing && state.playbackTarget == EditorPlaybackTarget.STICKER,
        state.playbackPreparing && state.playbackTarget == EditorPlaybackTarget.STICKER,
        if (sound) state.soundRepeat else project.animation?.selection?.loops == 0)
}

/** Traducción de UI a las APIs existentes; conserva selección, velocidad y límites del dominio. */
fun editorVisualSeekUs(project: EditorProject, outputUs: Long): Long =
    SoundTimeline.visualUs(project, outputUs.coerceIn(0, SoundTimeline.durationUs(project)))

data class CandidateWaveMarkers(val from: Float, val to: Float, val playhead: Float?)
fun candidateWaveMarkers(sound: SoundEdit, resultDurationUs: Long, state: EditorUiState): CandidateWaveMarkers {
    val plan = sound.selection.plan(sound.track.durationUs, com.dmc.stickersfaciles.feature.editor.audio.AudioTarget.LOCAL)
    val duration = resultDurationUs.coerceAtLeast(1)
    return CandidateWaveMarkers(
        (plan.leadUs.toFloat() / duration).coerceIn(0f, 1f),
        ((resultDurationUs - plan.tailUs).toFloat() / duration).coerceIn(0f, 1f),
        if (state.playbackTarget == EditorPlaybackTarget.CANDIDATE && !state.playbackPreparing)
            (state.soundPositionUs.toFloat() / duration).coerceIn(0f, 1f) else null,
    )
}
