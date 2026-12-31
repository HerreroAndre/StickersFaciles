package com.dmc.stickersfaciles.feature.editor

import org.junit.Assert.*
import org.junit.Test

class CreatePresentationTest {
    @Test fun unifiedPickerKeepsAllExistingVisualFormatsAndNoAudioOnlyOrigin() {
        assertEquals(setOf("image/png", "image/jpeg", "image/webp", "image/gif", "video/mp4"), visualInputMimeTypes().toSet())
        assertFalse(visualInputMimeTypes().any { it.startsWith("audio/") })
    }
    @Test fun newestDraftsAppearFirstWithoutRemovingDamagedOrRecoveredProjects() {
        val damaged = DraftEntry("damaged", null, 30, damaged = true)
        val recovered = DraftEntry("recovered", "Copia", 20, recovered = true)
        val ordinary = DraftEntry("ordinary", "Imagen", 10)
        assertEquals(listOf(damaged, recovered, ordinary), recentDrafts(listOf(ordinary, damaged, recovered)))
    }
    @Test fun draftPresentationKeepsIdentityStateAndVisualKind() {
        val entry = DraftEntry("id", "Animación", 9, recovered = true, animated = true)
        assertSame(entry, recentDrafts(listOf(entry)).single())
    }
    @Test fun equalDatesHaveStableOrderAndInputIsNotMutated() {
        val values = listOf(DraftEntry("b", "", 1), DraftEntry("a", "", 1))
        assertEquals(listOf("a", "b"), recentDrafts(values).map { it.id })
        assertEquals(listOf("b", "a"), values.map { it.id })
    }
    @Test fun noDraftsProducesAnEmptyState() { assertTrue(recentDrafts(emptyList()).isEmpty()) }
}
