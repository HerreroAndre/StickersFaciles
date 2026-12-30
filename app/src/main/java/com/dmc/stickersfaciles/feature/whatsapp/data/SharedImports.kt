package com.dmc.stickersfaciles.feature.whatsapp.data

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.net.toUri
import android.content.Context
import com.dmc.stickersfaciles.core.library.LibraryRepository
import com.dmc.stickersfaciles.feature.editor.EditorRepository
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import com.dmc.stickersfaciles.feature.editor.animation.AnimationEngine
import com.dmc.stickersfaciles.feature.editor.audio.AudioInspector
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SharedFile(val index: Int, val file: File?, val kind: SharedKind, val animated: Boolean = false, val hash: String? = null)

/** Own bounded staging only, no global cleanup. All file paths originate here, not from intent extras. */
class SharedImports(private val context: Context, private val library: LibraryRepository, private val editor: EditorRepository, cacheRoot: File = File(context.cacheDir,"shared-review")) {
    private val previewGate = Mutex()
    private val folder = File(cacheRoot,UUID.randomUUID().toString())
    suspend fun receive(uris: List<String>, update: (Int) -> Unit): List<SharedFile> = withContext(Dispatchers.IO) {
        require(uris.size in 1..SharedImportPolicy.MAX_FILES)
        check(folder.mkdirs())
        var total = 0L
        uris.mapIndexed { index, value ->
            ensureActive()
            val file = File(folder, "$index.part")
            try {
                val hash = requireNotNull(context.contentResolver.openInputStream(value.toUri())).use { input ->
                    FileOutputStream(file).use { target ->
                        copyImport(input, target, minOf(SharedImportPolicy.MAX_FILE_BYTES,
                            SharedImportPolicy.MAX_BATCH_BYTES - total)).also { target.fd.sync() }
                    }
                }
                total += file.length()
                require(file.length() > 0)
                val ready = File(folder, "$index.media")
                check(file.renameTo(ready))
                inspect(index, ready, hash)
            } catch (e: CancellationException) { file.delete(); throw e }
            catch (_: Exception) { file.delete(); SharedFile(index, null, SharedKind.INVALID) }
            catch (_: OutOfMemoryError) { file.delete(); SharedFile(index, null, SharedKind.INVALID) }
                .also { update(index + 1) }
        }
    }
    private suspend fun inspect(index: Int, file: File, hash: String): SharedFile {
        try {
            val image = inspectMedia(file)
            return SharedFile(index, file, SharedKind.IMAGE, image.animated, hash)
        } catch (_: Exception) { /* Try native multimedia inspection, not sender MIME or extension. */ }
        val header = ByteArray(12)
        file.inputStream().use { it.read(header) }
        if (String(header, 4, 4, Charsets.ISO_8859_1) == "ftyp") {
            try {
                val video = AnimationEngine().inspect(file)
                if (video.frames.size > 1) return SharedFile(index, file, SharedKind.VIDEO, true, hash)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* A real AAC/MP4 file can have no video. */ }
        }
        try {
            val audio = AudioInspector().inspect(file)
            if (!audio.hasVideo && audio.tracks.isNotEmpty()) return SharedFile(index, file, SharedKind.AUDIO, false, hash)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {}
        return SharedFile(index, file, SharedKind.INVALID)
    }
    suspend fun preview(item: SharedFile): Bitmap? = previewGate.withLock { withContext(Dispatchers.IO) {
        if(item.file == null) return@withContext null
        if(item.kind == SharedKind.VIDEO) return@withContext try {
            val engine = AnimationEngine()
            engine.preview(item.file, engine.inspect(item.file), 0, 160)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        if(item.kind != SharedKind.IMAGE) return@withContext null
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(item.file)) { decoder, info, _ ->
                val scale = minOf(1.0, 160.0 / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(maxOf(1,(info.size.width*scale).toInt()), maxOf(1,(info.size.height*scale).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setOnPartialImageListener { false }
            }
        } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
    } }
    suspend fun import(item: SharedFile) = library.importDetailed(Uri.fromFile(requireNotNull(item.file)).toString())
    suspend fun editor(visual: SharedFile?, visualUri: String?, audio: SharedFile?): String = withContext(Dispatchers.IO) {
        require(visual != null || visualUri != null)
        val selectedUri = visual?.file?.let { Uri.fromFile(it).toString() } ?: requireNotNull(visualUri).also {
            require(SharedImportPolicy.acceptsUri(it, context.packageName))
            if(context.checkUriPermission(it.toUri(), android.os.Process.myPid(), android.os.Process.myUid(),
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                throw SecurityException()
        }
        var project = editor.createForSound(selectedUri)
        if (audio != null) {
            val file = requireNotNull(audio.file)
            val info = AudioInspector().inspect(file)
            require(!info.hasVideo && info.tracks.size == 1)
            val sound = editor.stageSound(project, file, info.tracks.single(), false)
            project = project.copy(sound = sound)
            editor.drafts.save(project)
        }
        project.id
    }
    fun dispose() { folder.listFiles()?.forEach { it.delete() }; folder.delete() }
}
