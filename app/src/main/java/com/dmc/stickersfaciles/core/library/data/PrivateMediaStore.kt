package com.dmc.stickersfaciles.core.library.data

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class MediaCopyLimit : java.io.IOException()

suspend fun copyAndHash(input: InputStream, output: java.io.OutputStream, maximumBytes: Long = Long.MAX_VALUE): String {
    require(maximumBytes >= 0)
    var copied = 0L
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) continue
        if (copied > maximumBytes - count) throw MediaCopyLimit()
        copied += count
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

data class InspectedMedia(val mime: String, val width: Int, val height: Int, val animated: Boolean, val durationMs: Long? = null)

fun inspectMedia(file: File): InspectedMedia {
    var metadata: InspectedMedia? = null
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        require(info.mimeType in setOf("image/png", "image/jpeg", "image/webp", "image/gif"))
        require(info.size.width > 0 && info.size.height > 0)
        metadata = InspectedMedia(info.mimeType, info.size.width, info.size.height, info.isAnimated)
        val scale = minOf(1.0, 256.0 / maxOf(info.size.width, info.size.height))
        decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setOnPartialImageListener { false }
    }
    (drawable as? AnimatedImageDrawable)?.stop()
    val info = requireNotNull(metadata)
    val duration = if (info.mime in setOf("image/gif", "image/webp")) animationDuration(file, info.mime) else null
    return info.copy(durationMs = if (info.animated) duration else null)
}

class PrivateMediaStore(private val root: File) {
    private fun prepare() { listOf("originals", "thumbnails", "derived", "temporary", "recovery").forEach { require(File(root, it).isDirectory || File(root, it).mkdirs()) } }

    fun file(path: String): File {
        require(!File(path).isAbsolute && path.split('/').all { it != ".." && it.matches(Regex("[A-Za-z0-9._-]+")) })
        val base = root.absoluteFile.toPath().normalize()
        return base.resolve(path).normalize().also { require(it.startsWith(base)) }.toFile()
    }
    suspend fun intact(asset: MediaAsset): Boolean {
        val target = file(asset.path)
        if(!target.isFile || target.length() != asset.bytes || Files.isSymbolicLink(target.toPath())) return false
        return target.inputStream().use { input ->
            copyAndHash(input, object : java.io.OutputStream() {
                override fun write(value: Int) {}
                override fun write(buffer: ByteArray, offset: Int, length: Int) {}
            })
        } == asset.hash
    }
    suspend fun deleteMarkedOriginal(asset: MediaAsset): Boolean {
        if(asset.pendingDeleteAt == null) return false
        if(asset.path != "originals/" + asset.hash || !asset.hash.matches(Regex("[a-f0-9]{64}"))) return false
        val target = file(asset.path)
        if(target.canonicalFile != target.absoluteFile || Files.isSymbolicLink(target.toPath())) return false
        if(!target.exists()) return true
        if(!intact(asset)) return false
        return target.delete()
    }
    fun temporary(): File { prepare(); return File.createTempFile("import-", ".part", File(root, "temporary")) }
    suspend fun stage(input: InputStream, target: File): String =
        FileOutputStream(target).use { output ->
            val hash = copyAndHash(input, output, 256L * 1024 * 1024)
            output.fd.sync()
            hash
        }
    suspend fun publish(staged: File, hash: String): String {
        require(hash.matches(Regex("[a-f0-9]{64}")))
        val path = "originals/$hash"
        val destination = file(path)
        if (destination.exists()) {
            val actual = destination.inputStream().use { input ->
                copyAndHash(input, object : java.io.OutputStream() {
                    override fun write(value: Int) {}
                    override fun write(buffer: ByteArray, offset: Int, length: Int) {}
                })
            }
            if (actual == hash) { staged.delete(); return path }
            // Un huérfano corrupto no se sobrescribe: se conserva para revisión.
            quarantine(destination)
        }
        try {
            Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(staged.toPath(), destination.toPath())
        }
        return path
    }
    private fun quarantine(file: File) {
        Files.move(file.toPath(), File(root, "recovery/${java.util.UUID.randomUUID()}-${file.name}").toPath())
    }
    fun reconcile(referenced: Set<String>): Int {
        prepare()
        File(root, "temporary").listFiles()?.forEach(::quarantine)
        File(root, "thumbnails").listFiles()?.filter { it.extension == "part" }?.forEach(::quarantine)
        File(root, "originals").listFiles()?.filter { "originals/${it.name}" !in referenced }?.forEach(::quarantine)
        return referenced.count { !file(it).isFile }
    }
}
