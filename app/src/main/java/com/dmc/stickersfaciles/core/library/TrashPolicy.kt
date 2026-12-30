package com.dmc.stickersfaciles.core.library

object TrashPolicy {
    const val DAY_MS = 86_400_000L
    const val RETENTION_MS = 30 * DAY_MS
    fun expired(deletedAt: Long?, now: Long): Boolean =
        deletedAt != null && deletedAt >= 0 && now >= deletedAt && now - deletedAt >= RETENTION_MS
    fun remainingDays(deletedAt: Long, now: Long): Int {
        val elapsed = if(now >= deletedAt && deletedAt >= 0) now - deletedAt else 0L
        val remaining = (RETENTION_MS - elapsed.coerceAtMost(RETENTION_MS))
        return ((remaining + DAY_MS - 1) / DAY_MS).toInt()
    }
}
data class TrashToken(val generations: Map<String, Long> = emptyMap())
data class TrashResult(val changed: Set<String> = emptySet(), val failed: Set<String> = emptySet())
class StickerInTrash(val ids: Set<String>) : Exception()
enum class RetentionReason { FREE, DRAFT, SNAPSHOT, RECOVERY_OR_UNKNOWN, NON_CANONICAL }
fun canDeleteMedia(stickerReferences: Int, pending: Boolean, reason: RetentionReason, coldStart: Boolean) =
    stickerReferences == 0 && pending && reason == RetentionReason.FREE && coldStart
