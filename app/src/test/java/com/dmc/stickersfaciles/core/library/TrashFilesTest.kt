package com.dmc.stickersfaciles.core.library

import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.feature.editor.*
import java.io.File
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TrashFilesTest {
    private fun withFiles(block: (File) -> Unit) {
        val root = java.nio.file.Files.createTempDirectory("trash-tests").toFile()
        try { block(root) } finally { root.deleteRecursively() }
    }
    private fun bytesHash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    @Test fun noDraftOrRecoveryReferencesCanBeProvedFree() = withFiles { root ->
        assertEquals(RetentionReason.FREE,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason("a".repeat(64)))
    }
    @Test fun recoveryBytesPreventReclamationWithoutGuessing() = withFiles { root ->
        File(root,"recovery").mkdirs(); File(root,"recovery/unclassified").writeText("kept")
        assertEquals(RetentionReason.RECOVERY_OR_UNKNOWN,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason("a".repeat(64)))
    }
    @Test fun damagedRecipePreventsReclamation() = withFiles { root ->
        File(root,"drafts/project").mkdirs();File(root,"drafts/project/state.bin").writeBytes(byteArrayOf(1,2,3))
        assertEquals(RetentionReason.RECOVERY_OR_UNKNOWN,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason("a".repeat(64)))
    }
    @Test fun interruptedOriginalProtectsUncertainHistory() = withFiles { root ->
        File(root,"drafts/project").mkdirs();File(root,"drafts/project/original").writeText("unfinished")
        assertEquals(RetentionReason.RECOVERY_OR_UNKNOWN,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason("a".repeat(64)))
    }
    @Test fun currentPreviousAndDiscardedRecipesProtectOriginals() = withFiles { root ->
        val hash = "a".repeat(64)
        val project = EditorProject(UUID.randomUUID().toString(),"",hash,32,32,"image/png",0,0,0,EditRecipe())
        val audit = LibraryMediaAudit(File(root,"drafts"),File(root,"recovery"))
        for(path in listOf("project/state.bin","project/previous.bin","discarded/old/state.bin")) {
            val file = File(root,"drafts/$path");file.parentFile!!.mkdirs();file.writeBytes(DraftCodec.encode(project))
            assertEquals(RetentionReason.DRAFT,audit.reason(hash));file.delete()
        }
    }
    @Test fun unrelatedWellFormedRecipeDoesNotProtectEverything() = withFiles { root ->
        val p = EditorProject(UUID.randomUUID().toString(),"","a".repeat(64),32,32,"image/png",0,0,0,EditRecipe())
        val file = File(root,"drafts/project/state.bin");file.parentFile!!.mkdirs();file.writeBytes(DraftCodec.encode(p))
        assertEquals(RetentionReason.FREE,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason("b".repeat(64)))
    }
    @Test fun hashedAudioResourcesRetainHistoryNotOnlyCurrentRecipe() = withFiles { root ->
        val hash = "b".repeat(64)
        val file = File(root,"drafts/project/audio/$hash.source");file.parentFile!!.mkdirs();file.writeText("retained")
        assertEquals(RetentionReason.DRAFT,LibraryMediaAudit(File(root,"drafts"),File(root,"recovery")).reason(hash))
    }
    @Test fun successfulUnlinkDoesNotTouchAnotherResourceAndIsIdempotent() = withFiles { root -> runBlocking {
        val store = PrivateMediaStore(root)
        val first = byteArrayOf(1,2,3); val hash = bytesHash(first)
        val staged = store.temporary();staged.writeBytes(first);store.publish(staged,hash)
        val other = store.file("originals/"+"b".repeat(64));other.writeText("other")
        val asset = MediaAsset("id",hash,"originals/$hash","image/png",3,1,1,false,pendingDeleteAt = 0)
        assertTrue(store.intact(asset));assertTrue(store.deleteMarkedOriginal(asset));assertTrue(store.deleteMarkedOriginal(asset))
        assertTrue(other.exists())
    } }
    @Test fun unmarkedOriginalCannotBeUnlinkedEvenByTheStoreHelper() = withFiles { root -> runBlocking {
        val store = PrivateMediaStore(root)
        val bytes = byteArrayOf(7,8,9);val hash = bytesHash(bytes)
        val staged = store.temporary();staged.writeBytes(bytes);store.publish(staged,hash)
        assertFalse(store.deleteMarkedOriginal(MediaAsset("id",hash,"originals/$hash","image/png",3,1,1,false)))
        assertTrue(store.file("originals/$hash").isFile)
    } }
    @Test fun corruptBytesAreConservedInsteadOfUnlinked() = withFiles { root -> runBlocking {
        val store = PrivateMediaStore(root);store.temporary().delete()
        val hash = "a".repeat(64);val file = store.file("originals/$hash");file.writeText("corrupt")
        assertFalse(store.deleteMarkedOriginal(MediaAsset("id",hash,"originals/$hash","image/png",7,1,1,false,pendingDeleteAt = 0)))
        assertTrue(file.exists())
    } }
    @Test fun nonCanonicalAndRecoveryLocationsAreNeverDeletionTargets() = withFiles { root -> runBlocking {
        val store = PrivateMediaStore(root);store.temporary().delete()
        val f = store.file("recovery/file");f.writeText("recovery")
        assertFalse(store.deleteMarkedOriginal(MediaAsset("id","a".repeat(64),"recovery/file","image/png",8,1,1,false,pendingDeleteAt = 0)))
        assertTrue(f.exists())
    } }
}
