package com.dmc.stickersfaciles.core.library.data

import androidx.room.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import com.dmc.stickersfaciles.feature.whatsapp.data.*

@Entity(indices = [Index(value = ["hash"], unique = true), Index(value = ["path"], unique = true)])
data class MediaAsset(@PrimaryKey val id: String, val hash: String, val path: String, val mime: String, val bytes: Long, val width: Int, val height: Int, val animated: Boolean, val durationMs: Long? = null, val pendingDeleteAt: Long? = null, val pendingDeleteReason: String? = null)

@Entity(foreignKeys = [
    ForeignKey(entity = MediaAsset::class, parentColumns = ["id"], childColumns = ["visualId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = MediaAsset::class, parentColumns = ["id"], childColumns = ["audioId"], onDelete = ForeignKey.RESTRICT)
], indices = [Index("visualId"), Index("audioId"), Index("deletedAt")])
data class StickerEntity(@PrimaryKey val id: String, val name: String, val type: String, val visualId: String, val favorite: Boolean, val created: Long, val modified: Long, val audioId: String? = null, val audioOffsetMs: Long = 0, val deletedAt: Long? = null, @ColumnInfo(defaultValue = "0") val trashGeneration: Long = 0)

@Entity data class PackEntity(@PrimaryKey val id: String, val name: String, val created: Long, val modified: Long)
@Entity(indices = [Index(value = ["normalized"], unique = true)])
data class TagEntity(@PrimaryKey val id: String, val name: String, val normalized: String)

@Entity(primaryKeys = ["packId", "stickerId"], foreignKeys = [
    ForeignKey(entity = PackEntity::class, parentColumns = ["id"], childColumns = ["packId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = StickerEntity::class, parentColumns = ["id"], childColumns = ["stickerId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("stickerId"), Index(value = ["packId", "position"])])
data class PackSticker(@ColumnInfo val packId: String, val stickerId: String, val position: Int)

@Entity(primaryKeys = ["stickerId", "tagId"], foreignKeys = [
    ForeignKey(entity = StickerEntity::class, parentColumns = ["id"], childColumns = ["stickerId"], onDelete = ForeignKey.CASCADE),
    ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("tagId")])
data class StickerTag(val stickerId: String, val tagId: String)

data class StickerWithAsset(@Embedded val sticker: StickerEntity, @Relation(parentColumn = "visualId", entityColumn = "id") val asset: MediaAsset,
    @Relation(parentColumn = "audioId", entityColumn = "id") val audio: MediaAsset? = null)
data class LibrarySnapshot(
    val stickers: List<StickerWithAsset>, val packs: List<PackEntity>, val tags: List<TagEntity>,
    val memberships: List<PackSticker>, val labels: List<StickerTag>
)

@Dao
abstract class LibraryDao {
    @Transaction @Query("SELECT * FROM StickerEntity WHERE deletedAt IS NULL ORDER BY created DESC, id")
    abstract suspend fun stickers(): List<StickerWithAsset>
    @Transaction @Query("SELECT * FROM StickerEntity ORDER BY created DESC, id")
    abstract suspend fun allStickers(): List<StickerWithAsset>
    @Transaction @Query("SELECT * FROM StickerEntity WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC, id")
    abstract suspend fun trashedStickers(): List<StickerWithAsset>
    @Query("SELECT * FROM PackEntity ORDER BY name COLLATE NOCASE, id") abstract suspend fun packs(): List<PackEntity>
    @Query("SELECT * FROM TagEntity ORDER BY normalized") abstract suspend fun tags(): List<TagEntity>
    @Query("SELECT * FROM PackSticker ORDER BY position, stickerId") abstract suspend fun memberships(): List<PackSticker>
    @Query("SELECT * FROM StickerTag") abstract suspend fun labels(): List<StickerTag>
    @Transaction open suspend fun snapshot() = LibrarySnapshot(stickers(), packs(), tags(), memberships(), labels())
    @Query("SELECT * FROM MediaAsset WHERE hash = :hash") abstract suspend fun assetByHash(hash: String): MediaAsset?
    @Query("SELECT * FROM MediaAsset") abstract suspend fun assets(): List<MediaAsset>
    @Query("SELECT * FROM MediaAsset ORDER BY id LIMIT :limit OFFSET :offset") abstract suspend fun storageAssets(offset: Int, limit: Int): List<MediaAsset>
    @Query("SELECT id FROM StickerEntity WHERE visualId = :id OR audioId = :id ORDER BY id LIMIT 1") abstract suspend fun storageProblemSticker(id: String): String?
    @Query("SELECT COUNT(*) FROM MediaAsset") abstract suspend fun assetCount(): Int
    @Query("SELECT COUNT(*) FROM StickerEntity WHERE deletedAt IS NOT NULL") abstract suspend fun trashCount(): Int
    @Query("SELECT SUM(v.bytes + CASE WHEN s.audioId = s.visualId THEN 0 ELSE COALESCE(a.bytes,0) END) FROM StickerEntity s JOIN MediaAsset v ON v.id = s.visualId LEFT JOIN MediaAsset a ON a.id = s.audioId WHERE s.deletedAt IS NULL")
    abstract suspend fun logicalBytes(): Long?
    @Transaction @Query("SELECT s.* FROM StickerEntity s JOIN MediaAsset v ON v.id = s.visualId LEFT JOIN MediaAsset a ON a.id = s.audioId WHERE s.deletedAt IS NULL ORDER BY v.bytes + CASE WHEN s.audioId = s.visualId THEN 0 ELSE COALESCE(a.bytes,0) END DESC, s.id LIMIT 100")
    abstract suspend fun largestStickers(): List<StickerWithAsset>
    @Query("SELECT * FROM ExportSnapshot ORDER BY id LIMIT 200 OFFSET :offset") abstract suspend fun storageSnapshots(offset: Int): List<ExportSnapshot>
    @Query("SELECT * FROM ExportSticker WHERE snapshotId = :id ORDER BY position LIMIT 200 OFFSET :offset") abstract suspend fun storageExportMembers(id: String, offset: Int): List<ExportSticker>
    @Query("SELECT COUNT(*) FROM StickerEntity WHERE visualId = :assetId OR audioId = :assetId") abstract suspend fun assetReferences(assetId: String): Int
    @Query("SELECT id FROM StickerEntity WHERE visualId = :assetId AND deletedAt IS NOT NULL") abstract suspend fun trashedVisual(assetId: String): List<String>
    @Query("SELECT EXISTS(SELECT 1 FROM StickerEntity WHERE visualId = :assetId AND deletedAt IS NULL)") abstract suspend fun activeVisual(assetId: String): Boolean
    @Query("UPDATE StickerEntity SET deletedAt = :time, trashGeneration = trashGeneration + 1 WHERE id = :id AND deletedAt IS NULL") abstract suspend fun trash(id: String, time: Long)
    @Query("UPDATE StickerEntity SET deletedAt = NULL, trashGeneration = trashGeneration + 1 WHERE id = :id AND deletedAt IS NOT NULL AND trashGeneration = :generation") abstract suspend fun restore(id: String, generation: Long): Int
    @Query("DELETE FROM StickerEntity WHERE id = :id AND deletedAt IS NOT NULL AND trashGeneration = :generation") abstract suspend fun deleteTrashed(id: String, generation: Long): Int
    @Query("UPDATE MediaAsset SET pendingDeleteAt = :time, pendingDeleteReason = CASE WHEN :time IS NULL THEN NULL ELSE 'WAITING_SAFE_START' END WHERE id = :id") abstract suspend fun pendingDelete(id: String, time: Long?)
    @Query("UPDATE MediaAsset SET pendingDeleteReason = :reason WHERE id = :id") abstract suspend fun retentionReason(id: String, reason: String)
    @Query("DELETE FROM MediaAsset WHERE id = :id AND pendingDeleteAt IS NOT NULL AND NOT EXISTS (SELECT 1 FROM StickerEntity WHERE visualId = :id OR audioId = :id)") abstract suspend fun deleteUnreferencedAsset(id: String)
    @Query("SELECT EXISTS(SELECT 1 FROM ExportSticker WHERE hash = :hash OR sourceHash = :hash OR sound_hash = :hash OR sound_sourceHash = :hash OR baselineHash = :hash OR sourceHash IS NULL OR (sound_name IS NOT NULL AND sound_sourceHash IS NULL))") abstract suspend fun snapshotReferences(hash: String): Boolean
    @Insert abstract suspend fun insertAsset(asset: MediaAsset)
    @Insert abstract suspend fun insertSticker(sticker: StickerEntity)
    @Query("UPDATE StickerEntity SET name = :name, modified = :time WHERE id = :id") abstract suspend fun rename(id: String, name: String, time: Long)
    @Query("UPDATE StickerEntity SET favorite = :value, modified = :time WHERE id IN (:ids)") abstract suspend fun favorite(ids: Set<String>, value: Boolean, time: Long)
    @Upsert abstract suspend fun savePack(pack: PackEntity)
    @Upsert abstract suspend fun saveTag(tag: TagEntity)
    @Query("DELETE FROM PackEntity WHERE id = :id") abstract suspend fun deletePack(id: String)
    @Query("DELETE FROM TagEntity WHERE id = :id") abstract suspend fun deleteTag(id: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addLabel(label: StickerTag)
    @Query("DELETE FROM StickerTag WHERE stickerId = :id AND tagId = :tag") abstract suspend fun removeLabel(id: String, tag: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun addMember(member: PackSticker)
    @Query("DELETE FROM PackSticker WHERE stickerId = :id AND packId = :pack") abstract suspend fun removeMember(id: String, pack: String)
    @Query("UPDATE PackSticker SET position = :position WHERE packId = :pack AND stickerId = :id") abstract suspend fun position(pack: String, id: String, position: Int)
    @Query("UPDATE PackEntity SET modified = :time WHERE id = :id") abstract suspend fun touchPack(id: String, time: Long)
}

@Database(entities = [MediaAsset::class, StickerEntity::class, PackEntity::class, PackSticker::class, TagEntity::class, StickerTag::class, SourceRow::class, CandidateRow::class, ContentRow::class, OptionsRow::class, ExportPack::class, ExportSnapshot::class, ExportSticker::class, ExportObservation::class], version = 7, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun syncDao(): SyncDao
    abstract fun exportDao(): ExportDao
}
