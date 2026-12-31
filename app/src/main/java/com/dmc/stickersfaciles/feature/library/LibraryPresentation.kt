package com.dmc.stickersfaciles.feature.library

import com.dmc.stickersfaciles.core.library.Library
import com.dmc.stickersfaciles.core.library.LibraryFilter
import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.core.library.StickerType
import com.dmc.stickersfaciles.core.settings.validLibraryColumns

data class StickerSelection(val active: Boolean = false, val ids: Set<String> = emptySet()) {
    fun toggle(id: String, multiple: Boolean = true): StickerSelection =
        StickerSelection(true, if (id in ids) ids - id else if (multiple) ids + id else setOf(id))
    fun toggleAll(visible: Set<String>): StickerSelection = StickerSelection(true,
        if (visible.isNotEmpty() && ids.containsAll(visible)) ids - visible else ids + visible)
    fun retain(eligible: Set<String>) = copy(ids = ids.intersect(eligible))
}

data class LibraryBrowserState(
    val filter: LibraryFilter = LibraryFilter(),
    val selection: StickerSelection = StickerSelection(),
) {
    fun visible(library: Library) = filter.apply(library)
    fun reconcile(library: Library) = copy(selection = selection.retain(visible(library).map { it.id }.toSet()))
    fun filtered(filter: LibraryFilter, library: Library) = copy(filter = filter).reconcile(library)

    // Solo valores Bundle compatibles; filtros y selección sobreviven navegación/recreación.
    fun saved(): List<String> = listOf(filter.query, filter.type?.name.orEmpty(),
        filter.favorites.toString(), filter.tagId.orEmpty(), filter.packId.orEmpty(),
        filter.soundOnly.toString(), selection.active.toString()) + selection.ids.toList()

    companion object {
        fun restore(values: List<String>): LibraryBrowserState {
            if (values.size < 7) return LibraryBrowserState()
            return LibraryBrowserState(
                LibraryFilter(values[0], StickerType.entries.firstOrNull { it.name == values[1] },
                    values[2] == "true", values[3].ifEmpty { null }, values[4].ifEmpty { null }, values[5] == "true"),
                StickerSelection(values[6] == "true", if (values[6] == "true") values.drop(7).toSet() else emptySet()),
            )
        }
    }
}

// Anchura del contenido, sin márgenes; una ventana excepcionalmente estrecha puede usar1columna.
fun libraryGridColumns(preferred: Int, contentWidthDp: Float, fontScale: Float): Int {
    val minimumCell = 96f * maxOf(1f, fontScale / 1.5f)
    return (1..validLibraryColumns(preferred)).lastOrNull {
        (contentWidthDp - (it - 1) * 8f) / it >= minimumCell
    } ?: 1
}

enum class AssignmentState { NONE, SOME, ALL }
fun assignmentState(ids: Set<String>, assigned: Set<String>): AssignmentState = when {
    ids.isEmpty() || ids.intersect(assigned).isEmpty() -> AssignmentState.NONE
    assigned.containsAll(ids) -> AssignmentState.ALL
    else -> AssignmentState.SOME
}

fun activeDetailSticker(library: Library, id: String?): Sticker? =
    library.stickers.firstOrNull { it.id == id && it.deletedAt == null }

fun canEditOrExport(sticker: Sticker): Boolean =
    sticker.deletedAt == null && sticker.type in setOf(StickerType.STATIC, StickerType.ANIMATED)
