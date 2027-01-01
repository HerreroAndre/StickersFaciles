package com.dmc.stickersfaciles.feature.editor

enum class EditorToolGroup { ADJUST, BACKGROUND, TEXT, EMOJI, SOUND, MORE }

fun editorToolGroup(tool: Int): EditorToolGroup? = when (tool) {
    0, 1, 2 -> EditorToolGroup.ADJUST
    3 -> EditorToolGroup.BACKGROUND
    4 -> EditorToolGroup.TEXT
    5 -> EditorToolGroup.EMOJI
    10 -> EditorToolGroup.SOUND
    6, 7, 8, 9 -> EditorToolGroup.MORE
    else -> null
}

/** Solo presentación. No contiene recetas ni aplica/cancela operaciones al plegar. */
data class EditorWorkspaceState(val tool: Int = -1, val expanded: Boolean = true) {
    val cropping get() = tool == 0
    fun canSelect(next: Int, animated: Boolean, busy: Boolean, soundPending: Boolean): Boolean =
        next in 0..10 && (animated || next !in 8..9) && !busy &&
            (!cropping || next == 0) && (!soundPending || next == 10)
    fun select(next: Int, animated: Boolean, busy: Boolean, soundPending: Boolean): EditorWorkspaceState =
        if (canSelect(next, animated, busy, soundPending)) copy(tool = next, expanded = true) else this
    fun togglePanel() = copy(expanded = !expanded)
    fun reveal() = copy(expanded = true)
    fun finishCrop() = if (cropping) copy(tool = -1, expanded = false) else this
}

fun editorDefaultTool(group: EditorToolGroup): Int = when (group) {
    EditorToolGroup.ADJUST -> 1
    EditorToolGroup.BACKGROUND -> 3
    EditorToolGroup.TEXT -> 4
    EditorToolGroup.EMOJI -> 5
    EditorToolGroup.SOUND -> 10
    EditorToolGroup.MORE -> 6
}
