package com.dmc.stickersfaciles.feature.whatsapp.data

import com.dmc.stickersfaciles.core.library.data.copyAndHash
import com.dmc.stickersfaciles.core.library.data.MediaCopyLimit
import com.dmc.stickersfaciles.feature.whatsapp.domain.SharedImportPolicy
import java.io.InputStream
import java.io.OutputStream

class ImportBudgetExceeded : java.io.IOException()
/** Same streaming budget for selected files and source inspections, including unknown/false sizes. */
suspend fun copyImport(input: InputStream, output: OutputStream, maximum: Long = SharedImportPolicy.MAX_FILE_BYTES): String {
    require(maximum in 0..SharedImportPolicy.MAX_FILE_BYTES)
    return try { copyAndHash(input, output, maximum) } catch (_: MediaCopyLimit) { throw ImportBudgetExceeded() }
}
