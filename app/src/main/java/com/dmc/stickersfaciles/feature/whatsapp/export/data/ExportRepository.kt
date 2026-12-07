package com.dmc.stickersfaciles.feature.whatsapp.export.data

import androidx.room.withTransaction
import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ExportRequest(val stickers: List<Sticker>, val name: String, val publisher: String, val emojis: Map<String, String>, val iconStickerIds: List<String>, val sourcePackId: String?)
data class ExportProgress(val completed: Int = 0, val total: Int = 0, val position: Int? = null)

class ExportRepository(private val db: LibraryDatabase, private val library: LibraryRepository, val files: ExportFiles,
    private val converter: StaticExportConverter = StaticExportConverter()) {
    private val mutex = Mutex()
    private val dao = db.exportDao()
    val bundles: Flow<List<ExportBundle>> = db.invalidationTracker.createFlow("ExportPack", "ExportSnapshot", "ExportSticker", "ExportObservation")
        .map { dao.bundles() }.flowOn(Dispatchers.IO)
    private var initialized = false
    private suspend fun initializeLocked() {
        if (initialized) return
        val bundles = dao.bundles()
        files.reconcile(bundles.map { it.snapshot.id }.toSet())
        // Missing/corrupt resources stay recorded, but fail closed for external access.
        for (bundle in bundles) {
            if (!integrity(bundle)) dao.state(bundle.snapshot.id, "BROKEN")
        }
        initialized = true
    }
    suspend fun bundle(id: String) = withContext(Dispatchers.IO) { dao.bundles().firstOrNull { it.pack.id == id } }
    suspend fun initialize() = withContext(Dispatchers.IO) { mutex.withLock { initializeLocked() } }
    suspend fun integrity(b: ExportBundle): Boolean = try {
        files.intact(b.snapshot, b.snapshot.icon, b.snapshot.iconBytes, b.snapshot.iconHash) &&
            b.stickers.all { files.intact(b.snapshot, it.filename, it.bytes, it.hash) }
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { false }

    suspend fun validate(b: ExportBundle): List<Pair<Int?, ExportIssue>> = withContext(Dispatchers.IO) {
        buildList {
            ExportProfile.metadata(b.pack.externalId, b.pack.name, b.pack.publisher, b.stickers.size).forEach { add(null to it) }
            if (!ExportProfile.filename(b.snapshot.icon)) add(null to ExportIssue.FILENAME)
            if (!files.intact(b.snapshot, b.snapshot.icon, b.snapshot.iconBytes, b.snapshot.iconHash)) add(null to ExportIssue.INTEGRITY)
            else ExportProfile.assess(converter.facts(files.resource(b.snapshot, b.snapshot.icon), true), true).issues.forEach { add(null to it) }
            if (b.stickers.map { it.position } != b.stickers.indices.toList() || b.stickers.map { it.filename }.distinct().size != b.stickers.size)
                add(null to ExportIssue.INTEGRITY)
            for (s in b.stickers) {
                if (!ExportProfile.filename(s.filename)) { add(s.position to ExportIssue.FILENAME); continue }
                if (!ExportProfile.emojis(ExportProfile.parseEmojis(s.emojis))) add(s.position to ExportIssue.EMOJI)
                if (s.accessibility.length > 125) add(s.position to ExportIssue.METADATA)
                if (!files.intact(b.snapshot, s.filename, s.bytes, s.hash)) add(s.position to ExportIssue.INTEGRITY)
                else ExportProfile.assess(converter.facts(files.resource(b.snapshot, s.filename))).issues.forEach { add(s.position to it) }
            }
        }
    }
    suspend fun prepare(request: ExportRequest, progress: (ExportProgress) -> Unit): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            initializeLocked()
            if (request.stickers.size < 3) throw ExportFailure(ExportIssue.COUNT)
            if (request.stickers.map { it.id }.distinct().size != request.stickers.size) throw ExportFailure(ExportIssue.COUNT)
            if (request.stickers.any { it.type != StickerType.STATIC || it.asset.animated }) throw ExportFailure(ExportIssue.TYPE)
            request.stickers.forEachIndexed { index, sticker ->
                if (!ExportProfile.emojis(ExportProfile.parseEmojis(request.emojis[sticker.id].orEmpty()))) throw ExportFailure(ExportIssue.EMOJI, index + 1)
            }
            val parts = ExportProfile.split(request.stickers)
            val prepared = mutableListOf<ExportBundle>()
            val temporary = mutableListOf<File>()
            val total = request.stickers.size + parts.size
            var completed = 0
            progress(ExportProgress(0, total))
            try {
                for ((partIndex, stickers) in parts.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val id = UUID.randomUUID().toString()
                    val snapshotId = UUID.randomUUID().toString().replace("-", "")
                    val name = if (parts.size == 1) request.name else "${request.name} (${partIndex+1}/${parts.size})"
                    ExportProfile.configuration("sf_" + id.replace("-", ""), name, request.publisher, stickers.size, stickers.map { ExportProfile.parseEmojis(request.emojis[it.id].orEmpty()) }).issues.firstOrNull()?.let { throw ExportFailure(it) }
                    val pack = ExportPack(id, "sf_" + id.replace("-", ""), request.sourcePackId, name, request.publisher, System.currentTimeMillis(), null)
                    val staged = files.temporary(); temporary += staged
                    val rows = mutableListOf<ExportSticker>()
                    for ((index, sticker) in stickers.withIndex()) {
                        progress(ExportProgress(completed, total, request.stickers.indexOf(sticker) + 1))
                        val emoji = request.emojis[sticker.id].orEmpty()
                        if (!ExportProfile.emojis(ExportProfile.parseEmojis(emoji))) throw ExportFailure(ExportIssue.EMOJI, completed + 1)
                        val fileName = "s_${snapshotId}_${index.toString().padStart(3,'0')}.webp"
                        try {
                            val source = library.file(sticker.asset.path)
                            if (!source.isFile || files.hash(source) != sticker.asset.hash) throw ExportFailure(ExportIssue.INTEGRITY)
                            val target = File(staged, fileName)
                            val quality = converter.convert(source, target)
                            rows += ExportSticker(snapshotId, index, sticker.id, fileName, files.hash(target), target.length(), 512, 512, emoji, sticker.name.take(125), quality)
                        } catch (e: ExportFailure) { throw ExportFailure(e.issue, request.stickers.indexOf(sticker)+1) }
                        completed++
                        progress(ExportProgress(completed, total))
                    }
                    val iconSticker = stickers.firstOrNull { it.id in request.iconStickerIds } ?: stickers.first()
                    val iconName = "s_${snapshotId}_icon.png"
                    val icon = File(staged, iconName)
                    converter.convert(File(staged, rows[stickers.indexOf(iconSticker)].filename), icon, true)
                    val snapshot = ExportSnapshot(snapshotId, id, 1, iconName, files.hash(icon), icon.length(), System.currentTimeMillis(), "PREPARED")
                    files.move(staged, snapshotId)
                    val bundle = ExportBundle(pack, snapshot, rows)
                    val errors = validate(bundle)
                    if (errors.isNotEmpty()) throw ExportFailure(errors.first().second, errors.first().first?.plus(1))
                    prepared += bundle
                    completed++; progress(ExportProgress(completed, total))
                }
                currentCoroutineContext().ensureActive()
                // Once commit starts it completes or rolls back; cancellation never leaves partial DB packs.
                withContext(NonCancellable) {
                    db.withTransaction {
                        prepared.forEach { dao.insert(it.pack); dao.insert(it.snapshot); dao.insert(it.stickers) }
                    }
                }
                prepared.map { it.pack.id }
            } catch (e: CancellationException) { throw e }
            catch (e: ExportFailure) { throw e }
            catch (_: java.io.IOException) { throw ExportFailure(ExportIssue.STORAGE) }
            finally {
                temporary.filter(File::exists).forEach { it.deleteRecursively() }
                // Moved but uncommitted directories are conserved for recovery at next initialization.
                initialized = false
            }
        }
    }
    suspend fun publish(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            initializeLocked()
            val bundle = dao.bundles().firstOrNull { it.pack.id == id } ?: throw ExportFailure(ExportIssue.INTEGRITY)
            if (bundle.snapshot.state == "PUBLISHED") return@withLock
            if (bundle.snapshot.state != "PREPARED") throw ExportFailure(ExportIssue.INTEGRITY)
            val errors = validate(bundle)
            if (errors.isNotEmpty()) throw ExportFailure(errors.first().second, errors.first().first?.plus(1))
            db.withTransaction {
                if (dao.packs().count { it.publishedSnapshot != null } >= ExportProfile.MAX_PUBLISHED) throw ExportFailure(ExportIssue.PUBLICATION_LIMIT)
                dao.state(bundle.snapshot.id, "PUBLISHED")
                dao.publish(id, bundle.snapshot.id)
            }
        }
    }
    suspend fun observe(id: String, client: ExportClient, state: OwnPackState, result: AttemptResult, attempt: Boolean = false, clientVersion: String? = null) {
        val old = dao.observations(id).firstOrNull { it.client == client.name }
        val now = System.currentTimeMillis()
        dao.observation(ExportObservation(id, client.name, if (attempt) now else old?.lastAttempt, now, result.name, state.name, clientVersion))
    }
}
