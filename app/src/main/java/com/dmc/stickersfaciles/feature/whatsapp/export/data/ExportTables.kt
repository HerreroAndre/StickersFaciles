package com.dmc.stickersfaciles.feature.whatsapp.export.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(indices = [Index(value = ["externalId"], unique = true)])
data class ExportPack(@PrimaryKey val id: String, val externalId: String, val sourcePackId: String?, val name: String, val publisher: String, val created: Long, val publishedSnapshot: String?,
    @ColumnInfo(defaultValue = "0") val modified: Long = 0, val retiredAt: Long? = null, @ColumnInfo(defaultValue = "'STATIC'") val kind: String = "STATIC")
@Entity(foreignKeys = [ForeignKey(entity = ExportPack::class, parentColumns = ["id"], childColumns = ["packId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value = ["packId", "version"], unique = true)])
data class ExportSnapshot(@PrimaryKey val id: String, val packId: String, val version: Int, val icon: String, val iconHash: String, val iconBytes: Long, val generated: Long, val state: String,
    @ColumnInfo(defaultValue = "''") val name: String = "", @ColumnInfo(defaultValue = "''") val publisher: String = "",
    val publishedAt: Long? = null, @ColumnInfo(defaultValue = "'UNKNOWN'") val integrity: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "'SUBSET'") val sourceMode: String = "SUBSET", val originName: String? = null, @ColumnInfo(defaultValue = "'STATIC'") val kind: String = "STATIC")
data class ExportSound(val name: String, val hash: String, val bytes: Long, val mime: String, val durationUs: Long, val sourceHash: String?)
@Entity(primaryKeys = ["snapshotId", "position"], foreignKeys = [ForeignKey(entity = ExportSnapshot::class, parentColumns = ["id"], childColumns = ["snapshotId"], onDelete = ForeignKey.RESTRICT)], indices = [Index(value = ["snapshotId", "filename"], unique = true)])
data class ExportSticker(val snapshotId: String, val position: Int, val sourceStickerId: String?, val filename: String, val hash: String, val bytes: Long, val width: Int, val height: Int, val emojis: String, val accessibility: String, val quality: Int,
    val sourceHash: String? = null, val sourceName: String? = null, val sourceOrder: Int? = null, val baselineHash: String? = null, @Embedded(prefix = "sound_") val sound: ExportSound? = null)
@Entity(primaryKeys = ["packId", "client"], foreignKeys = [ForeignKey(entity = ExportPack::class, parentColumns = ["id"], childColumns = ["packId"], onDelete = ForeignKey.RESTRICT)])
data class ExportObservation(val packId: String, val client: String, val lastAttempt: Long?, val observed: Long, val result: String, val knownState: String, val clientVersion: String?,
    val attemptedVersion: Int? = null, val attemptFinished: Long? = null)
data class ExportVersion(val snapshot: ExportSnapshot, val stickers: List<ExportSticker>)
data class ExportBundle(val pack: ExportPack, val snapshot: ExportSnapshot, val stickers: List<ExportSticker>, val observations: List<ExportObservation> = emptyList(), val history: List<ExportVersion> = emptyList()) {
    val hasSound get() = stickers.any { it.sound != null }
    val animated get() = snapshot.kind == "ANIMATED"
    val name get() = snapshot.name.ifEmpty { pack.name }
    val publisher get() = snapshot.publisher.ifEmpty { pack.publisher }
    val current get() = history.firstOrNull { it.snapshot.id == pack.publishedSnapshot }
}

@Dao
abstract class ExportDao {
    @Query("SELECT * FROM ExportPack ORDER BY created, id") abstract suspend fun packs(): List<ExportPack>
    @Query("SELECT * FROM ExportPack WHERE externalId = :id") abstract suspend fun externalPack(id: String): ExportPack?
    @Query("SELECT * FROM ExportPack WHERE id = :id") abstract suspend fun pack(id: String): ExportPack?
    @Query("SELECT * FROM ExportSnapshot WHERE packId = :id ORDER BY version DESC LIMIT 1") abstract suspend fun snapshot(id: String): ExportSnapshot?
    @Query("SELECT * FROM ExportSnapshot WHERE id = :id") abstract suspend fun snapshotById(id: String): ExportSnapshot?
    @Query("SELECT * FROM ExportSnapshot WHERE packId = :id ORDER BY version DESC") abstract suspend fun versions(id: String): List<ExportSnapshot>
    @Query("SELECT * FROM ExportSnapshot") abstract suspend fun allSnapshots(): List<ExportSnapshot>
    @Query("SELECT * FROM ExportSticker WHERE snapshotId = :id ORDER BY position") abstract suspend fun stickers(id: String): List<ExportSticker>
    @Query("SELECT * FROM ExportObservation WHERE packId = :id ORDER BY client") abstract suspend fun observations(id: String): List<ExportObservation>
    @Insert abstract suspend fun insert(pack: ExportPack)
    @Insert abstract suspend fun insert(snapshot: ExportSnapshot)
    @Insert abstract suspend fun insert(stickers: List<ExportSticker>)
    @Upsert abstract suspend fun observation(row: ExportObservation)
    @Query("UPDATE ExportPack SET publishedSnapshot = :snapshot, name = :name, publisher = :publisher, modified = :time, retiredAt = NULL WHERE id = :id")
    abstract suspend fun publishVersion(id: String, snapshot: String, name: String, publisher: String, time: Long)
    @Query("UPDATE ExportPack SET retiredAt = :time, modified = :time WHERE id = :id") abstract suspend fun retire(id: String, time: Long)
    @Query("UPDATE ExportPack SET modified = :time WHERE id = :id") abstract suspend fun touch(id: String, time: Long)
    @Query("UPDATE ExportSnapshot SET state = :state, integrity = :integrity WHERE id = :id")
    abstract suspend fun integrity(id: String, state: String, integrity: String)
    @Query("UPDATE ExportSnapshot SET state = 'PUBLISHED', publishedAt = :time, integrity = 'VALID' WHERE id = :id")
    abstract suspend fun markPublished(id: String, time: Long)
    @Transaction open suspend fun bundles(): List<ExportBundle> = packs().mapNotNull { bundle(it.id) }
    @Transaction open suspend fun bundle(id: String): ExportBundle? {
        val p = pack(id) ?: return null
        val history = versions(id).map { ExportVersion(it, stickers(it.id)) }
        val latest = history.firstOrNull() ?: return null
        return ExportBundle(p, latest.snapshot, latest.stickers, observations(id), history)
    }
    @Query("SELECT p.* FROM ExportPack p INNER JOIN ExportSnapshot s ON p.publishedSnapshot = s.id AND s.packId = p.id WHERE p.retiredAt IS NULL AND s.integrity = 'VALID' AND s.publishedAt IS NOT NULL ORDER BY p.created, p.id")
    abstract suspend fun publishedPacks(): List<ExportPack>
    @Transaction open suspend fun published(): List<ExportBundle> = publishedPacks().mapNotNull { p ->
        p.publishedSnapshot?.let { snapshotById(it) }?.let { s -> ExportBundle(p, s, stickers(s.id)) }
    }
    @Transaction open suspend fun historical(externalId: String, filename: String): ExportBundle? {
        val p = externalPack(externalId) ?: return null
        // A request contains its immutable snapshot ID; never enumerate or expose private preparations.
        val id = filename.removePrefix("s_").substringBefore('_')
        val s = snapshotById(id)?.takeIf { it.packId == p.id && it.publishedAt != null && it.integrity == "VALID" } ?: return null
        return ExportBundle(p, s, stickers(s.id)).takeIf { filename == s.icon || it.stickers.any { row -> row.filename == filename || row.sound?.name == filename } }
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

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_name TEXT")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_hash TEXT")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_bytes INTEGER")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_mime TEXT")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_durationUs INTEGER")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sound_sourceHash TEXT")
    }
}
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ExportPack ADD COLUMN kind TEXT NOT NULL DEFAULT 'STATIC'")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN kind TEXT NOT NULL DEFAULT 'STATIC'")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ExportPack ADD COLUMN modified INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ExportPack ADD COLUMN retiredAt INTEGER")
        db.execSQL("UPDATE ExportPack SET modified = created")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN name TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN publisher TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN publishedAt INTEGER")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN integrity TEXT NOT NULL DEFAULT 'UNKNOWN'")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN sourceMode TEXT NOT NULL DEFAULT 'SUBSET'")
        db.execSQL("ALTER TABLE ExportSnapshot ADD COLUMN originName TEXT")
        db.execSQL("UPDATE ExportSnapshot SET name = (SELECT name FROM ExportPack WHERE id = packId), publisher = (SELECT publisher FROM ExportPack WHERE id = packId)")
        // v3 had no publication timestamp: do not fabricate one. Zero means published, date unknown.
        db.execSQL("UPDATE ExportSnapshot SET publishedAt = 0 WHERE id IN (SELECT publishedSnapshot FROM ExportPack WHERE publishedSnapshot IS NOT NULL) OR state = 'PUBLISHED'")
        db.execSQL("UPDATE ExportSnapshot SET integrity = 'BROKEN' WHERE state = 'BROKEN'")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sourceHash TEXT")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sourceName TEXT")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN sourceOrder INTEGER")
        db.execSQL("ALTER TABLE ExportSticker ADD COLUMN baselineHash TEXT")
        db.execSQL("ALTER TABLE ExportObservation ADD COLUMN attemptedVersion INTEGER")
        db.execSQL("ALTER TABLE ExportObservation ADD COLUMN attemptFinished INTEGER")
    }
}
