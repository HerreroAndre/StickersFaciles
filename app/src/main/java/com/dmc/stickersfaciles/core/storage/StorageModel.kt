package com.dmc.stickersfaciles.core.storage

import com.dmc.stickersfaciles.core.library.Sticker

enum class StorageCategory { LIBRARY, DRAFTS, EXPORTS, CACHE, RECOVERY, OTHER }
enum class MediaUse { IN_USE, PENDING, UNREFERENCED, UNKNOWN, MISSING, DAMAGED }
data class MediaStorageAudit(
    val logicalBytes: Long = 0, val pendingBytes: Long = 0, val trashCount: Int = 0,
    val states: Map<MediaUse,Int> = emptyMap(), val largest: List<Sticker> = emptyList(),
    val paths: Set<String> = emptySet(), val complete: Boolean = true, val problemIds: Set<String> = emptySet(),
)
data class StorageUsage(val bytes: Map<StorageCategory,Long> = emptyMap(), val files: Int = 0, val complete: Boolean = true) {
    val total get() = bytes.values.sum()
}
data class StorageReport(val usage: StorageUsage, val media: MediaStorageAudit, val available: Long?,
    val exportProblems: Int, val unknownOriginals: Int, val deep: Boolean)
fun stickerBytes(sticker: Sticker): Long = sticker.asset.bytes + (sticker.audio?.takeIf { it.path != sticker.asset.path }?.bytes ?: 0)
data class CacheEntry(val path: String, val bytes: Long, val modified: Long, val key: String?)
data class CachePlan(val entries: List<CacheEntry>, val complete: Boolean) { val bytes get() = entries.sumOf { it.bytes } }
data class CacheResult(val deletedBytes: Long = 0, val deleted: Int = 0, val skipped: Int = 0, val complete: Boolean = true)
