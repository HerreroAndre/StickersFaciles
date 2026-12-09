package com.dmc.stickersfaciles.feature.editor

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.dmc.stickersfaciles.core.library.LibraryRepository
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

class EditorRepository(val drafts: DraftFiles, private val resolver: ContentResolver, private val library: LibraryRepository,
    private val cache: File, private val renderer: EditorRenderer = EditorRenderer(drafts::readMask)) {
    suspend fun create(uri: String? = null, stickerId: String? = null): EditorProject = withContext(Dispatchers.IO) {
        val input = if (stickerId != null) {
            val sticker = library.library.first().stickers.first { it.id == stickerId }
            require(sticker.type == com.dmc.stickersfaciles.core.library.StickerType.STATIC && !sticker.asset.animated)
            library.file(sticker.asset.path).inputStream()
        } else requireNotNull(resolver.openInputStream(Uri.parse(requireNotNull(uri))))
        val id = UUID.randomUUID().toString()
        val context = currentCoroutineContext()
        val hash = input.use { drafts.create(id, it) { context.ensureActive() } }
        val info = staticEditorInput(drafts.original(id))
        val (w, h) = EditGeometry.dimensions(info.width, info.height)
        val now = System.currentTimeMillis()
        EditorProject(id, "", hash, info.width, info.height, info.mime, now, now, 0, EditRecipe(width = w, height = h))
            .also { drafts.save(it) }
    }
    suspend fun preview(project: EditorProject) = withContext(Dispatchers.Default) { renderer.render(drafts.original(project.id), project, true) }
    suspend fun save(project: EditorProject, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>): String = withContext(Dispatchers.IO) {
        drafts.save(project); drafts.verify(project)
        check(cache.isDirectory || cache.mkdirs())
        val result = File.createTempFile("editor-", ".png", cache)
        try {
            val bitmap = withContext(Dispatchers.Default) { renderer.render(drafts.original(project.id), project, false) }
            try { FileOutputStream(result).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)); it.fd.sync() } }
            finally { bitmap.recycle() }
            ensureActive()
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            result.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) { ensureActive(); val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            }
            val resultHash = digest.digest().joinToString("") { "%02x".format(it) }
            val token = project.outputId() + "|" + resultHash + "|" + name + "|" + favorite + "|" + tags.sorted().joinToString(",") + "|" + packs.sorted().joinToString(",")
            library.saveEdited(result, UUID.nameUUIDFromBytes(token.toByteArray(Charsets.UTF_8)).toString(), name, favorite, tags, packs)
        } finally { result.delete() }
    }
}
