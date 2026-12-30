package com.dmc.stickersfaciles.core.library.data

import com.dmc.stickersfaciles.core.library.RetentionReason
import com.dmc.stickersfaciles.feature.editor.DraftCodec
import java.io.File
import java.nio.file.Files

/** Read-only, bounded audit. Unknown or interrupted drafts/recovery prevent reclamation. */
class LibraryMediaAudit(private val drafts: File, private val recovery: File) {
    fun reason(hash: String): RetentionReason {
        if (recovery.exists() && (!recovery.isDirectory || recovery.listFiles() == null || recovery.listFiles()!!.isNotEmpty()))
            return RetentionReason.RECOVERY_OR_UNKNOWN
        if (!drafts.exists()) return RetentionReason.FREE
        if (!drafts.isDirectory) return RetentionReason.RECOVERY_OR_UNKNOWN
        return try {
            var count = 0
            for (file in drafts.walkTopDown()) {
                if(++count > 4096 || Files.isSymbolicLink(file.toPath())) return RetentionReason.RECOVERY_OR_UNKNOWN
                if(file.isDirectory) {
                    if(file.listFiles() == null) return RetentionReason.RECOVERY_OR_UNKNOWN
                    if(File(file,"original").exists() && !File(file,"state.bin").exists() && !File(file,"previous.bin").exists())
                        return RetentionReason.RECOVERY_OR_UNKNOWN
                } else {
                    if(file.name.contains(hash)) return RetentionReason.DRAFT
                    if(file.name.endsWith(".part")) return RetentionReason.RECOVERY_OR_UNKNOWN
                    if(file.name in setOf("state.bin","previous.bin")) {
                        if(file.length() !in 1..8_388_608) return RetentionReason.RECOVERY_OR_UNKNOWN
                        val project = DraftCodec.decode(file.readBytes())
                        if(project.originalHash == hash || project.sound?.hash == hash || project.recipe.mask?.hash == hash ||
                            project.recipe.temporalMask?.hash == hash) return RetentionReason.DRAFT
                    }
                }
            }
            RetentionReason.FREE
        } catch (_: OutOfMemoryError) { RetentionReason.RECOVERY_OR_UNKNOWN }
        catch (_: Exception) { RetentionReason.RECOVERY_OR_UNKNOWN }
    }
}
