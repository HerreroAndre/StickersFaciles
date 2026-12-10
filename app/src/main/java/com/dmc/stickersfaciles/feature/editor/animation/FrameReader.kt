package com.dmc.stickersfaciles.feature.editor.animation

import android.graphics.*
import android.media.MediaMetadataRetriever
import com.bumptech.glide.gifdecoder.GifDecoder
import com.bumptech.glide.gifdecoder.GifHeaderParser
import com.bumptech.glide.gifdecoder.StandardGifDecoder
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.*

/** Caller owns returned bitmap. Readers are single-consumer, forward-only, and always closed. */
interface FrameReader : Closeable {
    suspend fun frame(index: Int, timeUs: Long): Bitmap
}
fun openFrameReader(file: File, info: AnimationInfo, maxSide: Int = 1024): FrameReader {
    require(maxSide in 16..AnimationCapabilities.LOCAL_MAX_SIDE)
    return when (info.kind) {
        AnimationKind.GIF -> GifFrameReader(file, info, maxSide)
        AnimationKind.WEBP -> WebpFrameReader(file, info, maxSide)
        AnimationKind.MP4 -> VideoFrameReader(file, info, maxSide)
    }
}
private class GifFrameReader(file: File, info: AnimationInfo, side: Int) : FrameReader {
    private val provider = object : GifDecoder.BitmapProvider {
        override fun obtain(w: Int, h: Int, config: Bitmap.Config) = Bitmap.createBitmap(w, h, config)
        override fun release(bitmap: Bitmap) = bitmap.recycle()
        override fun obtainByteArray(size: Int) = ByteArray(size)
        override fun release(bytes: ByteArray) = Unit
        override fun obtainIntArray(size: Int) = IntArray(size)
        override fun release(array: IntArray) = Unit
    }
    private val count = info.frames.size
    private val decoder: StandardGifDecoder
    private var last = -1
    init {
        val size = file.length()
        if (size !in 1..AnimationCapabilities.MAX_GIF_BYTES) throw AnimationFailure(AnimationIssue.RESOURCES)
        val bytes = ByteArray(size.toInt())
        java.io.DataInputStream(file.inputStream()).use { input ->
            input.readFully(bytes)
            if (input.read() != -1) throw AnimationFailure(AnimationIssue.RESOURCES)
        }
        val parser = GifHeaderParser()
        val header = try { parser.setData(bytes).parseHeader() } finally { parser.clear() }
        if (header.status != GifDecoder.STATUS_OK || header.numFrames != info.frames.size) throw AnimationFailure(AnimationIssue.CORRUPT)
        var sample = 1
        while (maxOf(info.width, info.height) / sample > side && minOf(info.width, info.height) / (sample * 2) >= 1) sample *= 2
        decoder = StandardGifDecoder(provider, header, ByteBuffer.wrap(bytes), sample)
        decoder.setDefaultBitmapConfig(Bitmap.Config.ARGB_8888)
    }
    override suspend fun frame(index: Int, timeUs: Long): Bitmap {
        require(index > last && index in 0 until count)
        var bitmap: Bitmap? = null
        try {
            while (last < index) {
                currentCoroutineContext().ensureActive()
                bitmap?.recycle(); bitmap = null
                decoder.advance(); last++
                bitmap = decoder.nextFrame ?: throw AnimationFailure(AnimationIssue.CORRUPT)
                if (decoder.status != GifDecoder.STATUS_OK) throw AnimationFailure(AnimationIssue.CORRUPT)
            }
            return requireNotNull(bitmap).also { bitmap = null }
        } finally { bitmap?.recycle() }
    }
    override fun close() = decoder.clear()
}
private class WebpFrameReader(private val file: File, info: AnimationInfo, side: Int) : FrameReader {
    private val container = AnimatedWebp.inspect(file)
    private val scale = minOf(1f, side.toFloat() / max(info.width, info.height))
    private val bitmap = Bitmap.createBitmap(max(1, (info.width * scale).roundToInt()), max(1, (info.height * scale).roundToInt()), Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private var last = -1
    init { canvas.drawColor(container.background) }
    override suspend fun frame(index: Int, timeUs: Long): Bitmap {
        require(index > last && index < container.frames.size)
        while (last < index) {
            currentCoroutineContext().ensureActive()
            if (last >= 0) {
                val previous = container.frames[last]
                if (previous.flags and 1 != 0) {
                    val paint = Paint().apply { color = container.background; blendMode = BlendMode.SRC }
                    canvas.drawRect(previous.x * scale, previous.y * scale, (previous.x + previous.width) * scale, (previous.y + previous.height) * scale, paint)
                }
            }
            val f = container.frames[++last]
            val bytes = AnimatedWebp.standalone(file, f)
            val part = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                decoder.setTargetSize(max(1, (f.width * scale).roundToInt()), max(1, (f.height * scale).roundToInt()))
                decoder.setOnPartialImageListener { false }
            }
            try {
                val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = if (f.flags and 2 != 0) BlendMode.SRC else BlendMode.SRC_OVER }
                canvas.drawBitmap(part, null, RectF(f.x * scale, f.y * scale, (f.x + f.width) * scale, (f.y + f.height) * scale), paint)
            } finally { part.recycle() }
        }
        return requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false))
    }
    override fun close() = bitmap.recycle()
}
private class VideoFrameReader(file: File, private val info: AnimationInfo, private val side: Int) : FrameReader {
    private val retriever = MediaMetadataRetriever()
    private var last = -1
    init { try { retriever.setDataSource(file.absolutePath) } catch (e: Exception) { retriever.release(); throw AnimationFailure(AnimationIssue.CODEC, e) } }
    override suspend fun frame(index: Int, timeUs: Long): Bitmap {
        require(index > last && index in info.frames.indices)
        last = index
        currentCoroutineContext().ensureActive()
        val scale = minOf(1.0, side.toDouble() / max(info.width, info.height))
        // Android's retriever applies track rotation; do not rotate the bitmap a second time.
        return retriever.getScaledFrameAtTime(timeUs + info.videoOffsetUs, MediaMetadataRetriever.OPTION_CLOSEST,
            max(1, (info.width * scale).toInt()), max(1, (info.height * scale).toInt()))
            ?: throw AnimationFailure(AnimationIssue.CODEC)
    }
    override fun close() = retriever.release()
}

