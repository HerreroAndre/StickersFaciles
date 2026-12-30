package com.dmc.stickersfaciles.feature.whatsapp.data

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.dmc.stickersfaciles.core.library.LibraryRepository
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock

class RoomSyncRepository(
    private val context: Context, val database: LibraryDatabase, private val documents: DocumentSource,
    val scanner: SourceScanner, private val jobs: SyncJobs, private val library: LibraryRepository,
    private val additionalGrantOwner: (String) -> Boolean = { false }
) : SyncRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override val scans: Flow<Map<String, ScanState>> get() = snapshot.map { it.sources.map(Source::id) }
        .distinctUntilChanged().flatMapLatest { jobs.observe(it) }
    val dao get() = database.syncDao()
    override val snapshot: Flow<SyncSnapshot> = database.invalidationTracker.createFlow("AuthorizedSource", "ImportCandidate", "SyncOptions")
        .map { dao.snapshot().let { s -> SyncSnapshot(s.sources.map { it.model() }, s.candidates.map { it.model() }, s.options.model()) } }.flowOn(Dispatchers.IO)

    suspend fun initialize() = withContext(Dispatchers.IO) {
        if (dao.options() == null) dao.options(OptionsRow())
        scanner.gate.withLock {
            documents.recoverTemporaries()
            dao.sources().forEach { source ->
                try {
                    val access = documents.access(source.uri)
                    dao.source(source.copy(name = access.name, persisted = access.persisted, access = if (access.persisted) "READY" else "TEMPORARY"))
                } catch (e: CancellationException) { throw e }
                catch (_: SecurityException) { dao.source(source.copy(access = "REVOKED", persisted = false)) }
                catch (_: Exception) { dao.source(source.copy(access = "ERROR")) }
            }
            restoreJobs()
        }
    }
    suspend fun restoreJobs() {
        val options = (dao.options() ?: OptionsRow()).model()
        dao.sources().forEach { jobs.periodic(it.model(), options) }
    }
    suspend fun onOpen() = withContext(Dispatchers.IO) {
        val options = (dao.options() ?: OptionsRow()).model()
        dao.sources().filter { shouldScanOnOpen(it.model(), options, System.currentTimeMillis()) }.forEach { jobs.request(it.id, true) }
    }
    override suspend fun link(client: SourceClient, uri: String, flags: Int) = withContext(Dispatchers.IO) {
        require(flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val indexed = IndexedSources.client(uri)
        require(indexed == null || indexed == client)
        val tree = if (indexed != null) uri.toUri() else normalizedTree(uri)
        val grant = if (indexed != null) null else grantTree(uri)
        val resolver = context.contentResolver
        val previousGrant = resolver.persistedUriPermissions.any { grant != null && it.uri == grant && it.isReadPermission }
        try {
            if (grant != null && flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
                try { resolver.takePersistableUriPermission(grant, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
            }
            scanner.gate.withLock {
                // Validate the replacement before cancelling work or deleting the old source/candidates.
                val folder = documents.access(tree.toString())
                documents.page(tree.toString(), null, 1)
                SourceDiagnostics.record(context, if (folder.persisted) LinkStage.PERSISTED else LinkStage.TEMPORARY, client)
                val old = dao.sources().firstOrNull { it.client == client.name }
                val source = if (old?.uri == tree.toString()) old.copy(name = folder.name,
                    access = if (folder.persisted) "READY" else "TEMPORARY", persisted = folder.persisted,
                    automatic = folder.persisted && old.automatic)
                else SourceRow(UUID.randomUUID().toString(), client.name, tree.toString(), folder.name,
                    if (folder.persisted) "READY" else "TEMPORARY", folder.persisted, folder.persisted && old?.automatic == true,
                    System.currentTimeMillis(), null, null, null)
                database.withTransaction {
                    if (old != null && old.id != source.id) dao.deleteSource(old.id)
                    dao.source(source); settle()
                }
                SourceDiagnostics.record(context, LinkStage.SOURCE_SAVED, client)
                if (old != null && old.id != source.id) { jobs.cancel(old.id); releaseIfUnused(old.uri) }
                jobs.periodic(source.model(), (dao.options() ?: OptionsRow()).model())
                jobs.request(source.id, false)
                SourceDiagnostics.record(context, LinkStage.SCAN_QUEUED, client)
            }
        } catch (e: Exception) {
            if (!previousGrant) withContext(NonCancellable) { releaseIfUnused(tree.toString()) }
            throw e
        }
    }
    override suspend fun unlink(id: String) = withContext(Dispatchers.IO) {
        jobs.cancel(id)
        scanner.gate.withLock {
            val old = dao.source(id) ?: return@withLock
            database.withTransaction { dao.deleteSource(id); settle() }
            jobs.cancel(id)
            releaseIfUnused(old.uri)
        }
    }
    private suspend fun releaseIfUnused(uri: String) {
        if (IndexedSources.client(uri) != null) return
        val grant = grantTree(uri)
        if (dao.sources().any { IndexedSources.client(it.uri) == null && grantTree(it.uri) == grant } || additionalGrantOwner(grant.toString())) return
        try { context.contentResolver.releasePersistableUriPermission(grant, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
    }
    override suspend fun automatic(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        scanner.gate.withLock {
            val old = dao.source(id) ?: return@withLock
            if (!enabled) {
                dao.source(old.copy(automatic = false)); jobs.cancel(id); return@withLock
            }
            val access = try { documents.access(old.uri) } catch (_: SecurityException) {
                dao.source(old.copy(access = "REVOKED", persisted = false, automatic = false)); jobs.cancel(id); throw SecurityException()
            }
            require(!enabled || access.persisted)
            val row = old.copy(automatic = enabled, persisted = access.persisted, access = if (access.persisted) "READY" else "TEMPORARY")
            dao.source(row)
            if (!enabled) jobs.cancel(id)
            jobs.periodic(row.model(), (dao.options() ?: OptionsRow()).model())
        }
    }
    override suspend fun options(options: SyncOptions) = withContext(Dispatchers.IO) {
        require(options.intervalMinutes in reviewIntervals)
        scanner.gate.withLock {
            dao.options(OptionsRow(intervalMinutes = options.intervalMinutes, notifications = options.notifications, reviewOnOpen = options.reviewOnOpen))
            restoreJobs()
        }
    }
    override suspend fun scan(id: String, force: Boolean) = withContext(Dispatchers.IO) { jobs.request(id, false, force) }
    override suspend fun stopScan(id: String) = withContext(Dispatchers.IO) { jobs.stopScan(id) }
    override suspend fun ignore(ids: Set<String>) = withContext(Dispatchers.IO) {
        scanner.gate.withLock { database.withTransaction {
            ids.forEach { id ->
                val row = dao.candidate(id) ?: return@forEach
                if (row.state != "PENDING") return@forEach
                val hash = row.hash ?: return@forEach
                val content = dao.content(hash) ?: ContentRow(hash)
                if (content.decision != "IMPORTED") dao.content(content.copy(decision = "IGNORED"))
                dao.stateForHash(hash, "IGNORED")
            }
        } }
    }
    override suspend fun importSelected(ids: Set<String>, progress: (ImportSummary) -> Unit) = withContext(Dispatchers.IO) {
        var result = ImportSummary(total = ids.size)
        progress(result)
        for (id in ids) {
            ensureActive()
            scanner.gate.withLock {
                val row = dao.candidate(id)
                if (row == null || row.state != "PENDING") result = result.copy(done = result.done + 1)
                else try {
                    val source = dao.source(row.sourceId) ?: error("Source removed")
                    documents.access(source.uri)
                    val outcome = library.importDetailed(row.uri)
                    if(outcome.trashedIds.isNotEmpty()) {
                        result = result.copy(done = result.done + 1, failures = result.failures + 1)
                        return@withLock
                    }
                    val actualHash = requireNotNull(outcome.hash)
                    database.withTransaction {
                        val content = dao.content(actualHash) ?: ContentRow(actualHash)
                        dao.content(content.copy(decision = "IMPORTED"))
                        dao.candidate(row.copy(hash = actualHash, state = if (outcome.created) "IMPORTED" else "DUPLICATE", verified = System.currentTimeMillis()))
                        dao.stateForHash(actualHash, "DUPLICATE")
                        if (outcome.created) dao.candidate(requireNotNull(dao.candidate(id)).copy(state = "IMPORTED"))
                    }
                    SourceDiagnostics.outcome(context, LinkStage.IMPORT_COMPLETED, SourceClient.valueOf(source.client), 1, if(outcome.created) 0 else 1)
                    result = result.copy(done = result.done + 1, imported = result.imported + if (outcome.created) 1 else 0, duplicates = result.duplicates + if (outcome.created) 0 else 1)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    dao.candidate(row.copy(state = if (e is SecurityException) "INACCESSIBLE" else "RETRY", hash = null))
                    result = result.copy(done = result.done + 1, failures = result.failures + 1)
                }
            }
            progress(result)
        }
    }
    /** Repara representantes duplicados tras desvincular y reconcilia importaciones manuales. */
    suspend fun settle() {
        val pendingHashes = mutableSetOf<String>()
        dao.candidates().sortedBy { if (it.state == "PENDING") 0 else 1 }.forEach { row ->
            val hash = row.hash ?: return@forEach
            if (row.state !in setOf("PENDING", "DUPLICATE")) return@forEach
            val decision = dao.content(hash)?.decision
            val state = when {
                decision == "IGNORED" -> "IGNORED"
                decision == "IMPORTED" || dao.inLibrary(hash) -> "DUPLICATE"
                !pendingHashes.add(hash) -> "DUPLICATE"
                else -> "PENDING"
            }
            if (row.state != state) dao.candidate(row.copy(state = state))
        }
    }
    suspend fun continueIfAllowed(id: String, automatic: Boolean, enqueue: suspend () -> Unit) {
        scanner.gate.withLock {
            val source = dao.source(id) ?: return
            if (!automatic || shouldSchedule(source.model())) enqueue()
        }
    }
}
