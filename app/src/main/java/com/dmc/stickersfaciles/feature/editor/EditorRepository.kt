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
    val animationEngine: AnimationEngine = AnimationEngine(), private val audioDiagnostic: (String) -> Unit = {}) {
    @Volatile private var temporalCache: Triple<String,String,TemporalMasks>? = null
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
        val complete = if (sticker?.audio != null) {
            val source = library.file(sticker.audio.path)
            drafts.saveAudio(id, source, sticker.audio.hash)
            val track = com.dmc.stickersfaciles.feature.editor.audio.AudioInspector().inspect(source).tracks.single()
            project.copy(sound = SoundEdit.initial(sticker.audio.hash, source.length(), track).let {
                it.copy(selection = it.selection.copy(offsetUs = sticker.audioOffsetMs * 1000))
            })
        } else project
        drafts.save(complete); complete
    }
    suspend fun createForSound(uri:String):EditorProject = withContext(Dispatchers.IO) {
        // Classify the selected content once; MIME supplied by a document provider is not trusted.
        val workspace = com.dmc.stickersfaciles.feature.editor.audio.AudioWorkspace(File(cache,"visual-selection"))
        val source = workspace.import { resolver.openInputStream(Uri.parse(uri)) }.first
        try {
            val head=ByteArray(12)
            source.inputStream().use { it.read(head) }
            val text=String(head,Charsets.ISO_8859_1)
            val animated=if(text.substring(4,8)=="ftyp") true else com.dmc.stickersfaciles.core.library.data.inspectMedia(source).animated
            create(Uri.fromFile(source).toString(),animated=animated)
        } finally { source.delete() }
    }
    suspend fun importSound(project: EditorProject, uri: String?, useVideo: Boolean = false): Pair<File,com.dmc.stickersfaciles.feature.editor.audio.AudioInfo> = withContext(Dispatchers.IO) {
        val workspace = soundWorkspace(project)
        val source = if (useVideo) drafts.original(project.id) else workspace.import { resolver.openInputStream(Uri.parse(requireNotNull(uri))) }.first
        source to com.dmc.stickersfaciles.feature.editor.audio.AudioInspector(audioDiagnostic).inspect(source)
    }
    fun soundWorkspace(project: EditorProject) = com.dmc.stickersfaciles.feature.editor.audio.AudioWorkspace(File(cache,"sound-" + project.id))
    suspend fun stageSound(project: EditorProject, file: File, track: com.dmc.stickersfaciles.feature.editor.audio.AudioTrackInfo, fromVideo: Boolean): SoundEdit = withContext(Dispatchers.IO) {
        val hash = com.dmc.stickersfaciles.feature.editor.audio.AudioEngine.hash(file)
        val context=currentCoroutineContext()
        if(!fromVideo || hash!=project.originalHash) drafts.saveAudio(project.id,file,hash) { context.ensureActive() }
        SoundEdit.initial(hash,file.length(),track,fromVideo,project.animation?.selection?.startUs ?: 0,
            if (fromVideo) animationInfo(project).videoOffsetUs else 0)
    }
    suspend fun releaseSoundTemporary(id:String,file:File?) = withContext(Dispatchers.IO) {
        if(file!=null && file.parentFile?.absoluteFile==File(cache,"sound-"+id).absoluteFile) file.delete()
    }
    suspend fun soundPreview(project: EditorProject, sound: SoundEdit, waveformRequired:Boolean = true,
        progress: (com.dmc.stickersfaciles.feature.editor.audio.AudioProgress) -> Unit = {}) = withContext(Dispatchers.IO) {
        com.dmc.stickersfaciles.feature.editor.audio.AudioEngine(
            inspector=com.dmc.stickersfaciles.feature.editor.audio.AudioInspector(audioDiagnostic),
            diagnostic=audioDiagnostic).process(
            drafts.soundFile(project,sound),sound.track.index,sound.selection,
            com.dmc.stickersfaciles.feature.editor.audio.AudioTarget.LOCAL,soundWorkspace(project),waveformRequired=waveformRequired,progress=progress)
    }
    fun backgroundProcessor(cpu: com.dmc.stickersfaciles.feature.editor.segmentation.U2NetCpu) =
        com.dmc.stickersfaciles.feature.editor.segmentation.BackgroundProcessor(drafts,animationEngine,cpu)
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
    suspend fun renderFrame(project: EditorProject, bitmap: Bitmap, preview: Boolean, sourceTimeUs: Long? = null): Bitmap = withContext(Dispatchers.Default) {
        val scale = if (preview) minOf(1.0,384.0/maxOf(project.recipe.width,project.recipe.height)) else 1.0
        val r=project.recipe
        val rendering=if (preview) project.copy(recipe=r.copy(width=maxOf(16,(r.width*scale).toInt()),height=maxOf(16,(r.height*scale).toInt()))) else project
        val mask=project.recipe.temporalMask?.let { ref ->
            val cached=temporalCache?.takeIf { it.first==project.id && it.second==ref.hash }?.third
                ?: drafts.readTemporal(project.id,ref).also { masks ->
                    val sourceInfo=animationInfo(project)
                    masks.frames.forEach { frame ->
                        val actual=sourceInfo.frames.getOrNull(frame.index) ?: error("Invalid frame reference")
                        require(actual.index==frame.index && actual.timestampUs==frame.startUs && actual.timestampUs+actual.durationUs==frame.endUs)
                    }
                    temporalCache=Triple(project.id,ref.hash,masks)
                }
            require(cached.sourceHash==project.originalHash)
            cached.at(requireNotNull(sourceTimeUs))
        }
        renderer.renderFrame(bitmap,rendering,false,mask)
    }
    suspend fun preview(project: EditorProject, timeUs: Long = project.animation?.selection?.startUs ?: 0): Bitmap = withContext(Dispatchers.Default) {
        if (project.animation == null) renderer.render(drafts.original(project.id),project,true)
        else {
            val info=animationInfo(project)
            val bitmap=animationEngine.preview(drafts.original(project.id),info,timeUs.coerceIn(0,info.durationUs-1),384)
            try { renderFrame(project,bitmap,true,timeUs) } finally { bitmap.recycle() }
        }
    }
    suspend fun save(project: EditorProject, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>,
        progress: (AnimationProgress)->Unit = {}): String = withContext(Dispatchers.IO) {
        drafts.save(project); drafts.verify(project)
        check(cache.isDirectory || cache.mkdirs())
        progress(AnimationProgress(0,0,1))
        val result = if (project.animation != null) {
            animationEngine.process(drafts.original(project.id),animationInfo(project),project.animation.selection,
                AnimationTarget.LOCAL,directory=cache,renderTimedFrame={ bitmap,_,time -> renderFrame(project,bitmap,false,time) },progress=progress).file
        } else {
            File.createTempFile("editor-", ".png", cache).also { file ->
                try {
                    val bitmap=withContext(Dispatchers.Default) { renderer.render(drafts.original(project.id),project,false) }
                    try { FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it));it.fd.sync() } }
                    finally { bitmap.recycle() }
                } catch (e: Throwable) { file.delete();throw e }
            }
        }
        var soundResult: java.io.File? = null
        try {
            project.sound?.let { sound ->
                progress(AnimationProgress(0,0,1,com.dmc.stickersfaciles.core.media.MediaStage.AUDIO))
                soundResult = soundPreview(project,sound,waveformRequired=false) { p ->
                    progress(AnimationProgress((p.completedUs/1000).toInt(),(p.totalUs/1000).toInt(),1,
                        com.dmc.stickersfaciles.core.media.MediaStage.AUDIO))
                }.file
            }
            ensureActive()
            progress(AnimationProgress(0,0,1,com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
            val resultHash=result.inputStream().use { input -> com.dmc.stickersfaciles.core.library.data.copyAndHash(input,object:java.io.OutputStream(){
                override fun write(b:Int) {}
                override fun write(b:ByteArray,off:Int,len:Int) {}
            }) }
            val token=project.outputId()+"|"+resultHash+"|"+name+"|"+favorite+"|"+tags.sorted().joinToString(",")+"|"+packs.sorted().joinToString(",")
            library.saveEditedWithAudio(result,soundResult,UUID.nameUUIDFromBytes(token.toByteArray(Charsets.UTF_8)).toString(),name,favorite,tags,packs)
        } finally { result.delete(); soundResult?.delete() }
    }
}
