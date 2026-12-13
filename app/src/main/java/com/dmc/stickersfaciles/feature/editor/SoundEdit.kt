package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.audio.*

/** Immutable original stored by hash inside the owning draft, independent of the visual kind. */
data class SoundEdit(val hash: String, val bytes: Long, val track: AudioTrackInfo,
    val selection: AudioSelection, val fromVideo: Boolean = false) {
    val resourceId get() = hash
    val durationUs get() = selection.plan(track.durationUs, AudioTarget.LOCAL).durationUs
    fun validate() {
        require(hash.matches(Regex("[a-f0-9]{64}")) && bytes in 1..AudioCapabilities.MAX_INPUT_BYTES)
        require(track.index in 0 until AudioCapabilities.MAX_TRACKS && track.mime in AudioCapabilities.decoderMimes)
        require(track.rate in AudioCapabilities.MIN_INPUT_RATE..AudioCapabilities.MAX_INPUT_RATE && track.channels in 1..AudioCapabilities.MAX_CHANNELS && track.startUs >= 0)
        selection.plan(track.durationUs, AudioTarget.LOCAL)
    }
    companion object {
        fun initial(hash: String, bytes: Long, track: AudioTrackInfo, fromVideo: Boolean = false,
            visualStartUs: Long = 0, videoPtsUs: Long = 0): SoundEdit {
            // Track times are relative to their first PTS. Preserve the common source clock explicitly.
            require(track.durationUs>0)
            val relative = Math.subtractExact(Math.addExact(visualStartUs,videoPtsUs),track.startUs)
            if(fromVideo && relative>=track.durationUs) throw AudioFailure(AudioIssue.NO_AUDIO)
            if(fromVideo && relative<=-AudioCapabilities.LOCAL_MAX_US) throw AudioFailure(AudioIssue.DURATION)
            val start = if (fromVideo) relative.coerceAtLeast(0).coerceAtMost(track.durationUs - 1) else 0
            val lead = if (fromVideo) (-relative).coerceIn(0, AudioCapabilities.LOCAL_MAX_US - 1) else 0
            val end = minOf(track.durationUs, start + AudioCapabilities.LOCAL_MAX_US - lead)
            return SoundEdit(hash, bytes, track, AudioSelection(start, end, offsetUs = lead), fromVideo).also { it.validate() }
        }
    }
}
data class EditorEdit(val visual: EditRecipe, val animation: AnimatedEdit?, val sound: SoundEdit?) {
    fun validate() { visual.validate(); animation?.validate(); sound?.validate() }
}
/** One forty-state history for all tools. Resources are immutable references, never copies per gesture. */
class EditorHistory(initial: EditorEdit) {
    private val undo = ArrayDeque<EditorEdit>()
    private val redo = ArrayDeque<EditorEdit>()
    var current = initial; private set
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    fun commit(next: EditorEdit) {
        next.validate()
        if (next == current) return
        undo.addLast(current); while (undo.size > 40) undo.removeFirst()
        current = next; redo.clear()
    }
    fun undo() { if (canUndo) { redo.addLast(current); current = undo.removeLast() } }
    fun redo() { if (canRedo) { undo.addLast(current); current = redo.removeLast() } }
}
/** Complete local cycle holds the last visual until both media end. Loop repeats the complete cycle. */
object SoundTimeline {
    fun durationUs(project: EditorProject) = maxOf(project.sound?.durationUs ?: 0, project.animation?.resultMs?.times(1000) ?: 0)
    fun visualUs(project: EditorProject, outputUs: Long): Long {
        val a = project.animation ?: return 0
        val bounded=outputUs.coerceIn(0,maxOf(0,a.resultMs*1000))
        val source = a.selection.startUs + bounded / 1000 * a.selection.speedPermille +
            bounded % 1000 * a.selection.speedPermille / 1000
        return source.coerceIn(a.selection.startUs, a.selection.endUs - 1)
    }
}
