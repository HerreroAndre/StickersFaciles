package com.dmc.stickersfaciles.feature.editor

import android.graphics.Bitmap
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
    val animationIssue: AnimationIssue? = null)
class EditorViewModel(private val repository: EditorRepository, private val saved: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    val state = _state.asStateFlow()
    private var history: EditHistory? = null
    private var animatedHistory: AnimatedHistory? = null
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
    init { refresh(); saved.get<String>("draft")?.let(::open) }
    fun refresh() { viewModelScope.launch { try {
        val entries = withContext(Dispatchers.IO) { repository.drafts.list() }; _state.update { it.copy(drafts = entries) }
    } catch (_: Exception) { _state.update { it.copy(error = true) } } } }
    private fun operation(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        work = viewModelScope.launch {
            pause(); rendering?.cancel()
            _state.update { it.copy(busy = true, error = false, animationIssue = null, savedId = null, progress = null) }
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: AnimationFailure) { _state.update { it.copy(error = true, animationIssue = e.issue) } }
            catch (_: OutOfMemoryError) { _state.update { it.copy(error = true, animationIssue = AnimationIssue.RESOURCES) } }
            catch (_: Exception) { _state.update { it.copy(error = true) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }
    fun create(uri: String? = null, sticker: String? = null, animated: Boolean = false) = operation { activate(repository.create(uri, sticker, animated)) }
    fun open(id: String) = operation {
        val (project, backup) = withContext(Dispatchers.IO) { repository.drafts.load(id) }
        activate(project); _state.update { it.copy(recovered = backup) }
    }
    private fun activate(project: EditorProject) {
        cropPreview = false
        saved["draft"] = project.id
        history = EditHistory(project.recipe)
        animatedHistory = project.animation?.let { AnimatedHistory(project.recipe to it) }
        _state.update { it.copy(project = project, preview = null, thumbnails = emptyList(), positionUs = project.animation?.selection?.startUs ?: 0, canUndo = false, canRedo = false, recovered = false, error = false) }
        render(project)
        if (project.animation != null) thumbnails(0)
    }
    fun change(recipe: EditRecipe) {
        if (state.value.busy) return
        try {
            val a = state.value.project?.animation
            if (a != null) animatedHistory?.commit(recipe to a) else history?.commit(recipe)
            changed()
        } catch (_: IllegalArgumentException) { _state.update { it.copy(error = true) } }
    }
    fun undo() { if (!state.value.busy) { if (animatedHistory != null) animatedHistory?.undo() else history?.undo(); changed() } }
    fun redo() { if (!state.value.busy) { if (animatedHistory != null) animatedHistory?.redo() else history?.redo(); changed() } }
    private fun changed() {
        val p = state.value.project ?: return
        val next = p.copy(recipe = animatedHistory?.current?.first ?: history?.current ?: p.recipe,
            animation = animatedHistory?.current?.second ?: p.animation, revision = p.revision + 1, modified = System.currentTimeMillis())
        _state.update { it.copy(project = next, canUndo = (animatedHistory?.canUndo ?: history?.canUndo) == true, canRedo = (animatedHistory?.canRedo ?: history?.canRedo) == true, savedId = null) }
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
        _state.update { it.copy(savingDraft = true) }
        return try {
            disk.withLock { withContext(Dispatchers.IO) { repository.drafts.save(p) } }
            _state.update { it.copy(savingDraft = false) }; true
        } catch (e: CancellationException) { _state.update { it.copy(savingDraft = false) }; throw e }
        catch (_: Exception) { _state.update { it.copy(savingDraft = false, error = true) }; false }
    }
    fun retry() { viewModelScope.launch { if (flush()) state.value.project?.let(::render) }; refresh() }
    fun close(onClosed: () -> Unit) {
        if (state.value.busy) return
        persist?.cancel()
        viewModelScope.launch { if (flush()) {
            pause(); rendering?.cancel(); thumbnailJob?.cancel()
            frames.withLock {
                saved["draft"] = null
                _state.update { it.copy(project = null, preview = null, thumbnails = emptyList()) }
            }
            refresh(); onClosed()
        } }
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
    fun save(name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>, onSaved: (String) -> Unit) = operation {
        persist?.cancel(); rendering?.cancel()
        val old = state.value.project ?: return@operation
        val p = if (old.name == name) old else old.copy(name = name.take(120), revision = old.revision + 1, modified = System.currentTimeMillis())
        _state.update { it.copy(project = p) }
        val id = disk.withLock { frames.withLock { repository.save(p, name, favorite, tags, packs) { progress ->
            _state.update { if (it.busy && it.project?.id == p.id) it.copy(progress = progress) else it }
        } } }
        _state.update { it.copy(savedId = id, busy = false) }; onSaved(id)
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
            animatedHistory?.commit(p.recipe to next)
            _state.update { it.copy(positionUs=startUs) }; changed()
        } catch (_: IllegalArgumentException) { _state.update { it.copy(error=true,animationIssue=AnimationIssue.DURATION) } }
    }
    fun temporalLoop(loops:Int) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if(state.value.busy) return
        animatedHistory?.commit(p.recipe to a.copy(selection=a.selection.copy(loops=loops)))
        changed()
    }
    fun persistOnStop() { viewModelScope.launch { flush() } }
    fun seek(timeUs: Long) {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if (state.value.busy) return
        _state.update { it.copy(positionUs=timeUs.coerceIn(0,a.durationUs-1)) }
        render(p)
    }
    fun pause() { playbackGeneration++; playback?.cancel(); _state.update { it.copy(playing=false) } }
    fun play() {
        val p=state.value.project ?: return
        val a=p.animation ?: return
        if (state.value.busy) return
        if (state.value.playing) { pause();return }
        rendering?.cancel();previewGeneration++
        _state.update { it.copy(playing=true,rendering=false,error=false,animationIssue=null) }
        val token=++playbackGeneration
        playback=viewModelScope.launch(Dispatchers.Default) {
            try {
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
                                val image=try { repository.renderFrame(p,source,true) } finally { source.recycle() }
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
            finally { if(token==playbackGeneration) _state.update { it.copy(playing=false) } }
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
    fun cancel() { work?.cancel();pause() }
    override fun onCleared() { pause();thumbnailJob?.cancel();rendering?.cancel() }

}
