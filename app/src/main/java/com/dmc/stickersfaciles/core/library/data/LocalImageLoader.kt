package com.dmc.stickersfaciles.core.library.data

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Decodificación y cachés locales; no conoce pantallas ni estados de reproducción. */
object LocalImageLoader {
    private val gate = Mutex()
    suspend fun <T> withCacheAccess(block: suspend () -> T): T = gate.withLock { block() }
    fun forgetMemory() { thumbnails.evictAll() }
    private val thumbnails = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    suspend fun load(file: File, playing: Boolean, resources: Resources): Drawable = withContext(Dispatchers.IO) { withCacheAccess {
        if (playing) ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            configure(decoder, info, 1024)
        } else BitmapDrawable(resources, thumbnail(file))
    } }
    private fun configure(decoder: ImageDecoder, info: ImageDecoder.ImageInfo, edge: Int) {
        val scale = minOf(1.0, edge.toDouble() / maxOf(info.size.width, info.size.height))
        decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setOnPartialImageListener { false }
    }
    private fun decodeThumbnail(file: File): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ -> configure(decoder, info, 256) }

    private fun thumbnail(file: File): Bitmap {
        thumbnails.get(file.absolutePath)?.let { return it }
        val cached = File(file.parentFile?.parentFile, "thumbnails/${file.name}.png")
        var regenerate = !cached.isFile
        val bitmap = if (!regenerate) {
            try { ImageDecoder.decodeBitmap(ImageDecoder.createSource(cached)) }
            catch (_: Exception) { regenerate = true; decodeThumbnail(file) }
        } else decodeThumbnail(file)
        if (regenerate) {
            var temporary: File? = null
            try {
                val directory = requireNotNull(cached.parentFile)
                check(directory.isDirectory || directory.mkdirs())
                temporary = File.createTempFile("thumbnail-", ".part", directory)
                FileOutputStream(temporary).use { output -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) }
                Files.move(temporary.toPath(), cached.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                // El fallo de una miniatura regenerable no invalida el original.
            } finally { temporary?.delete() }
        }
        thumbnails.put(file.absolutePath, bitmap)
        return bitmap
    }
}
