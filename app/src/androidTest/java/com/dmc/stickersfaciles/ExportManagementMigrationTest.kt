package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExportManagementMigrationTest {
    @get:Rule val helper=MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),LibraryDatabase::class.java)
    @Test fun preservesV3ExportsAndAllEarlierDataWithoutInventingExternalVersion() {
        val name="v4-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,3).apply {
            execSQL("INSERT INTO MediaAsset VALUES ('a','hash','originals/hash','image/png',3,1,1,0,NULL)")
            execSQL("INSERT INTO StickerEntity VALUES ('s','Nombre','STATIC','a',1,1,2,NULL,0)")
            execSQL("INSERT INTO PackEntity VALUES ('p','Local',1,2)")
            execSQL("INSERT INTO TagEntity VALUES ('t','Etiqueta','etiqueta')")
            execSQL("INSERT INTO PackSticker VALUES ('p','s',0)")
            execSQL("INSERT INTO StickerTag VALUES ('s','t')")
            execSQL("INSERT INTO AuthorizedSource VALUES ('src','CONSUMER','content://test/tree/a','Fuente','READY',1,1,1,2,3,'cp')")
            execSQL("INSERT INTO ImportCandidate VALUES ('c','src','doc','content://test/document/a','Candidato','image/webp',42,1,'h',1,2,'PENDING',0)")
            execSQL("INSERT INTO DetectedContent VALUES ('h','IGNORED',1)")
            execSQL("INSERT INTO SyncOptions VALUES (0,60,1,0)")
            execSQL("INSERT INTO ExportPack VALUES ('e','sf_stable','p','Exportado','Editor',1,'v')")
            execSQL("INSERT INTO ExportSnapshot VALUES ('v','e',1,'icon','iconhash',22,2,'PUBLISHED')")
            execSQL("INSERT INTO ExportSticker VALUES ('v',0,'s','image','hash',12,512,512,'😀','Descripción',100)")
            execSQL("INSERT INTO ExportObservation VALUES ('e','CONSUMER',3,4,'RETURNED','ADDED','1.0')")
            close()
        }
        helper.runMigrationsAndValidate(name,4,true,MIGRATION_3_4).use { db ->
            listOf("MediaAsset","StickerEntity","PackEntity","TagEntity","PackSticker","StickerTag","AuthorizedSource","ImportCandidate","DetectedContent","SyncOptions",
                "ExportPack","ExportSnapshot","ExportSticker","ExportObservation").forEach { table ->
                db.query("SELECT COUNT(*) FROM $table").use { assertTrue(it.moveToFirst()); assertEquals(1,it.getInt(0)) }
            }
            db.query("SELECT externalId,publishedSnapshot,retiredAt,modified FROM ExportPack").use {
                assertTrue(it.moveToFirst());assertEquals("sf_stable",it.getString(0));assertEquals("v",it.getString(1));assertTrue(it.isNull(2));assertEquals(1,it.getLong(3))
            }
            db.query("SELECT name,publisher,publishedAt,integrity,sourceMode FROM ExportSnapshot").use {
                assertTrue(it.moveToFirst());assertEquals("Exportado",it.getString(0));assertEquals("Editor",it.getString(1))
                assertEquals(0,it.getLong(2));assertEquals("UNKNOWN",it.getString(3));assertEquals("SUBSET",it.getString(4))
            }
            db.query("SELECT sourceHash,sourceName,sourceOrder,baselineHash FROM ExportSticker").use {
                assertTrue(it.moveToFirst());repeat(4) { col->assertTrue(it.isNull(col)) }
            }
            db.query("SELECT knownState,result,attemptedVersion FROM ExportObservation").use {
                assertTrue(it.moveToFirst());assertEquals("ADDED",it.getString(0));assertEquals("RETURNED",it.getString(1));assertTrue(it.isNull(2))
            }
            db.query("SELECT favorite FROM StickerEntity").use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
            db.query("SELECT checkpoint FROM AuthorizedSource").use { assertTrue(it.moveToFirst());assertEquals("cp",it.getString(0)) }
            db.query("SELECT intervalMinutes,notifications,reviewOnOpen FROM SyncOptions").use {
                assertTrue(it.moveToFirst());assertEquals(60,it.getInt(0));assertEquals(1,it.getInt(1));assertEquals(0,it.getInt(2))
            }
        }
    }
    @Test fun fullChainFromV1ToV4() {
        val name="v1-v4-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,1).close()
        helper.runMigrationsAndValidate(name,4,true,MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4).close()
    }
}
