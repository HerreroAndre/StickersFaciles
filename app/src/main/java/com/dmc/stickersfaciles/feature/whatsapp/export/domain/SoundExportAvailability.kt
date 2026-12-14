package com.dmc.stickersfaciles.feature.whatsapp.export.domain

/** Availability authorized in 6C.1; neither installation version nor an add result proves playback. */
object SoundExportAvailability {
    val enabled: Boolean get() = true
    val physicalCompatibilityVerified: Boolean get() = false
    fun canPublish(hasSound:Boolean) = !hasSound || enabled
    fun requirePublication(hasSound:Boolean) {
        if(!canPublish(hasSound)) throw ExportFailure(ExportIssue.SOUND_PENDING)
    }
}
