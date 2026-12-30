package com.dmc.stickersfaciles.feature.editor

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

fun staticEditorInput(file: File): com.dmc.stickersfaciles.core.library.data.InspectedMedia {
    val info = inspectMedia(file)
    require(!info.animated && info.mime in listOf("image/png", "image/jpeg", "image/webp"))
    // Reject APNG even on a decoder which exposes just its first frame.
    if (info.mime == "image/png") RandomAccessFile(file, "r").use { input ->
        require(input.length() >= 8); input.seek(8)
        while (input.filePointer + 12 <= input.length()) {
            val size = input.readInt().toLong() and 0xffffffffL
            val type = ByteArray(4).also(input::readFully).toString(Charsets.US_ASCII)
            require(type != "acTL" && size <= input.length() - input.filePointer - 4)
            input.seek(input.filePointer + size + 4)
            if (type == "IEND") break
        }
    }
    return info
}

/** Same native pipeline for preview and final PNG; no UI screenshot is used as output. */
class EditorRenderer(private val readMask: (String, EditMaskRef) -> SoftMask = { _, _ -> error("Mask reader unavailable") }) {
    suspend fun render(original: File, project: EditorProject, preview: Boolean): Bitmap {
        project.validate()
        val r = project.recipe
        val context = currentCoroutineContext(); context.ensureActive()
        val source = ImageDecoder.decodeBitmap(ImageDecoder.createSource(original)) { decoder, info, _ ->
            val maxEdge = if (preview) 768.0 else max(r.width, r.height).toDouble()
            val sizeScale = minOf(1.0, maxEdge / max(info.size.width, info.size.height),
                sqrt(EditRecipe.MAX_PIXELS.toDouble() / (info.size.width.toDouble() * info.size.height)))
            decoder.setTargetSize(max(1, (info.size.width * sizeScale).toInt()), max(1, (info.size.height * sizeScale).toInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setOnPartialImageListener { false }
        }
        return try { renderFrame(source, project, preview) } finally { source.recycle() }
    }
    /** Same layers, geometry and alpha border for static images and animation frames. Consumes source. */
    suspend fun renderFrame(source: Bitmap, project: EditorProject, preview: Boolean, temporalMask: EditMaskRef? = null): Bitmap {
        project.validate()
        val r = project.recipe
        require(r.temporalMask == null || temporalMask != null)
        val activeMask = temporalMask ?: r.mask
        val scale = if (preview) min(1f, 768f / max(r.width, r.height)) else 1f
        val ow = max(1, (r.width * scale).roundToInt()); val oh = max(1, (r.height * scale).roundToInt())
        val context = currentCoroutineContext(); context.ensureActive()
        var merged: Bitmap? = null
        var output: Bitmap? = null
        try {
            merged = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val base = Canvas(merged)
            base.drawBitmap(source, 0f, 0f, null)
            if (activeMask != null || r.strokes.isNotEmpty()) {
                val mask = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ALPHA_8)
                try {
                    val canvas = Canvas(mask)
                    if (activeMask == null) canvas.drawColor(Color.WHITE) else {
                        val stored = readMask(project.id, activeMask)
                        val alpha = stored.pixels()
                        val pixels = IntArray(alpha.size) { ((alpha[it].toInt() and 255) shl 24) or 0xffffff }
                        val small = Bitmap.createBitmap(pixels, stored.width, stored.height, Bitmap.Config.ARGB_8888)
                        try { canvas.drawBitmap(small, null, Rect(0, 0, source.width, source.height), Paint(Paint.FILTER_BITMAP_FLAG)) }
                        finally { small.recycle() }
                    }
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                    for (stroke in r.strokes) {
                        context.ensureActive()
                        val radius = max(1f, stroke.radius * min(source.width, source.height))
                        paint.xfermode = PorterDuffXfermode(if (stroke.restore) PorterDuff.Mode.SRC_OVER else PorterDuff.Mode.DST_OUT)
                        fun stamp(p: EditPoint) {
                            val x = p.x * source.width; val y = p.y * source.height
                            paint.shader = if (stroke.softness > 0) RadialGradient(x, y, radius,
                                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                                floatArrayOf(0f, (1f - stroke.softness).coerceAtLeast(.001f), 1f), Shader.TileMode.CLAMP) else null
                            paint.color = Color.WHITE
                            canvas.drawCircle(x, y, radius, paint)
                        }
                        var previous = stroke.points.first(); stamp(previous)
                        for (point in stroke.points.drop(1)) {
                            val distance = hypot((point.x - previous.x) * source.width, (point.y - previous.y) * source.height)
                            val steps = max(1, ceil(distance / max(1f, radius * .3f)).toInt())
                            for (step in 1..steps) {
                                context.ensureActive(); val t = step.toFloat() / steps
                                stamp(EditPoint(previous.x + (point.x - previous.x) * t, previous.y + (point.y - previous.y) * t))
                            }
                            previous = point
                        }
                    }
                    base.drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
                } finally { mask.recycle() }
            }
            for (layer in r.layers) {
                context.ensureActive()
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = layer.size * min(source.width, source.height)
                    color = layer.color
                    typeface = Typeface.create(listOf("sans-serif", "serif", "monospace")[layer.font], if (layer.bold) Typeface.BOLD else Typeface.NORMAL)
                }
                val width = max(1, (source.width * .9f).toInt())
                fun layout() = StaticLayout.Builder.obtain(layer.text, 0, layer.text.length, paint, width)
                    .setAlignment(listOf(Layout.Alignment.ALIGN_NORMAL, Layout.Alignment.ALIGN_CENTER, Layout.Alignment.ALIGN_OPPOSITE)[layer.alignment])
                    .setIncludePad(true).build()
                val text = layout()
                base.save()
                base.rotate(layer.angle, layer.x * source.width, layer.y * source.height)
                base.translate(layer.x * source.width - width / 2f, layer.y * source.height - text.height / 2f)
                if (layer.outline > 0 && layer.kind == LayerKind.TEXT) {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = layer.outline * min(source.width, source.height); paint.color = layer.outlineColor
                    layout().draw(base)
                }
                paint.style = Paint.Style.FILL; paint.color = layer.color; text.draw(base)
                base.restore()
            }
            output = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val cw = (r.crop.right - r.crop.left) * source.width
            val ch = (r.crop.bottom - r.crop.top) * source.height
            val rad = Math.toRadians(r.angle.toDouble())
            val bw = abs(cos(rad)).toFloat() * cw + abs(sin(rad)).toFloat() * ch
            val bh = abs(sin(rad)).toFloat() * cw + abs(cos(rad)).toFloat() * ch
            val pad = (r.border * min(r.width, r.height) + if (r.border > 0) 2f else 0f) * scale
            if(project.animation == null) {
                canvas.translate(pad,pad);canvas.scale((ow-2*pad)/bw,(oh-2*pad)/bh)
            } else {
                val fit=min((ow-2*pad)/bw,(oh-2*pad)/bh)
                canvas.translate((ow-bw*fit)/2,(oh-bh*fit)/2);canvas.scale(fit,fit)
            }
            canvas.translate(bw / 2, bh / 2); canvas.rotate(r.angle)
            canvas.scale(if (r.flipX) -1f else 1f, if (r.flipY) -1f else 1f)
            canvas.translate(-cw / 2, -ch / 2)
            canvas.clipRect(0f, 0f, cw, ch)
            canvas.translate(-r.crop.left * source.width, -r.crop.top * source.height)
            canvas.drawBitmap(merged, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            merged.recycle(); merged = null
            source.recycle()
            if (r.border > 0) {
                context.ensureActive()
                val pixels = IntArray(ow * oh); output.getPixels(pixels, 0, ow, 0, 0, ow, oh)
                val alpha = ByteArray(pixels.size) { (pixels[it] ushr 24).toByte() }
                val dilated = dilateAlpha(alpha, ow, oh, max(1, (r.border * min(ow, oh)).roundToInt()))
                val color = r.borderColor
                for (index in pixels.indices) {
                    if (index % ow == 0) context.ensureActive()
                    val p = pixels[index]; val a = Color.alpha(p)
                    val background = (dilated[index].toInt() and 255) * Color.alpha(color) / 255
                    val contribution = background * (255 - a) / 255
                    val outA = a + contribution
                    fun channel(src: Int, dst: Int) = if (outA == 0) 0 else (src * a + dst * contribution) / outA
                    pixels[index] = Color.argb(outA, channel(Color.red(p), Color.red(color)),
                        channel(Color.green(p), Color.green(color)), channel(Color.blue(p), Color.blue(color)))
                }
                output.setPixels(pixels, 0, ow, 0, 0, ow, oh)
            }
            context.ensureActive()
            return output.also { output = null }
        } finally { source.recycle(); merged?.recycle(); output?.recycle() }
    }
}
