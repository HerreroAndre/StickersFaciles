package com.dmc.stickersfaciles.feature.editor.audio.lab

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.audio.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** This suite really generates and decodes native files when run, never executed automatically in 6A. */
class SoundPocProviderTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun routesRejectPrivateTraversalAndEncodedVariants() {
        listOf("/stickers_asset/sf_sound_static_04/../source.wav","/stickers_asset/sf_sound_static_04/%2e%2e.opus",
            "/stickers_asset/foreign/o_"+"a".repeat(32)+".opus","/source.wav").forEach {
            try { SoundPocStore.route(it);fail("route") } catch(_:IllegalArgumentException) {}
        }
    }
    @Test fun nativeFixturesExposeOptionalSoundsAndHomogeneousVisuals()= runBlocking {
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val store=SoundPocStore(context);store.prepare()
        val base="content://"+context.packageName+".poc.sounds/"
        val resolver=context.contentResolver
        resolver.query(Uri.parse(base+"metadata"),null,null,null,null)!!.use { cursor ->
            assertEquals(2,cursor.count)
            val types=mutableSetOf<Int>()
            while(cursor.moveToNext()) types+=cursor.getInt(cursor.getColumnIndexOrThrow("animated_sticker_pack"))
            assertEquals(setOf(0,1),types)
        }
        SoundPocStore.ids.forEach { id ->
            resolver.query(Uri.parse(base+"stickers/"+id),null,null,null,null)!!.use { cursor ->
                assertEquals(3,cursor.count)
                var sounds=0
                while(cursor.moveToNext()) {
                    val sound=cursor.getString(cursor.getColumnIndexOrThrow("sticker_sound_file_name"))
                    if(!sound.isNullOrEmpty()) {
                        sounds++
                        resolver.openAssetFileDescriptor(Uri.parse(base+"stickers_asset/"+id+"/"+sound),"r")!!.use { assertTrue(it.length>0) }
                    }
                }
                assertEquals(2,sounds)
            }
        }
    }
    @Test fun privateVersionsAreNeverReadable() {
        val name="o_"+"0".repeat(32)+".opus"
        try { SoundPocStore(context).resource(SoundPocStore.ids.first(),name);fail("private") } catch(_:IllegalArgumentException) {}
    }
    @Test fun historicalPublishedUrisKeepTheirBytesAfterNewPublication()=runBlocking {
        assumeTrue(AudioEncoder().available(SoundEncoding.OPUS))
        val store=SoundPocStore(context)
        val first=store.prepare()
        val name=store.sound(first,0)!!
        val hash=AudioEngine.hash(store.resource(SoundPocStore.ids[0],name))
        val second=store.prepare()
        assertTrue(second.getProperty("version").toLong()>first.getProperty("version").toLong())
        assertNotEquals(first.getProperty("token"),second.getProperty("token"))
        assertEquals(hash,AudioEngine.hash(store.resource(SoundPocStore.ids[0],name)))
    }
    @Test fun writesAndUnknownColumnsAreRejected() {
        val resolver=context.contentResolver;val uri=Uri.parse("content://"+context.packageName+".poc.sounds/metadata")
        try { resolver.delete(uri,null,null);fail("write") } catch(_:UnsupportedOperationException) {}
        try { resolver.query(uri,arrayOf("private_path"),null,null,null);fail("column") } catch(_:IllegalArgumentException) {}
    }
}
