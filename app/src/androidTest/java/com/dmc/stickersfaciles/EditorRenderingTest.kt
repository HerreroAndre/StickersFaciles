package com.dmc.stickersfaciles

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.*
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Prepared for Phase 6. Native rendering tests are compiled, not executed during Phase 4. */
class EditorRenderingTest {
    private lateinit var root: File
    private lateinit var source: File
    private lateinit var project: EditorProject
    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        root = File(context.cacheDir, "editor-render-" + UUID.randomUUID()).apply { mkdirs() }
        source = File(root, "original.png")
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawRect(32f, 32f, 96f, 96f, Paint().apply { color = Color.RED })
        source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }; bitmap.recycle()
        val hash = MessageDigest.getInstance("SHA-256").digest(source.readBytes()).joinToString("") { "%02x".format(it) }
        project = EditorProject(UUID.randomUUID().toString(), "", hash, 128, 128, "image/png", 1, 1, 0, EditRecipe(width = 128, height = 128))
    }
    @After fun cleanup() { root.deleteRecursively() }
    @Test fun uneditedRenderPreservesOriginalTransparencyAndBytes() = runBlocking {
        val before = source.readBytes()
        val result = EditorRenderer().render(source, project, false)
        try {
            assertEquals(0, Color.alpha(result.getPixel(0, 0)))
            assertEquals(Color.RED, result.getPixel(64, 64))
            assertArrayEquals(before, source.readBytes())
        } finally { result.recycle() }
    }
    @Test fun eraseAndRestoreRecoverOriginalPixelsRatherThanPaintingColor() = runBlocking {
        val erase = MaskStroke(false, .2f, 0f, listOf(EditPoint(.5f, .5f)))
        val erased = EditorRenderer().render(source, project.copy(recipe = project.recipe.copy(strokes = listOf(erase))), false)
        try { assertEquals(0, Color.alpha(erased.getPixel(64, 64))) } finally { erased.recycle() }
        val restored = EditorRenderer().render(source, project.copy(recipe = project.recipe.copy(strokes = listOf(erase, erase.copy(restore = true)))), false)
        try { assertEquals(Color.RED, restored.getPixel(64, 64)); assertEquals(0, Color.alpha(restored.getPixel(0, 0))) }
        finally { restored.recycle() }
    }
    @Test fun automaticBaseMaskCanBeRestoredWithoutChangingOriginalAlpha() = runBlocking {
        val before = source.readBytes()
        val ref = EditMaskRef("a".repeat(64), 2, 2)
        val renderer = EditorRenderer { _, requested -> assertEquals(ref, requested); SoftMask(2, 2, ByteArray(4)) }
        val recipe = project.recipe.copy(mask = ref)
        val hidden = renderer.render(source, project.copy(recipe = recipe), false)
        try { assertEquals(0, Color.alpha(hidden.getPixel(64, 64))) } finally { hidden.recycle() }
        val restored = renderer.render(source, project.copy(recipe = recipe.copy(strokes =
            listOf(MaskStroke(true, .2f, 0f, listOf(EditPoint(.5f, .5f)))))), false)
        try { assertEquals(Color.RED, restored.getPixel(64, 64)); assertEquals(0, Color.alpha(restored.getPixel(0, 0))) }
        finally { restored.recycle() }
        assertArrayEquals(before, source.readBytes())
    }
    @Test fun borderTracksAlphaAndReservesTransparentOuterMargin() = runBlocking {
        val result = EditorRenderer().render(source, project.copy(recipe = project.recipe.copy(border = .04f, borderColor = Color.BLUE)), false)
        try {
            assertEquals(0, Color.alpha(result.getPixel(0, 64)))
            assertEquals(Color.BLUE, result.getPixel(32, 64))
            assertEquals(Color.RED, result.getPixel(64, 64))
        } finally { result.recycle() }
    }
    @Test fun combinedCropRotationFlipAndResizeUseDeclaredOutputBounds() = runBlocking {
        val recipe = project.recipe.copy(crop = EditCrop(.25f, .25f, .75f, .75f), angle = 90f, flipX = true, width = 80, height = 160)
        val result = EditorRenderer().render(source, project.copy(recipe = recipe), false)
        try { assertEquals(80, result.width); assertEquals(160, result.height); assertEquals(Color.RED, result.getPixel(40, 80)) }
        finally { result.recycle() }
    }
    @Test fun previewAndFinalUseSameGeometryWithDifferentResolution() = runBlocking {
        val p = project.copy(recipe = project.recipe.copy(width = 1200, height = 800, angle = 27f, flipY = true))
        val preview = EditorRenderer().render(source, p, true)
        val final = EditorRenderer().render(source, p, false)
        try {
            assertEquals(768, preview.width); assertEquals(1200, final.width)
            for (point in listOf(.1f to .1f, .5f to .5f, .9f to .9f)) {
                val a = preview.getPixel((point.first * preview.width).toInt(), (point.second * preview.height).toInt())
                val b = final.getPixel((point.first * final.width).toInt(), (point.second * final.height).toInt())
                assertEquals(Color.alpha(a), Color.alpha(b))
            }
        } finally { preview.recycle(); final.recycle() }
    }
    @Test fun textAndUnicodeEmojiAreRasterizedIntoTransparentArea() = runBlocking {
        val layers = listOf(EditLayer(UUID.randomUUID().toString(), LayerKind.TEXT, "Áñ", y = .13f, size = .2f, bold = true),
            EditLayer(UUID.randomUUID().toString(), LayerKind.EMOJI, "👍🏽", y = .9f, size = .15f, outline = 0f))
        val result = EditorRenderer().render(source, project.copy(recipe = project.recipe.copy(layers = layers)), false)
        try {
            val pixels = IntArray(128 * 128); result.getPixels(pixels, 0, 128, 0, 0, 128, 128)
            assertTrue(pixels.take(128 * 32).any { Color.alpha(it) > 0 })
            assertTrue(pixels.drop(128 * 96).any { Color.alpha(it) > 0 })
        } finally { result.recycle() }
        // Glyph shape/ZWJ composition remains device-dependent; this does not assert a universal emoji design.
    }
    @Test fun editorRejectsAnimationAndInvalidContentWithoutOverwritingInput() {
        val header = byteArrayOf(71,73,70,56,57,97,1,0,1,0,-128,0,0,0,0,0,-1,-1,-1)
        val frame = byteArrayOf(33,-7,4,0,10,0,0,0,44,0,0,0,0,1,0,1,0,0,2,2,68,1,0)
        val gif = File(root, "motion.png").apply { writeBytes(header + frame + frame + byteArrayOf(59)) }
        try { staticEditorInput(gif); fail() } catch (_: IllegalArgumentException) {}
        val invalid = File(root, "invalid.png").apply { writeText("not an image") }
        try { staticEditorInput(invalid); fail() } catch (_: Exception) {}
        assertEquals("image/png", staticEditorInput(source).mime)
    }
    @Test fun cancelledRenderingLeavesOriginalIntact() = runBlocking {
        val original = source.readBytes()
        val job = launch(start = CoroutineStart.LAZY) { EditorRenderer().render(source, project, false).recycle() }
        job.cancel(); job.join()
        assertTrue(job.isCancelled); assertArrayEquals(original, source.readBytes())
    }
}
