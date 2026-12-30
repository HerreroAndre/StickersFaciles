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

data class ExportRequest(val stickers: List<Sticker>, val name: String, val publisher: String, val emojis: Map<String, String>, val iconStickerIds: List<String>, val sourcePackId: String?, val soundMode: SoundExportMode = SoundExportMode.INCLUDE)
data class ExportEditItem(val libraryId: String? = null, val snapshotId: String? = null, val position: Int? = null, val emojis: String = "😀")
data class ExportEdit(val items: List<ExportEditItem>, val name: String, val publisher: String, val iconIndex: Int = 0, val adoptSource: Boolean = false, val iconSnapshotId: String? = null)
data class ExportProgress(val completed: Int = 0, val total: Int = 0, val position: Int? = null,
    val media:com.dmc.stickersfaciles.core.media.MediaProgress = com.dmc.stickersfaciles.core.media.MediaProgress()) {
    fun visual(p:com.dmc.stickersfaciles.feature.editor.animation.AnimationProgress) = copy(media=
        com.dmc.stickersfaciles.core.media.MediaProgress(p.stage,p.completed.toLong(),p.total.toLong(),p.attempt))
    fun audio(p:com.dmc.stickersfaciles.feature.editor.audio.AudioProgress) = copy(media=
        com.dmc.stickersfaciles.core.media.MediaProgress(com.dmc.stickersfaciles.core.media.MediaStage.AUDIO,p.completedUs,p.totalUs))
    fun stage(value:com.dmc.stickersfaciles.core.media.MediaStage) = copy(media=com.dmc.stickersfaciles.core.media.MediaProgress(value))
}

