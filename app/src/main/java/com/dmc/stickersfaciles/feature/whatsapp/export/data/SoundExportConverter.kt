package com.dmc.stickersfaciles.feature.whatsapp.export.data

import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import kotlinx.coroutines.*

/** Preparation only. Successful conversion cannot grant publication authorization. */
class SoundExportConverter(private val engine:AudioEngine = AudioEngine()) {
    suspend fun convert(sticker:Sticker, source:File, directory:File, basename:String):ExportSound {
        val audio=requireNotNull(sticker.audio)
        if(!source.isFile || AudioEngine.hash(source)!=audio.hash) throw ExportFailure(ExportIssue.INTEGRITY)
        val info=AudioInspector().inspect(source)
        val track=info.tracks.single()
        val selection=AudioSelection(0,track.durationUs,offsetUs=sticker.audioOffsetMs*1000)
        try { selection.plan(track.durationUs,AudioTarget.WHATSAPP) }
        catch(_:Exception) { throw ExportFailure(ExportIssue.DURATION) }
        val encoding=when(audio.mime) { "audio/ogg","audio/opus" -> SoundEncoding.OPUS; "audio/mp4" -> SoundEncoding.AAC; else -> null }
        if(encoding!=null && sticker.audioOffsetMs==0L) {
            val target=File(directory,basename+"."+encoding.extension)
            source.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output);output.fd.sync() } }
            try {
                val duration=engine.validate(target,encoding,AudioTarget.WHATSAPP)
                return ExportSound(target.name,AudioEngine.hash(target),target.length(),if(encoding==SoundEncoding.OPUS) "audio/ogg" else "audio/mp4",duration,audio.hash)
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { target.delete() } // Re-encode content; never disguise it with a new extension.
        }
        val workspace=AudioWorkspace(directory)
        val result=try { engine.process(source,track.index,selection,AudioTarget.WHATSAPP,workspace,SoundEncoding.OPUS) }
        catch(e:AudioFailure) { throw ExportFailure(if(e.issue==AudioIssue.DURATION) ExportIssue.DURATION else ExportIssue.COMPRESSION) }
        val target=File(directory,basename+".opus")
        check(result.file.renameTo(target))
        return ExportSound(target.name,result.hash,target.length(),"audio/ogg",result.durationUs,audio.hash)
    }
    suspend fun validate(file:File,sound:ExportSound) {
        SoundProfile.validate(sound.name,sound.bytes,sound.durationUs)
        require(sound.hash.matches(Regex("[a-f0-9]{64}")) && AudioEngine.hash(file)==sound.hash && file.length()==sound.bytes)
        val encoding=when(sound.mime) { "audio/ogg" -> SoundEncoding.OPUS; "audio/mp4" -> SoundEncoding.AAC; else -> throw ExportFailure(ExportIssue.FORMAT) }
        require(file.extension==encoding.extension)
        engine.validate(file,encoding,AudioTarget.WHATSAPP,sound.durationUs)
    }
}
