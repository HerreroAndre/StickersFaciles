package com.dmc.stickersfaciles.feature.editor

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class SoftMaskTest {
    private fun project(files: DraftFiles): EditorProject {
        val id = UUID.randomUUID().toString()
        val hash = files.create(id, ByteArrayInputStream(byteArrayOf(1, 2, 3)))
        return EditorProject(id, "", hash, 10, 20, "image/png", 1, 1, 0, EditRecipe())
    }
    @Test fun softMaskRoundTripAndDefensiveCopy() {
        val pixels = byteArrayOf(0, 127, -1)
        val mask = SoftMask(3, 1, pixels)
        pixels[0] = -1
        assertArrayEquals(byteArrayOf(0, 127, -1), SoftMask.decode(mask.encode()).pixels())
        val copy = mask.pixels(); copy[1] = 0
        assertEquals(127, mask.pixels()[1].toInt())
    }
    @Test fun originalAlphaIsNeverIncreased() {
        val mask = SoftMask(3, 1, byteArrayOf(0, 127, -1))
        for (a in 0..255) for (i in 0..2) assertTrue(mask.combinedAlpha(a, i) <= a)
        assertEquals(0, mask.combinedAlpha(0, 2))
        assertEquals(128, mask.combinedAlpha(128, 2))
        assertEquals(63, mask.combinedAlpha(128, 1))
    }
    @Test fun maskAndRecipeVersionTwoSurviveReopen() {
        val root = Files.createTempDirectory("mask-draft").toFile()
        try {
            val files = DraftFiles(root); val p = project(files); files.save(p)
            val original = files.original(p.id).readBytes()
            val ref = files.saveMask(p.id, SoftMask(2, 1, byteArrayOf(0, -1)))
            val next = p.copy(recipe = p.recipe.copy(mask = ref), revision = 1)
            files.save(next)
            assertEquals(next, DraftFiles(root).load(p.id).first)
            assertArrayEquals(original, files.original(p.id).readBytes())
            assertArrayEquals(byteArrayOf(0, -1), files.readMask(p.id, ref).pixels())
            assertEquals(1, java.nio.ByteBuffer.wrap(DraftCodec.encode(p)).getInt(4))
            assertEquals(2, java.nio.ByteBuffer.wrap(DraftCodec.encode(next)).getInt(4))
        } finally { root.deleteRecursively() }
    }
    @Test fun corruptMaskRecoversPreviousRecipe() {
        val root = Files.createTempDirectory("mask-recovery").toFile()
        try {
            val files = DraftFiles(root); val p = project(files); files.save(p)
            val ref = files.saveMask(p.id, SoftMask(1, 1, byteArrayOf(-1)))
            files.save(p.copy(recipe = p.recipe.copy(mask = ref), revision = 1))
            File(files.directory(p.id), "masks/" + ref.hash + ".bin").writeBytes(byteArrayOf(0))
            val recovered = files.load(p.id)
            assertTrue(recovered.second); assertEquals(p, recovered.first)
            // A bad current recipe must not replace the valid backup.
            files.save(p.copy(revision = 2))
            assertEquals(p.copy(revision = 2), files.load(p.id).first)
        } finally { root.deleteRecursively() }
    }
    @Test fun missingResourceCannotReplaceSavedDraft() {
        val root = Files.createTempDirectory("mask-missing").toFile()
        try {
            val files = DraftFiles(root); val p = project(files); files.save(p)
            try { files.save(p.copy(recipe = p.recipe.copy(mask = EditMaskRef("0".repeat(64), 1, 1)))); fail() }
            catch (_: IllegalArgumentException) { }
            assertEquals(p, files.load(p.id).first)
        } finally { root.deleteRecursively() }
    }
    @Test fun historySharesMaskResourcesAndPreservesOtherEdits() {
        val ref = EditMaskRef("a".repeat(64), 2, 2)
        val original = EditRecipe(angle = 90f, flipX = true)
        val history = EditHistory(original)
        val masked = original.copy(mask = ref)
        history.commit(masked)
        val retouched = masked.copy(strokes = listOf(MaskStroke(true, .1f, .5f, listOf(EditPoint(.5f, .5f)))))
        history.commit(retouched)
        assertEquals(masked, history.undo()); assertEquals(original, history.undo())
        assertEquals(masked, history.redo()); assertEquals(retouched, history.redo())
    }
    @Test(expected = IllegalArgumentException::class)
    fun invalidDimensionsRejected() { SoftMask.decode(java.nio.ByteBuffer.allocate(17).putInt(0x53464d4b).putInt(1).putInt(Int.MAX_VALUE).putInt(2).put(0).array()) }
}