class ExportRepository(private val db: LibraryDatabase, private val library: LibraryRepository, val files: ExportFiles,
    private val converter: StaticExportConverter = StaticExportConverter(), private val animatedConverter: AnimatedExportConverter = AnimatedExportConverter(),
    private val soundConverter: SoundExportConverter = SoundExportConverter()) {
    private val mutex = Mutex()
    private val dao = db.exportDao()
    val bundles: Flow<List<ExportBundle>> = db.invalidationTracker.createFlow("ExportPack", "ExportSnapshot", "ExportSticker", "ExportObservation")
        .map { dao.bundles() }.flowOn(Dispatchers.IO)
    private var initialized = false
    private suspend fun initializeLocked() {
        if (initialized) return
        val snapshots = dao.allSnapshots()
        files.reconcile(snapshots.map { it.id }.toSet())
        // Missing/corrupt resources stay recorded, but fail closed for external access.
        for (snapshot in snapshots) {
            val pack = dao.pack(snapshot.packId) ?: continue
            val b = ExportBundle(pack, snapshot, dao.stickers(snapshot.id))
            val valid = integrity(b)
            dao.integrity(snapshot.id, if (!valid) "BROKEN" else if (snapshot.publishedAt != null) "PUBLISHED" else "PREPARED", if (valid) "VALID" else "BROKEN")
        }
        initialized = true
    }
    suspend fun bundle(id: String) = withContext(Dispatchers.IO) { dao.bundle(id) }
    suspend fun initialize() = withContext(Dispatchers.IO) { mutex.withLock { initializeLocked() } }
    suspend fun integrity(b: ExportBundle): Boolean = try {
        b.pack.kind == b.snapshot.kind && b.snapshot.kind in listOf("STATIC","ANIMATED") &&
            ExportProfile.metadata(b.pack.externalId, b.name, b.publisher, b.stickers.size).isEmpty() &&
            b.stickers.map { it.position } == b.stickers.indices.toList() && b.stickers.map { it.filename }.distinct().size == b.stickers.size &&
        files.intact(b.snapshot, b.snapshot.icon, b.snapshot.iconBytes, b.snapshot.iconHash) &&
            b.stickers.all { files.intact(b.snapshot, it.filename, it.bytes, it.hash) && (it.sound?.let { s -> files.intact(b.snapshot,s.name,s.bytes,s.hash) } ?: true) }
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { false }

    suspend fun validate(b: ExportBundle, historical:Boolean=false): List<Pair<Int?, ExportIssue>> = withContext(Dispatchers.IO) {
        buildList {
            if (b.pack.kind != b.snapshot.kind || b.snapshot.kind !in listOf("STATIC","ANIMATED")) add(null to ExportIssue.TYPE)
            ExportProfile.metadata(b.pack.externalId, b.name, b.publisher, b.stickers.size).forEach { add(null to it) }
            if (b.snapshot.icon != "s_${b.snapshot.id}_icon.png") add(null to ExportIssue.FILENAME)
            if (!files.intact(b.snapshot, b.snapshot.icon, b.snapshot.iconBytes, b.snapshot.iconHash)) add(null to ExportIssue.ICON)
            else if(ExportProfile.assess(converter.facts(files.resource(b.snapshot, b.snapshot.icon), true), true).issues.isNotEmpty()) add(null to ExportIssue.ICON)
            if (b.stickers.map { it.position } != b.stickers.indices.toList() || b.stickers.map { it.filename }.distinct().size != b.stickers.size)
                add(null to ExportIssue.INTEGRITY)
            for (s in b.stickers) {
                s.sound?.let { sound ->
                    try {
                        require(sound.name.startsWith("s_${b.snapshot.id}_") && ExportProfile.filename(sound.name))
                        soundConverter.validate(files.resource(b.snapshot,sound.name),sound,historical)
                    } catch(e:CancellationException) { throw e }
                    catch(e:ExportFailure) { add(s.position to e.issue) }
                    catch(_:Exception) { add(s.position to ExportIssue.SOUND_FORMAT) }
                }
                if (!ExportProfile.filename(s.filename) || !s.filename.endsWith(".webp")) { add(s.position to ExportIssue.FILENAME); continue }
                if (!ExportProfile.emojis(ExportProfile.parseEmojis(s.emojis))) add(s.position to ExportIssue.EMOJI)
                if (s.accessibility.length > 125) add(s.position to ExportIssue.METADATA)
                if (!files.intact(b.snapshot, s.filename, s.bytes, s.hash)) add(s.position to ExportIssue.INTEGRITY)
                else (if (b.animated) animatedConverter.issues(files.resource(b.snapshot,s.filename)) else ExportProfile.assess(converter.facts(files.resource(b.snapshot, s.filename))).issues).forEach { add(s.position to it) }
            }
        }
    }
    suspend fun prepare(request: ExportRequest, progress: (ExportProgress) -> Unit): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            initializeLocked()
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.SELECTION,selected=request.stickers.size,sound=request.stickers.any { it.hasSound }))
            val kind = ExportProfile.selection(request.stickers)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.PREPARE,animated=kind=="ANIMATED",selected=request.stickers.size,valid=request.stickers.size))
            request.stickers.forEachIndexed { index, sticker ->
                if (!ExportProfile.emojis(ExportProfile.parseEmojis(request.emojis[sticker.id].orEmpty()))) throw ExportFailure(ExportIssue.EMOJI, index + 1)
            }
            val parts = ExportProfile.split(SoundExportPolicy.members(request.stickers, request.soundMode))
            val origin = library.library.first()
            val activeIds = origin.stickers.filter { it.deletedAt == null }.map { it.id }.toSet()
            request.stickers.forEachIndexed { index, sticker ->
                if(sticker.deletedAt != null || sticker.id !in activeIds) throw ExportFailure(ExportIssue.CONFLICT,index + 1)
            }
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
                    val pack = ExportPack(id, "sf_" + id.replace("-", ""), request.sourcePackId, name, request.publisher, System.currentTimeMillis(), null, kind = kind)
                    val staged = files.temporary(); temporary += staged
                    val rows = mutableListOf<ExportSticker>()
                    for ((index, sticker) in stickers.withIndex()) {
                        val itemProgress=ExportProgress(completed,total,request.stickers.indexOfFirst { it.id == sticker.id }+1)
                        progress(itemProgress.stage(com.dmc.stickersfaciles.core.media.MediaStage.VISUAL))
                        val emoji = request.emojis[sticker.id].orEmpty()
                        if (!ExportProfile.emojis(ExportProfile.parseEmojis(emoji))) throw ExportFailure(ExportIssue.EMOJI, completed + 1)
                        val fileName = "s_${snapshotId}_${index.toString().padStart(3,'0')}.webp"
                        try {
                            ExportDiagnostics.record(ExportDiagnostic(ExportStage.MEMBER,animated=kind=="ANIMATED",sound=sticker.hasSound,member=request.stickers.indexOfFirst { it.id==sticker.id }+1,inputBytes=sticker.asset.bytes))
                            val source = library.file(sticker.asset.path)
                            if (!source.isFile || files.hash(source) != sticker.asset.hash) throw ExportFailure(ExportIssue.INTEGRITY)
                            val target = File(staged, fileName)
                            val quality = if (kind=="ANIMATED") animatedConverter.convert(source,target) { p -> progress(itemProgress.visual(p)) } else converter.convert(source, target)
                            rows += ExportSticker(snapshotId, index, sticker.id, fileName, files.hash(target), target.length(), 512, 512, emoji, sticker.name.take(125), quality, sticker.asset.hash, sticker.name,
                                origin.memberships.firstOrNull { it.packId == request.sourcePackId && it.stickerId == sticker.id }?.position, sticker.contentHash, sound = prepareSound(sticker,staged,snapshotId,index) { p -> progress(itemProgress.audio(p)) })
                        } catch (e: CancellationException) { throw e }
                        catch (e: ExportFailure) { throw ExportFailure(e.issue, request.stickers.indexOfFirst { it.id == sticker.id }+1) }
                        catch (_: OutOfMemoryError) { throw ExportFailure(ExportIssue.SPACE,request.stickers.indexOfFirst { it.id == sticker.id }+1) }
                        catch (_: Exception) { throw ExportFailure(ExportIssue.INTEGRITY,request.stickers.indexOfFirst { it.id == sticker.id }+1) }
                        completed++
                        progress(ExportProgress(completed, total))
                    }
                    val iconSticker = stickers.firstOrNull { it.id in request.iconStickerIds } ?: stickers.first()
                    val iconName = "s_${snapshotId}_icon.png"
                    val icon = File(staged, iconName)
                    prepareIcon(File(staged,rows[stickers.indexOf(iconSticker)].filename),icon,kind=="ANIMATED")
                    val originIds = origin.memberships.filter { it.packId == request.sourcePackId }.sortedBy { it.position }.map { it.stickerId }
                    val mode = if (request.sourcePackId != null && originIds == stickers.map { it.id }) "FULL" else "SUBSET"
                    val snapshot = ExportSnapshot(snapshotId, id, 1, iconName, files.hash(icon), icon.length(), System.currentTimeMillis(), "PREPARED",
                        name, request.publisher, integrity = "VALID", sourceMode = mode, originName = origin.packs.firstOrNull { it.id == request.sourcePackId }?.name, kind = kind)
                    files.move(staged, snapshotId)
                    val bundle = ExportBundle(pack, snapshot, rows)
                    progress(ExportProgress(completed,total).stage(com.dmc.stickersfaciles.core.media.MediaStage.VALIDATING))
                    val errors = validate(bundle)
                    if (errors.isNotEmpty()) throw ExportFailure(errors.first().second, errors.first().first?.plus(1))
                    prepared += bundle
                    completed++; progress(ExportProgress(completed, total))
                }
                currentCoroutineContext().ensureActive()
                progress(ExportProgress(completed,total).stage(com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
                // Once commit starts it completes or rolls back; cancellation never leaves partial DB packs.
                withContext(NonCancellable) {
                    db.withTransaction {
                        // Recheck in the commit transaction: a concurrent move to trash cannot create a new export.
                        val stillActive = db.libraryDao().stickers().map { it.sticker.id }.toSet()
                        request.stickers.forEachIndexed { index, sticker ->
                            if(sticker.id !in stillActive) throw ExportFailure(ExportIssue.CONFLICT,index + 1)
                        }
                        prepared.forEach { dao.insert(it.pack); dao.insert(it.snapshot); dao.insert(it.stickers) }
                    }
                }
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.PREPARED,animated=kind=="ANIMATED",valid=request.stickers.size))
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

    /** Explicit, independent visual copy. Never mutates the source pack or any historical sound. */
    suspend fun prepareWithoutSound(id: String, snapshotId: String, mode: SoundExportMode,
        name: String, progress: (ExportProgress) -> Unit): String = withContext(Dispatchers.IO) {
        require(mode == SoundExportMode.WITHOUT_SOUND_CONFIRMED)
        mutex.withLock {
            initializeLocked()
            val b = dao.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
            val source = b.history.firstOrNull { it.snapshot.id == snapshotId } ?: throw ExportFailure(ExportIssue.INTEGRITY)
            val visual = ExportBundle(b.pack, source.snapshot, source.stickers.map { it.copy(sound = null) })
            validate(visual).firstOrNull()?.let { throw ExportFailure(it.second, it.first?.plus(1)) }
            val packId = UUID.randomUUID().toString()
            val sid = UUID.randomUUID().toString().replace("-", "")
            ExportProfile.metadata("sf_" + packId.replace("-", ""), name, visual.publisher, visual.stickers.size)
                .firstOrNull()?.let { throw ExportFailure(it) }
            val stage = files.temporary()
            try {
                val rows = visual.stickers.mapIndexed { index, row ->
                    currentCoroutineContext().ensureActive()
                    progress(ExportProgress(index, visual.stickers.size + 1, index + 1))
                    val filename = "s_${sid}_${index.toString().padStart(3,'0')}.webp"
                    files.copy(files.resource(source.snapshot, row.filename), File(stage, filename))
                    row.copy(snapshotId = sid, position = index, filename = filename, sound = null)
                }
                val icon = "s_${sid}_icon.png"
                files.copy(files.resource(source.snapshot, source.snapshot.icon), File(stage, icon))
                val now = System.currentTimeMillis()
                val pack = ExportPack(packId, "sf_" + packId.replace("-", ""), b.pack.sourcePackId, name, visual.publisher, now, null, kind = b.pack.kind)
                val snapshot = source.snapshot.copy(id = sid, packId = packId, version = 1, icon = icon,
                    generated = now, state = "PREPARED", name = name, publishedAt = null, integrity = "VALID")
                files.move(stage, sid)
                validate(ExportBundle(pack, snapshot, rows)).firstOrNull()?.let { throw ExportFailure(it.second, it.first?.plus(1)) }
                currentCoroutineContext().ensureActive()
                progress(ExportProgress(rows.size,rows.size+1).stage(com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
                withContext(NonCancellable) { db.withTransaction { dao.insert(pack); dao.insert(snapshot); dao.insert(rows) } }
                progress(ExportProgress(rows.size + 1, rows.size + 1))
                packId
            } finally { if (stage.exists()) stage.deleteRecursively(); initialized = false }
        }
    }

    suspend fun prepareUpdate(id: String, expectedLatest: String, edit: ExportEdit, progress: (ExportProgress) -> Unit): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            initializeLocked()
            val b = dao.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
            if (b.snapshot.id != expectedLatest) throw ExportFailure(ExportIssue.CONFLICT)
            ExportProfile.metadata(b.pack.externalId, edit.name, edit.publisher, edit.items.size).firstOrNull()?.let { throw ExportFailure(it) }
            if (edit.iconIndex !in edit.items.indices) throw ExportFailure(ExportIssue.METADATA)
            val libraryNow = library.library.first()
            val sid = UUID.randomUUID().toString().replace("-", "")
            val version = ExportManagement.nextVersion(b.history.map { it.snapshot.version })
            val staged = files.temporary()
            val rows = mutableListOf<ExportSticker>()
            try {
                progress(ExportProgress(0, edit.items.size + 1))
                for ((index, item) in edit.items.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val itemProgress=ExportProgress(index,edit.items.size+1,index+1)
                    progress(itemProgress.stage(com.dmc.stickersfaciles.core.media.MediaStage.VISUAL))
                    if (!ExportProfile.emojis(ExportProfile.parseEmojis(item.emojis))) throw ExportFailure(ExportIssue.EMOJI, index + 1)
                    val name = "s_${sid}_${index.toString().padStart(3,'0')}.webp"
                    val target = File(staged, name)
                    val row = try { if (item.libraryId != null) {
                        val sticker = libraryNow.stickers.firstOrNull { it.id == item.libraryId } ?: throw ExportFailure(ExportIssue.INTEGRITY, index + 1)
                        if (!ExportProfile.member(b.pack.kind,sticker)) throw ExportFailure(ExportIssue.TYPE, index + 1)
                        val source = library.file(sticker.asset.path)
                        if (!source.isFile || files.hash(source) != sticker.asset.hash) throw ExportFailure(ExportIssue.INTEGRITY, index + 1)
                        // Reuse the validated derivative only if the original content fingerprint is unchanged.
                        val previous = b.history.asSequence().flatMap { v -> v.stickers.map { v.snapshot to it }.asSequence() }
                            .firstOrNull { (_, s) -> s.sourceHash == sticker.asset.hash && s.sourceStickerId == sticker.id }
                        val quality = if (previous != null && files.intact(previous.first, previous.second.filename, previous.second.bytes, previous.second.hash) &&
                            (if (b.animated) animatedConverter.issues(files.resource(previous.first,previous.second.filename)).isEmpty() else ExportProfile.assess(converter.facts(files.resource(previous.first, previous.second.filename))).compatibility == Compatibility.VALID)) {
                            files.copy(files.resource(previous.first, previous.second.filename), target); previous.second.quality
                        } else if (b.animated) animatedConverter.convert(source,target) { p -> progress(itemProgress.visual(p)) } else converter.convert(source, target)
                        ExportSticker(sid, index, sticker.id, name, files.hash(target), target.length(), 512, 512, item.emojis, sticker.name.take(125), quality, sticker.asset.hash, sticker.name,
                                libraryNow.memberships.firstOrNull { it.packId == b.pack.sourcePackId && it.stickerId == sticker.id }?.position, sticker.contentHash, sound = prepareSound(sticker,staged,sid,index) { p -> progress(itemProgress.audio(p)) })
                    } else {
                        val previous = b.history.firstOrNull { it.snapshot.id == item.snapshotId } ?: throw ExportFailure(ExportIssue.INTEGRITY, index + 1)
                        val s = previous.stickers.firstOrNull { it.position == item.position } ?: throw ExportFailure(ExportIssue.INTEGRITY, index + 1)
                        if (!files.intact(previous.snapshot, s.filename, s.bytes, s.hash)) throw ExportFailure(ExportIssue.INTEGRITY, index + 1)
                        files.copy(files.resource(previous.snapshot, s.filename), target)
                        s.copy(snapshotId = sid, position = index, filename = name, emojis = item.emojis, sound = copySound(previous.snapshot,s.sound,staged,sid,index))
                    } } catch(e:CancellationException) { throw e }
                    catch(e:ExportFailure) { throw ExportFailure(e.issue,index+1) }
                    catch(_:Exception) { throw ExportFailure(ExportIssue.INTEGRITY,index+1) }
                    if (rows.any { (row.sourceStickerId != null && it.sourceStickerId == row.sourceStickerId) ||
                        (row.sourceHash != null && it.sourceHash == row.sourceHash && it.sound?.hash == row.sound?.hash) || (it.hash == row.hash && it.sound?.hash == row.sound?.hash) })
                        throw ExportFailure(ExportIssue.DUPLICATE, index + 1)
                    val baseline = libraryNow.stickers.firstOrNull { it.id == row.sourceStickerId }
                    rows += row.copy(sourceOrder = libraryNow.memberships.firstOrNull { it.packId == b.pack.sourcePackId && it.stickerId == row.sourceStickerId }?.position,
                        sourceName = baseline?.name, baselineHash = baseline?.contentHash)
                    progress(ExportProgress(index + 1, edit.items.size + 1, index + 1))
                }
                val iconName = "s_${sid}_icon.png"
                val icon = File(staged, iconName)
                if (edit.iconSnapshotId != null) {
                    val oldIcon = b.history.firstOrNull { it.snapshot.id == edit.iconSnapshotId }?.snapshot ?: throw ExportFailure(ExportIssue.INTEGRITY)
                    if (!files.intact(oldIcon, oldIcon.icon, oldIcon.iconBytes, oldIcon.iconHash)) throw ExportFailure(ExportIssue.INTEGRITY)
                    files.copy(files.resource(oldIcon, oldIcon.icon), icon)
                } else prepareIcon(File(staged,rows[edit.iconIndex].filename),icon,b.animated)
                val local = libraryNow.packs.firstOrNull { it.id == b.pack.sourcePackId }
                val members = libraryNow.memberships.filter { it.packId == b.pack.sourcePackId }.sortedBy { it.position }.map { it.stickerId }
                val ids = rows.map { it.sourceStickerId }
                val mode = if (local != null && members == ids && (edit.adoptSource || b.snapshot.sourceMode == "FULL")) "FULL" else "SUBSET"
                val snapshot = ExportSnapshot(sid, id, version, iconName, files.hash(icon), icon.length(), System.currentTimeMillis(), "PREPARED",
                    edit.name, edit.publisher, integrity = "VALID", sourceMode = mode, originName = local?.name, kind = b.pack.kind)
                files.move(staged, sid)
                val candidate = ExportBundle(b.pack, snapshot, rows)
                progress(ExportProgress(rows.size,edit.items.size+1).stage(com.dmc.stickersfaciles.core.media.MediaStage.VALIDATING))
                val errors = validate(candidate)
                if (errors.isNotEmpty()) throw ExportFailure(errors.first().second, errors.first().first?.plus(1))
                currentCoroutineContext().ensureActive()
                progress(ExportProgress(rows.size,edit.items.size+1).stage(com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
                withContext(NonCancellable) {
                    db.withTransaction {
                        // Optimistic conflict detection also protects callers using another repository instance.
                        if (dao.snapshot(id)?.id != expectedLatest) throw ExportFailure(ExportIssue.CONFLICT)
                        dao.insert(snapshot); dao.insert(rows); dao.touch(id, snapshot.generated)
                    }
                }
                progress(ExportProgress(edit.items.size + 1, edit.items.size + 1))
                sid
            } catch (e: CancellationException) { throw e }
            catch (e: ExportFailure) { throw e }
            catch (_: java.io.IOException) { throw ExportFailure(ExportIssue.STORAGE) }
            finally { if (staged.exists()) staged.deleteRecursively(); initialized = false }
        }
    }
    suspend fun restore(id: String, snapshotId: String, progress: (ExportProgress) -> Unit): String {
        val b = bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
        val version = b.history.firstOrNull { it.snapshot.id == snapshotId } ?: throw ExportFailure(ExportIssue.INTEGRITY)
        val old = ExportBundle(b.pack, version.snapshot, version.stickers)
        validate(old).firstOrNull()?.let { throw ExportFailure(it.second,it.first?.plus(1)) }
        return prepareUpdate(id, b.snapshot.id, ExportEdit(version.stickers.map { ExportEditItem(snapshotId = snapshotId, position = it.position, emojis = it.emojis) },
            old.name, old.publisher, iconSnapshotId = snapshotId), progress)
    }
    suspend fun publish(id: String, snapshotId: String? = null, progress:(ExportProgress)->Unit = {}) = withContext(Dispatchers.IO) {
        mutex.withLock {
            initializeLocked()
            val b = dao.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
            val version = b.history.firstOrNull { it.snapshot.id == (snapshotId ?: b.snapshot.id) } ?: throw ExportFailure(ExportIssue.INTEGRITY)
            val candidate = ExportBundle(b.pack, version.snapshot, version.stickers)
            if (b.pack.publishedSnapshot != version.snapshot.id && version.snapshot.publishedAt != null) throw ExportFailure(ExportIssue.CONFLICT)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.PUBLISH,animated=candidate.animated,sound=candidate.hasSound,selected=candidate.stickers.size))
            SoundExportAvailability.requirePublication(candidate.hasSound)
            val currentVersion = b.current?.snapshot?.version ?: 0
            if (b.pack.publishedSnapshot != version.snapshot.id && version.snapshot.version <= currentVersion) throw ExportFailure(ExportIssue.CONFLICT)
            progress(ExportProgress().stage(com.dmc.stickersfaciles.core.media.MediaStage.VALIDATING))
            val errors = validate(candidate)
            if (errors.isNotEmpty()) throw ExportFailure(errors.first().second, errors.first().first?.plus(1))
            progress(ExportProgress().stage(com.dmc.stickersfaciles.core.media.MediaStage.SAVING))
            db.withTransaction {
                val active = dao.packs().count { it.publishedSnapshot != null && it.retiredAt == null }
                val alreadyActive = b.pack.publishedSnapshot != null && b.pack.retiredAt == null
                if (!ExportManagement.canPublish(active, alreadyActive)) throw ExportFailure(ExportIssue.PUBLICATION_LIMIT)
                dao.markPublished(version.snapshot.id, version.snapshot.publishedAt ?: System.currentTimeMillis())
                dao.publishVersion(id, version.snapshot.id, candidate.name, candidate.publisher, System.currentTimeMillis())
            }
        }
    }
    suspend fun retire(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (dao.pack(id) == null) throw ExportFailure(ExportIssue.INTEGRITY)
            db.withTransaction { dao.retire(id, System.currentTimeMillis()) }
        }
    }
    suspend fun revalidate(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val b = dao.bundle(id) ?: throw ExportFailure(ExportIssue.INTEGRITY)
            for (v in b.history) {
                val valid = validate(ExportBundle(b.pack, v.snapshot, v.stickers),historical=v.snapshot.publishedAt!=null).isEmpty()
                dao.integrity(v.snapshot.id, if (!valid) "BROKEN" else if (v.snapshot.publishedAt != null) "PUBLISHED" else "PREPARED", if (valid) "VALID" else "BROKEN")
            }
            files.reconcile(dao.allSnapshots().map { it.id }.toSet())
        }
    }
    suspend fun differences(id: String): OriginDifference = withContext(Dispatchers.IO) {
        val b = bundle(id) ?: return@withContext OriginDifference(originMissing = true)
        val version = b.current ?: ExportVersion(b.snapshot, b.stickers)
        val lib = library.library.first()
        val local = lib.packs.firstOrNull { it.id == b.pack.sourcePackId }
        val baseline = version.stickers.mapNotNull { s -> s.sourceStickerId?.let { OriginItem(it, s.baselineHash, s.sourceName, sourceOrder = s.sourceOrder, trackedMember = s.sourceOrder != null) } }
        val actual = lib.stickers.map { s ->
            val file = library.file(s.asset.path)
            val available = file.isFile
            val hash = if (available && s.id in baseline.map { it.id }) try { files.hash(file) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } else s.asset.hash
            val soundHash=s.audio?.let { a ->
                val f=library.file(a.path)
                if(f.isFile) files.hash(f).takeIf { it==a.hash } else null
            }
            val content=if(s.audio==null) hash else hash+"|"+soundHash+"|"+s.audioOffsetMs
            OriginItem(s.id, content, s.name, ExportProfile.member(b.pack.kind,s), available && hash != null && (s.audio==null || soundHash!=null))
        }
        val members = if (local == null) null else lib.memberships.filter { it.packId == local.id }.sortedBy { it.position }.mapNotNull { m -> actual.firstOrNull { it.id == m.stickerId } }
        ExportManagement.differences(baseline, members, version.snapshot.sourceMode, version.snapshot.originName, local?.name, actual)
    }
    private suspend fun prepareIcon(source:File,target:File,animated:Boolean) {
        ExportDiagnostics.record(ExportDiagnostic(ExportStage.ICON,animated=animated))
        try {
            if(animated) animatedConverter.icon(source,target) else converter.convert(source,target,true)
            if(ExportProfile.assess(converter.facts(target,true),true).compatibility!=Compatibility.VALID) throw ExportFailure(ExportIssue.ICON)
            ExportDiagnostics.record(ExportDiagnostic(ExportStage.ICON,animated=animated,width=96,height=96,outputBytes=target.length()))
        } catch(e:CancellationException) { throw e }
          catch(_:Exception) { throw ExportFailure(ExportIssue.ICON) }
    }
    private suspend fun prepareSound(sticker:Sticker,staged:File,snapshot:String,index:Int,
        progress:(com.dmc.stickersfaciles.feature.editor.audio.AudioProgress)->Unit = {}):ExportSound? =
        sticker.audio?.let {
            progress(com.dmc.stickersfaciles.feature.editor.audio.AudioProgress(0,0))
            soundConverter.convert(sticker,library.file(it.path),staged,"s_${snapshot}_${index.toString().padStart(3,'0')}",progress)
        }
    private suspend fun copySound(snapshot:ExportSnapshot,sound:ExportSound?,staged:File,id:String,index:Int):ExportSound? {
        if(sound==null) return null
        if(!files.intact(snapshot,sound.name,sound.bytes,sound.hash)) throw ExportFailure(ExportIssue.INTEGRITY)
        val target=File(staged,"s_${id}_${index.toString().padStart(3,'0')}."+sound.name.substringAfterLast('.'))
        files.copy(files.resource(snapshot,sound.name),target)
        return sound.copy(name=target.name)
    }
    suspend fun observe(id: String, client: ExportClient, state: OwnPackState, result: AttemptResult, attempt: Boolean = false,
        clientVersion: String? = null, attemptedVersion: Int? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            db.withTransaction {
                val old = dao.observations(id).firstOrNull { it.client == client.name }
                val now = System.currentTimeMillis()
                val querying = result == AttemptResult.QUERIED
                ExportDiagnostics.record(ExportDiagnostic(ExportStage.QUERY,client=client,result=result,observed=state))
                dao.observation(ExportObservation(id, client.name, if (attempt) now else old?.lastAttempt, now,
                    if (querying) old?.result ?: result.name else result.name, state.name, clientVersion,
                    if (attempt) attemptedVersion else old?.attemptedVersion,
                    if (attempt) null else if (!querying) now else old?.attemptFinished))
            }
        }
    }
}
