package com.dmc.stickersfaciles.feature.editor.animation

import android.content.ContentResolver
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AnimationResult(val file: File, val info: AnimatedWebp.Info, val attempts: Int, val reducedFrames: Boolean)
class AnimationEngine(private val inspector: AnimationInspector = AnimationInspector()) {
    private val processing = Mutex()
    suspend fun inspect(file: File) = inspector.inspect(file)
    suspend fun preview(file: File, info: AnimationInfo, timeUs: Long, side: Int = 256): Bitmap = withContext(Dispatchers.Default) {
        require(side in 16..AnimationCapabilities.LOCAL_MAX_SIDE && timeUs in 0 until info.durationUs)
        val frame = info.frames.last { it.timestampUs <= timeUs }
        openFrameReader(file, info, side).use { it.frame(frame.index, frame.timestampUs) }
    }
    /** Destination must be a NEW file belonging to the caller. No source/original is ever written. */
    suspend fun process(source: File, info: AnimationInfo, selection: AnimationSelection, target: AnimationTarget,
        transform: FrameTransform = FrameTransform(), directory: File, renderFrame: (suspend (Bitmap) -> Bitmap)? = null,
        renderTimedFrame: (suspend (Bitmap, Int, Long) -> Bitmap)? = null, progress: (AnimationProgress) -> Unit = {}): AnimationResult = processing.withLock { withContext(Dispatchers.Default) {
        transform.validate()
        val plan = try { AnimationTimeline.plan(info, selection, target) }
        catch (e: IllegalArgumentException) { throw AnimationFailure(AnimationIssue.DURATION, e) }
        if (target == AnimationTarget.WHATSAPP && selection.loops != 0) throw AnimationFailure(AnimationIssue.DURATION)
        if (!directory.isDirectory && !directory.mkdirs()) throw AnimationFailure(AnimationIssue.INACCESSIBLE)
        val output = File(directory, UUID.randomUUID().toString() + ".webp")
        val temp = File(directory, output.name + ".part")
        val limit = if (target == AnimationTarget.WHATSAPP) AnimationCapabilities.WHATSAPP_MAX_BYTES else AnimationCapabilities.LOCAL_MAX_BYTES
        // Few bounded choices; first preserve timing, then hold selected frames longer. Never change selected duration/speed.
        val attempts = AnimationEncodingPolicy.attempts(Build.VERSION.SDK_INT,target)
        try {
            for ((attempt, settings) in attempts.withIndex()) {
                ensureActive()
                val selected = AnimationTimeline.reduce(plan, settings.minimumFrameMs, AnimationCapabilities.MAX_OUTPUT_FRAMES)
                if (selected.size < 2) throw AnimationFailure(AnimationIssue.DURATION)
                progress(AnimationProgress(0,selected.size,attempt+1))
                val rendering = if (target == AnimationTarget.WHATSAPP) transform.copy(maxSide = AnimationCapabilities.WHATSAPP_SIDE, square = true) else transform
                try {
                    openFrameReader(source, info, AnimationEncodingPolicy.decodeSide(target,renderFrame!=null || renderTimedFrame!=null || transform.crop!=com.dmc.stickersfaciles.feature.editor.EditCrop())).use { reader ->
                        var writer: AnimatedWebp.Writer? = null
                        try {
                            selected.forEachIndexed { index, frame ->
                                ensureActive()
                                val decoded = reader.frame(frame.sourceIndex, frame.sourceTimeUs)
                                val bitmap = try {
                                    if (renderFrame == null && renderTimedFrame == null) AnimationFrameTransform.render(decoded, rendering)
                                    else {
                                        val edited = if (renderTimedFrame != null) renderTimedFrame(decoded, frame.sourceIndex, frame.sourceTimeUs) else requireNotNull(renderFrame)(decoded)
                                        if (target == AnimationTarget.WHATSAPP) try { AnimationFrameTransform.render(edited, rendering.copy(crop = com.dmc.stickersfaciles.feature.editor.EditCrop(), angle = 0f, flipX = false, flipY = false)) } finally { edited.recycle() }
                                        else edited
                                    }
                                } finally { decoded.recycle() }
                                require(bitmap.width <= AnimationCapabilities.LOCAL_MAX_SIDE && bitmap.height <= AnimationCapabilities.LOCAL_MAX_SIDE)
                                try {
                                    if (writer == null) writer = AnimatedWebp.Writer(temp, bitmap.width, bitmap.height, selection.loops, AnimationCapabilities.LOCAL_MAX_BYTES)
                                    val encoded = ByteArrayOutputStream()
                                    val format = if (Build.VERSION.SDK_INT >= 30) {
                                        if (settings.quality == -1) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
                                    } else {
                                        @Suppress("DEPRECATION") val compatible = Bitmap.CompressFormat.WEBP
                                        compatible
                                    }
                                    if (!bitmap.compress(format, if (settings.quality == -1) 100 else settings.quality, encoded)) throw AnimationFailure(AnimationIssue.CORRUPT)
                                    try { requireNotNull(writer).add(encoded.toByteArray(), frame.durationMs) }
                                    catch (e: AnimatedWebp.SizeLimitException) { throw AnimationFailure(AnimationIssue.TOO_LARGE, e) }
                                    // Cut an oversized WhatsApp attempt early, before more decoding/compression.
                                    if (temp.length() > limit) throw AnimationFailure(AnimationIssue.TOO_LARGE)
                                } finally { bitmap.recycle() }
                                ensureActive()
                                progress(AnimationProgress(index + 1, selected.size, attempt + 1))
                            }
                            requireNotNull(writer).finish()
                        } finally { writer?.close() }
                    }
                    ensureActive()
                    progress(AnimationProgress(0,0,attempt+1,com.dmc.stickersfaciles.core.media.MediaStage.VALIDATING))
                    val checked = AnimatedWebp.inspect(temp)
                    if (checked.durationMs() != selected.sumOf { it.durationMs }.toLong()) throw AnimationFailure(AnimationIssue.DURATION)
                    if (target == AnimationTarget.WHATSAPP) {
                        val issues = AnimatedWhatsAppProfile.validate(checked, temp.length())
                        if (issues.isNotEmpty()) throw AnimationFailure(issues.first())
                    }
                    // Independent Android decoder must recognize the generated animation.
                    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(temp))
                    if (drawable !is AnimatedImageDrawable) throw AnimationFailure(AnimationIssue.CORRUPT)
                    drawable.stop()
                    val resultInfo = inspector.inspect(temp)
                    openFrameReader(temp, resultInfo).use { reader ->
                        val last = resultInfo.frames.last()
                        reader.frame(last.index, last.timestampUs).recycle() // Walks/decodes every generated ANMF.
                    }
                    ensureActive()
                    progress(AnimationProgress(0,0,attempt+1,com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
                    withContext(Dispatchers.IO) {
                        try { Files.move(temp.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE) }
                        catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(temp.toPath(), output.toPath()) }
                    }
                    return@withContext AnimationResult(output, checked, attempt + 1, selected.size < plan.size)
                } catch (e: AnimationFailure) {
                    if (e.issue != AnimationIssue.TOO_LARGE || attempt == attempts.lastIndex) {
                        throw e
                    }
                } finally { temp.delete() }
            }
            throw AnimationFailure(AnimationIssue.TOO_LARGE)
        } catch (e: CancellationException) { output.delete(); throw e }
        catch (e: AnimationFailure) { throw e }
        catch (e: OutOfMemoryError) { throw AnimationFailure(AnimationIssue.RESOURCES, e) }
        catch (e: IOException) { throw AnimationFailure(AnimationIssue.INACCESSIBLE, e) }
        catch (e: Exception) { throw AnimationFailure(AnimationIssue.CORRUPT, e) }
        finally { temp.delete() }
    } }
}
/** One operation owns one cache directory; cleanup never traverses library/drafts/export storage. */
class AnimationWorkspace(private val root: File) : Closeable {
    val directory = File(root, UUID.randomUUID().toString()).apply {
        if (!mkdirs()) throw AnimationFailure(AnimationIssue.INACCESSIBLE)
    }
    suspend fun copy(resolver: ContentResolver, uri: Uri): File = withContext(Dispatchers.IO) {
        val file = File(directory, "source")
        try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(65536); var bytes = 0L
                    while (true) {
                        ensureActive(); val n = input.read(buffer); if (n < 0) break
                        bytes += n
                        if (bytes > AnimationCapabilities.MAX_INPUT_BYTES) throw AnimationFailure(AnimationIssue.RESOURCES)
                        output.write(buffer, 0, n)
                    }
                    output.fd.sync()
                }
            } ?: throw AnimationFailure(AnimationIssue.INACCESSIBLE)
            file
        } catch (e: CancellationException) { file.delete(); throw e }
        catch (e: AnimationFailure) { file.delete(); throw e }
        catch (e: Exception) { file.delete(); throw AnimationFailure(AnimationIssue.INACCESSIBLE, e) }
    }
    override fun close() { directory.deleteRecursively() }
}
