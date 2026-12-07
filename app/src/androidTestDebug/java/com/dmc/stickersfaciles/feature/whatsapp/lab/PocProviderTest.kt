package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.core.library.data.copyAndHash
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

/** Compilada para ejecución posterior en dispositivo; no valida la aceptación de WhatsApp. */
class PocProviderTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver get() = context.contentResolver
    private fun uri(path: String) = Uri.parse("content://${context.packageName}.poc.stickers/$path")
    private fun hash(name: String): String = runBlocking {
        requireNotNull(resolver.openInputStream(uri("stickers_asset/${PocContract.ID}/$name"))).use { source ->
            copyAndHash(source, object : java.io.OutputStream() {
                override fun write(value: Int) {}
                override fun write(buffer: ByteArray, offset: Int, length: Int) {}
            })
        }
    }
    @Test fun generatedFixturesMatchProfileAndMetadataContract() {
        val store = PocPackStore(context)
        val library = (context.applicationContext as com.dmc.stickersfaciles.StickersFacilesApplication).libraryRepository
        val before =  runBlocking { library.library.first().stickers.size }
        store.prepareAndPublish(1)
        store.validateVersion(1); store.validateVersion(2)
        resolver.query(uri("metadata/${PocContract.ID}"), null, null, null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals("1", it.getString(it.getColumnIndexOrThrow("image_data_version")))
            assertEquals(0, it.getInt(it.getColumnIndexOrThrow("animated_sticker_pack")))
        }
        resolver.query(uri("stickers/${PocContract.ID}"), null, null, null, null)!!.use { assertEquals(3, it.count) }
        val after = runBlocking { library.library.first().stickers.size }
        assertEquals(before, after)
    }
    @Test fun publicationKeepsPinnedMetadataAndImmutableOldFiles() {
        val store = PocPackStore(context)
        store.prepareAndPublish(1)
        resolver.query(uri("metadata"), null, null, null, null)!!.close()
        val oldHash = hash(PocContract.names(1).last())
        store.prepareAndPublish(2)
        resolver.query(uri("stickers/${PocContract.ID}"), null, null, null, null)!!.use {
            assertTrue(it.moveToFirst()); assertTrue(it.getString(0).startsWith("poc_v1_"))
        }
        assertEquals(oldHash, hash(PocContract.names(1).last()))
        assertNotEquals(oldHash, hash(PocContract.names(2).last()))
        resolver.query(uri("metadata"), null, null, null, null)!!.use {
            assertTrue(it.moveToFirst()); assertEquals("2", it.getString(it.getColumnIndexOrThrow("image_data_version")))
        }
        resolver.query(uri("stickers/${PocContract.ID}"), null, null, null, null)!!.use {
            assertTrue(it.moveToFirst()); assertTrue(it.getString(0).startsWith("poc_v2_"))
        }
    }
    @Test fun manifestEnforcesReadContractAndPrivateActivity() {
        @Suppress("DEPRECATION")
        val provider = context.packageManager.resolveContentProvider(context.packageName + ".poc.stickers", 0)!!
        assertTrue(provider.exported)
        assertEquals("com.whatsapp.sticker.READ", provider.readPermission)
        assertEquals(context.packageName + ".permission.POC_WRITE", provider.writePermission)
        assertFalse(provider.grantUriPermissions)
        @Suppress("DEPRECATION")
        val activity = context.packageManager.getActivityInfo(android.content.ComponentName(context, WhatsAppLabActivity::class.java), 0)
        assertFalse(activity.exported)
    }
    @Test fun rejectsUnknownPathsAndAllWriteModesEvenFromOwnUid() {
        PocPackStore(context).prepareAndPublish(1)
        listOf("metadata/unknown", "stickers_asset/${PocContract.ID}/%2e%2e", "stickers_asset/${PocContract.ID}/library.db", "metadata?x=1").forEach {
            try { assertNull(resolver.getType(uri(it))) } catch (_: IllegalArgumentException) {}
        }
        val asset = uri("stickers_asset/${PocContract.ID}/${PocContract.names(1).first()}")
        listOf("w", "rw", "rwt", "wa").forEach { mode ->
            try { resolver.openFileDescriptor(asset, mode)?.close(); fail(mode) } catch (_: Exception) {}
        }
        try { resolver.delete(uri("metadata"), null, null); fail() } catch (_: Exception) {}
        try { resolver.insert(uri("metadata"), android.content.ContentValues()); fail() } catch (_: Exception) {}
    }
    @Test fun inaccessibleTreeDoesNotBecomeAnEmptySuccessfulScan() = runBlocking {
        try {
            TreeScanner(context).scan(Uri.parse("content://not.an.authorized.provider/tree/absent"), emptyList(), emptySet()) {}
            fail()
        } catch (_: Exception) {}
    }
}
