package com.dmc.stickersfaciles.feature.whatsapp.data

import androidx.room.withTransaction
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Una sola coordinación de lectura/edición de fuentes en el proceso; Room confirma cada documento. */
class SourceScanner(
    private val database: LibraryDatabase, private val documents: DocumentSource,
    val gate: Mutex = Mutex(), private val now: () -> Long = System::currentTimeMillis,
    private val diagnostic: (LinkStage, SourceClient, Int, Int) -> Unit = { _,_,_,_ -> }
) {
    private val dao get() = database.syncDao()
    suspend fun batch(id: String, automatic: Boolean, force: Boolean): BatchResult = withContext(Dispatchers.IO) { gate.withLock {
        var source = dao.source(id) ?: return@withLock BatchResult.STOP
        if (automatic && !shouldSchedule(source.model())) return@withLock BatchResult.STOP
        val started = now()
        source = source.copy(lastAttempt = started)
        dao.source(source)
        try {
            val access = documents.access(source.uri)
            source = source.copy(name = access.name, access = if (access.persisted) "READY" else "TEMPORARY", persisted = access.persisted, lastAttempt = started)
            dao.source(source)
            if (automatic && !access.persisted) return@withLock BatchResult.STOP
            val page = documents.page(source.uri, source.checkpoint, 25)
            var duplicates = 0
            for ((index, doc) in page.documents.withIndex()) {
                currentCoroutineContext().ensureActive()
                val old = dao.document(id, doc.id)
                val candidateId = old?.id ?: UUID.nameUUIDFromBytes((id + "\n" + doc.id).toByteArray(Charsets.UTF_8)).toString()
                var row = old ?: CandidateRow(candidateId, id, doc.id, doc.uri, doc.name, null, doc.bytes, doc.modified, null, now(), null, "RETRY", false)
                if (needsVerification(old?.model(), doc.bytes, doc.modified, now(), force)) {
                    row = row.copy(uri = doc.uri, name = doc.name, bytes = doc.bytes, modified = doc.modified)
                    try {
                        val media = documents.inspect(doc)
                        row = row.copy(hash = media.hash, mime = media.mime, bytes = media.bytes, verified = now(), animated = media.animated)
                        database.withTransaction {
                            val decision = dao.content(media.hash)
                            val state = classifyContent(media.hash, old?.model(), decision?.decision, dao.inLibrary(media.hash), dao.otherPending(media.hash, candidateId))
                            if (decision == null) dao.content(ContentRow(media.hash))
                            row = row.copy(state = state.name, detected = if (old?.hash == media.hash) row.detected else now())
                            dao.candidate(row)
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: SecurityException) { dao.candidate(row.copy(hash = null, state = "INACCESSIBLE")); throw e }
                    catch (_: ChangingDocument) { dao.candidate(row.copy(hash = null, state = "RETRY")) }
                    catch (_: UnsupportedDocument) { dao.candidate(row.copy(hash = null, state = "UNSUPPORTED")) }
                    catch (_: Exception) { dao.candidate(row.copy(hash = null, state = "RETRY")) }
                } else {
                    // Aun sin releer bytes, reclasificar si se importó/ignoró el hash desde otra pantalla.
                    val hash = row.hash
                    if (hash != null) {
                        val decision = dao.content(hash)
                        row = row.copy(name = doc.name, state = classifyContent(hash, row.model(), decision?.decision, dao.inLibrary(hash), dao.otherPending(hash, row.id)).name)
                    }
                    dao.candidate(row)
                }
                if(dao.candidate(candidateId)?.state == CandidateState.DUPLICATE.name) duplicates++
                diagnostic(LinkStage.SCAN_BATCH, SourceClient.valueOf(source.client), index + 1, duplicates)
                source = source.copy(checkpoint = doc.id)
                dao.source(source)
                if (index < page.documents.lastIndex && now() - started >= 30_000) return@withLock BatchResult.MORE
            }
            if (page.more) BatchResult.MORE else {
                dao.source(source.copy(checkpoint = null, lastComplete = now()))
                BatchResult.COMPLETE
            }
        } catch (e: CancellationException) { throw e }
        catch (_: SecurityException) { diagnostic(LinkStage.ACCESS_REVOKED, SourceClient.valueOf(source.client), 0, 0); dao.source(source.copy(access = "REVOKED", persisted = false)); BatchResult.STOP }
        catch (_: OutOfMemoryError) { dao.source(source.copy(access = "ERROR")); BatchResult.RETRY }
        catch (_: Exception) { dao.source(source.copy(access = "ERROR")); BatchResult.RETRY }
    } }
}
