package com.dmc.stickersfaciles

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.editor.segmentation.U2NetCpu
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Native tests prepared only. Synthetic-mask rendering tests are not inference evidence. */
class BackgroundRemovalTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun root()=File(context.cacheDir,"background-test-"+UUID.randomUUID()).apply { mkdirs() }
    private fun frame(color:Int):Bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawCircle(32f,32f,24f,Paint().apply { this.color=color })
    }
    @Test fun actualCpuInferenceUsesVerifiedAssetAndReturnsNontrivialMask()=runBlocking {
        val cpu=U2NetCpu(context);assumeTrue(cpu.available)
        val root=root()
        try {
            val file=File(root,"synthetic.png")
            val bitmap=frame(Color.RED)
            try { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } } finally { bitmap.recycle() }
            val model=context.assets.open("segmentation/u2netp.tflite").use { it.readBytes() }
            assertEquals(U2NetCpu.SIZE,model.size);assertEquals(U2NetCpu.HASH,SoftMask.hash(model))
            val result=cpu.segment(file).mask
            assertEquals(320,result.width);assertEquals(320,result.height)
            val values=result.pixels().map { it.toInt() and 255 }
            assertTrue(values.max()>values.min())
        } finally { root.deleteRecursively() }
    }
    @Test fun batchSessionRunsEverySyntheticFrameAndCancelsWithoutPublishing()=runBlocking {
        val cpu=U2NetCpu(context);assumeTrue(cpu.available)
        try {
            cpu.withSession<Unit> { session ->
                for(color in listOf(Color.RED,Color.BLUE)) {
                    val bitmap=frame(color)
                    try { assertEquals(320,session.infer(bitmap).width) } finally { bitmap.recycle() }
                }
                assertEquals(2,session.frames)
                throw CancellationException("Synthetic test cancellation")
            }
            fail("must cancel")
        } catch(_:CancellationException) {}
    }
    @Test fun temporalAlphaRenderingKeepsTimesAndOriginalSound()=runBlocking {
        val root=root()
        try {
            val drafts=DraftFiles(File(root,"drafts"));val id=UUID.randomUUID().toString()
            val original=File(root,"source.webp")
            AnimatedWebp.Writer(original,64,64,0,1_000_000).use { writer ->
                for((color,duration) in listOf(Color.RED to 200,Color.BLUE to 800)) {
                    val bitmap=frame(color)
                    try {
                        val bytes=java.io.ByteArrayOutputStream()
                        val format=if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                        assertTrue(bitmap.compress(format,100,bytes));writer.add(bytes.toByteArray(),duration)
                    } finally { bitmap.recycle() }
                }
                writer.finish()
            }
            val sourceHash=original.inputStream().use { drafts.create(id,it) }
            val first=drafts.saveMask(id,SoftMask(2,2,byteArrayOf(127,127,127,127)))
            val second=drafts.saveMask(id,SoftMask(2,2,byteArrayOf(63,63,63,63)))
            val temporal=drafts.saveTemporal(id,TemporalMasks(sourceHash,listOf(
                TimedMask(0,0,200_000,first),TimedMask(1,200_000,1_000_000,second))))
            val audio=SoundEdit("e".repeat(64),4,com.dmc.stickersfaciles.feature.editor.audio.AudioTrackInfo(0,"audio/raw",48000,1,500_000,0,null),
                com.dmc.stickersfaciles.feature.editor.audio.AudioSelection(0,500_000,gain=.5f))
            val p=EditorProject(id,"Prueba",sourceHash,64,64,"image/webp",1,1,0,
                EditRecipe(width=64,height=64,temporalMask=temporal),AnimatedEdit.initial(1_000_000),audio)
            val renderer=EditorRenderer(drafts::readMask)
            val info=AnimationInspector().inspect(original)
            val masks=drafts.readTemporal(id,temporal)
            val result=AnimationEngine().process(original,info,p.animation!!.selection,AnimationTarget.LOCAL,directory=root,
                renderTimedFrame={ bitmap,_,time -> renderer.renderFrame(bitmap,p,false,masks.at(time)) })
            val output=AnimationInspector().inspect(result.file)
            assertEquals(1_000_000L,output.durationUs);assertEquals(listOf(200_000L,800_000L),output.frames.map { it.durationUs })
            openFrameReader(result.file,output).use { reader ->
                val a=reader.frame(0,0);val b=reader.frame(1,200_000)
                try {
                    assertTrue(Color.alpha(a.getPixel(32,32)) in 120..132)
                    assertTrue(Color.alpha(b.getPixel(32,32)) in 58..68)
                } finally { a.recycle();b.recycle() }
            }
            assertEquals(sourceHash,com.dmc.stickersfaciles.feature.editor.audio.AudioEngine.hash(original))
            assertEquals(audio,p.sound)
        } finally { root.deleteRecursively() }
    }
}
