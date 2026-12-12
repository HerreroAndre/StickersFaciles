package com.dmc.stickersfaciles.feature.editor

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class EditorRepository(val drafts: DraftFiles, private val resolver: ContentResolver, private val library: LibraryRepository,
    private val cache: File, private val renderer: EditorRenderer = EditorRenderer(drafts::readMask),
    val animationEngine: AnimationEngine = AnimationEngine()) {
    private val inspection = Mutex()
    private var infoCache: Pair<String, AnimationInfo>? = null
    suspend fun create(uri: String? = null, stickerId: String? = null, animated: Boolean = false): EditorProject = withContext(Dispatchers.IO) {
        val sticker = stickerId?.let { id -> library.library.first().stickers.first { it.id == id } }
        val animation = animated || sticker?.type == StickerType.ANIMATED
        if (sticker != null) require(sticker.type == if (animation) StickerType.ANIMATED else StickerType.STATIC)
        val input = if (sticker != null) library.file(sticker.asset.path).inputStream()
            else requireNotNull(resolver.openInputStream(Uri.parse(requireNotNull(uri))))
        val id = UUID.randomUUID().toString()
        val context = currentCoroutineContext()
        val hash = input.use { drafts.create(id, it, if (animation) AnimationCapabilities.MAX_INPUT_BYTES else 64L * 1024 * 1024) { context.ensureActive() } }
        val now = System.currentTimeMillis()
        val project = if (animation) {
            val info = animationEngine.inspect(drafts.original(id))
            if (info.frames.size < 2) throw AnimationFailure(AnimationIssue.FORMAT)
            val rotated = info.orientation in listOf(90,270)
            val sw = if (rotated) info.height else info.width; val sh = if (rotated) info.width else info.height
            val scale = minOf(1.0, AnimationCapabilities.LOCAL_MAX_SIDE.toDouble() / maxOf(sw,sh))
            EditorProject(id, "", hash, sw, sh, info.mime, now, now, 0,
                EditRecipe(width=maxOf(16,(sw*scale).toInt()),height=maxOf(16,(sh*scale).toInt())),
                AnimatedEdit.initial(info.durationUs,info.audio)).also { infoCache = id to info }
        } else {
            val info = staticEditorInput(drafts.original(id))
            val (w,h) = EditGeometry.dimensions(info.width,info.height)
            EditorProject(id,"",hash,info.width,info.height,info.mime,now,now,0,EditRecipe(width=w,height=h))
        }
        drafts.save(project); project
    }
    suspend fun animationInfo(project: EditorProject): AnimationInfo = withContext(Dispatchers.IO) {
        inspection.withLock {
            infoCache?.takeIf { it.first == project.id }?.second ?: run {
                drafts.verify(project)
                val info=animationEngine.inspect(drafts.original(project.id))
                require(info.durationUs == requireNotNull(project.animation).durationUs && info.mime == project.mime)
                infoCache=project.id to info; info
            }
        }
    }
    suspend fun renderFrame(project: EditorProject, bitmap: Bitmap, preview: Boolean): Bitmap = withContext(Dispatchers.Default) {
        val scale = if (preview) minOf(1.0,384.0/maxOf(project.recipe.width,project.recipe.height)) else 1.0
        val r=project.recipe
        val rendering=if (preview) project.copy(recipe=r.copy(width=maxOf(16,(r.width*scale).toInt()),height=maxOf(16,(r.height*scale).toInt()))) else project
        renderer.renderFrame(bitmap,rendering,false)
    }
    suspend fun preview(project: EditorProject, timeUs: Long = project.animation?.selection?.startUs ?: 0): Bitmap = withContext(Dispatchers.Default) {
        if (project.animation == null) renderer.render(drafts.original(project.id),project,true)
        else {
            val info=animationInfo(project)
            val bitmap=animationEngine.preview(drafts.original(project.id),info,timeUs.coerceIn(0,info.durationUs-1),384)
            try { renderFrame(project,bitmap,true) } finally { bitmap.recycle() }
        }
    }
    suspend fun save(project: EditorProject, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>,
        progress: (AnimationProgress)->Unit = {}): String = withContext(Dispatchers.IO) {
        drafts.save(project); drafts.verify(project)
        check(cache.isDirectory || cache.mkdirs())
        val result = if (project.animation != null) {
            animationEngine.process(drafts.original(project.id),animationInfo(project),project.animation.selection,
                AnimationTarget.LOCAL,directory=cache,renderFrame={ renderFrame(project,it,false) },progress=progress).file
        } else {
            File.createTempFile("editor-", ".png", cache).also { file ->
                try {
                    val bitmap=withContext(Dispatchers.Default) { renderer.render(drafts.original(project.id),project,false) }
                    try { FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it));it.fd.sync() } }
                    finally { bitmap.recycle() }
                } catch (e: Throwable) { file.delete();throw e }
            }
        }
        try {
            ensureActive()
            val resultHash=result.inputStream().use { input -> com.dmc.stickersfaciles.core.library.data.copyAndHash(input,object:java.io.OutputStream(){
                override fun write(b:Int) {}
                override fun write(b:ByteArray,off:Int,len:Int) {}
            }) }
            val token=project.outputId()+"|"+resultHash+"|"+name+"|"+favorite+"|"+tags.sorted().joinToString(",")+"|"+packs.sorted().joinToString(",")
            library.saveEdited(result,UUID.nameUUIDFromBytes(token.toByteArray(Charsets.UTF_8)).toString(),name,favorite,tags,packs)
        } finally { result.delete() }
    }
}
