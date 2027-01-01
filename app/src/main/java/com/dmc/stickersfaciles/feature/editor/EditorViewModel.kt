package com.dmc.stickersfaciles.feature.editor

import android.graphics.Bitmap
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class EditorUiState(val drafts: List<DraftEntry> = emptyList(), val project: EditorProject? = null,
    val preview: Bitmap? = null, val busy: Boolean = false, val savingDraft: Boolean = false, val error: Boolean = false,
    val recovered: Boolean = false, val rendering: Boolean = false, val canUndo: Boolean = false, val canRedo: Boolean = false, val savedId: String? = null, val playing: Boolean = false, val positionUs: Long = 0,
    val thumbnails: List<Pair<Long, Bitmap>> = emptyList(), val progress: AnimationProgress? = null,
    val animationIssue: AnimationIssue? = null, val soundTool: SoundToolState? = null,
    val audioIssue: AudioIssue? = null, val soundPositionUs: Long = 0, val soundRepeat: Boolean = false,
    val pendingBackgroundSelection: AnimatedEdit? = null,
    val playbackTarget: EditorPlaybackTarget = EditorPlaybackTarget.STICKER, val playbackPreparing: Boolean = false,
    val saveReceipt: EditorSaveReceipt? = null, val draftSaved: DraftSaveStamp? = null, val draftError: Boolean = false,
    val saveCancelled: Boolean = false)
