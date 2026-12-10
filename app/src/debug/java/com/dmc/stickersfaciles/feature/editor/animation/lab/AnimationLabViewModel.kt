package com.dmc.stickersfaciles.feature.editor.animation.lab

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.feature.editor.animation.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AnimationLabState(val busy: Boolean = false, val info: AnimationInfo? = null,
    val preview: Bitmap? = null, val result: AnimationResult? = null, val selection: AnimationSelection? = null,
    val progress: AnimationProgress? = null, val error: AnimationIssue? = null, val elapsedMs: Long? = null)
class AnimationLabViewModel(application: Application, private val engine: AnimationEngine = AnimationEngine()) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    private val mutable = MutableStateFlow(AnimationLabState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var workspace: AnimationWorkspace? = null
    private var source: File? = null
    private var generation = 0L
    private val operations = Mutex()
    private fun operation(block: suspend () -> Unit) {
        val previous = job
        previous?.cancel()
        val token = ++generation
        job = viewModelScope.launch {
            operations.withLock {
            currentCoroutineContext().ensureActive()
            if (token != generation) return@withLock
            mutable.update { it.copy(busy = true, error = null, progress = null, elapsedMs = null) }
            val started = SystemClock.elapsedRealtime()
            try { block(); currentCoroutineContext().ensureActive() }
            catch (e: CancellationException) { throw e }
            catch (e: AnimationFailure) { if (token == generation) mutable.update { it.copy(error = e.issue) }; Log.e("StickerAnimation", "failed issue=" + e.issue) }
            catch (_: OutOfMemoryError) { if (token == generation) mutable.update { it.copy(error = AnimationIssue.RESOURCES) } }
            catch (e: Exception) { if (token == generation) mutable.update { it.copy(error = AnimationIssue.CORRUPT) }; Log.e("StickerAnimation", "failed type=" + e.javaClass.simpleName) }
            finally { if (token == generation) mutable.update { it.copy(busy = false, progress = null, elapsedMs = SystemClock.elapsedRealtime() - started) } }
            }
        }
    }
    fun load(uri: Uri? = null, example: String? = null) = operation {
        withContext(Dispatchers.IO) { workspace?.close() }
        workspace = null; source = null
        mutable.value = AnimationLabState(busy = true)
        val owned = withContext(Dispatchers.IO) { AnimationWorkspace(File(context.cacheDir, "animation-poc")) }
        workspace = owned
        val file = if (example == null) owned.copy(context.contentResolver, requireNotNull(uri)) else withContext(Dispatchers.IO) {
            require(example in setOf("gif", "webp"))
            val bytes = context.assets.open("animation_poc/sample.$example.b64").use { it.readBytes() }
            File(owned.directory, "source").apply { writeBytes(Base64.decode(bytes, Base64.DEFAULT)) }
        }
        source = file
        val info = engine.inspect(file)
        if (info.frames.size < 2) throw AnimationFailure(AnimationIssue.FORMAT)
        val selection = AnimationSelection(0, minOf(info.durationUs, AnimationCapabilities.WHATSAPP_MAX_DURATION_MS * 1000))
        val preview = engine.preview(file, info, 0)
        currentCoroutineContext().ensureActive()
        mutable.value = AnimationLabState(busy = true, info = info, selection = selection, preview = preview)
    }
    fun select(startUs: Long, endUs: Long, speed: Int) {
        if (state.value.busy) return
        mutable.update { it.copy(selection = AnimationSelection(startUs, endUs, speed), result = null, error = null) }
    }
    fun thumbnail(timeUs: Long) = operation {
        val info = state.value.info ?: return@operation
        val bitmap = engine.preview(requireNotNull(source), info, timeUs.coerceIn(0, info.durationUs - 1))
        currentCoroutineContext().ensureActive(); mutable.update { it.copy(preview = bitmap) }
    }
    fun process(target: AnimationTarget) = operation {
        val snapshot = state.value
        val file = requireNotNull(source); val info = requireNotNull(snapshot.info)
        val result = engine.process(file, info, requireNotNull(snapshot.selection), target,
            directory = requireNotNull(workspace).directory) { progress -> mutable.update { if (it.busy) it.copy(progress = progress) else it } }
        currentCoroutineContext().ensureActive()
        mutable.update { it.copy(result = result) }
        withContext(Dispatchers.IO) { snapshot.result?.file?.takeIf { it != result.file }?.delete() }
        Log.i("StickerAnimation", "success frames=" + result.info.frames.size + " durationMs=" + result.info.durationMs() + " bytes=" + result.file.length() + " attempts=" + result.attempts)
    }
    fun cancel() {
        generation++; job?.cancel()
        mutable.update { it.copy(busy = false, progress = null) }
    }
    fun reset() {
        val token = ++generation
        job?.cancel()
        mutable.value = AnimationLabState()
        // All operations and cleanup share the gate, including a chain of cancelled jobs.
        CoroutineScope(Dispatchers.Main.immediate).launch {
            operations.withLock {
                if (token == generation) {
                    val owned = workspace; workspace = null; source = null
                    withContext(Dispatchers.IO) { owned?.close() }
                }
            }
        }
    }
    override fun onCleared() { reset() }
}
