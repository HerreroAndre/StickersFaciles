package com.dmc.stickersfaciles.feature.editor

/** Filtro del selector del SO, no sustituye la inspección del contenido del repositorio. */
fun visualInputMimeTypes(): Array<String> = arrayOf("image/png", "image/jpeg", "image/webp", "image/gif", "video/mp4")
fun recentDrafts(entries: List<DraftEntry>): List<DraftEntry> = entries.sortedWith(
    compareByDescending<DraftEntry> { it.modified }.thenBy { it.id },
)
