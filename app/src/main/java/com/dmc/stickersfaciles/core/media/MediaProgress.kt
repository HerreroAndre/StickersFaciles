package com.dmc.stickersfaciles.core.media

enum class MediaStage { PREPARING, VISUAL, AUDIO, VALIDATING, SAVING }

/** Progress belongs to one measured stage/attempt, never a fabricated overall ETA. */
data class MediaProgress(
    val stage: MediaStage = MediaStage.PREPARING,
    val completed: Long = 0,
    val total: Long = 0,
    val attempt: Int = 0
) {
    val fraction: Float? get() = if(total > 0) (completed.toDouble() / total).coerceIn(0.0,1.0).toFloat() else null
    val canCancel get() = stage != MediaStage.SAVING
}
