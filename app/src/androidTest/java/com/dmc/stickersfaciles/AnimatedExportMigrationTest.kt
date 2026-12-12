package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AnimatedExportMigrationTest {
    @get:Rule val helper=MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),LibraryDatabase::class.java)
    @Test fun migrationV4PreservesAllDataAndClassifiesOldSnapshotsAsStatic() {
        val name="v5-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,4).apply {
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
            execSQL("INSERT INTO ExportPack (id,externalId,sourcePackId,name,publisher,created,publishedSnapshot,modified) VALUES ('e','sf_stable','p','Exportado','Editor',1,'v',5)")
            execSQL("INSERT INTO ExportSnapshot (id,packId,version,icon,iconHash,iconBytes,generated,state,name,publisher,publishedAt,integrity) VALUES ('v','e',7,'icon','iconhash',22,2,'PUBLISHED','Congelado','Editor',4,'VALID')")
            execSQL("INSERT INTO ExportSticker (snapshotId,position,sourceStickerId,filename,hash,bytes,width,height,emojis,accessibility,quality) VALUES ('v',0,'s','image','hash',12,512,512,'😀','Descripción',100)")
            execSQL("INSERT INTO ExportObservation (packId,client,lastAttempt,observed,result,knownState,clientVersion,attemptedVersion) VALUES ('e','CONSUMER',3,4,'RETURNED','ADDED','1.0',7)")
            close()
        }
        helper.runMigrationsAndValidate(name,5,true,MIGRATION_4_5).use { db ->
            listOf("MediaAsset","StickerEntity","PackEntity","TagEntity","PackSticker","StickerTag","AuthorizedSource","ImportCandidate","DetectedContent","SyncOptions","ExportPack","ExportSnapshot","ExportSticker","ExportObservation").forEach { table ->
                db.query("SELECT COUNT(*) FROM $table").use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
            }
            db.query("SELECT externalId,publishedSnapshot,kind FROM ExportPack").use {
                assertTrue(it.moveToFirst());assertEquals("sf_stable",it.getString(0));assertEquals("v",it.getString(1));assertEquals("STATIC",it.getString(2))
            }
            db.query("SELECT kind,version,name,publishedAt FROM ExportSnapshot").use {
                assertTrue(it.moveToFirst());assertEquals("STATIC",it.getString(0));assertEquals(7,it.getInt(1));assertEquals("Congelado",it.getString(2));assertEquals(4,it.getLong(3))
            }
            db.query("SELECT knownState,attemptedVersion FROM ExportObservation").use {
                assertTrue(it.moveToFirst());assertEquals("ADDED",it.getString(0));assertEquals(7,it.getInt(1))
            }
            db.query("SELECT favorite FROM StickerEntity").use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
            db.query("SELECT checkpoint FROM AuthorizedSource").use { assertTrue(it.moveToFirst());assertEquals("cp",it.getString(0)) }
        }
    }
    @Test fun completeNonDestructiveChainFromV1ToV5() {
        val name="v1-v5-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,1).close()
        helper.runMigrationsAndValidate(name,5,true,MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5).close()
    }
}
