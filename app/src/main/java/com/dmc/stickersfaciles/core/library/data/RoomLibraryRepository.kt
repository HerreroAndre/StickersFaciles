package com.dmc.stickersfaciles.core.library.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.dmc.stickersfaciles.core.library.*
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoomLibraryRepository(
    private val database: LibraryDatabase,
    private val store: PrivateMediaStore,
    private val resolver: ContentResolver,
) : LibraryRepository {
    private val dao = database.libraryDao()
    private val mediaLock = Mutex()
    override val library: Flow<Library> = database.invalidationTracker.createFlow(
        "StickerEntity", "MediaAsset", "PackEntity", "TagEntity", "PackSticker", "StickerTag"
    ).map {
        val s = dao.snapshot()
        Library(s.stickers.map {
            val a = it.asset
            val v = it.sticker
            Sticker(v.id, v.name, StickerType.valueOf(v.type), Asset(a.id, a.hash, a.path, a.mime, a.bytes, a.width, a.height, a.animated, a.durationMs), v.favorite, v.created, v.modified, it.audio?.let { s -> Asset(s.id,s.hash,s.path,s.mime,s.bytes,s.width,s.height,s.animated,s.durationMs) }, v.audioOffsetMs)
        }, s.packs.map { Pack(it.id, it.name, it.created, it.modified) },
            s.tags.map { Tag(it.id, it.name) }, s.memberships.map { Membership(it.packId, it.stickerId, it.position) },
            s.labels.map { Label(it.stickerId, it.tagId) })
    }.flowOn(Dispatchers.IO)

    override fun file(path: String) = store.file(path)
    override suspend fun reconcile(): Int = withContext(Dispatchers.IO) {
        mediaLock.withLock { store.reconcile(dao.assets().map { it.path }.toSet()) }
    }
    override suspend fun import(source: String): Boolean = importDetailed(source).created
    override suspend fun importDetailed(source: String): ImportOutcome = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            val staged = store.temporary()
            try {
                val uri = Uri.parse(source)
                val hash = requireNotNull(resolver.openInputStream(uri)).use { store.stage(it, staged) }
                val existing = dao.assetByHash(hash)
                if (existing != null) {
                    if (!store.file(existing.path).isFile) {
                        inspectMedia(staged)
                        store.publish(staged, hash)
                    }
                    return@withLock ImportOutcome(false, hash)
                }
                val info = inspectMedia(staged)
                val displayName = if (uri.scheme == "file") null else resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
                val now = System.currentTimeMillis()
                val asset = MediaAsset(UUID.randomUUID().toString(), hash, "originals/$hash", info.mime, staged.length(), info.width, info.height, info.animated, info.durationMs)
                // Si el proceso muere después de publish, reconcile conserva el huérfano en recovery.
                store.publish(staged, hash)
                database.withTransaction {
                    check(store.file(asset.path).isFile)
                    dao.insertAsset(asset)
                    dao.insertSticker(StickerEntity(UUID.randomUUID().toString(), stickerName(displayName, hash),
                        if (info.animated) "ANIMATED" else "STATIC", asset.id, false, now, now))
                }
                ImportOutcome(true, hash)
            } finally {
                // Solo temporales de esta importación; nunca originales o medios referenciados.
                staged.delete()
            }
        }
    }
    override suspend fun saveEdited(file: java.io.File, id: String, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>): String =
        saveEditedWithAudio(file, null, id, name, favorite, tags, packs)
    override suspend fun saveEditedWithAudio(file: java.io.File, audio: java.io.File?, id: String, name: String, favorite: Boolean, tags: Set<String>, packs: Set<String>): String = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            require(id.matches(Regex("[a-f0-9-]{36}")))
            if (dao.stickers().any { it.sticker.id == id }) return@withLock id // Retry of the same draft revision.
            val staged = store.temporary()
            val stagedAudio = audio?.let { store.temporary() }
            try {
                val sound = if (audio != null && stagedAudio != null) {
                    require(audio.length() in 1..com.dmc.stickersfaciles.feature.editor.audio.AudioCapabilities.LOCAL_MAX_BYTES)
                    val ah = audio.inputStream().use { store.stage(it, stagedAudio) }
                    val ai = com.dmc.stickersfaciles.feature.editor.audio.AudioInspector().inspect(stagedAudio)
                    val at = ai.tracks.single()
                    require(!ai.hasVideo && at.mime == "audio/raw" && at.durationUs in 1..30_000_000L)
                    var frames = 0L
                    com.dmc.stickersfaciles.feature.editor.audio.AudioDecoder().decode(stagedAudio,at,0,at.durationUs) { block,_,_ -> frames += block.size }
                    require(frames > 0 && kotlin.math.abs(frames * 1_000_000 / at.rate - at.durationUs) <= 80_000)
                    val old = dao.assetByHash(ah)
                    val ap = store.publish(stagedAudio,ah)
                    old ?: MediaAsset(UUID.randomUUID().toString(),ah,ap,"audio/wav",audio.length(),0,0,false,at.durationUs/1000)
                } else null
                val hash = file.inputStream().use { store.stage(it, staged) }
                val info = inspectMedia(staged)
                require(info.mime in listOf("image/png", "image/jpeg", "image/webp") && (!info.animated || info.mime == "image/webp"))
                if (info.animated) {
                    val animated = com.dmc.stickersfaciles.feature.editor.animation.AnimationInspector().inspect(staged)
                    val limits = com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities
                    require(animated.durationUs <= limits.LOCAL_MAX_DURATION_MS * 1000 && animated.frames.size in 2..limits.MAX_OUTPUT_FRAMES && staged.length() <= limits.LOCAL_MAX_BYTES && info.width <= limits.LOCAL_MAX_SIDE && info.height <= limits.LOCAL_MAX_SIDE)
                }
                val existing = dao.assetByHash(hash)
                val path = store.publish(staged, hash)
                val asset = existing ?: MediaAsset(UUID.randomUUID().toString(), hash, path, info.mime, file.length(), info.width, info.height, info.animated, info.durationMs)
                val now = System.currentTimeMillis()
                database.withTransaction {
                    require(tags.all { tag -> dao.tags().any { it.id == tag } } && packs.all { pack -> dao.packs().any { it.id == pack } })
                    if (existing == null) dao.insertAsset(asset)
                    if (sound != null && dao.assetByHash(sound.hash) == null) dao.insertAsset(sound)
                    dao.insertSticker(StickerEntity(id, name.trim().take(120).ifBlank { stickerName(null, hash) }, if (info.animated) "ANIMATED" else "STATIC", asset.id, favorite, now, now, audioId = sound?.id))
                    tags.forEach { dao.addLabel(StickerTag(id, it)) }
                    packs.forEach { pack ->
                        val next = (dao.memberships().filter { it.packId == pack }.maxOfOrNull { it.position } ?: -1) + 1
                        dao.addMember(PackSticker(pack, id, next)); dao.touchPack(pack, now)
                    }
                }
                id
            } finally { staged.delete(); stagedAudio?.delete() }
        }
    }
    override suspend fun renameSticker(id: String, name: String) {
        require(name.isNotBlank())
        dao.rename(id, name.trim().take(120), System.currentTimeMillis())
    }
    override suspend fun favorite(ids: Set<String>, value: Boolean) = dao.favorite(ids, value, System.currentTimeMillis())
    override suspend fun saveTag(id: String?, name: String) {
        require(name.isNotBlank())
        val display = name.trim().replace(Regex("\\s+"), " ").take(120)
        dao.saveTag(TagEntity(id ?: UUID.randomUUID().toString(), display, normalize(display)))
    }
    override suspend fun deleteTag(id: String) = dao.deleteTag(id)
    override suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean) {
        database.withTransaction { ids.forEach { if (assigned) dao.addLabel(StickerTag(it, tagId)) else dao.removeLabel(it, tagId) } }
    }
    override suspend fun savePack(id: String?, name: String) {
        require(name.isNotBlank())
        database.withTransaction {
            val old = dao.packs().firstOrNull { it.id == id }
            val now = System.currentTimeMillis()
            dao.savePack(PackEntity(id ?: UUID.randomUUID().toString(), name.trim().take(120), old?.created ?: now, now))
        }
    }
    override suspend fun deletePack(id: String) = dao.deletePack(id)
    override suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean) {
        database.withTransaction {
            var next = (dao.memberships().filter { it.packId == packId }.maxOfOrNull { it.position } ?: -1) + 1
            ids.forEach { if (assigned) dao.addMember(PackSticker(packId, it, next++)) else dao.removeMember(it, packId) }
            dao.touchPack(packId, System.currentTimeMillis())
        }
    }
    override suspend fun move(packId: String, stickerId: String, offset: Int) {
        database.withTransaction {
            val members = dao.memberships().filter { it.packId == packId }.toMutableList()
            val index = members.indexOfFirst { it.stickerId == stickerId }
            if (index < 0) return@withTransaction
            val target = (index + offset).coerceIn(0, members.lastIndex)
            members.add(target, members.removeAt(index))
            members.forEachIndexed { position, member -> dao.position(packId, member.stickerId, position) }
            dao.touchPack(packId, System.currentTimeMillis())
        }
    }
}
