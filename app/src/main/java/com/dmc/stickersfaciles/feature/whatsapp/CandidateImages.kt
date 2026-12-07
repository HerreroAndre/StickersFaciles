package com.dmc.stickersfaciles.feature.whatsapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import com.dmc.stickersfaciles.feature.whatsapp.domain.Candidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Solo primer fotograma; caché de memoria acotada, sin conservar medios pendientes en disco. */
class CandidateImages(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val permits = Semaphore(4)
    suspend fun load(candidate: Candidate): Bitmap? = withContext(Dispatchers.IO) { permits.withPermit {
        val hash = candidate.hash ?: return@withPermit null
        cache.get(hash)?.let { return@withPermit it }
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(candidate.uri))) { decoder, info, _ ->
                val scale = minOf(1.0, 192.0 / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setOnPartialImageListener { false }
            }.also { cache.put(hash, it) }
        } catch (_: Exception) { null }
    } }
}
