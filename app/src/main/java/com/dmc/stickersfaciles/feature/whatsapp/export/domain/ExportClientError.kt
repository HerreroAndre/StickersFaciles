package com.dmc.stickersfaciles.feature.whatsapp.export.domain

import java.util.Locale

/** Categories of documented diagnostic text, not private client error codes or proof of file validity. */
enum class ExportClientError {
    NOT_PROVIDED, EMPTY, GENERIC_PACK, SOUND_EDIT_LIST, SOUND_DURATION, SOUND_SIZE, SOUND_FORMAT,
    SOUND_READ, VISUAL_FORMAT, VISUAL_SIZE, VISUAL_DURATION, OTHER
}
object ExportClientErrorClassifier {
    /** Inspect a bounded prefix only. Never return/log the text, filenames, identifiers or captured values. */
    fun classify(text:String?):ExportClientError {
        if(text==null) return ExportClientError.NOT_PROVIDED
        val prefix=text.take(2048).trim().lowercase(Locale.ROOT)
        if(prefix.isEmpty()) return ExportClientError.EMPTY
        return when {
            prefix.startsWith("there's a problem with the sticker pack") -> ExportClientError.GENERIC_PACK
            prefix.startsWith("a .m4a sticker sound must not contain an edit list") -> ExportClientError.SOUND_EDIT_LIST
            prefix.startsWith("sticker sound max duration is:") || prefix.startsWith("cannot read the duration of the sticker sound") -> ExportClientError.SOUND_DURATION
            prefix.startsWith("sticker sound should be at most") -> ExportClientError.SOUND_SIZE
            prefix.startsWith("a .opus sticker sound should be opus audio in an ogg container") ||
                prefix.startsWith("a .m4a sticker sound should be aac audio in an mp4") ||
                prefix.startsWith("sticker sound should be a .opus") -> ExportClientError.SOUND_FORMAT
            prefix.startsWith("cannot open sticker sound file") || prefix.startsWith("sticker sound file is empty") -> ExportClientError.SOUND_READ
            prefix.startsWith("error parsing webp image") -> ExportClientError.VISUAL_FORMAT
            prefix.startsWith("animated sticker should be less than") || prefix.startsWith("static sticker should be less than") -> ExportClientError.VISUAL_SIZE
            prefix.startsWith("sticker animation max duration is:") || prefix.startsWith("animated sticker frame duration limit is") -> ExportClientError.VISUAL_DURATION
            else -> ExportClientError.OTHER
        }
    }
}
