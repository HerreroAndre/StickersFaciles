package com.dmc.stickersfaciles.feature.editor.animation

import com.dmc.stickersfaciles.feature.editor.EditCrop

/** Budgets are processing policy, not format limits or WhatsApp input limits. */
object AnimationCapabilities {
    val inputMimes = listOf(AnimationKind.MP4, AnimationKind.GIF, AnimationKind.WEBP).map { it.mime }
    const val MAX_INPUT_BYTES = 256L * 1024 * 1024
    const val MAX_GIF_BYTES = 32L * 1024 * 1024 // Decoder retains compressed input.
    const val MAX_VIDEO_PIXELS = 8_388_608L // Retriever may allocate the full decoded frame before scaling.
    const val MAX_GIF_PIXELS = 16_777_216L // Source index plane; composed frames are downsampled.
    const val MAX_TIMESTAMPS = 200_000 // Bounded metadata index, not a duration rejection.
    const val LOCAL_MAX_SIDE = 1024
    const val LOCAL_MAX_DURATION_MS = 30_000L
    const val LOCAL_MAX_BYTES = 64L * 1024 * 1024
    const val MAX_OUTPUT_FRAMES = 600
    const val ZERO_DELAY_FALLBACK_US = 100_000L
    const val WHATSAPP_SIDE = 512
    const val WHATSAPP_MAX_BYTES = 500L * 1024
    const val WHATSAPP_MAX_DURATION_MS = 10_000L
    const val WHATSAPP_MIN_FRAME_MS = 8
    const val MIN_PACK = 3
    const val MAX_PACK = 30
}
enum class AnimationKind(val mime: String) { GIF("image/gif"), WEBP("image/webp"), MP4("video/mp4") }
enum class AnimationIssue { INACCESSIBLE, CORRUPT, FORMAT, CODEC, DURATION, RESOURCES, TOO_LARGE, SHORTEN_SELECTION }
class AnimationFailure(val issue: AnimationIssue, cause: Throwable? = null) : Exception(issue.name, cause)
data class SourceFrame(val index: Int, val timestampUs: Long, val durationUs: Long)
data class AnimationInfo(val kind: AnimationKind, val bytes: Long, val width: Int, val height: Int,
    val durationUs: Long, val frames: List<SourceFrame>, val orientation: Int = 0, val alpha: Boolean? = null,
    val audio: Boolean = false, val loops: Int = 0, val codec: String? = null, val substitutedZeroDelays: Boolean = false, val videoOffsetUs: Long = 0) {
    val mime: String get() = kind.mime
}
data class AnimationSelection(val startUs: Long, val endUs: Long, val speedPermille: Int = 1000, val loops: Int = 0)
data class PlannedFrame(val sourceIndex: Int, val sourceTimeUs: Long, val durationMs: Int)
data class FrameTransform(val crop: EditCrop = EditCrop(), val angle: Float = 0f,
    val flipX: Boolean = false, val flipY: Boolean = false, val maxSide: Int = 768, val square: Boolean = false) {
    fun validate() {
        require(crop.valid() && angle.isFinite() && angle in -360f..360f && maxSide in 16..AnimationCapabilities.LOCAL_MAX_SIDE)
    }
}
data class AnimationProgress(val completed: Int, val total: Int, val attempt: Int,
    val stage: com.dmc.stickersfaciles.core.media.MediaStage = com.dmc.stickersfaciles.core.media.MediaStage.VISUAL)
enum class AnimationTarget { LOCAL, WHATSAPP }

object AnimationTimeline {
    /** Microseconds from source; integer speed in thousandths. Quantize cumulative time, never every interval independently. */
    fun plan(info: AnimationInfo, selection: AnimationSelection, target: AnimationTarget): List<PlannedFrame> {
        require(selection.startUs >= 0 && selection.endUs > selection.startUs && selection.endUs <= info.durationUs)
        require(selection.speedPermille in 250..4000 && selection.loops in 0..65535)
        val maximum = if (target == AnimationTarget.WHATSAPP) AnimationCapabilities.WHATSAPP_MAX_DURATION_MS else AnimationCapabilities.LOCAL_MAX_DURATION_MS
        if (selection.endUs - selection.startUs > maximum * selection.speedPermille) throw AnimationFailure(AnimationIssue.SHORTEN_SELECTION)
        require(info.frames.isNotEmpty() && info.frames.size <= AnimationCapabilities.MAX_TIMESTAMPS)
        var lastEnd = 0L
        val result = mutableListOf<PlannedFrame>()
        for (frame in info.frames) {
            require(frame.timestampUs >= lastEnd && frame.durationUs > 0 && frame.timestampUs <= info.durationUs - frame.durationUs)
            lastEnd = frame.timestampUs + frame.durationUs
            val from = maxOf(selection.startUs, frame.timestampUs)
            val to = minOf(selection.endUs, lastEnd)
            if (to <= from) continue
            fun ms(t: Long) = (t - selection.startUs + selection.speedPermille / 2) / selection.speedPermille
            val duration = (ms(to) - ms(from)).toInt()
            if (duration > 0) result += PlannedFrame(frame.index, from, duration)
        }
        if (result.sumOf { it.durationMs }.toLong() != (selection.endUs - selection.startUs + selection.speedPermille / 2) / selection.speedPermille)
            throw AnimationFailure(AnimationIssue.DURATION)
        val minimum = if (target == AnimationTarget.WHATSAPP) AnimationCapabilities.WHATSAPP_MIN_FRAME_MS else 1
        return reduce(result, minimum, AnimationCapabilities.MAX_OUTPUT_FRAMES).also {
            if (it.size < 2) throw AnimationFailure(AnimationIssue.DURATION)
        }
    }
    /** Keep first image of each window, add its held time. Never trim duration or change playback speed. */
    fun reduce(frames: List<PlannedFrame>, minimumMs: Int, maximumFrames: Int): List<PlannedFrame> {
        require(minimumMs > 0 && maximumFrames >= 2)
        val total = frames.sumOf { it.durationMs }
        val window = maxOf(minimumMs, (total + maximumFrames - 1) / maximumFrames)
        val out = mutableListOf<PlannedFrame>()
        var first: PlannedFrame? = null; var duration = 0
        for (frame in frames) {
            require(frame.durationMs > 0)
            if (first == null) first = frame
            duration += frame.durationMs
            if (duration >= window) { out += first.copy(durationMs = duration); first = null; duration = 0 }
        }
        if (first != null) {
            if (out.isEmpty()) out += first.copy(durationMs = duration)
            else out[out.lastIndex] = out.last().copy(durationMs = out.last().durationMs + duration)
        }
        return out
    }
}
object AnimatedWhatsAppProfile {
    /** Container integrity and header facts only; decode validation is also mandatory before publishing an engine result. */
    fun validate(info: AnimatedWebp.Info, bytes: Long): Set<AnimationIssue> = buildSet {
        if (info.frames.size < 2 || info.width != AnimationCapabilities.WHATSAPP_SIDE || info.height != AnimationCapabilities.WHATSAPP_SIDE)
            add(AnimationIssue.FORMAT)
        if (!info.alpha || bytes <= 0) add(AnimationIssue.FORMAT)
        if (bytes > AnimationCapabilities.WHATSAPP_MAX_BYTES) add(AnimationIssue.TOO_LARGE)
        if (info.durationMs() !in 1..AnimationCapabilities.WHATSAPP_MAX_DURATION_MS ||
            info.frames.any { it.durationMs < AnimationCapabilities.WHATSAPP_MIN_FRAME_MS } || info.loopCount != 0) add(AnimationIssue.DURATION)
    }
}
