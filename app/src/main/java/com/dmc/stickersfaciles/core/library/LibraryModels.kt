package com.dmc.stickersfaciles.core.library

import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.flow.Flow

enum class StickerType { STATIC, ANIMATED, SOUND }
data class Asset(val id: String, val hash: String, val path: String, val mime: String, val bytes: Long, val width: Int, val height: Int, val animated: Boolean, val durationMs: Long? = null)
data class Sticker(val id: String, val name: String, val type: StickerType, val asset: Asset, val favorite: Boolean, val created: Long, val modified: Long, val audio: Asset? = null, val audioOffsetMs: Long = 0, val deletedAt: Long? = null) {
    val hasSound get() = audio != null
    val contentHash get() = if (audio == null) asset.hash else asset.hash + "|" + audio.hash + "|" + audioOffsetMs
}
data class Pack(val id: String, val name: String, val created: Long, val modified: Long)
data class Tag(val id: String, val name: String)
data class Membership(val packId: String, val stickerId: String, val position: Int)
data class Label(val stickerId: String, val tagId: String)
data class Library(val stickers: List<Sticker> = emptyList(), val packs: List<Pack> = emptyList(), val tags: List<Tag> = emptyList(), val memberships: List<Membership> = emptyList(), val labels: List<Label> = emptyList())
data class LibraryFilter(val query: String = "", val type: StickerType? = null, val favorites: Boolean = false, val tagId: String? = null, val packId: String? = null, val soundOnly: Boolean = false) {
    fun apply(library: Library): List<Sticker> {
        val text = normalize(query)
        val matchingTags = library.tags.filter { normalize(it.name).contains(text) }.map { it.id }.toSet()
        val matchingPacks = library.packs.filter { normalize(it.name).contains(text) }.map { it.id }.toSet()
        val relatedMatches = library.labels.filter { it.tagId in matchingTags }.map { it.stickerId }.toSet() +
            library.memberships.filter { it.packId in matchingPacks }.map { it.stickerId }
        val tagged = if (tagId == null) emptySet() else library.labels.filter { it.tagId == tagId }.map { it.stickerId }.toSet()
        val packed = if (packId == null) emptySet() else library.memberships.filter { it.packId == packId }.map { it.stickerId }.toSet()
        return library.stickers.filter { sticker ->
            sticker.deletedAt == null && (!soundOnly || sticker.hasSound) && (type == null || if (type == StickerType.SOUND) sticker.hasSound else sticker.type == type) && (!favorites || sticker.favorite) &&
                (tagId == null || sticker.id in tagged) && (packId == null || sticker.id in packed) &&
                (text.isEmpty() || normalize(sticker.name).contains(text) || sticker.id in relatedMatches)
        }
    }
}
fun normalize(value: String): String = Normalizer.normalize(value.trim().replace(Regex("\\s+"), " "), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
fun stickerName(source: String?, hash: String): String = source?.substringBeforeLast('.')?.trim()?.take(120)?.takeIf { it.isNotBlank() } ?: "Sticker ${hash.take(8)}"

data class ImportOutcome(val created: Boolean, val hash: String?, val trashedIds: Set<String> = emptySet())

interface LibraryRepository {
    val library: Flow<Library>
    val trash: Flow<List<Sticker>> get() = kotlinx.coroutines.flow.flowOf(emptyList())
    val trashConflicts: Flow<Set<String>> get() = kotlinx.coroutines.flow.flowOf(emptySet())
    fun dismissTrashConflict() {}
    suspend fun moveToTrash(ids: Set<String>): TrashToken = throw UnsupportedOperationException()
    suspend fun restoreTrash(ids: Set<String>, expected: TrashToken? = null): TrashResult = throw UnsupportedOperationException()
    suspend fun deleteTrash(ids: Set<String>): TrashResult = throw UnsupportedOperationException()
    suspend fun maintainTrash(): TrashResult = TrashResult()
    suspend fun repairTrashMedia(source: String): Boolean = false
    suspend fun import(source: String): Boolean
    suspend fun importDetailed(source: String): ImportOutcome = ImportOutcome(import(source), null)
    suspend fun saveEdited(file: java.io.File, id: String, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>): String = throw UnsupportedOperationException()
    suspend fun saveEditedWithAudio(file: java.io.File, audio: java.io.File?, id: String, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>): String =
        if (audio == null) saveEdited(file, id, name, favorite, tags, packs) else throw UnsupportedOperationException()
    suspend fun reconcile(): Int
    suspend fun renameSticker(id: String, name: String)
    suspend fun favorite(ids: Set<String>, value: Boolean)
    suspend fun saveTag(id: String?, name: String)
    suspend fun deleteTag(id: String)
    suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean)
    suspend fun savePack(id: String?, name: String)
    suspend fun deletePack(id: String)
    suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean)
    suspend fun move(packId: String, stickerId: String, offset: Int)
    fun file(path: String): java.io.File
}
