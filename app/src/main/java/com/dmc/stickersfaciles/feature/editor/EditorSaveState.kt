package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.whatsapp.export.domain.SoundExportAvailability
import kotlinx.coroutines.sync.Mutex

enum class EditorSaveDestination { LIBRARY, EXPORT }

data class EditorSaveForm(
    val name: String = "",
    val favorite: Boolean = false,
    val tags: Set<String> = emptySet(),
    val packs: Set<String> = emptySet(),
    val organizationExpanded: Boolean = false,
    val advancedExpanded: Boolean = false,
)

data class EditorSaveRequest(val projectId: String, val form: EditorSaveForm, val destination: EditorSaveDestination)
data class EditorSaveReceipt(val projectId: String, val stickerId: String, val name: String, val destination: EditorSaveDestination) {
    fun savedState() = arrayListOf(projectId, stickerId, name, destination.name)
    companion object {
        fun restore(values: List<String>?): EditorSaveReceipt? = values?.takeIf { it.size == 4 }?.let {
            runCatching { EditorSaveReceipt(it[0], it[1], it[2], EditorSaveDestination.valueOf(it[3])) }.getOrNull()
        }
    }
}

data class DraftSaveStamp(val projectId: String, val revision: Long) {
    fun matches(project: EditorProject?) = project?.id == projectId && project.revision == revision
}

fun editorCanSave(state: EditorUiState): Boolean = state.project != null && !state.busy &&
    !state.rendering && state.soundTool == null && state.project.animation?.localCompatible != false

fun editorCanSaveAndExport(state: EditorUiState, exportAvailable: Boolean = true): Boolean =
    exportAvailable && editorCanSave(state) && SoundExportAvailability.canPublish(state.project?.sound != null)

/**
 * A confirmed identity survives a failed exit. Retrying only completes that exit.
 * The mutex covers both persistence and delivery; duplicate UI callbacks cannot save or navigate twice.
 * This is session/navigation state, never part of a recipe or a draft file.
 */
class EditorSaveContinuation(initial: EditorSaveReceipt? = null) {
    var receipt: EditorSaveReceipt? = initial; private set
    private val gate = Mutex()
    private var delivered = false

    suspend fun run(
        request: EditorSaveRequest,
        commit: suspend (EditorSaveRequest) -> String,
        onConfirmed: (EditorSaveReceipt) -> Unit,
        close: suspend () -> Boolean,
        onCompleted: (EditorSaveReceipt) -> Unit,
    ) {
        if (!gate.tryLock()) return
        try {
            if (delivered) return
            val confirmed = receipt ?: EditorSaveReceipt(request.projectId, commit(request),
                request.form.name, request.destination).also { receipt = it; onConfirmed(it) }
            check(confirmed.projectId == request.projectId)
            if (!close()) return
            delivered = true
            receipt = null
            onCompleted(confirmed)
        } finally { gate.unlock() }
    }
}