object AnimationFrameTransform {
    fun render(source: Bitmap, transform: FrameTransform): Bitmap {
        transform.validate()
        val crop = transform.crop
        val cw = (crop.right - crop.left) * source.width
        val ch = (crop.bottom - crop.top) * source.height
        val angle = Math.toRadians(transform.angle.toDouble())
        val bw = abs(cos(angle)) * cw + abs(sin(angle)) * ch
        val bh = abs(sin(angle)) * cw + abs(cos(angle)) * ch
        // Keep a transparent border even when the input is an opaque square.
        val available = if (transform.square) transform.maxSide * 0.96875 else transform.maxSide.toDouble()
        val fit = available / max(bw, bh)
        val scale = if (transform.square) fit else minOf(1.0, fit)
        val w = if (transform.square) transform.maxSide else max(1, (bw * scale).roundToInt())
        val h = if (transform.square) transform.maxSide else max(1, (bh * scale).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            canvas.translate(w / 2f, h / 2f); canvas.scale(scale.toFloat(), scale.toFloat())
            canvas.rotate(transform.angle); canvas.scale(if (transform.flipX) -1f else 1f, if (transform.flipY) -1f else 1f)
            canvas.translate(-cw / 2, -ch / 2); canvas.clipRect(0f, 0f, cw, ch)
            canvas.translate(-crop.left * source.width, -crop.top * source.height)
            canvas.drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            return out
        } catch (e: Throwable) { out.recycle(); throw e }
    }
}
