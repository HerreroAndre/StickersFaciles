package com.dmc.stickersfaciles.feature.editor

import kotlin.math.*

data class EditPoint(val x: Float, val y: Float)
data class EditCrop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    fun valid() = listOf(left, top, right, bottom).all(Float::isFinite) &&
        left >= 0 && top >= 0 && right <= 1 && bottom <= 1 && right - left >= .01f && bottom - top >= .01f
}
data class MaskStroke(val restore: Boolean, val radius: Float, val softness: Float, val points: List<EditPoint>)
enum class LayerKind { TEXT, EMOJI }
data class EditLayer(
    val id: String, val kind: LayerKind, val text: String, val x: Float = .5f, val y: Float = .5f,
    val size: Float = .12f, val angle: Float = 0f, val color: Int = -1, val bold: Boolean = false,
    val font: Int = 0, val alignment: Int = 1, val outline: Float = .008f, val outlineColor: Int = 0xFF000000.toInt()
)
data class EditRecipe(
    val crop: EditCrop = EditCrop(), val angle: Float = 0f, val flipX: Boolean = false, val flipY: Boolean = false,
    val width: Int = 1024, val height: Int = 1024, val strokes: List<MaskStroke> = emptyList(),
    val layers: List<EditLayer> = emptyList(), val border: Float = 0f, val borderColor: Int = -1,
    val mask: EditMaskRef? = null, val temporalMask: TemporalMaskRef? = null
) {
    fun validate() {
        mask?.validate(); temporalMask?.validate()
        require(mask == null || temporalMask == null)
        require(crop.valid() && angle.isFinite() && angle in -360f..360f)
        require(width in 16..4096 && height in 16..4096 && width.toLong() * height <= MAX_PIXELS)
        require(border.isFinite() && border in 0f..0.08f && layers.size <= 32 && strokes.size <= 512)
        require(strokes.sumOf { it.points.size } <= 50_000)
        strokes.forEach { stroke ->
            require(stroke.radius.isFinite() && stroke.radius in .001f..0.3f && stroke.softness.isFinite() && stroke.softness in 0f..1f && stroke.points.isNotEmpty())
            require(stroke.points.all { it.x.isFinite() && it.y.isFinite() && it.x in 0f..1f && it.y in 0f..1f })
        }
        require(layers.map { it.id }.distinct().size == layers.size)
        layers.forEach {
            require(it.text.length <= 512 && it.id.matches(Regex("[a-f0-9-]{36}")))
            require(listOf(it.x, it.y, it.size, it.angle, it.outline).all(Float::isFinite))
            require(it.x in 0f..1f && it.y in 0f..1f && it.size in .02f..1f && it.angle in -360f..360f &&
                it.outline in 0f..0.04f && it.font in 0..2 && it.alignment in 0..2)
        }
    }
    companion object { const val MAX_PIXELS = 4_194_304L }
}
data class EditorProject(val id: String, val name: String, val originalHash: String, val sourceWidth: Int,
    val sourceHeight: Int, val mime: String, val created: Long, val modified: Long, val revision: Long, val recipe: EditRecipe, val animation: AnimatedEdit? = null, val sound: SoundEdit? = null) {
    fun validate() {
        require(id.matches(Regex("[a-f0-9-]{36}")) && name.length <= 120 && originalHash.matches(Regex("[a-f0-9]{64}")))
        require(sourceWidth in 1..100_000 && sourceHeight in 1..100_000 && revision >= 0)
        require(mime in if (animation == null) listOf("image/png", "image/jpeg", "image/webp") else listOf("image/gif", "image/webp", "video/mp4"))
        recipe.validate()
        require(recipe.temporalMask == null || animation != null)
        recipe.temporalMask?.let { require(it.covers(requireNotNull(animation).selection.startUs, animation.selection.endUs) && it.endUs <= animation.durationUs) }
        animation?.validate()
        sound?.validate()
        if(sound?.fromVideo==true) require(animation!=null && mime=="video/mp4" && sound.hash==originalHash)
        if (animation != null) require(recipe.width <= com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.LOCAL_MAX_SIDE && recipe.height <= com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.LOCAL_MAX_SIDE && recipe.mask == null && recipe.strokes.isEmpty())
    }
    fun outputId(): String = java.util.UUID.nameUUIDFromBytes(DraftCodec.encode(this)).toString()
}
data class DraftEntry(val id: String, val name: String?, val modified: Long, val recovered: Boolean = false, val damaged: Boolean = false, val animated: Boolean = false)

