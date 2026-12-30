package com.dmc.stickersfaciles.feature.whatsapp.export.domain

import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.feature.editor.audio.*
import kotlinx.coroutines.CancellationException

enum class SoundExportMode { INCLUDE, WITHOUT_SOUND_CONFIRMED }
enum class SoundClientStatus { OLDER_VERSION, UNVERIFIED }

/** The installed version is advisory; rollout and actual playback remain independent. */
object SoundClientCompatibility {
    fun status(version: String?): SoundClientStatus {
        val parts = version?.takeIf { it.matches(Regex("[0-9]+(\\.[0-9]+){3}")) }
            ?.split('.')?.map { it.toIntOrNull() ?: return SoundClientStatus.UNVERIFIED }
            ?: return SoundClientStatus.UNVERIFIED
        val minimum = listOf(2, 26, 48, 10)
        parts.indices.forEach { i ->
            if (parts[i] < minimum[i]) return SoundClientStatus.OLDER_VERSION
            if (parts[i] > minimum[i]) return SoundClientStatus.UNVERIFIED
        }
        return SoundClientStatus.UNVERIFIED
    }
}

object SoundExportPolicy {
    // Frozen historical bytes remain addressable; only new validation/publication uses the current official ceiling.
    const val HISTORICAL_MAX_BYTES = 1_000_000L
    fun members(stickers: List<Sticker>, mode: SoundExportMode) =
        if (mode == SoundExportMode.INCLUDE) stickers else stickers.map { it.copy(audio = null, audioOffsetMs = 0) }

    fun metadata(name: String, mime: String, bytes: Long, durationUs: Long, hash: String, historical: Boolean = false): Boolean =
        ExportProfile.filename(name) && SoundProfile.safeName(name) &&
            ((name.endsWith(".opus") && mime == "audio/ogg") || (name.endsWith(".m4a") && mime == "audio/mp4")) &&
            bytes in 1..(if(historical) HISTORICAL_MAX_BYTES else AudioCapabilities.WHATSAPP_MAX_BYTES) && durationUs in 1..AudioCapabilities.WHATSAPP_MAX_US &&
            hash.matches(Regex("[a-f0-9]{64}"))

    fun issue(failure: AudioFailure): ExportIssue = when (failure.issue) {
        AudioIssue.DURATION -> ExportIssue.SOUND_DURATION
        AudioIssue.TOO_LARGE -> ExportIssue.SOUND_SIZE
        AudioIssue.CODEC -> ExportIssue.SOUND_ENCODER
        AudioIssue.RESOURCES -> ExportIssue.STORAGE
        else -> ExportIssue.SOUND_FORMAT
    }

    /** Each attempt must return only after structure, actual format, size and full decode validation. */
    suspend fun <T> encode(onFailure:(SoundEncoding,AudioIssue)->Unit = { _,_-> },attempt: suspend (SoundEncoding) -> T): T {
        val failures = mutableListOf<AudioFailure>()
        for (encoding in listOf(SoundEncoding.OPUS, SoundEncoding.AAC)) {
            try { return attempt(encoding) }
            catch (e: CancellationException) { throw e }
            catch (e: AudioFailure) {
                onFailure(encoding,e.issue)
                if (e.issue == AudioIssue.RESOURCES || e.issue == AudioIssue.ACCESS) throw ExportFailure(issue(e))
                failures += e
            }
        }
        val failure = failures.firstOrNull { it.issue != AudioIssue.CODEC } ?: failures.last()
        throw ExportFailure(issue(failure))
    }
}
