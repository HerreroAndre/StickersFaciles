package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import com.dmc.stickersfaciles.feature.whatsapp.export.data.MIGRATION_2_3
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExportMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LibraryDatabase::class.java)
    @Test fun v2ToV3PreservesLibrarySourcesCandidatesAndOptions() {
        val name = "export-migration-" + java.util.UUID.randomUUID()
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO MediaAsset VALUES ('a','hash','originals/hash','image/png',3,1,1,0,NULL)")
            execSQL("INSERT INTO StickerEntity VALUES ('s','Nombre','STATIC','a',1,1,2,NULL,0)")
            execSQL("INSERT INTO PackEntity VALUES ('p','Paquete',1,2)")
            execSQL("INSERT INTO TagEntity VALUES ('t','Etiqueta','etiqueta')")
            execSQL("INSERT INTO PackSticker VALUES ('p','s',0)")
            execSQL("INSERT INTO StickerTag VALUES ('s','t')")
            execSQL("INSERT INTO AuthorizedSource VALUES ('src','CONSUMER','content://test/tree/a','Fuente','READY',1,1,1,2,3,'checkpoint')")
            execSQL("INSERT INTO ImportCandidate VALUES ('c','src','doc','content://test/document/a','Candidato','image/webp',42,1,'hash2',1,2,'PENDING',0)")
            execSQL("INSERT INTO DetectedContent VALUES ('hash2','PENDING',1)")
            execSQL("INSERT INTO SyncOptions VALUES (0,60,1,0)")
            close()
        }
        helper.runMigrationsAndValidate(name,3,true,MIGRATION_2_3).use { db ->
            listOf("MediaAsset","StickerEntity","PackEntity","TagEntity","PackSticker","StickerTag","AuthorizedSource","ImportCandidate","DetectedContent","SyncOptions").forEach { table ->
                db.query("SELECT COUNT(*) FROM $table").use { assertTrue(it.moveToFirst()); assertEquals(1,it.getInt(0)) }
            }
            db.query("SELECT name,favorite FROM StickerEntity").use { assertTrue(it.moveToFirst()); assertEquals("Nombre",it.getString(0)); assertEquals(1,it.getInt(1)) }
            db.query("SELECT checkpoint,automatic FROM AuthorizedSource").use { assertTrue(it.moveToFirst()); assertEquals("checkpoint",it.getString(0)); assertEquals(1,it.getInt(1)) }
            db.query("SELECT intervalMinutes,notifications,reviewOnOpen FROM SyncOptions").use { assertTrue(it.moveToFirst()); assertEquals(60,it.getInt(0)); assertEquals(1,it.getInt(1)); assertEquals(0,it.getInt(2)) }
            db.query("SELECT state,hash FROM ImportCandidate").use { assertTrue(it.moveToFirst()); assertEquals("PENDING",it.getString(0)); assertEquals("hash2",it.getString(1)) }
            db.query("SELECT COUNT(*) FROM ExportPack").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
        }
    }
    @Test fun fullMigrationChainHasNoDestructiveFallback() {
        val name = "export-chain-" + java.util.UUID.randomUUID()
        helper.createDatabase(name,1).close()
        helper.runMigrationsAndValidate(name,3,true,MIGRATION_1_2,MIGRATION_2_3).close()
    }
}
