package com.dmc.stickersfaciles.feature.whatsapp.export.data

import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import kotlinx.coroutines.*

/** Private preparation, always validated before a resource can enter a published snapshot. */
class SoundExportConverter(private val engine: AudioEngine = AudioEngine()) {
    suspend fun convert(sticker: Sticker, source: File, directory: File, basename: String): ExportSound {
        return try {
        require(ExportProfile.filename("$basename.opus"))
        val audio = requireNotNull(sticker.audio)
        if (!source.isFile || AudioEngine.hash(source) != audio.hash) throw ExportFailure(ExportIssue.INTEGRITY)
        val info = AudioInspector().inspect(source)
        val track = info.tracks.singleOrNull() ?: throw ExportFailure(ExportIssue.SOUND_FORMAT)
        if (info.hasVideo) throw ExportFailure(ExportIssue.SOUND_FORMAT)
        val selection = AudioSelection(0, track.durationUs, offsetUs = Math.multiplyExact(sticker.audioOffsetMs, 1000L))
        try { selection.plan(track.durationUs, AudioTarget.WHATSAPP) }
        catch (_: IllegalArgumentException) { throw ExportFailure(ExportIssue.SOUND_DURATION) }
        val encoding = when (audio.mime) {
            "audio/ogg", "audio/opus" -> SoundEncoding.OPUS
            "audio/mp4" -> SoundEncoding.AAC
            else -> null
        }
        if (encoding != null && sticker.audioOffsetMs == 0L && source.length() <= AudioCapabilities.WHATSAPP_MAX_BYTES) {
            val target = File(directory, basename + "." + encoding.extension)
            require(!target.exists())
            var accepted = false
            try {
                source.inputStream().use { input -> target.outputStream().use { output -> copyAndHash(input, output); output.fd.sync() } }
                val duration = engine.validate(target, encoding, AudioTarget.WHATSAPP)
                currentCoroutineContext().ensureActive()
                val sound = descriptor(target, duration, encoding, audio.hash)
                accepted = true
                return sound
            } catch (e: CancellationException) { throw e }
            catch (_: AudioFailure) { /* Re-encode; the original remains immutable. */ }
            catch (_: IllegalArgumentException) { /* Container/decoder validation rejected reuse. */ }
            finally { if (!accepted) target.delete() }
        }
        val (chosen, result) = SoundExportPolicy.encode { codec ->
            codec to engine.process(source, track.index, selection, AudioTarget.WHATSAPP, AudioWorkspace(directory), codec)
        }
        try {
            currentCoroutineContext().ensureActive()
            val target = File(directory, basename + "." + chosen.extension)
            check(!target.exists() && result.file.renameTo(target))
            descriptor(target, result.durationUs, chosen, audio.hash)
        } finally { result.file.delete() }
    } catch (e: CancellationException) { throw e }
      catch (e: AudioFailure) { throw ExportFailure(SoundExportPolicy.issue(e)) }
    }

    private fun descriptor(file: File, duration: Long, encoding: SoundEncoding, sourceHash: String) =
        ExportSound(file.name, AudioEngine.hash(file), file.length(),
            if (encoding == SoundEncoding.OPUS) "audio/ogg" else "audio/mp4", duration, sourceHash)

    suspend fun validate(file: File, sound: ExportSound) {
        require(SoundExportPolicy.metadata(sound.name, sound.mime, sound.bytes, sound.durationUs, sound.hash))
        require(AudioEngine.hash(file) == sound.hash && file.length() == sound.bytes)
        val encoding = if (sound.mime == "audio/ogg") SoundEncoding.OPUS else SoundEncoding.AAC
        engine.validate(file, encoding, AudioTarget.WHATSAPP, sound.durationUs)
    }
}
