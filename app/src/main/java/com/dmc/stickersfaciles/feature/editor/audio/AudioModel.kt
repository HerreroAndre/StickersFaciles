package com.dmc.stickersfaciles.feature.editor.audio

/** Processing budgets, independent of the official output limits. All timeline values use microseconds. */
object AudioCapabilities {
    const val MAX_INPUT_BYTES = 256L * 1024 * 1024 // Private bounded copy, never loaded whole.
    const val LOCAL_MAX_US = 30_000_000L
    const val LOCAL_MAX_BYTES = 8L * 1024 * 1024 // 30s mono PCM16/48k is 2.88MB.
    const val WHATSAPP_MAX_US = 10_000_000L
    const val WHATSAPP_MAX_BYTES = 256L * 1024 // Official Android README and validator, rechecked 2026-12-15.
    const val RECOMMENDED_BYTES = 100_000L
    const val RATE = 48_000
    const val MIN_INPUT_RATE = 8_000
    const val MAX_INPUT_RATE = 192_000
    const val MAX_CHANNELS = 8
    const val MAX_TRACKS = 32
    const val WAVE_POINTS = 256
    const val BLOCK_SAMPLES = 4096
    val inputMimes = arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/aac", "audio/ogg", "audio/opus", "video/mp4")
    val decoderMimes = setOf("audio/mpeg", "audio/raw", "audio/mp4a-latm", "audio/opus", "audio/vorbis")
}
enum class AudioIssue { ACCESS, FORMAT, CORRUPT, CODEC, NO_AUDIO, DURATION, TOO_LARGE, RESOURCES, MICROPHONE, PERMISSION, PROCESSING }
class AudioFailure(val issue: AudioIssue, cause: Throwable? = null) : Exception(issue.name, cause)
enum class AudioTarget { LOCAL, WHATSAPP }
enum class SoundEncoding(val mime: String, val extension: String) { OPUS("audio/opus", "opus"), AAC("audio/mp4a-latm", "m4a") }
data class AudioTrackInfo(val index: Int, val mime: String, val rate: Int, val channels: Int, val durationUs: Long, val startUs: Long, val language: String?)
data class AudioInfo(val bytes: Long, val tracks: List<AudioTrackInfo>, val hasVideo: Boolean)
data class AudioSelection(val startUs: Long, val endUs: Long, val offsetUs: Long = 0, val tailUs: Long = 0, val gain: Float = 1f, val normalize: Boolean = false) {
    fun plan(sourceUs: Long, target: AudioTarget): AudioPlan {
        require(sourceUs > 0 && startUs >= 0 && endUs > startUs && endUs <= sourceUs)
        require(offsetUs in -AudioCapabilities.LOCAL_MAX_US..AudioCapabilities.LOCAL_MAX_US &&
            tailUs in 0..AudioCapabilities.LOCAL_MAX_US && gain.isFinite() && gain in 0f..2f)
        val crop = maxOf(0, -offsetUs)
        require(crop < endUs - startUs)
        val lead = maxOf(0, offsetUs)
        val content = endUs - startUs - crop
        val maximum = if (target == AudioTarget.WHATSAPP) AudioCapabilities.WHATSAPP_MAX_US else AudioCapabilities.LOCAL_MAX_US
        if (content > maximum - lead - tailUs) throw AudioFailure(AudioIssue.DURATION)
        val duration = lead + content + tailUs
        return AudioPlan(startUs + crop, endUs, lead, tailUs, duration)
    }
}
data class AudioPlan(val fromUs: Long, val toUs: Long, val leadUs: Long, val tailUs: Long, val durationUs: Long)
data class AudioProgress(val completedUs: Long, val totalUs: Long)
data class AudioResult(val file: java.io.File, val durationUs: Long, val hash: String, val waveform: List<Float>, val encoding: SoundEncoding?)
object SoundProfile {
    /** Mirrors the official AAC metadata-reader requirement, independent of successful sample decoding. */
    fun aacMetadataDurationMs(value:Long?):Long {
        if(value==null || value<=0) throw AudioFailure(AudioIssue.CORRUPT)
        if(value>AudioCapabilities.WHATSAPP_MAX_US/1000) throw AudioFailure(AudioIssue.DURATION)
        return value
    }
    fun safeName(name: String) = name.length in 1..128 && name.matches(Regex("[A-Za-z0-9_-]+\\.(opus|m4a)"))
    fun validate(name: String, bytes: Long, durationUs: Long) {
        require(safeName(name))
        if (bytes !in 1..AudioCapabilities.WHATSAPP_MAX_BYTES) throw AudioFailure(AudioIssue.TOO_LARGE)
        if (durationUs !in 1..AudioCapabilities.WHATSAPP_MAX_US) throw AudioFailure(AudioIssue.DURATION)
    }
}
