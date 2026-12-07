package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SyncMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LibraryDatabase::class.java)
    @Test fun migrationPreservesMediaStickersFavoritesAndRelations() {
        val name = "migration-" + java.util.UUID.randomUUID()
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO MediaAsset VALUES ('a','hash','originals/hash','image/png',3,1,1,0,NULL)")
            execSQL("INSERT INTO StickerEntity VALUES ('s','Nombre','STATIC','a',1,1,2,NULL,0)")
            execSQL("INSERT INTO PackEntity VALUES ('p','Paquete',1,2)")
            execSQL("INSERT INTO TagEntity VALUES ('t','Etiqueta','etiqueta')")
            execSQL("INSERT INTO PackSticker VALUES ('p','s',0)")
            execSQL("INSERT INTO StickerTag VALUES ('s','t')")
            close()
        }
        helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2).use { db ->
            db.query("SELECT name,favorite,visualId FROM StickerEntity WHERE id='s'").use {
                assertTrue(it.moveToFirst()); assertEquals("Nombre", it.getString(0)); assertEquals(1, it.getInt(1)); assertEquals("a", it.getString(2))
            }
            listOf("MediaAsset", "PackEntity", "TagEntity", "PackSticker", "StickerTag").forEach { table ->
                db.query("SELECT COUNT(*) FROM $table").use { assertTrue(it.moveToFirst()); assertEquals(1, it.getInt(0)) }
            }
            db.query("SELECT intervalMinutes,notifications,reviewOnOpen FROM SyncOptions").use {
                assertTrue(it.moveToFirst()); assertEquals(30, it.getInt(0)); assertEquals(0, it.getInt(1)); assertEquals(1, it.getInt(2))
            }
            db.query("SELECT COUNT(*) FROM AuthorizedSource").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        }
    }
}
