package com.dmc.stickersfaciles.feature.editor

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InterruptedIOException
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class EditorLogicTest {
    private fun project() = EditorProject(UUID.randomUUID().toString(), "Edición ágil 👩‍👩‍👧‍👦", "a".repeat(64),
        1200, 800, "image/png", 1, 2, 0, EditRecipe(width = 1200, height = 800))
    private fun rejected(block: () -> Unit) { try { block(); fail("Expected invalid input") } catch (_: IllegalArgumentException) {} }

    @Test fun combinedGeometryHasInvertibleCoordinatesWithPadding() {
        for (angle in listOf(-90f, 0f, 37f, 180f)) for (flip in listOf(false, true)) {
            val r = EditRecipe(EditCrop(.1f, .2f, .8f, .9f), angle, flip, !flip, 600, 900, border = .06f)
            for (point in listOf(EditPoint(.1f, .2f), EditPoint(.45f, .55f), EditPoint(.8f, .9f))) {
                val mapped = EditGeometry.map(point, r, 1200, 800)
                val restored = EditGeometry.map(mapped, r, 1200, 800, true)
                assertEquals(point.x, restored.x, .00001f); assertEquals(point.y, restored.y, .00001f)
                assertTrue(mapped.x in 0f..1f && mapped.y in 0f..1f)
            }
        }
    }
    @Test fun quarterTurnAndMirrorKeepCenterAndReverseAxes() {
        val center = EditGeometry.map(EditPoint(.5f, .5f), EditRecipe(angle = 90f, flipX = true), 800, 400)
        assertEquals(.5f, center.x, .00001f); assertEquals(.5f, center.y, .00001f)
        val edge = EditGeometry.map(EditPoint(1f, .5f), EditRecipe(flipX = true), 800, 400)
        assertEquals(0f, edge.x, .00001f)
    }
    @Test fun proportionalCropUsesSourceAspectAndRemainsInsideSelection() {
        val input = EditCrop(.1f, .2f, .9f, .8f)
        for (ratio in listOf(1f, 1.5f)) {
            val c = EditGeometry.proportionalCrop(input, ratio, 1200, 800)
            assertTrue(c.valid())
            assertEquals(ratio, (c.right - c.left) * 1200 / ((c.bottom - c.top) * 800), .0001f)
            assertTrue(c.left >= input.left && c.top >= input.top && c.right <= input.right && c.bottom <= input.bottom)
        }
    }
    @Test fun resolutionBudgetRetainsSmallImagesAndBoundsHugeImages() {
        assertEquals(320 to 240, EditGeometry.dimensions(320, 240))
        for ((w, h) in listOf(10000 to 10000, 100000 to 1, 1 to 100000, 8192 to 4096)) {
            val (a, b) = EditGeometry.dimensions(w, h)
            assertTrue(a in 16..4096 && b in 16..4096 && a.toLong() * b <= EditRecipe.MAX_PIXELS)
        }
        rejected { EditGeometry.dimensions(0, 1) }
    }
    @Test fun invalidGeometryAndNonFiniteCoordinatesAreRejected() {
        assertFalse(EditCrop(right = 0f).valid()); assertFalse(EditCrop(left = Float.NaN).valid())
        rejected { EditRecipe(width = 4096, height = 4096).validate() }
        rejected { EditRecipe(angle = Float.POSITIVE_INFINITY).validate() }
        rejected { EditRecipe(strokes = listOf(MaskStroke(false, .1f, .5f, listOf(EditPoint(-1f, .5f))))).validate() }
    }
    @Test fun historyGroupsWholeStrokeAndSupportsRedoThenBranch() {
        val initial = EditRecipe()
        val stroke = MaskStroke(false, .1f, .5f, listOf(EditPoint(.2f, .2f), EditPoint(.4f, .4f)))
        val h = EditHistory(initial)
        h.commit(initial.copy(strokes = listOf(stroke)))
        assertEquals(initial, h.undo()); assertTrue(h.canRedo)
        assertEquals(listOf(stroke), h.redo().strokes)
        h.undo(); h.commit(initial.copy(flipY = true))
        assertFalse(h.canRedo); assertTrue(h.current.flipY)
    }
    @Test fun historyIsBoundedWithoutDuplicatingBitmapsOrNoOpEntries() {
        val h = EditHistory(EditRecipe())
        h.commit(h.current); assertFalse(h.canUndo)
        repeat(60) { h.commit(h.current.copy(angle = (it + 1).toFloat())) }
        var count = 0
        while (h.canUndo) { h.undo(); count++ }
        assertEquals(40, count); assertEquals(20f, h.current.angle)
    }
    @Test fun layersKeepOrderAndIndependentIdentityAcrossHistory() {
        val a = EditLayer(UUID.randomUUID().toString(), LayerKind.TEXT, "España", bold = true, font = 2)
        val b = a.copy(id = UUID.randomUUID().toString(), kind = LayerKind.EMOJI, text = "👍🏽")
        val h = EditHistory(EditRecipe(layers = listOf(a, b)))
        h.commit(h.current.copy(layers = listOf(b, a.copy(angle = 32f, x = .2f))))
        assertEquals(listOf(a, b), h.undo().layers)
        assertEquals(listOf(b.id, a.id), h.redo().layers.map { it.id })
        rejected { EditRecipe(layers = listOf(a, a)).validate() }
    }
    @Test fun alphaOutlineFollowsIsolatedPixelsAndPreservesHolesOutsideRadius() {
        val src = ByteArray(49); src[24] = 127
        val result = dilateAlpha(src, 7, 7, 1)
        assertEquals(9, result.count { it.toInt() != 0 })
        assertEquals(127, result[16].toInt()); assertEquals(0, result[0].toInt())
        assertArrayEquals(src, dilateAlpha(src, 7, 7, 0))
        assertEquals(1, src.count { it.toInt() != 0 })
    }
    @Test fun dilationTreatsAlphaAsUnsignedAndSupportsNarrowImages() {
        val src = byteArrayOf(0, -1, 0, 12)
        assertArrayEquals(byteArrayOf(-1, -1, -1, 12), dilateAlpha(src, 1, 4, 1))
    }
    @Test fun codecRoundTripsAllEditableStateIncludingUnicodeAndMasks() {
        val p = project().copy(recipe = EditRecipe(EditCrop(.1f, .2f, .9f, .8f), 37f, true, true, 400, 300,
            listOf(MaskStroke(false, .04f, .7f, listOf(EditPoint(.2f, .3f))), MaskStroke(true, .08f, 0f, listOf(EditPoint(.2f, .3f)))),
            listOf(EditLayer(UUID.randomUUID().toString(), LayerKind.TEXT, "Árbol ñ", .3f, .6f, .4f, -17f, -65536, true, 2, 0, .02f, -1),
                EditLayer(UUID.randomUUID().toString(), LayerKind.EMOJI, "👩‍👩‍👧‍👦👍🏽")), .04f, -16777216))
        assertEquals(p, DraftCodec.decode(DraftCodec.encode(p)))
    }
    @Test fun codecRejectsCorruptionTruncationUnknownVersionAndTrailingBytes() {
        val bytes = DraftCodec.encode(project())
        rejected { DraftCodec.decode(bytes.copyOf(bytes.size - 1)) }
        rejected { DraftCodec.decode(bytes + byteArrayOf(1)) }
        rejected { DraftCodec.decode(bytes.clone().also { it[20] = (it[20].toInt() xor 1).toByte() }) }
        rejected { DraftCodec.decode(bytes.clone().also { it[7] = 2 }) }
    }
    @Test fun outputIdentityCannotCollideAfterFallbackRevisionReuse() {
        val p = project()
        assertEquals(p.outputId(), p.copy().outputId())
        assertNotEquals(p.outputId(), p.copy(recipe = p.recipe.copy(flipX = true)).outputId())
    }
    private fun draftTest(block: (File, DraftFiles, EditorProject) -> Unit) {
        val root = Files.createTempDirectory("editor-test-").toFile()
        try {
            val store = DraftFiles(root); val p = project()
            val hash = store.create(p.id, ByteArrayInputStream(byteArrayOf(1, 2, 3)))
            block(root, store, p.copy(originalHash = hash))
        } finally { root.deleteRecursively() }
    }
    @Test fun draftsRecoverLastFullyPersistedStateAfterRestart() = draftTest { root, store, p ->
        store.save(p)
        val changed = p.copy(revision = 1, recipe = p.recipe.copy(flipY = true))
        store.save(changed)
        assertEquals(changed to false, DraftFiles(root).load(p.id))
        File(store.directory(p.id), "state.part").writeText("interrupted next save")
        assertEquals(changed, DraftFiles(root).load(p.id).first)
    }
    @Test fun corruptPrimaryFallsBackWithoutPromotingBadBytes() = draftTest { _, store, p ->
        store.save(p); store.save(p.copy(revision = 1))
        File(store.directory(p.id), "state.bin").writeText("broken")
        assertEquals(p to true, store.load(p.id))
        store.save(p.copy(revision = 2))
        File(store.directory(p.id), "state.bin").writeText("broken again")
        assertEquals(p to true, store.load(p.id))
    }
    @Test fun missingAndModifiedOriginalAreReportedAsDamaged() = draftTest { _, store, p ->
        store.save(p); store.original(p.id).writeText("changed bytes")
        assertTrue(store.list().single().damaged)
        store.original(p.id).delete()
        assertTrue(store.list().single().damaged)
        try { store.load(p.id); fail() } catch (_: java.io.IOException) {}
    }
    @Test fun discardOnlyQuarantinesOwnedDraftAndKeepsOtherOriginals() = draftTest { root, store, p ->
        store.save(p)
        val second = p.copy(id = UUID.randomUUID().toString())
        store.create(second.id, ByteArrayInputStream(byteArrayOf(1, 2, 3))); store.save(second)
        store.discard(p.id)
        assertEquals(second.id, store.list().single().id)
        assertArrayEquals(byteArrayOf(1, 2, 3), store.original(second.id).readBytes())
        assertTrue(File(root, "discarded").listFiles()!!.single().resolve("original").exists())
    }
    @Test fun cancelledCopyNeverBecomesVisibleDraft() = draftTest { _, store, _ ->
        val id = UUID.randomUUID().toString()
        try { store.create(id, ByteArrayInputStream(ByteArray(100000))) { throw InterruptedIOException() }; fail() }
        catch (_: InterruptedIOException) {}
        assertFalse(store.original(id).exists()); assertTrue(store.list().isEmpty())
    }
    @Test fun invalidDraftPathIsRejected() = draftTest { _, store, _ ->
        rejected { store.directory("../outside") }
    }
}