/** Forty recipes, shared immutable lists, no bitmaps; history is session-only. */
class EditHistory(initial: EditRecipe) {
    private val undo = ArrayDeque<EditRecipe>()
    private val redo = ArrayDeque<EditRecipe>()
    var current = initial; private set
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    fun commit(next: EditRecipe) {
        next.validate()
        if (next == current) return
        undo.addLast(current); while (undo.size > 40) undo.removeFirst()
        current = next; redo.clear()
    }
    fun undo(): EditRecipe { if (canUndo) { redo.addLast(current); current = undo.removeLast() }; return current }
    fun redo(): EditRecipe { if (canRedo) { undo.addLast(current); current = redo.removeLast() }; return current }
}

object EditGeometry {
    fun dimensions(width: Int, height: Int): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val scale = minOf(1.0, 4096.0 / max(width, height), sqrt(EditRecipe.MAX_PIXELS.toDouble() / (width.toDouble() * height)))
        return max(16, (width * scale).toInt()) to max(16, (height * scale).toInt())
    }
    /** Original normalized coordinates -> final normalized coordinates, including border padding. */
    fun map(point: EditPoint, recipe: EditRecipe, sw: Int, sh: Int, inverse: Boolean = false, fit: Boolean = false): EditPoint {
        val cw = (recipe.crop.right - recipe.crop.left) * sw
        val ch = (recipe.crop.bottom - recipe.crop.top) * sh
        val rad = Math.toRadians(recipe.angle.toDouble()); val c = cos(rad).toFloat(); val s = sin(rad).toFloat()
        val bw = abs(c) * cw + abs(s) * ch; val bh = abs(s) * cw + abs(c) * ch
        val pad = recipe.border * min(recipe.width, recipe.height) + if (recipe.border > 0) 2f else 0f
        val scale = min((recipe.width - 2 * pad) / bw,(recipe.height - 2 * pad) / bh)
        val outputW = if(fit) bw*scale else recipe.width-2*pad
        val outputH = if(fit) bh*scale else recipe.height-2*pad
        val offsetX = (recipe.width-outputW)/2;val offsetY=(recipe.height-outputH)/2
        val fx = if (recipe.flipX) -1 else 1; val fy = if (recipe.flipY) -1 else 1
        if (!inverse) {
            val x = ((point.x - recipe.crop.left) * sw - cw / 2) * fx
            val y = ((point.y - recipe.crop.top) * sh - ch / 2) * fy
            return EditPoint((offsetX + (x * c - y * s + bw / 2) * outputW / bw) / recipe.width,
                (offsetY + (x * s + y * c + bh / 2) * outputH / bh) / recipe.height)
        }
        val x = (point.x * recipe.width - offsetX) * bw / outputW - bw / 2
        val y = (point.y * recipe.height - offsetY) * bh / outputH - bh / 2
        return EditPoint(((x * c + y * s) * fx + cw / 2) / sw + recipe.crop.left,
            ((-x * s + y * c) * fy + ch / 2) / sh + recipe.crop.top)
    }
    fun proportionalCrop(crop: EditCrop, ratio: Float, sw: Int, sh: Int): EditCrop {
        require(ratio.isFinite() && ratio > 0)
        val centerX = (crop.left + crop.right) / 2; val centerY = (crop.top + crop.bottom) / 2
        var w = crop.right - crop.left; var h = w * sw / (ratio * sh)
        if (h > crop.bottom - crop.top) { h = crop.bottom - crop.top; w = h * ratio * sh / sw }
        return EditCrop((centerX - w / 2).coerceIn(crop.left, crop.right),
            (centerY - h / 2).coerceIn(crop.top, crop.bottom), (centerX + w / 2).coerceIn(crop.left, crop.right),
            (centerY + h / 2).coerceIn(crop.top, crop.bottom))
    }
}

/** Separable max filter, O(pixels); alpha outline follows transparency, not image bounds. */
fun dilateAlpha(input: ByteArray, width: Int, height: Int, radius: Int): ByteArray {
    require(width > 0 && height > 0 && input.size == width * height && radius >= 0)
    fun pass(src: ByteArray, horizontal: Boolean): ByteArray {
        val out = ByteArray(src.size)
        val lines = if (horizontal) height else width; val length = if (horizontal) width else height
        val queue = IntArray(length)
        for (line in 0 until lines) {
            fun index(i: Int) = if (horizontal) line * width + i else i * width + line
            var head = 0; var tail = 0; var next = 0
            for (i in 0 until length) {
                while (next <= min(length - 1, i + radius)) {
                    val v = src[index(next)].toInt() and 255
                    while (tail > head && (src[index(queue[tail - 1])].toInt() and 255) <= v) tail--
                    queue[tail++] = next++
                }
                while (head < tail && queue[head] < i - radius) head++
                out[index(i)] = src[index(queue[head])]
            }
        }
        return out
    }
    return pass(pass(input, true), false)
}
