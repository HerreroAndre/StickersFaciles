package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.export.data.*
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExportFilesTest {
    @get:Rule val folder=TemporaryFolder()
    private fun snapshot(id:String,name:String,hash:String,bytes:Long)=ExportSnapshot(id,"pack",1,name,hash,bytes,1,"PREPARED")
    @Test fun atomicMoveAndIntegrityAreIndependentFromOriginals() = runBlocking {
        val files=ExportFiles(folder.newFolder("exports"))
        val source=folder.newFile("original").apply { writeText("contenido original") }
        val original=source.readBytes()
        val staged=files.temporary()
        val id="a".repeat(32); val name="s_${id}_icon.png"
        val hash=files.copy(source,File(staged,name))
        files.move(staged,id)
        val s=snapshot(id,name,hash,source.length())
        assertTrue(files.intact(s,name,source.length(),hash))
        assertArrayEquals(original,source.readBytes())
        assertFalse(staged.exists())
        files.resource(s,name).writeText("corrupto")
        assertFalse(files.intact(s,name,source.length(),hash))
    }
    @Test fun onlyGeneratedSegmentsCanResolveAndNoPathEscapes() {
        val files=ExportFiles(folder.newFolder("exports"))
        for(id in listOf("..","../a","a/b","a".repeat(31),"A".repeat(32))) assertThrows(IllegalArgumentException::class.java) { files.directory(id) }
        val id="b".repeat(32); val s=snapshot(id,"s_${id}_icon.png","hash",1)
        for(name in listOf("../originals/hash","originals/hash","s_"+"a".repeat(32)+"_icon.png","/x","s_${id}_icon.png%00")) {
            assertThrows(IllegalArgumentException::class.java) { files.resource(s,name) }
        }
    }
    @Test fun interruptedDirectoriesAreConservedAndReferencedSnapshotsStay() {
        val root=folder.newFolder("exports"); val files=ExportFiles(root)
        val orphan=files.temporary(); File(orphan,"partial").writeText("partial")
        val good=files.temporary(); File(good,"asset").writeText("published")
        files.move(good,"c".repeat(32))
        val unfinished=files.temporary(); File(unfinished,"asset").writeText("uncommitted")
        files.move(unfinished,"d".repeat(32))
        files.reconcile(setOf("c".repeat(32)))
        assertTrue(File(files.directory("c".repeat(32)),"asset").isFile)
        assertFalse(orphan.exists())
        assertFalse(files.directory("d".repeat(32)).exists())
        assertEquals(2,File(root,"recovery").listFiles()!!.size)
        files.reconcile(setOf("c".repeat(32)))
        assertEquals(2,File(root,"recovery").listFiles()!!.size)
    }
}
