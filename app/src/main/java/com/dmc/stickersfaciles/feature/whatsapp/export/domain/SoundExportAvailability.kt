package com.dmc.stickersfaciles.feature.whatsapp.export.domain

/** Code-level gate. No preference, UI switch or installed client version can authorize publication. */
object SoundExportAvailability {
    val enabled: Boolean get() = false // Requires physical POC-04 AND explicit user approval in a later change.
    fun canPublish(hasSound:Boolean) = !hasSound || enabled
    fun requirePublication(hasSound:Boolean) {
        if(!canPublish(hasSound)) throw ExportFailure(ExportIssue.SOUND_PENDING)
    }
}
