package com.dmc.stickersfaciles.core.library.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE StickerEntity ADD COLUMN deletedAt INTEGER")
        db.execSQL("ALTER TABLE StickerEntity ADD COLUMN trashGeneration INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_StickerEntity_deletedAt ON StickerEntity(deletedAt)")
        db.execSQL("ALTER TABLE MediaAsset ADD COLUMN pendingDeleteAt INTEGER")
        db.execSQL("ALTER TABLE MediaAsset ADD COLUMN pendingDeleteReason TEXT")
    }
}
