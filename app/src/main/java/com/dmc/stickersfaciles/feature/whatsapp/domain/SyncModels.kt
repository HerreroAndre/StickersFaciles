package com.dmc.stickersfaciles.feature.whatsapp.domain

import kotlinx.coroutines.flow.Flow

enum class SourceClient { CONSUMER, BUSINESS }
enum class AccessState { UNKNOWN, READY, TEMPORARY, REVOKED, ERROR }
enum class CandidateState { PENDING, IMPORTED, DUPLICATE, IGNORED, UNSUPPORTED, INACCESSIBLE, RETRY }
data class Source(val id: String, val client: SourceClient, val uri: String, val name: String, val access: AccessState, val persisted: Boolean, val automatic: Boolean, val linked: Long, val lastComplete: Long?, val lastAttempt: Long?, val checkpoint: String?)
data class Candidate(val id: String, val sourceId: String, val documentId: String, val uri: String, val name: String, val mime: String?, val bytes: Long?, val modified: Long?, val hash: String?, val detected: Long, val verified: Long?, val state: CandidateState, val animated: Boolean)
data class SyncOptions(val intervalMinutes: Long = 30, val notifications: Boolean = false, val reviewOnOpen: Boolean = true)
data class SyncSnapshot(val sources: List<Source> = emptyList(), val candidates: List<Candidate> = emptyList(), val options: SyncOptions = SyncOptions())
enum class BatchResult { COMPLETE, MORE, RETRY, STOP }
data class ImportSummary(val done: Int = 0, val total: Int = 0, val imported: Int = 0, val duplicates: Int = 0, val failures: Int = 0)
val reviewIntervals = listOf(15L, 30L, 60L, 180L, 360L)
fun periodicName(sourceId: String) = "wa.periodic.$sourceId"
fun scanName(sourceId: String) = "wa.scan.$sourceId"
fun shouldSchedule(source: Source) = source.automatic && source.persisted && source.access != AccessState.REVOKED
fun shouldScanOnOpen(source: Source, options: SyncOptions, now: Long): Boolean =
    options.reviewOnOpen && shouldSchedule(source) && (source.checkpoint != null || now - (source.lastAttempt ?: 0) >= 5 * 60_000)
fun needsVerification(old: Candidate?, size: Long?, modified: Long?, now: Long, force: Boolean): Boolean =
    force || old == null || old.hash == null || size == null || modified == null ||
        old.bytes != size || old.modified != modified || old.verified == null || now - old.verified >= 24 * 60 * 60_000L
fun classifyContent(hash: String, old: Candidate?, decision: String?, inLibrary: Boolean, otherPending: Boolean): CandidateState = when {
    decision == "IMPORTED" -> if (old?.hash == hash && old.state == CandidateState.IMPORTED) CandidateState.IMPORTED else CandidateState.DUPLICATE
    decision == "IGNORED" -> CandidateState.IGNORED
    inLibrary -> CandidateState.DUPLICATE
    otherPending -> CandidateState.DUPLICATE
    old?.hash == hash && old.state == CandidateState.IMPORTED -> CandidateState.IMPORTED
    else -> CandidateState.PENDING
}
interface SyncJobs {
    fun observe(ids: List<String>): Flow<Map<String, ScanState>> = kotlinx.coroutines.flow.flowOf(emptyMap())
    suspend fun periodic(source: Source, options: SyncOptions)
    suspend fun request(id: String, automatic: Boolean, force: Boolean = false)
    suspend fun cancel(id: String)
    suspend fun stopScan(id: String)
}
interface SyncRepository {
    val scans: Flow<Map<String, ScanState>> get() = kotlinx.coroutines.flow.flowOf(emptyMap())
    val snapshot: Flow<SyncSnapshot>
    suspend fun link(client: SourceClient, uri: String, flags: Int)
    suspend fun unlink(id: String)
    suspend fun automatic(id: String, enabled: Boolean)
    suspend fun options(options: SyncOptions)
    suspend fun scan(id: String, force: Boolean = true)
    suspend fun stopScan(id: String)
    suspend fun ignore(ids: Set<String>)
    suspend fun importSelected(ids: Set<String>, progress: (ImportSummary) -> Unit)
}