class EditorViewModel(private val repository: EditorRepository, private val saved: SavedStateHandle = SavedStateHandle(),
    private val soundPlayer: AudioPlayback? = null, private val recorder: AudioRecorder? = null) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    val state = _state.asStateFlow()
    private var history: EditorHistory? = null
    private var backgroundPreviewProject: EditorProject? = null
    private var soundWork: Job? = null
    @Volatile private var soundGeneration = 0L
    private var playback: Job? = null
    private var thumbnailJob: Job? = null
    private val frames = Mutex()
    private var previewGeneration = 0L
    @Volatile private var playbackGeneration = 0L
    private var persist: Job? = null
    private var rendering: Job? = null
    private var cropPreview = false
    private var work: Job? = null
    private val disk = Mutex()
    private val draftWrites = java.util.concurrent.atomic.AtomicInteger()
    private var saveContinuation = EditorSaveContinuation()
    private fun restoredSave(projectId: String) =
        EditorSaveReceipt.restore(saved.get<ArrayList<String>>("saveReceipt"))?.takeIf { it.projectId == projectId }
    init { refresh(); saved.get<String>("draft")?.let(::open) }
    fun refresh() { viewModelScope.launch { try {
        val entries = withContext(Dispatchers.IO) { repository.drafts.list() }; _state.update { it.copy(drafts = entries) }
    } catch (_: Exception) { _state.update { it.copy(error = true) } } } }
    private fun operation(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        work = viewModelScope.launch {
            cancelSoundTool(); pause(); rendering?.cancel()
            _state.update { it.copy(busy = true, error = false, animationIssue = null, savedId = null, progress = null) }
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: AudioFailure) { _state.update { it.copy(error = true, audioIssue = e.issue) } }
            catch (e: AnimationFailure) { _state.update { it.copy(error = true, animationIssue = e.issue) } }
            catch (_: OutOfMemoryError) { _state.update { it.copy(error = true, animationIssue = AnimationIssue.RESOURCES) } }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    fun create(uri: String? = null, sticker: String? = null, animated: Boolean = false) = operation { activate(repository.create(uri, sticker, animated)) }
    /** Entrada visual unificada: reutiliza la clasificación y validaciones reales existentes. */
    fun createFromFile(uri: String) = operation { activate(repository.createForSound(uri)) }
    fun createVisualForSound(uri:String) = operation {
        activate(repository.createForSound(uri))
        _state.update { it.copy(soundTool=SoundToolState()) }
    }
    fun open(id: String) = operation {
        val (project, backup) = withContext(Dispatchers.IO) { repository.drafts.load(id) }
        activate(project); _state.update { it.copy(recovered = backup) }
    }
    private fun activate(project: EditorProject) {
        val receipt = restoredSave(project.id)
        saveContinuation = EditorSaveContinuation(receipt)
        if (receipt == null) saved["saveReceipt"] = null
        _state.update { it.copy(saveReceipt = receipt, savedId = receipt?.stickerId, draftSaved = null, draftError = false) }
        backgroundPreviewProject = null
        cropPreview = false
        saved["draft"] = project.id
        cancelSoundTool()
        history = EditorHistory(EditorEdit(project.recipe,project.animation,project.sound))
        _state.update { it.copy(project = project, preview = null, thumbnails = emptyList(), positionUs = project.animation?.selection?.startUs ?: 0, soundPositionUs = 0, playbackTarget = EditorPlaybackTarget.STICKER, playbackPreparing = false, audioIssue = null, canUndo = false, canRedo = false, recovered = false, error = false) }
        render(project)
        if (project.animation != null) thumbnails(0)
    }
    fun change(recipe: EditRecipe) {
        if (state.value.busy) return
        try {
            val old = history?.current ?: return
            history?.commit(old.copy(visual = recipe))
            changed()
        } catch (_: IllegalArgumentException) { _state.update { it.copy(error = true) } }
    }
    fun undo() { if (!state.value.busy) { history?.undo(); changed() } }
    fun redo() { if (!state.value.busy) { history?.redo(); changed() } }
    private fun changed() {
        backgroundPreviewProject = null
        _state.update { it.copy(pendingBackgroundSelection = null) }
        cancelSoundTool()
        val p = state.value.project ?: return
        val edit = history?.current ?: return
        val next = p.copy(recipe = edit.visual, animation = edit.animation, sound = edit.sound, revision = p.revision + 1, modified = System.currentTimeMillis())
        _state.update { it.copy(project = next, canUndo = history?.canUndo == true, canRedo = history?.canRedo == true, savedId = null, soundPositionUs = 0) }
        render(next)
        persist?.cancel()
        persist = viewModelScope.launch { delay(500); flush() }
    }
    fun rename(name: String) {
        val p = state.value.project ?: return
        _state.update { it.copy(project = p.copy(name = name.take(120))) }; changed()
    }
    fun showCrop(enabled: Boolean) { cropPreview = enabled; state.value.project?.let(::render) }
    private fun render(project: EditorProject) {
        pause(); rendering?.cancel()
        val generation = ++previewGeneration
        _state.update { it.copy(rendering = true) }
        rendering = viewModelScope.launch {
            try {
                val bitmap = frames.withLock { repository.preview(if (cropPreview) project.copy(recipe = project.recipe.copy(crop = EditCrop())) else project, state.value.positionUs) }
                currentCoroutineContext().ensureActive()
                if (state.value.project?.id != project.id || generation != previewGeneration) { bitmap.recycle(); return@launch }
                // Compose still owns the last displayed frame; allow GC to reclaim old previews.
                _state.update { it.copy(preview = bitmap, rendering = false) }
            } catch (e: CancellationException) { throw e }
            catch (_: OutOfMemoryError) { _state.update { it.copy(error = true, rendering = false) } }
            catch (_: Exception) { _state.update { it.copy(error = true, rendering = false) } }
        }
    }
    suspend fun flush(): Boolean {
        val p = state.value.project ?: return true
        draftWrites.incrementAndGet()
        _state.update { it.copy(savingDraft = true) }
        return try {
            disk.withLock { withContext(Dispatchers.IO) { repository.drafts.save(p) } }
            _state.update {
                if (it.project?.id == p.id && it.project.revision == p.revision)
                    it.copy(draftSaved = DraftSaveStamp(p.id, p.revision), draftError = false) else it
            }
            true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            _state.update { if (it.project?.id == p.id) it.copy(draftError = true, error = true) else it }
            false
        } finally {
            draftWrites.decrementAndGet()
            _state.update { it.copy(savingDraft = draftWrites.get() > 0) }
        }
    }
    fun retry() { viewModelScope.launch { if (flush()) state.value.project?.let(::render) }; refresh() }
    fun close(onClosed: () -> Unit) {
        if (state.value.project == null) return
        operation { if (finishClose()) onClosed() }
    }
    private suspend fun finishClose(mayClose: () -> Boolean = { true }): Boolean {
        if (!mayClose()) return false
        persist?.cancel()
        _state.update { it.copy(progress = AnimationProgress(0, 0, 1, com.dmc.stickersfaciles.core.media.MediaStage.SAVING)) }
        val project = state.value.project
        if (!flush()) {
            _state.update { it.copy(rendering = false) }
            return false
        }
        cancelSoundTool(); pause(); rendering?.cancel(); thumbnailJob?.cancel()
        return frames.withLock {
            if (!mayClose() || state.value.project?.id != project?.id || state.value.project?.revision != project?.revision) return@withLock false
            saved["draft"] = null
            _state.update { it.copy(project = null, preview = null, thumbnails = emptyList(), draftSaved = null) }
            refresh()
            true
        }
    }
    fun discard(id: String) = operation {
        withContext(Dispatchers.IO) { disk.withLock { repository.drafts.discard(id) } }; refresh()
    }
    fun renameDraft(id: String, name: String) = operation {
        withContext(Dispatchers.IO) { disk.withLock {
            val p = repository.drafts.load(id).first
            repository.drafts.save(p.copy(name = name.take(120), revision = p.revision + 1, modified = System.currentTimeMillis()))
        } }; refresh()
    }
    fun saveAndLeave(form: EditorSaveForm, destination: EditorSaveDestination,
        canContinue: () -> Boolean = { true }, onCompleted: (EditorSaveReceipt) -> Unit) {
        val current = state.value
        val project = current.project ?: return
        if (current.saveReceipt == null && !(if (destination == EditorSaveDestination.EXPORT)
                editorCanSaveAndExport(current) else editorCanSave(current))) return
        val request = EditorSaveRequest(project.id, form.copy(name = form.name.take(120),
            tags = form.tags.toSet(), packs = form.packs.toSet()), destination)
        operation {
            _state.update { it.copy(saveCancelled = false, audioIssue = null) }
            try { saveContinuation.run(request, commit = { input ->
                persist?.cancel(); rendering?.cancel()
                val old = state.value.project ?: error("Project closed")
                check(old.id == input.projectId)
                val p = if (old.name == input.form.name) old else old.copy(name = input.form.name,
                    revision = old.revision + 1, modified = System.currentTimeMillis())
                _state.update { it.copy(project = p) }
                disk.withLock { frames.withLock {
                    repository.save(p, input.form.name, input.form.favorite, input.form.tags, input.form.packs) { progress ->
                        _state.update { if (it.busy && it.project?.id == p.id) it.copy(progress = progress) else it }
                    }
                } }
            }, onConfirmed = { receipt ->
                saved["saveReceipt"] = receipt.savedState()
                _state.update { it.copy(savedId = receipt.stickerId, saveReceipt = receipt) }
            }, close = {
                finishClose { saveContinuation.receipt?.destination != EditorSaveDestination.EXPORT || canContinue() }
            }, onCompleted = { receipt ->
                saved["saveReceipt"] = null
                _state.update { it.copy(saveReceipt = null, savedId = receipt.stickerId) }
                onCompleted(receipt)
            }) } catch (e: CancellationException) {
                _state.update { it.copy(saveCancelled = it.saveReceipt == null) }
                throw e
            }
        }
    }
    fun backgroundProcessor(cpu: com.dmc.stickersfaciles.feature.editor.segmentation.U2NetCpu) = repository.backgroundProcessor(cpu)
    fun showBackgroundPreview(source: EditorProject, recipe: EditRecipe): Boolean {
        val current = state.value.project ?: return false
        if (current.id != source.id || current.revision != source.revision || state.value.busy) return false
        val candidate = source.copy(recipe = recipe)
        candidate.validate()
        backgroundPreviewProject = candidate
        _state.update { it.copy(positionUs = source.animation?.selection?.startUs ?: 0, soundPositionUs = 0, error = false) }
        render(candidate)
        return true
    }
    fun clearBackgroundPreview() {
        if (backgroundPreviewProject == null) return
        backgroundPreviewProject = null; pause()
        state.value.project?.let(::render)
    }
    fun acceptBackground(source: EditorProject, recipe: EditRecipe): Boolean {
        val p = state.value.project ?: return false
        if (state.value.busy || p.id != source.id || p.revision != source.revision) return false
        p.copy(recipe = recipe).validate()
        backgroundPreviewProject = null
        change(recipe)
        return state.value.project?.recipe == recipe
    }
    fun confirmBackgroundSelection(accept:Boolean) {
        val next = state.value.pendingBackgroundSelection ?: return
        _state.update { it.copy(pendingBackgroundSelection = null) }
        if (!accept) return
        history?.current?.let { history?.commit(it.copy(animation = next, visual = it.visual.copy(temporalMask = null))) }
        _state.update { it.copy(positionUs = next.selection.startUs) };changed()
    }
    fun originalForTool(id: String) = repository.drafts.original(id)
    suspend fun maskPreview(project: EditorProject, mask: SoftMask): Pair<EditMaskRef, Bitmap> {
        val ref = withContext(Dispatchers.IO) { repository.drafts.saveMask(project.id, mask) }
        return ref to repository.preview(project.copy(recipe = project.recipe.copy(mask = ref, strokes = emptyList())))
    }
    suspend fun originalPreview(project: EditorProject) =
        repository.preview(project.copy(recipe = project.recipe.copy(mask = null, strokes = emptyList())))
    fun acceptMask(id: String, revision: Long, ref: EditMaskRef): Boolean {
        val project = state.value.project ?: return false
        if (state.value.busy || project.id != id || project.revision != revision) return false
        change(project.recipe.copy(mask = ref, strokes = emptyList()))
        return state.value.project?.recipe?.mask == ref
    }
    fun temporal(startUs: Long, endUs: Long, speed: Int) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if (state.value.busy) return
        try {
            val next=a.copy(selection=a.selection.copy(startUs=startUs,endUs=endUs,speedPermille=speed))
            next.validate()
            val mask=p.recipe.temporalMask
            if(mask!=null && !mask.covers(startUs,endUs)) {
                _state.update { it.copy(pendingBackgroundSelection=next) }
                return
            }
            history?.current?.let { history?.commit(it.copy(animation = next)) }
            _state.update { it.copy(positionUs=startUs) }; changed()
        } catch (_: IllegalArgumentException) { _state.update { it.copy(error=true,animationIssue=AnimationIssue.DURATION) } }
    }
    fun temporalLoop(loops:Int) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if(state.value.busy) return
        history?.current?.let { history?.commit(it.copy(animation = a.copy(selection=a.selection.copy(loops=loops)))) }
        changed()
    }
    fun persistOnStop() { cancelSoundTool(); pause(); viewModelScope.launch { flush() } }
    fun seek(timeUs: Long) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if (state.value.busy) return
        val bounded=if(p.recipe.temporalMask==null) timeUs.coerceIn(0,a.durationUs-1)
            else timeUs.coerceIn(a.selection.startUs,a.selection.endUs-1)
        _state.update { it.copy(positionUs=bounded, playbackTarget=EditorPlaybackTarget.STICKER) }
        render(backgroundPreviewProject ?: p)
    }
    fun pause() { playbackGeneration++; playback?.cancel(); soundPlayer?.stop(); _state.update { it.copy(playing=false,playbackPreparing=false) } }
    fun play() {
        if(state.value.playbackTarget==EditorPlaybackTarget.STICKER && state.value.playbackPreparing) { pause();return }
        if(state.value.playbackTarget==EditorPlaybackTarget.CANDIDATE) pause()
        val p=backgroundPreviewProject ?: state.value.project ?: return
        if (p.sound != null) { playSound(p); return }
        val a=p.animation ?: return
        if (state.value.busy) return
        if (state.value.playing) { pause();return }
        rendering?.cancel();previewGeneration++
        _state.update { it.copy(playing=true,rendering=false,error=false,animationIssue=null,playbackTarget=EditorPlaybackTarget.STICKER,playbackPreparing=false) }
        val token=++playbackGeneration
        val previous=playback
        playback=viewModelScope.launch(Dispatchers.Default) {
            try {
                previous?.join()
                ensureActive()
                val info=repository.animationInfo(p)
                val plan=AnimationTimeline.plan(info,a.selection,AnimationTarget.LOCAL)
                var loops=0
                while (isActive && (a.selection.loops==0 || loops<a.selection.loops)) {
                    loops++
                    var deadline=android.os.SystemClock.elapsedRealtime()
                    frames.withLock {
                        openFrameReader(repository.drafts.original(p.id),info,384).use { reader ->
                            for (frame in plan) {
                                ensureActive()
                                val source=withContext(Dispatchers.Default) { reader.frame(frame.sourceIndex,frame.sourceTimeUs) }
                                val image=try { repository.renderFrame(p,source,true,frame.sourceTimeUs) } finally { source.recycle() }
                                ensureActive()
                                if (!isActive || token!=playbackGeneration || state.value.project?.id != p.id || state.value.project?.revision != p.revision) { image.recycle();return@launch }
                                withContext(Dispatchers.Main.immediate) {
                                    if (token==playbackGeneration) _state.update { it.copy(preview=image,positionUs=frame.sourceTimeUs) } else image.recycle()
                                }
                                deadline+=frame.durationMs
                                delay(maxOf(0,deadline-android.os.SystemClock.elapsedRealtime()))
                            }
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: AnimationFailure) { if(token==playbackGeneration) _state.update { it.copy(error=true,animationIssue=e.issue) } }
            catch (_: OutOfMemoryError) { if(token==playbackGeneration) _state.update { it.copy(error=true,animationIssue=AnimationIssue.RESOURCES) } }
            catch (_: Exception) { if(token==playbackGeneration) _state.update { it.copy(error=true,animationIssue=AnimationIssue.CORRUPT) } }
            finally { if(token==playbackGeneration) _state.update { it.copy(playing=false,playbackPreparing=false) } }
        }
    }
    fun thumbnails(windowStartUs: Long) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        thumbnailJob?.cancel()
        thumbnailJob=viewModelScope.launch {
            try {
                val info=repository.animationInfo(p)
                val end=minOf(a.durationUs,windowStartUs+30_000_000)
                val times=(0..4).map { windowStartUs+(end-windowStartUs-1)*it/4 }
                val selected=times.map { t -> info.frames.last { it.timestampUs<=t } }.distinctBy { it.index }
                val images=mutableListOf<Pair<Long,Bitmap>>()
                try {
                    frames.withLock {
                        withContext(Dispatchers.Default) {
                            openFrameReader(repository.drafts.original(p.id),info,96).use { reader ->
                                for (frame in selected) { ensureActive();images+=frame.timestampUs to reader.frame(frame.index,frame.timestampUs) }
                            }
                        }
                    }
                    ensureActive()
                    if (state.value.project?.id==p.id) _state.update { it.copy(thumbnails=images.toList()) }
                    else images.forEach { it.second.recycle() }
                } catch (e: Throwable) { images.forEach { it.second.recycle() };throw e }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Preview/editor remain usable if thumbnails fail. */ }
            catch (_: OutOfMemoryError) { _state.update { it.copy(error=true,animationIssue=AnimationIssue.RESOURCES) } }
        }
    }
    fun openSoundTool() {
        if (state.value.busy) return
        pause()
        _state.update { it.copy(soundTool = SoundToolState(candidate = it.project?.sound), audioIssue = null) }
    }
    fun cancelSoundTool() {
        pause()
        val old=state.value.soundTool
        val id=state.value.project?.id
        val previous=soundWork
        soundGeneration++; recorder?.stop(); previous?.cancel(); soundWork = null
        if(id!=null && old!=null) viewModelScope.launch {
            previous?.join()
            repository.releaseSoundTemporary(id,old.source)
            repository.releaseSoundTemporary(id,old.result?.file)
        }
        _state.update { it.copy(soundTool = null) }
        pause()
    }
    private fun soundOperation(block: suspend (EditorProject,Long) -> Unit) {
        val p = state.value.project ?: return
        if (state.value.busy) return
        recorder?.stop(); soundWork?.cancel(); pause()
        val token = ++soundGeneration
        val previous=soundWork
        _state.update { it.copy(audioIssue = null, soundPositionUs = 0, soundTool = (it.soundTool ?: SoundToolState()).copy(busy = true, progress = null)) }
        soundWork = viewModelScope.launch {
            try { previous?.join();block(p,token) }
            catch(e:CancellationException) { throw e }
            catch(e:AudioFailure) { if(token==soundGeneration) _state.update { it.copy(audioIssue=e.issue) } }
            catch(_:SecurityException) { if(token==soundGeneration) permissionDenied() }
            catch(_:OutOfMemoryError) { if(token==soundGeneration) _state.update { it.copy(audioIssue=AudioIssue.RESOURCES) } }
            catch(_:Exception) { if(token==soundGeneration) _state.update { it.copy(audioIssue=AudioIssue.PROCESSING) } }
            finally { if(token==soundGeneration) _state.update { it.copy(soundTool=it.soundTool?.copy(busy=false,recording=false,progress=null)) } }
        }
    }
    private fun soundCurrent(p:EditorProject,token:Long) = token==soundGeneration && state.value.project?.id==p.id && state.value.project?.revision==p.revision
    fun importSound(uri:String? = null, useVideo:Boolean = false) = soundOperation { p,token ->
        val (source,info) = repository.importSound(p,uri,useVideo)
        currentCoroutineContext().ensureActive()
        if(soundCurrent(p,token)) {
            repository.releaseSoundTemporary(p.id,state.value.soundTool?.source)
            _state.update { it.copy(soundTool=it.soundTool?.copy(source=source,tracks=info.tracks,fromVideo=useVideo)) }
            stageSound(p,source,info.tracks.first(),useVideo,token)
        }
    }
    private suspend fun stageSound(p:EditorProject,file:java.io.File,track:AudioTrackInfo,video:Boolean,token:Long) {
        val candidate=repository.stageSound(p,file,track,video)
        val result=repository.soundPreview(p,candidate) { progress ->
            if(soundCurrent(p,token)) _state.update { it.copy(soundTool=it.soundTool?.copy(progress=progress)) }
        }
        currentCoroutineContext().ensureActive()
        if(soundCurrent(p,token)) {
            repository.releaseSoundTemporary(p.id,state.value.soundTool?.result?.file)
            _state.update { it.copy(soundTool=it.soundTool?.copy(candidate=candidate,result=result)) }
        } else result.file.delete()
    }
    fun chooseSoundTrack(index:Int) = soundOperation { p,token ->
        val t=state.value.soundTool ?: return@soundOperation
        val track=t.tracks.first { it.index==index }
        stageSound(p,requireNotNull(t.source),track,t.fromVideo,token)
    }
    fun adjustSound(selection:AudioSelection) = soundOperation { p,token ->
        val candidate=state.value.soundTool?.candidate?.copy(selection=selection) ?: return@soundOperation
        try { candidate.validate() } catch(e:Exception) { throw AudioFailure(AudioIssue.DURATION,e) }
        val result=repository.soundPreview(p,candidate) { progress ->
            if(soundCurrent(p,token)) _state.update { it.copy(soundTool=it.soundTool?.copy(progress=progress)) }
        }
        currentCoroutineContext().ensureActive()
        if(soundCurrent(p,token)) {
            repository.releaseSoundTemporary(p.id,state.value.soundTool?.result?.file)
            _state.update { it.copy(soundTool=it.soundTool?.copy(candidate=candidate,result=result)) }
        } else result.file.delete()
    }
    fun prepareSoundPreview() = soundOperation { p,token ->
        val candidate=state.value.soundTool?.candidate ?: return@soundOperation
        val result=repository.soundPreview(p,candidate) { progress ->
            if(soundCurrent(p,token)) _state.update { it.copy(soundTool=it.soundTool?.copy(progress=progress)) }
        }
        currentCoroutineContext().ensureActive()
        if(soundCurrent(p,token)) {
            repository.releaseSoundTemporary(p.id,state.value.soundTool?.result?.file)
            _state.update { it.copy(soundTool=it.soundTool?.copy(result=result)) }
        } else result.file.delete()
    }
    fun recordSound() = soundOperation { p,token ->
        _state.update { it.copy(soundTool=it.soundTool?.copy(recording=true,recordedUs=0,reachedMaximum=false)) }
        val file=requireNotNull(recorder).record(repository.soundWorkspace(p)) { us ->
            if(soundCurrent(p,token)) _state.update { it.copy(soundTool=it.soundTool?.copy(recordedUs=us,reachedMaximum=us>=AudioCapabilities.LOCAL_MAX_US)) }
        }
        val track=withContext(Dispatchers.IO) { AudioInspector().inspect(file).tracks.single() }
        _state.update { it.copy(soundTool=it.soundTool?.copy(recording=false,source=file,tracks=listOf(track),fromVideo=false)) }
        stageSound(p,file,track,false,token)
    }
    fun stopRecording() { recorder?.stop() }
    fun permissionDenied() { _state.update { it.copy(audioIssue=AudioIssue.PERMISSION) } }
    fun applySound() {
        val tool=state.value.soundTool ?: return
        if(tool.busy || state.value.busy) return
        val candidate=tool.candidate ?: return
        candidate.validate()
        history?.current?.let { history?.commit(it.copy(sound=candidate)) }
        cancelSoundTool(); changed()
    }
    fun removeSound() {
        if(state.value.busy) return
        history?.current?.let { history?.commit(it.copy(sound=null)) }
        cancelSoundTool(); changed()
    }
    fun repeatSound(value:Boolean) { _state.update { it.copy(soundRepeat=value) } }
    fun seekSound(us:Long) {
        val p=state.value.project ?: return
        pause()
        val at=us.coerceIn(0,SoundTimeline.durationUs(p))
        _state.update { it.copy(soundPositionUs=at,positionUs=SoundTimeline.visualUs(p,at),playbackTarget=EditorPlaybackTarget.STICKER) }
        render(p)
    }
    fun listenCandidate() {
        if(state.value.playbackTarget==EditorPlaybackTarget.CANDIDATE && state.value.playbackPreparing) { pause();return }
        if(state.value.playbackTarget==EditorPlaybackTarget.STICKER) pause()
        val p=state.value.project ?: return
        val t=state.value.soundTool ?: return
        val s=t.candidate ?: return
        playSound(p.copy(sound=s),t.result,EditorPlaybackTarget.CANDIDATE)
    }
    private fun playSound(p:EditorProject, prepared:AudioResult? = null, target:EditorPlaybackTarget = EditorPlaybackTarget.STICKER) {
        if(state.value.playing) { pause(); return }
        if(state.value.busy || state.value.soundTool?.busy==true) return
        if(p.animation?.localCompatible==false) { _state.update { it.copy(animationIssue=AnimationIssue.DURATION,error=true) };return }
        val sound=p.sound ?: return
        val player=soundPlayer ?: return
        pause(); rendering?.cancel(); previewGeneration++
        val token=++playbackGeneration
        _state.update { it.copy(playbackTarget=target,playbackPreparing=true) }
        val start=state.value.soundPositionUs.takeIf { it<SoundTimeline.durationUs(p) } ?: 0
        val previous=playback
        playback=viewModelScope.launch {
            var generated:java.io.File?=null
            try {
                previous?.join()
                ensureActive()
                val result=prepared ?: repository.soundPreview(p,sound).also { generated=it.file }
                ensureActive()
                if(token!=playbackGeneration) return@launch
                val length=SoundTimeline.durationUs(p)
                suspend fun cycle(from:Long):Boolean {
                    val info=if(p.animation!=null) repository.animationInfo(p) else null
                    val reader=info?.let { withContext(Dispatchers.Default) { openFrameReader(repository.drafts.original(p.id),it,384) } }
                    try {
                        var ready=false; var failed=false
                        var tailStart=0L
                        if(from<result.durationUs) {
                            player.open(result.file,from,onReady={ if(token==playbackGeneration) { ready=true;player.play() } },onError={failed=true})
                            withTimeout(10_000) { while(!ready && !failed) delay(10) }
                            if(failed) throw AudioFailure(AudioIssue.CORRUPT)
                            if(!player.playing) throw AudioFailure(AudioIssue.ACCESS)
                        } else tailStart=android.os.SystemClock.elapsedRealtime()
                        _state.update { it.copy(playing=true,playbackPreparing=false) }
                        var lastVisual=-1
                        while(isActive && token==playbackGeneration) {
                            val at=if(tailStart>0) maxOf(from,result.durationUs)+(android.os.SystemClock.elapsedRealtime()-tailStart)*1000
                            else if(player.playing) player.positionUs else {
                                if(player.positionUs<result.durationUs-80_000) return false
                                tailStart=android.os.SystemClock.elapsedRealtime();result.durationUs
                            }
                            _state.update { it.copy(soundPositionUs=at.coerceAtMost(length)) }
                            if(p.animation!=null) {
                                val visual=SoundTimeline.visualUs(p,at)
                                val frame=requireNotNull(info).frames.last { it.timestampUs<=visual }
                                if(frame.index!=lastVisual) {
                                    val bitmap=frames.withLock {
                                        val source=withContext(Dispatchers.Default) { requireNotNull(reader).frame(frame.index,frame.timestampUs) }
                                        try { repository.renderFrame(p,source,true,visual) } finally { source.recycle() }
                                    }
                                    ensureActive()
                                    if(token==playbackGeneration && state.value.project?.id==p.id) _state.update { it.copy(preview=bitmap,positionUs=visual) }
                                    else bitmap.recycle()
                                    lastVisual=frame.index
                                }
                            }
                            if(at>=length) return true
                            delay(33)
                        }
                        return false
                    } finally {
                        withContext(NonCancellable + Dispatchers.IO) { reader?.close() }
                        player.stop()
                    }
                }
                var completed=cycle(start)
                while(completed && isActive && token==playbackGeneration && state.value.soundRepeat) completed=cycle(0)
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { if(token==playbackGeneration) _state.update { it.copy(audioIssue=AudioIssue.PROCESSING) } }
            finally {
                if(token==playbackGeneration) { player.stop();_state.update { it.copy(playing=false,playbackPreparing=false) } }
                withContext(NonCancellable) { repository.releaseSoundTemporary(p.id,generated) }
            }
        }
    }
    fun cancel() {
        if (state.value.progress?.stage == com.dmc.stickersfaciles.core.media.MediaStage.SAVING) return
        work?.cancel(); cancelSoundTool(); pause()
    }
    override fun onCleared() { cancelSoundTool(); pause(); soundPlayer?.close();thumbnailJob?.cancel();rendering?.cancel() }

}
