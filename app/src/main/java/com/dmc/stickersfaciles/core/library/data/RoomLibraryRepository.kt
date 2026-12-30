package com.dmc.stickersfaciles.core.library.data

import android.content.ContentResolver
import androidx.core.net.toUri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.storage.*
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoomLibraryRepository(
    private val database: LibraryDatabase,
    private val store: PrivateMediaStore,
    private val resolver: ContentResolver,
    private val clock: () -> Long = System::currentTimeMillis,
    private val coldCleanup: Boolean = false,
    private val retention: suspend (String) -> RetentionReason = { RetentionReason.RECOVERY_OR_UNKNOWN },
) : LibraryRepository {
    private val dao = database.libraryDao()
    private val mediaLock = Mutex()
    @Volatile private var initialized = false
    private val conflicts = MutableStateFlow<Set<String>>(emptySet())
    override val trashConflicts = conflicts.asStateFlow()
    override fun dismissTrashConflict() { conflicts.value = emptySet() }
    private fun StickerWithAsset.model(): Sticker {
        val a = asset; val v = sticker
        return Sticker(v.id,v.name,StickerType.valueOf(v.type),Asset(a.id,a.hash,a.path,a.mime,a.bytes,a.width,a.height,a.animated,a.durationMs),
            v.favorite,v.created,v.modified,audio?.let { s -> Asset(s.id,s.hash,s.path,s.mime,s.bytes,s.width,s.height,s.animated,s.durationMs) },v.audioOffsetMs,v.deletedAt)
    }
    override val trash = database.invalidationTracker.createFlow("StickerEntity","MediaAsset").map {
        mediaLock.withLock { initializeLocked(); dao.trashedStickers().map { it.model() } }
    }.flowOn(Dispatchers.IO)
    override val library: Flow<Library> = database.invalidationTracker.createFlow(
        "StickerEntity", "MediaAsset", "PackEntity", "TagEntity", "PackSticker", "StickerTag"
    ).map { mediaLock.withLock {
        initializeLocked()
        val s = dao.snapshot()
        val active = s.stickers.filter { it.sticker.deletedAt == null }
        val ids = active.map { it.sticker.id }.toSet()
        Library(active.map {
            val a = it.asset
            val v = it.sticker
            Sticker(v.id, v.name, StickerType.valueOf(v.type), Asset(a.id, a.hash, a.path, a.mime, a.bytes, a.width, a.height, a.animated, a.durationMs), v.favorite, v.created, v.modified, it.audio?.let { s -> Asset(s.id,s.hash,s.path,s.mime,s.bytes,s.width,s.height,s.animated,s.durationMs) }, v.audioOffsetMs)
        }, s.packs.map { Pack(it.id, it.name, it.created, it.modified) },
            s.tags.map { Tag(it.id, it.name) }, s.memberships.filter { it.stickerId in ids }.map { Membership(it.packId, it.stickerId, it.position) },
            s.labels.filter { it.stickerId in ids }.map { Label(it.stickerId, it.tagId) })
    } }.flowOn(Dispatchers.IO)

    /** Read-only inspection under the same gate as imports/reclamation; never marks new orphans for deletion. */
    suspend fun storageAudit(deep: Boolean, progress: (Int,Int) -> Unit = { _,_ -> }): MediaStorageAudit = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked()
            val states = mutableMapOf<MediaUse,Int>();val paths = hashSetOf<String>()
            var pending = 0L;var offset = 0;val problems = linkedSetOf<String>()
            val total = dao.assetCount()
            while(offset < minOf(total,StorageFiles.MAX_FILES)) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val rows = dao.storageAssets(offset,200)
                if(rows.isEmpty()) break
                for(asset in rows) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    paths += asset.path
                    val use = try {
                        val file = store.file(asset.path)
                        if(asset.pendingDeleteAt != null && file.isFile) pending += file.length()
                        when {
                            !file.isFile -> MediaUse.MISSING
                            file.length() != asset.bytes -> MediaUse.DAMAGED
                            deep && !store.intact(asset) -> MediaUse.DAMAGED
                            dao.assetReferences(asset.id) > 0 -> MediaUse.IN_USE
                            asset.pendingDeleteAt != null -> MediaUse.PENDING
                            deep && !dao.snapshotReferences(asset.hash) && retention(asset.hash) == RetentionReason.FREE -> MediaUse.UNREFERENCED
                            else -> MediaUse.UNKNOWN
                        }
                    } catch(e: kotlinx.coroutines.CancellationException) { throw e }
                    catch(_: Exception) { MediaUse.UNKNOWN }
                    if(use in setOf(MediaUse.MISSING,MediaUse.DAMAGED) && problems.size < 100)
                        dao.storageProblemSticker(asset.id)?.let { problems += it }
                    states[use] = (states[use] ?: 0) + 1
                    offset++;progress(offset,total)
                }
            }
            MediaStorageAudit(dao.logicalBytes() ?: 0,pending,dao.trashCount(),states,
                dao.largestStickers().map { it.model() },paths,offset == total,problems)
        }
    }

    private suspend fun validMedia(row: StickerWithAsset): Boolean = try {
        store.intact(row.asset) && (row.audio?.let { store.intact(it) } ?: true)
    } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(_: Exception) { false }

    /** Only called with mediaLock held, before any media is handed to this process. */
    private suspend fun initializeLocked() {
        if(initialized) return
        expireLocked()
        if(coldCleanup) {
            for(asset in dao.assets().filter { it.pendingDeleteAt != null }) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                try {
                    val reason = if(dao.snapshotReferences(asset.hash)) RetentionReason.SNAPSHOT else retention(asset.hash)
                    database.withTransaction {
                        val references = dao.assetReferences(asset.id)
                        if(canDeleteMedia(references,true,reason,true)) {
                            if(store.deleteMarkedOriginal(asset)) dao.deleteUnreferencedAsset(asset.id)
                            else dao.retentionReason(asset.id,"INTEGRITY_OR_IO")
                        } else dao.retentionReason(asset.id,if(references > 0) "STICKER" else reason.name)
                    }
                } catch(e: kotlinx.coroutines.CancellationException) { throw e }
                catch(_: Exception) { dao.retentionReason(asset.id,"RECOVERY_OR_UNKNOWN") }
            }
        }
        initialized = true
    }
    override suspend fun moveToTrash(ids: Set<String>): TrashToken = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked()
            val generations = linkedMapOf<String,Long>()
            database.withTransaction {
                val active = dao.allStickers().filter { it.sticker.id in ids && it.sticker.deletedAt == null }
                for(row in active) {
                    dao.trash(row.sticker.id,clock().coerceAtLeast(0))
                    generations[row.sticker.id] = row.sticker.trashGeneration + 1
                }
            }
            TrashToken(generations)
        }
    }
    override suspend fun restoreTrash(ids: Set<String>, expected: TrashToken?): TrashResult = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked()
            val changed = linkedSetOf<String>(); val failed = linkedSetOf<String>()
            for(id in ids) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val row = dao.allStickers().firstOrNull { it.sticker.id == id }
                if(row == null) { failed += id; continue }
                if(row.sticker.deletedAt == null) continue
                if(expected != null && expected.generations[id] != row.sticker.trashGeneration) continue
                if(!validMedia(row)) { failed += id; continue }
                database.withTransaction {
                    if(dao.restore(id,row.sticker.trashGeneration) == 1) {
                        dao.pendingDelete(row.asset.id,null)
                        row.audio?.let { dao.pendingDelete(it.id,null) }
                        changed += id
                    }
                }
            }
            TrashResult(changed,failed)
        }
    }
    private suspend fun removeLocked(ids: Set<String>, automatic: Boolean): TrashResult {
        val changed = linkedSetOf<String>(); val failed = linkedSetOf<String>()
        for(row in dao.allStickers().filter { it.sticker.id in ids && it.sticker.deletedAt != null }) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if(automatic && !TrashPolicy.expired(row.sticker.deletedAt,clock())) continue
            // Preserve recovery metadata if automatic expiry encounters missing/damaged resources.
            if(automatic && !validMedia(row)) { failed += row.sticker.id; continue }
            database.withTransaction {
                if(dao.deleteTrashed(row.sticker.id,row.sticker.trashGeneration) == 1) {
                    listOfNotNull(row.asset,row.audio).distinctBy { it.id }.forEach {
                        if(dao.assetReferences(it.id) == 0) dao.pendingDelete(it.id,clock().coerceAtLeast(0))
                    }
                    changed += row.sticker.id
                }
            }
        }
        return TrashResult(changed,failed)
    }
    private suspend fun expireLocked(): TrashResult = removeLocked(dao.allStickers()
        .filter { TrashPolicy.expired(it.sticker.deletedAt,clock()) }.map { it.sticker.id }.toSet(),true)
    override suspend fun deleteTrash(ids: Set<String>): TrashResult = withContext(Dispatchers.IO) {
        mediaLock.withLock { initializeLocked(); removeLocked(ids,false) }
    }
    override suspend fun repairTrashMedia(source: String): Boolean = repairMedia(source,true)
    suspend fun repairStorageMedia(source: String): Boolean = repairMedia(source,false)
    private suspend fun repairMedia(source: String, trashOnly: Boolean): Boolean = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked()
            val uri = source.toUri()
            require(uri.scheme == "content")
            val staged = store.temporary()
            try {
                val hash = requireNotNull(resolver.openInputStream(uri)).use { store.stage(it,staged) }
                val asset = dao.assetByHash(hash) ?: return@withLock false
                if(asset.path != "originals/$hash" || asset.bytes != staged.length() ||
                    dao.allStickers().none { (!trashOnly || it.sticker.deletedAt != null) && (it.asset.id == asset.id || it.audio?.id == asset.id) }) return@withLock false
                store.publish(staged,hash)
                store.intact(asset)
            } finally { staged.delete() }
        }
    }
    override suspend fun maintainTrash(): TrashResult = withContext(Dispatchers.IO) {
        mediaLock.withLock { initializeLocked(); expireLocked() }
    }

    override fun file(path: String): java.io.File {
        check(!coldCleanup || initialized) { "Library not initialized" }
        return store.file(path)
    }
    override suspend fun reconcile(): Int = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked(); store.reconcile(dao.assets().map { it.path }.toSet())
            dao.allStickers().filter { it.sticker.deletedAt == null }.flatMap { listOfNotNull(it.asset,it.audio) }
                .distinctBy { it.id }.count { !store.file(it.path).isFile }
        }
    }
    override suspend fun import(source: String): Boolean {
        val result = importDetailed(source)
        if(result.trashedIds.isNotEmpty()) throw StickerInTrash(result.trashedIds)
        return result.created
    }
    override suspend fun importDetailed(source: String): ImportOutcome = withContext(Dispatchers.IO) {
        mediaLock.withLock {
            initializeLocked()
            val staged = store.temporary()
            try {
                val uri = source.toUri()
                val hash = requireNotNull(resolver.openInputStream(uri)).use { store.stage(it, staged) }
                val info = inspectMedia(staged)
                val existing = dao.assetByHash(hash)
                if (existing != null) {
                    if (!store.intact(existing)) { inspectMedia(staged); store.publish(staged, hash) }
                    val trashed = dao.trashedVisual(existing.id).toSet()
                    if(trashed.isNotEmpty()) {
                        conflicts.value = conflicts.value + trashed
                        return@withLock ImportOutcome(false, hash, trashed)
                    }
                    if(dao.activeVisual(existing.id)) return@withLock ImportOutcome(false, hash)
                    val now = clock()
                    database.withTransaction {
                        dao.pendingDelete(existing.id,null)
                        dao.insertSticker(StickerEntity(UUID.randomUUID().toString(),stickerName(null,hash),
                            if(existing.animated) "ANIMATED" else "STATIC",existing.id,false,now,now))
                    }
                    return@withLock ImportOutcome(true,hash)
                }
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
            initializeLocked()
            require(id.matches(Regex("[a-f0-9-]{36}")))
            dao.allStickers().firstOrNull { it.sticker.id == id }?.let { old ->
                if(old.sticker.deletedAt != null) { conflicts.value = conflicts.value + id; throw StickerInTrash(setOf(id)) }
                return@withLock id // Retry of an active draft revision only.
            }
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
                    if (existing == null) dao.insertAsset(asset) else dao.pendingDelete(asset.id,null)
                    if (sound != null) {
                        if(dao.assetByHash(sound.hash) == null) dao.insertAsset(sound) else dao.pendingDelete(sound.id,null)
                    }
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
            val active = dao.allStickers().filter { it.sticker.deletedAt == null }.map { it.sticker.id }.toSet()
            val members = dao.memberships().filter { it.packId == packId && it.stickerId in active }.toMutableList()
            val slots = members.map { it.position }
            val index = members.indexOfFirst { it.stickerId == stickerId }
            if (index < 0) return@withTransaction
            val target = (index + offset).coerceIn(0, members.lastIndex)
            members.add(target, members.removeAt(index))
            members.forEachIndexed { position, member -> dao.position(packId, member.stickerId, slots[position]) }
            dao.touchPack(packId, System.currentTimeMillis())
        }
    }
}
