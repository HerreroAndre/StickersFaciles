package com.dmc.stickersfaciles

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.whatsapp.data.MIGRATION_1_2
import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Only compiled by the agent. Fixtures and databases belong exclusively to this test. */
class TrashMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(),LibraryDatabase::class.java)
    @Test fun sixToSevenKeepsIdentitiesRelationsAndPublishedHistoryActive() {
        val name = "trash-migration-" + java.util.UUID.randomUUID()
        helper.createDatabase(name,6).apply {
            execSQL("INSERT INTO MediaAsset VALUES ('a','hash','originals/hash','image/png',3,32,32,0,NULL)")
            execSQL("INSERT INTO StickerEntity VALUES ('s','Conservado','STATIC','a',1,1,2,NULL,0)")
            execSQL("INSERT INTO TagEntity VALUES ('t','Etiqueta','etiqueta')")
            execSQL("INSERT INTO PackEntity VALUES ('p','Paquete',1,2)")
            execSQL("INSERT INTO StickerTag VALUES ('s','t')")
            execSQL("INSERT INTO PackSticker VALUES ('p','s',4)")
            execSQL("INSERT INTO ExportPack(id,externalId,name,publisher,created,publishedSnapshot) VALUES ('e','external','Nombre','Editor',1,'v')")
            execSQL("INSERT INTO ExportSnapshot(id,packId,version,icon,iconHash,iconBytes,generated,state,publishedAt,integrity) VALUES ('v','e',3,'icon','hash',2,1,'PUBLISHED',1,'VALID')")
            close()
        }
        helper.runMigrationsAndValidate(name,7,true,MIGRATION_6_7).use { db ->
            db.query("SELECT id,name,favorite,deletedAt,trashGeneration FROM StickerEntity").use {
                assertTrue(it.moveToFirst());assertEquals("s",it.getString(0));assertEquals("Conservado",it.getString(1))
                assertEquals(1,it.getInt(2));assertTrue(it.isNull(3));assertEquals(0,it.getInt(4))
            }
            db.query("SELECT pendingDeleteAt,pendingDeleteReason FROM MediaAsset").use { assertTrue(it.moveToFirst());assertTrue(it.isNull(0));assertTrue(it.isNull(1)) }
            listOf("StickerTag","PackSticker","ExportPack","ExportSnapshot").forEach { table ->
                db.query("SELECT COUNT(*) FROM " + table).use { assertTrue(it.moveToFirst());assertEquals(1,it.getInt(0)) }
            }
            db.query("SELECT version,state,publishedAt FROM ExportSnapshot").use {
                assertTrue(it.moveToFirst());assertEquals(3,it.getInt(0));assertEquals("PUBLISHED",it.getString(1));assertEquals(1,it.getInt(2))
            }
        }
    }
    @Test fun completeChainOneToSevenIsNonDestructive() {
        val name = "trash-chain-" + java.util.UUID.randomUUID()
        helper.createDatabase(name,1).close()
        helper.runMigrationsAndValidate(name,7,true,MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7).close()
    }
}
