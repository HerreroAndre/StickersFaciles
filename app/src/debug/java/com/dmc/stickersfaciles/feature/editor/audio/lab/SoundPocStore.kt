package com.dmc.stickersfaciles.feature.editor.audio.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AtomicFile
import com.dmc.stickersfaciles.feature.editor.animation.AnimatedWebp
import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.Properties
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Receives NO user media: all exported art and sounds are generated here. Immutable versions survive restarts. */
class SoundPocStore(private val context: Context) {
    private val directory get() = File(context.noBackupFilesDir,"sound-poc-packages")
    private val pointer get() = AtomicFile(File(directory,"active"))
    companion object {
        val ids = listOf("sf_sound_static_04","sf_sound_animated_04")
        private val lock = Mutex()
        fun route(path: String) {
            require(path == "/metadata" || ids.any { path == "/metadata/$it" || path == "/stickers/$it" ||
                path == "/stickers_asset/$it/"+path.substringAfterLast('/') && path.substringAfterLast('/').matches(Regex("[aismou]_[a-f0-9]{32}(_[0-2])?\\.(webp|png|opus|m4a)")) })
        }
    }
    fun current(): Properties? = try { pointer.openRead().use { input -> Properties().apply { load(input) } } } catch(_:java.io.FileNotFoundException) { null }
    suspend fun prepare(): Properties = withContext(Dispatchers.IO) { lock.withLock {
        check(directory.isDirectory || directory.mkdirs())
        val token = UUID.randomUUID().toString().replace("-","")
        val folder = File(directory,token); check(folder.mkdir())
        var published = false
        try {
            val workspace = AudioWorkspace(folder)
            val tone = workspace.fresh("wav")
            val count = AudioCapabilities.RATE.toLong()
            RandomAccessFile(tone,"rw").use { out ->
                out.setLength(44); out.seek(44)
                for(i in 0 until count) {
                    val edge = minOf(1.0,i/480.0,(count-i)/480.0)
                    val value = (kotlin.math.sin(i*2*Math.PI*440/AudioCapabilities.RATE)*9000*edge).toInt()
                    out.write(value and 255); out.write((value shr 8) and 255)
                }
            }
            PcmAudio.finishWav(tone,count)
            val engine = AudioEngine()
            val opus = engine.process(tone,0,AudioSelection(0,1_000_000),AudioTarget.WHATSAPP,workspace,SoundEncoding.OPUS)
            val opusName = "o_$token.opus"; check(opus.file.renameTo(File(folder,opusName)))
            var aacName: String? = null
            // Optional alternative is advertised ONLY if native container and complete decode validation both pass.
            try {
                val aac = engine.process(tone,0,AudioSelection(0,1_000_000),AudioTarget.WHATSAPP,workspace,SoundEncoding.AAC)
                aacName = "m_$token.m4a"; check(aac.file.renameTo(File(folder,aacName)))
            } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(_:Exception) { /* Not advertised. Opus remains mandatory. */ }
            tone.delete()
            val manifest = Properties()
            manifest["token"] = token
            manifest["version"] = ((current()?.getProperty("version")?.toLongOrNull() ?: 0)+1).toString()
            manifest["aac"] = aacName.orEmpty()
            for(animated in listOf(false,true)) for(index in 0..2) {
                currentCoroutineContext().ensureActive()
                val name = (if(animated) "a" else "s")+"_${token}_$index.webp"
                val target = File(folder,name)
                if(animated) {
                    AnimatedWebp.Writer(target,512,512,0,512000).use { writer ->
                        writer.add(art(512,index,0),500); writer.add(art(512,index,1),500); writer.finish()
                    }
                    val info = AnimatedWebp.inspect(target); require(info.frames.size == 2 && info.durationMs() == 1000L)
                } else target.writeBytes(art(512,index,0))
                require(target.length() in 1..(if(animated) 512000L else 102400L))
            }
            val iconName = "i_$token.png"
            val icon = Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888)
            try {
                Canvas(icon).drawCircle(48f,48f,32f,Paint().apply { color = Color.rgb(50,150,130) })
                File(folder,iconName).outputStream().use { check(icon.compress(Bitmap.CompressFormat.PNG,100,it)); it.fd.sync() }
            } finally { icon.recycle() }
            val names = (0..2).flatMap { listOf("s_${token}_$it.webp","a_${token}_$it.webp") } + listOfNotNull(iconName,opusName,aacName)
            names.forEach { name -> manifest["sha.$name"] = AudioEngine.hash(File(folder,name)) }
            File(folder,"manifest").outputStream().use { manifest.store(it,null); it.fd.sync() }
            currentCoroutineContext().ensureActive()
            // Heal the previous publication marker before replacing the pointer after an interrupted process.
            current()?.getProperty("token")?.takeIf { it.matches(Regex("[a-f0-9]{32}")) }?.let {
                File(File(directory,it),"published").createNewFile()
            }
            val output = pointer.startWrite()
            try {
                manifest.store(output,null); pointer.finishWrite(output); published = true
                File(folder,"published").createNewFile()
            } catch(e:Exception) { pointer.failWrite(output); throw e }
            manifest
        } finally {
            // Delete only a never-published directory owned by THIS operation. Historic resources are never purged.
            if(!published) folder.deleteRecursively()
        }
    } }
    fun names(meta: Properties, animated: Boolean) = (0..2).map { (if(animated) "a" else "s")+"_${meta.getProperty("token")}_$it.webp" }
    fun sound(meta: Properties,index: Int): String? = when(index) {
        0 -> "o_${meta.getProperty("token")}.opus"
        1 -> meta.getProperty("aac")?.takeIf { it.isNotEmpty() } ?: "o_${meta.getProperty("token")}.opus"
        else -> null
    }
    fun resource(pack: String,name: String): File {
        require(pack in ids && name.matches(Regex("[aismou]_[a-f0-9]{32}(_[0-2])?\\.(webp|png|opus|m4a)")))
        val token = name.substringAfter('_').take(32)
        val folder = File(directory,token)
        // Current pointer proves publication even if process died before the historical marker write.
        require(File(folder,"published").isFile || current()?.getProperty("token") == token)
        val manifest = File(folder,"manifest").inputStream().use { Properties().apply { load(it) } }
        val approved = names(manifest,pack == ids[1]) + listOfNotNull("i_$token.png",sound(manifest,0),sound(manifest,1))
        require(name in approved)
        val file = File(folder,name)
        require(file.isFile && file.length() in 1..1_000_000L && AudioEngine.hash(file) == manifest.getProperty("sha.$name"))
        return file
    }
    private fun art(side: Int,index: Int,phase: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = intArrayOf(Color.RED,Color.BLUE,Color.GREEN)[index] }
            Canvas(bitmap).drawCircle(240f+phase*25,240f,125f,paint)
            val bytes = ByteArrayOutputStream()
            @Suppress("DEPRECATION")
            check(bitmap.compress(Bitmap.CompressFormat.WEBP,90,bytes))
            return bytes.toByteArray()
        } finally { bitmap.recycle() }
    }
}
