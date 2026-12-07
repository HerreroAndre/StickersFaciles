package com.dmc.stickersfaciles.feature.whatsapp.export.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// References to local content are optional provenance, deliberately not cascading foreign keys.
@Entity(indices = [Index(value = ["externalId"], unique = true)])
data class ExportPack(@PrimaryKey val id: String, val externalId: String, val sourcePackId: String?, val name: String, val publisher: String, val created: Long, val publishedSnapshot: String?)
@Entity(foreignKeys = [ForeignKey(entity = ExportPack::class, parentColumns = ["id"], childColumns = ["packId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value = ["packId", "version"], unique = true)])
data class ExportSnapshot(@PrimaryKey val id: String, val packId: String, val version: Int, val icon: String, val iconHash: String, val iconBytes: Long, val generated: Long, val state: String)
@Entity(primaryKeys = ["snapshotId", "position"], foreignKeys = [ForeignKey(entity = ExportSnapshot::class, parentColumns = ["id"], childColumns = ["snapshotId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value = ["snapshotId", "filename"], unique = true)])
data class ExportSticker(val snapshotId: String, val position: Int, val sourceStickerId: String?, val filename: String, val hash: String, val bytes: Long, val width: Int, val height: Int, val emojis: String, val accessibility: String, val quality: Int)
@Entity(primaryKeys = ["packId", "client"], foreignKeys = [ForeignKey(entity = ExportPack::class, parentColumns = ["id"], childColumns = ["packId"], onDelete = ForeignKey.RESTRICT)])
data class ExportObservation(val packId: String, val client: String, val lastAttempt: Long?, val observed: Long, val result: String, val knownState: String, val clientVersion: String?)

data class ExportBundle(val pack: ExportPack, val snapshot: ExportSnapshot, val stickers: List<ExportSticker>, val observations: List<ExportObservation> = emptyList())

@Dao
abstract class ExportDao {
    @Query("SELECT * FROM ExportPack ORDER BY created, id") abstract suspend fun packs(): List<ExportPack>
    @Query("SELECT * FROM ExportSnapshot WHERE packId = :id ORDER BY version DESC LIMIT 1") abstract suspend fun snapshot(id: String): ExportSnapshot?
    @Query("SELECT * FROM ExportSticker WHERE snapshotId = :id ORDER BY position") abstract suspend fun stickers(id: String): List<ExportSticker>
    @Query("SELECT * FROM ExportObservation WHERE packId = :id ORDER BY client") abstract suspend fun observations(id: String): List<ExportObservation>
    @Insert abstract suspend fun insert(pack: ExportPack)
    @Insert abstract suspend fun insert(snapshot: ExportSnapshot)
    @Insert abstract suspend fun insert(stickers: List<ExportSticker>)
    @Upsert abstract suspend fun observation(row: ExportObservation)
    @Query("UPDATE ExportPack SET publishedSnapshot = :snapshot WHERE id = :id AND publishedSnapshot IS NULL") abstract suspend fun publish(id: String, snapshot: String)
    @Query("UPDATE ExportSnapshot SET state = :state WHERE id = :id") abstract suspend fun state(id: String, state: String)
    @Transaction open suspend fun bundles(): List<ExportBundle> = packs().mapNotNull { p ->
        snapshot(p.id)?.let { s -> ExportBundle(p, s, stickers(s.id), observations(p.id)) }
    }
    @Query("SELECT p.* FROM ExportPack p INNER JOIN ExportSnapshot s ON p.publishedSnapshot = s.id WHERE s.state = 'PUBLISHED' ORDER BY p.created, p.id")
    abstract suspend fun publishedPacks(): List<ExportPack>
    @Transaction open suspend fun published(): List<ExportBundle> = publishedPacks().mapNotNull { p ->
        snapshot(p.id)?.takeIf { it.id == p.publishedSnapshot && it.state == "PUBLISHED" }?.let { s -> ExportBundle(p, s, stickers(s.id)) }
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS ExportPack (id TEXT NOT NULL PRIMARY KEY, externalId TEXT NOT NULL, sourcePackId TEXT, name TEXT NOT NULL, publisher TEXT NOT NULL, created INTEGER NOT NULL, publishedSnapshot TEXT)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ExportPack_externalId ON ExportPack(externalId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ExportSnapshot (id TEXT NOT NULL PRIMARY KEY, packId TEXT NOT NULL, version INTEGER NOT NULL, icon TEXT NOT NULL, iconHash TEXT NOT NULL, iconBytes INTEGER NOT NULL, generated INTEGER NOT NULL, state TEXT NOT NULL, FOREIGN KEY(packId) REFERENCES ExportPack(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ExportSnapshot_packId_version ON ExportSnapshot(packId,version)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ExportSticker (snapshotId TEXT NOT NULL, position INTEGER NOT NULL, sourceStickerId TEXT, filename TEXT NOT NULL, hash TEXT NOT NULL, bytes INTEGER NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, emojis TEXT NOT NULL, accessibility TEXT NOT NULL, quality INTEGER NOT NULL, PRIMARY KEY(snapshotId,position), FOREIGN KEY(snapshotId) REFERENCES ExportSnapshot(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ExportSticker_snapshotId_filename ON ExportSticker(snapshotId,filename)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ExportObservation (packId TEXT NOT NULL, client TEXT NOT NULL, lastAttempt INTEGER, observed INTEGER NOT NULL, result TEXT NOT NULL, knownState TEXT NOT NULL, clientVersion TEXT, PRIMARY KEY(packId,client), FOREIGN KEY(packId) REFERENCES ExportPack(id) ON UPDATE NO ACTION ON DELETE RESTRICT)")
    }
}
