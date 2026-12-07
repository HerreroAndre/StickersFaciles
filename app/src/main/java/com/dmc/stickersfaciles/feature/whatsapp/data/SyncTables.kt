package com.dmc.stickersfaciles.feature.whatsapp.data

import androidx.room.*
import com.dmc.stickersfaciles.feature.whatsapp.domain.*

@Entity(tableName = "AuthorizedSource", indices = [Index(value = ["client"], unique = true), Index("uri")])
data class SourceRow(@PrimaryKey val id: String, val client: String, val uri: String, val name: String, val access: String, val persisted: Boolean, val automatic: Boolean, val linked: Long, val lastComplete: Long?, val lastAttempt: Long?, val checkpoint: String?) {
    fun model() = Source(id, SourceClient.valueOf(client), uri, name, AccessState.valueOf(access), persisted, automatic, linked, lastComplete, lastAttempt, checkpoint)
}
@Entity(tableName = "ImportCandidate",
    foreignKeys = [ForeignKey(entity = SourceRow::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["sourceId", "documentId"], unique = true), Index("hash"), Index("state")])
data class CandidateRow(@PrimaryKey val id: String, val sourceId: String, val documentId: String, val uri: String, val name: String, val mime: String?, val bytes: Long?, val modified: Long?, val hash: String?, val detected: Long, val verified: Long?, val state: String, val animated: Boolean) {
    fun model() = Candidate(id, sourceId, documentId, uri, name, mime, bytes, modified, hash, detected, verified, CandidateState.valueOf(state), animated)
}
@Entity(tableName = "DetectedContent")
data class ContentRow(@PrimaryKey val hash: String, val decision: String = "PENDING", val notified: Boolean = false)
@Entity(tableName = "SyncOptions")
data class OptionsRow(@PrimaryKey val id: Int = 0, val intervalMinutes: Long = 30, val notifications: Boolean = false, val reviewOnOpen: Boolean = true) {
    fun model() = SyncOptions(intervalMinutes, notifications, reviewOnOpen)
}
data class SyncRows(val sources: List<SourceRow>, val candidates: List<CandidateRow>, val options: OptionsRow)

@Dao
abstract class SyncDao {
    @Query("SELECT * FROM AuthorizedSource ORDER BY client") abstract suspend fun sources(): List<SourceRow>
    @Query("SELECT * FROM AuthorizedSource WHERE id = :id") abstract suspend fun source(id: String): SourceRow?
    @Query("SELECT * FROM ImportCandidate ORDER BY detected DESC, id") abstract suspend fun candidates(): List<CandidateRow>
    @Query("SELECT * FROM ImportCandidate WHERE id = :id") abstract suspend fun candidate(id: String): CandidateRow?
    @Query("SELECT * FROM ImportCandidate WHERE sourceId = :source AND documentId = :document") abstract suspend fun document(source: String, document: String): CandidateRow?
    @Query("SELECT * FROM SyncOptions WHERE id = 0") abstract suspend fun options(): OptionsRow?
    @Query("SELECT * FROM DetectedContent WHERE hash = :hash") abstract suspend fun content(hash: String): ContentRow?
    @Query("SELECT EXISTS(SELECT 1 FROM MediaAsset WHERE hash = :hash)") abstract suspend fun inLibrary(hash: String): Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM ImportCandidate WHERE hash = :hash AND id != :id AND state = 'PENDING')") abstract suspend fun otherPending(hash: String, id: String): Boolean
    @Upsert abstract suspend fun source(row: SourceRow)
    @Upsert abstract suspend fun candidate(row: CandidateRow)
    @Upsert abstract suspend fun content(row: ContentRow)
    @Upsert abstract suspend fun options(row: OptionsRow)
    @Query("DELETE FROM AuthorizedSource WHERE id = :id") abstract suspend fun deleteSource(id: String)
    @Query("UPDATE ImportCandidate SET state = :state WHERE hash = :hash AND state IN ('PENDING','DUPLICATE','RETRY','INACCESSIBLE')") abstract suspend fun stateForHash(hash: String, state: String)
    @Transaction open suspend fun snapshot() = SyncRows(sources(), candidates(), options() ?: OptionsRow())
}
