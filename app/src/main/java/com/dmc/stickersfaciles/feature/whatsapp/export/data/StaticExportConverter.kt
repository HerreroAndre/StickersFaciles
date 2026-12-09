package com.dmc.stickersfaciles.feature.whatsapp.export.data

import android.graphics.*
import android.os.Build
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.*

class StaticExportConverter(private val encode: (Bitmap, Bitmap.CompressFormat, Int, java.io.OutputStream) -> Boolean = { bitmap, format, quality, output -> bitmap.compress(format, quality, output) }) {
    private fun rejectAnimatedContainer(file: File) {
        // Reject APNG even on decoders exposing only its default still image.
        RandomAccessFile(file, "r").use { input ->
            if (input.length() < 12) throw ExportFailure(ExportIssue.INTEGRITY)
            val signature = ByteArray(8); input.readFully(signature)
            if (signature.contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 13, 10, 26, 10))) {
                while (input.filePointer + 12 <= input.length()) {
                    val size = input.readInt().toLong() and 0xffffffffL
                    val type = ByteArray(4); input.readFully(type)
                    if (String(type, Charsets.US_ASCII) == "acTL") throw ExportFailure(ExportIssue.TYPE)
                    val next = input.filePointer + size + 4
                    if (next > input.length()) throw ExportFailure(ExportIssue.INTEGRITY)
                    input.seek(next)
                    if (String(type, Charsets.US_ASCII) == "IEND") break
                }
            } else {
                input.seek(0)
                val header = ByteArray(12); input.readFully(header)
                if (String(header, 0, 4, Charsets.US_ASCII) == "RIFF" && String(header, 8, 4, Charsets.US_ASCII) == "WEBP") {
                    while (input.filePointer + 8 <= input.length()) {
                        val type = ByteArray(4); input.readFully(type)
                        val size = Integer.reverseBytes(input.readInt()).toLong() and 0xffffffffL
                        if (String(type, Charsets.US_ASCII) in setOf("ANIM", "ANMF")) throw ExportFailure(ExportIssue.TYPE)
                        val next = input.filePointer + size + (size and 1)
                        if (next > input.length()) throw ExportFailure(ExportIssue.INTEGRITY)
                        input.seek(next)
                    }
                }
            }
        }
    }
    private fun decode(file: File, maxSide: Int): Pair<Bitmap, ResourceFacts> {
        rejectAnimatedContainer(file)
        var facts: ResourceFacts? = null
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            if (info.isAnimated || info.mimeType !in setOf("image/png", "image/jpeg", "image/webp")) throw ExportFailure(ExportIssue.TYPE)
            facts = ResourceFacts(info.mimeType, info.size.width, info.size.height, file.length(), false, false)
            val scale = minOf(1.0, maxSide.toDouble() / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setOnPartialImageListener { false }
        }
        // ImageDecoder applies encoded EXIF orientation before scaling.
        return bitmap to requireNotNull(facts).copy(transparent = transparent(bitmap))
    }
    private fun transparent(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            if (row.any { Color.alpha(it) < 255 }) return true
        }
        return false
    }
    fun facts(file: File, icon: Boolean = false): ResourceFacts {
        if (!file.isFile) return ResourceFacts("", 0, 0, 0, false, false, false)
        return try {
            val (b, f) = decode(file, if (icon) 96 else 512)
            b.recycle()
            f
        } catch (e: ExportFailure) {
            if (e.issue == ExportIssue.TYPE) ResourceFacts("", 0, 0, file.length(), true, false)
            else ResourceFacts("", 0, 0, file.length(), false, false, false)
        } catch (_: Exception) { ResourceFacts("", 0, 0, file.length(), false, false, false) }
    }
    @Suppress("DEPRECATION")
    suspend fun convert(source: File, target: File, icon: Boolean = false): Int = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val (decoded, original) = try { decode(source, if (icon) 96 else 512) }
        catch (e: ExportFailure) { throw e }
        catch (_: Exception) { throw ExportFailure(ExportIssue.INTEGRITY) }
        try {
            if (!icon && ExportProfile.assess(original).compatibility == Compatibility.VALID) {
                source.inputStream().use { input -> FileOutputStream(target).use { output ->
                    com.dmc.stickersfaciles.core.library.data.copyAndHash(input, output); output.fd.sync()
                } }
                return@withContext -1 // Byte-for-byte compatible copy.
            }
            val side = if (icon) 96 else 512
            val canvasBitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            try {
                // Transparent border for opaque originals; no crop, distortion or background removal.
                val inner = if (icon) 90f else 480f
                val scale = minOf(inner / decoded.width, inner / decoded.height)
                val w = decoded.width * scale; val h = decoded.height * scale
                Canvas(canvasBitmap).drawBitmap(decoded, null, RectF((side-w)/2, (side-h)/2, (side+w)/2, (side+h)/2), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                val qualities = if (icon) listOf(100) else listOf(-2, 100, 95, 90, 85, 80, 75, 70)
                for (quality in qualities) {
                    currentCoroutineContext().ensureActive()
                    if (quality == -2 && Build.VERSION.SDK_INT < 30) continue
                    val format = when {
                        icon -> Bitmap.CompressFormat.PNG
                        Build.VERSION.SDK_INT >= 30 -> {
                            if (quality == -2) Bitmap.CompressFormat.WEBP_LOSSLESS
                            else Bitmap.CompressFormat.WEBP_LOSSY
                        }
                        else -> Bitmap.CompressFormat.WEBP
                    }
                    FileOutputStream(target).use { out ->
                        if (!encode(canvasBitmap, format, if (quality == -2) 100 else maxOf(0, quality), out)) throw ExportFailure(ExportIssue.COMPRESSION)
                        out.fd.sync()
                    }
                    if (target.length() <= if (icon) ExportProfile.ICON_BYTES else ExportProfile.MAX_BYTES) {
                        currentCoroutineContext().ensureActive()
                        if (ExportProfile.assess(facts(target, icon), icon).compatibility != Compatibility.VALID) throw ExportFailure(ExportIssue.INTEGRITY)
                        return@withContext quality
                    }
                }
                throw ExportFailure(ExportIssue.COMPRESSION)
            } finally { canvasBitmap.recycle() }
        } finally { decoded.recycle() }
    }
}
