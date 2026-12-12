package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.animation.*

/** Only the recipe is persisted; frame indexes are rebuilt from the immutable source. */
data class AnimatedEdit(val durationUs: Long, val selection: AnimationSelection, val audioOmitted: Boolean = false) {
    fun validate() {
        require(durationUs > 0 && selection.startUs >= 0 && selection.endUs > selection.startUs && selection.endUs <= durationUs)
        require(selection.speedPermille in 250..4000 && selection.loops in 0..65535)
    }
    val resultMs get(): Long {
        val span=selection.endUs-selection.startUs
        return span/selection.speedPermille+(span%selection.speedPermille+selection.speedPermille/2)/selection.speedPermille
    }
    val localCompatible get() = resultMs in 1..AnimationCapabilities.LOCAL_MAX_DURATION_MS
    val whatsappCompatible get() = resultMs in 1..AnimationCapabilities.WHATSAPP_MAX_DURATION_MS
    companion object {
        fun initial(durationUs: Long, audio: Boolean = false) = AnimatedEdit(durationUs,
            AnimationSelection(0, minOf(durationUs, AnimationCapabilities.LOCAL_MAX_DURATION_MS * 1000)), audio)
    }
}

/** Bounded history uses recipes, never bitmaps or encoded animations. */
class AnimatedHistory(initial: Pair<EditRecipe, AnimatedEdit>) {
    private val undo = ArrayDeque<Pair<EditRecipe, AnimatedEdit>>()
    private val redo = ArrayDeque<Pair<EditRecipe, AnimatedEdit>>()
    var current = initial; private set
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    fun commit(next: Pair<EditRecipe, AnimatedEdit>) {
        next.first.validate(); next.second.validate()
        if (next == current) return
        undo.addLast(current); while (undo.size > 40) undo.removeFirst()
        current = next; redo.clear()
    }
    fun undo() { if (canUndo) { redo.addLast(current); current = undo.removeLast() } }
    fun redo() { if (canRedo) { undo.addLast(current); current = redo.removeLast() } }
}
