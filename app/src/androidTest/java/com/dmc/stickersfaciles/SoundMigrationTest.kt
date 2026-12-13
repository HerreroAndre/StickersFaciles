package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.LibraryDatabase
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Compiled in6B, never executed automatically. */
class SoundMigrationTest {
    @get:Rule val helper=MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),LibraryDatabase::class.java)
    @Test fun fiveToSixPreservesExistingExportsWithAbsentSound() {
        val name="sound-v6-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,5).apply {
            execSQL("INSERT INTO MediaAsset VALUES ('a','hash','originals/hash','image/png',3,1,1,0,NULL)")
            execSQL("INSERT INTO StickerEntity VALUES ('s','Nombre','STATIC','a',1,1,2,NULL,0)")
            execSQL("INSERT INTO PackEntity VALUES ('p','Local',1,2)")
            execSQL("INSERT INTO TagEntity VALUES ('t','Etiqueta','etiqueta')")
            execSQL("INSERT INTO PackSticker VALUES ('p','s',0)")
            execSQL("INSERT INTO StickerTag VALUES ('s','t')")
            execSQL("INSERT INTO ExportPack (id,externalId,sourcePackId,name,publisher,created,publishedSnapshot,modified,kind) VALUES ('e','sf_stable','p','Exportado','Editor',1,'v',5,'STATIC')")
            execSQL("INSERT INTO ExportSnapshot (id,packId,version,icon,iconHash,iconBytes,generated,state,name,publisher,publishedAt,integrity,kind) VALUES ('v','e',7,'icon','iconhash',22,2,'PUBLISHED','Congelado','Editor',4,'VALID','STATIC')")
            execSQL("INSERT INTO ExportSticker (snapshotId,position,sourceStickerId,filename,hash,bytes,width,height,emojis,accessibility,quality) VALUES ('v',0,'s','image','hash',12,512,512,'😀','Descripción',100)")
            execSQL("INSERT INTO ExportObservation (packId,client,lastAttempt,observed,result,knownState,clientVersion,attemptedVersion) VALUES ('e','CONSUMER',3,4,'RETURNED','ADDED','1.0',7)")
            close()
        }
        helper.runMigrationsAndValidate(name,6,true,MIGRATION_5_6).use { db ->
            db.query("SELECT sound_name,sound_hash,sound_bytes,sound_mime,sound_durationUs,sound_sourceHash FROM ExportSticker").use {
                assertTrue(it.moveToFirst());repeat(6) { column -> assertTrue(it.isNull(column)) }
            }
            db.query("SELECT externalId,publishedSnapshot,kind FROM ExportPack").use {
                assertTrue(it.moveToFirst());assertEquals("sf_stable",it.getString(0));assertEquals("v",it.getString(1));assertEquals("STATIC",it.getString(2))
            }
            listOf("MediaAsset","StickerEntity","PackEntity","TagEntity","PackSticker","StickerTag","ExportSnapshot","ExportObservation").forEach { table ->
                db.query("SELECT COUNT(*) FROM "+table).use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
            }
        }
    }
    @Test fun fullNonDestructiveChainOneToSix() {
        val name="sound-chain-"+java.util.UUID.randomUUID()
        helper.createDatabase(name,1).close()
        helper.runMigrationsAndValidate(name,6,true,MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6).close()
    }
}
