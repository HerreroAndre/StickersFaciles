package com.dmc.stickersfaciles.feature.whatsapp.export.data

import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

class ExportFiles(private val root: File) {
    private fun initialize() {
        listOf("staging", "snapshots", "recovery").forEach { check(File(root, it).isDirectory || File(root, it).mkdirs()) }
    }
    fun temporary(): File { initialize(); return File(root, "staging/" + UUID.randomUUID()).also { check(it.mkdir()) } }
    fun directory(id: String): File {
        require(id.matches(Regex("[a-f0-9]{32}")))
        return File(root, "snapshots/$id")
    }
    fun resource(snapshot: ExportSnapshot, filename: String): File {
        require(ExportProfile.filename(filename) && filename.startsWith("s_${snapshot.id}_"))
        return File(directory(snapshot.id), filename)
    }
    fun move(staged: File, id: String) {
        val destination = directory(id)
        require(!destination.exists())
        try { Files.move(staged.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE) }
        catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(staged.toPath(), destination.toPath()) }
    }
    suspend fun hash(file: File): String = file.inputStream().use { copyAndHash(it, object : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }) }
    suspend fun intact(snapshot: ExportSnapshot, name: String, bytes: Long, hash: String): Boolean {
        val f = resource(snapshot, name)
        val maximum = if (name.endsWith(".opus") || name.endsWith(".m4a")) com.dmc.stickersfaciles.feature.editor.audio.AudioCapabilities.WHATSAPP_MAX_BYTES else if (name == snapshot.icon) ExportProfile.ICON_BYTES else if (snapshot.kind == "ANIMATED") com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.WHATSAPP_MAX_BYTES else ExportProfile.MAX_BYTES
        return bytes in 1..maximum && f.isFile && f.length() == bytes && hash(f) == hash
    }
    suspend fun copy(source: File, target: File): String = source.inputStream().use { input ->
        FileOutputStream(target).use { output -> copyAndHash(input, output).also { output.fd.sync() } }
    }
    // Interrupted files are retained, never exposed and never purged automatically.
    fun reconcile(referenced: Set<String>) {
        initialize()
        File(root, "staging").listFiles()?.forEach { quarantine(it) }
        File(root, "snapshots").listFiles()?.filter { it.name !in referenced }?.forEach { quarantine(it) }
    }
    private fun quarantine(file: File) {
        Files.move(file.toPath(), File(root, "recovery/" + UUID.randomUUID()).toPath())
    }
}
