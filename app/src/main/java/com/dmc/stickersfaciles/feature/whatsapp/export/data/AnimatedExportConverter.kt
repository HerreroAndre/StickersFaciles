package com.dmc.stickersfaciles.feature.whatsapp.export.data

import android.graphics.Bitmap
import android.os.Build
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.*

/** Uses the same engine as the editor. Never trims a library animation implicitly. */
class AnimatedExportConverter(private val engine: AnimationEngine = AnimationEngine(), private val static: StaticExportConverter = StaticExportConverter()) {
    suspend fun issues(file: File): List<ExportIssue> = withContext(Dispatchers.Default) {
        try {
            val info=engine.inspect(file)
            if (info.kind != AnimationKind.WEBP) return@withContext listOf(ExportIssue.FORMAT)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.VALIDATE,animated=true,width=info.width,height=info.height,frames=info.frames.size,durationMs=info.durationUs/1000,outputBytes=file.length()))
            val errors=AnimatedWhatsAppProfile.validate(AnimatedWebp.inspect(file),file.length())
            if (errors.isNotEmpty()) return@withContext errors.map(::issue)
            openFrameReader(file,info,512).use { reader ->
                val row=IntArray(info.width)
                for(frame in info.frames) {
                    currentCoroutineContext().ensureActive()
                    val bitmap=reader.frame(frame.index,frame.timestampUs)
                    try {
                        var transparent=false
                        for(y in 0 until bitmap.height) {
                            currentCoroutineContext().ensureActive()
                            bitmap.getPixels(row,0,bitmap.width,0,y,bitmap.width,1)
                            if(row.any { android.graphics.Color.alpha(it)<255 }) { transparent=true;break }
                        }
                        if(!transparent) return@withContext listOf(ExportIssue.TRANSPARENCY)
                    } finally { bitmap.recycle() }
                }
            }
            emptyList()
        } catch (e: CancellationException) { throw e }
        catch (e: AnimationFailure) { listOf(issue(e.issue)) }
        catch (_: Exception) { listOf(ExportIssue.INTEGRITY) }
    }
    suspend fun convert(source: File, target: File, progress:(AnimationProgress)->Unit = {}): Int = withContext(Dispatchers.Default) {
        try {
            val info=engine.inspect(source)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.INSPECT,animated=true,width=info.width,height=info.height,frames=info.frames.size,durationMs=info.durationUs/1000,inputBytes=source.length()))
            if (info.durationUs > AnimationCapabilities.WHATSAPP_MAX_DURATION_MS*1000) throw ExportFailure(ExportIssue.DURATION)
            if (info.kind==AnimationKind.WEBP && info.width==512 && info.height==512 && source.length()<=AnimationCapabilities.WHATSAPP_MAX_BYTES && issues(source).isEmpty()) {
                source.inputStream().use { input -> FileOutputStream(target).use { out ->
                    com.dmc.stickersfaciles.core.library.data.copyAndHash(input,out);out.fd.sync()
                } }
                return@withContext -1
            }
            var lastAttempt=0
            val result=engine.process(source,info,AnimationSelection(0,info.durationUs),AnimationTarget.WHATSAPP,directory=target.parentFile!!) { p ->
                progress(p)
                if(p.attempt!=lastAttempt) {
                    lastAttempt=p.attempt
                    ExportDiagnostics.record(ExportDiagnostic(ExportStage.CONVERT,animated=true,attempt=p.attempt,frames=p.total))
                }
            }
            try {
                sourceCopy(result.file,target)
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.CONVERT,animated=true,outputBytes=target.length(),frames=result.info.frames.size,durationMs=result.info.durationMs(),attempt=result.attempts))
                AnimationEncodingPolicy.attempts(Build.VERSION.SDK_INT,AnimationTarget.WHATSAPP)[result.attempts-1].quality
            } finally { result.file.delete() }
        } catch (e: CancellationException) { throw e }
        catch (e: AnimationFailure) { throw ExportFailure(issue(e.issue)) }
        catch (e: ExportFailure) { throw e }
        catch (_: OutOfMemoryError) { throw ExportFailure(ExportIssue.SPACE) }
        catch (_: Exception) { throw ExportFailure(ExportIssue.INTEGRITY) }
    }
    private suspend fun sourceCopy(source:File,target:File) {
        source.inputStream().use { input -> FileOutputStream(target).use { out ->
            com.dmc.stickersfaciles.core.library.data.copyAndHash(input,out);out.fd.sync()
        } }
    }
    suspend fun icon(source: File, target: File) = withContext(Dispatchers.Default) {
        val info=engine.inspect(source)
        val bitmap=engine.preview(source,info,0,96)
        val still=File.createTempFile("icon-", ".png", target.parentFile)
        try {
            try { FileOutputStream(still).use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it));it.fd.sync() } }
            finally { bitmap.recycle() }
            static.convert(still,target,true)
        } finally { still.delete() }
    }
    private fun issue(issue:AnimationIssue) = when(issue) {
        AnimationIssue.DURATION,AnimationIssue.SHORTEN_SELECTION -> ExportIssue.DURATION
        AnimationIssue.TOO_LARGE -> ExportIssue.SIZE
        AnimationIssue.INACCESSIBLE -> ExportIssue.STORAGE
        AnimationIssue.RESOURCES -> ExportIssue.COMPRESSION
        AnimationIssue.FORMAT,AnimationIssue.CODEC -> ExportIssue.FORMAT
        else -> ExportIssue.INTEGRITY
    }
}
