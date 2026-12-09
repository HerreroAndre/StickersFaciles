package com.dmc.stickersfaciles

import android.graphics.*
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.whatsapp.export.data.StaticExportConverter
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class StaticExportConversionTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun temporary() = File(context.cacheDir,"conversion-"+java.util.UUID.randomUUID()).also { it.mkdir() }
    private fun image(file: File, width: Int, height: Int, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG) {
        val b = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        try { Canvas(b).drawColor(Color.RED); file.outputStream().use { assertTrue(b.compress(format,100,it)) } }
        finally { b.recycle() }
    }
    @Test fun landscapePortraitAndTransparentPngKeepContentAndOriginalBytes() = runBlocking {
        val root = temporary()
        try {
            for ((w,h) in listOf(1200 to 300,300 to 1200,400 to 400)) {
                val source = File(root,"$w-$h.png"); image(source,w,h)
                val before = source.readBytes()
                val out = File(root,"$w-$h.webp")
                StaticExportConverter().convert(source,out)
                assertArrayEquals(before,source.readBytes())
                assertEquals(Compatibility.VALID,ExportProfile.assess(StaticExportConverter().facts(out)).compatibility)
                val bitmap = BitmapFactory.decodeFile(out.absolutePath)
                try {
                    assertEquals(0,Color.alpha(bitmap.getPixel(0,0)))
                    assertTrue(Color.red(bitmap.getPixel(256,256)) > 200)
                    // Aspect ratio is visible in transparent padding, not a crop/stretch.
                    if (w > h) assertEquals(0,Color.alpha(bitmap.getPixel(256,100)))
                    if (h > w) assertEquals(0,Color.alpha(bitmap.getPixel(100,256)))
                } finally { bitmap.recycle() }
            }
            val transparent = File(root,"alpha.png")
            val b = Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
            Canvas(b).drawCircle(64f,64f,40f,Paint().apply { color=Color.BLUE })
            transparent.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }; b.recycle()
            val out = File(root,"alpha.webp"); StaticExportConverter().convert(transparent,out)
            assertTrue(StaticExportConverter().facts(out).transparent)
        } finally { root.deleteRecursively() }
    }
    @Test fun jpegExifOrientationIsAppliedBeforeCanvasFit() = runBlocking {
        val root=temporary()
        try {
            val source=File(root,"oriented.jpg"); image(source,800,200,Bitmap.CompressFormat.JPEG)
            ExifInterface(source.absolutePath).apply { setAttribute(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_ROTATE_90.toString()); saveAttributes() }
            val before=source.readBytes()
            val out=File(root,"out.webp"); StaticExportConverter().convert(source,out)
            val b=BitmapFactory.decodeFile(out.absolutePath)
            try {
                assertEquals(0,Color.alpha(b.getPixel(100,256)))
                assertTrue(Color.alpha(b.getPixel(256,100)) > 200)
            } finally { b.recycle() }
            assertArrayEquals(before,source.readBytes())
        } finally { root.deleteRecursively() }
    }
    @Test fun compatibleWebpIsCopiedWithoutRecompressionAndIconIsPng() = runBlocking {
        val root=temporary()
        try {
            val source=File(root,"input.png"); image(source,400,200)
            val valid=File(root,"valid.webp"); StaticExportConverter().convert(source,valid)
            val copy=File(root,"copy.webp")
            assertEquals(-1,StaticExportConverter().convert(valid,copy))
            assertArrayEquals(valid.readBytes(),copy.readBytes())
            val icon=File(root,"icon.png"); StaticExportConverter().convert(copy,icon,true)
            assertEquals(Compatibility.VALID,ExportProfile.assess(StaticExportConverter().facts(icon,true),true).compatibility)
        } finally { root.deleteRecursively() }
    }
    @Test fun corruptionAndEncoderFailureAreExplicit() = runBlocking {
        val root=temporary()
        try {
            val corrupt=File(root,"false.webp").apply { writeBytes(byteArrayOf(1,2,3)) }
            assertEquals(Compatibility.MISSING_OR_CORRUPT,ExportProfile.assess(StaticExportConverter().facts(corrupt)).compatibility)
            val source=File(root,"source.png"); image(source,100,50)
            try { StaticExportConverter { _,_,_,_ -> false }.convert(source,File(root,"out.webp")); fail("Expected encoder failure") }
            catch (e: ExportFailure) { assertEquals(ExportIssue.COMPRESSION,e.issue) }
        } finally { root.deleteRecursively() }
    }
    @Test fun compressionSearchIsBoundedAndNeverDropsContentSilently() = runBlocking {
        val root=temporary()
        try {
            val source=File(root,"source.png"); image(source,100,50)
            val before=source.readBytes(); var attempts=0
            try {
                StaticExportConverter { _,_,_,out ->
                    attempts++; out.write(ByteArray(102401)); true
                }.convert(source,File(root,"out.webp"))
                fail("Expected compression limit")
            } catch (e: ExportFailure) { assertEquals(ExportIssue.COMPRESSION,e.issue) }
            assertTrue(attempts in 7..8); assertArrayEquals(before,source.readBytes())
        } finally { root.deleteRecursively() }
    }
    /** Run on API 29 and API 30+ in Phase 6; native codecs are not simulated on the JVM. */
    @Suppress("DEPRECATION")
    @Test fun compressionFormatsAndQualityOrderRespectPlatformApi() = runBlocking {
        val root = temporary()
        try {
            val source = File(root, "source.png"); image(source, 100, 50)
            val before = source.readBytes()
            val formats = mutableListOf<Bitmap.CompressFormat>()
            val qualities = mutableListOf<Int>()
            try {
                StaticExportConverter { _, format, quality, out ->
                    formats += format; qualities += quality
                    out.write(ByteArray(102401)); true
                }.convert(source, File(root, "out.webp"))
                fail("Expected size limit")
            } catch (e: ExportFailure) { assertEquals(ExportIssue.COMPRESSION, e.issue) }
            val lossyQualities = listOf(100, 95, 90, 85, 80, 75, 70)
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                assertEquals(listOf(100) + lossyQualities, qualities)
                assertEquals(Bitmap.CompressFormat.WEBP_LOSSLESS, formats.first())
                assertTrue(formats.drop(1).all { it == Bitmap.CompressFormat.WEBP_LOSSY })
            } else {
                assertEquals(lossyQualities, qualities)
                assertTrue(formats.all { it == Bitmap.CompressFormat.WEBP })
            }
            var iconFormat: Bitmap.CompressFormat? = null
            StaticExportConverter { bitmap, format, quality, out ->
                iconFormat = format; bitmap.compress(format, quality, out)
            }.convert(source, File(root, "icon.png"), true)
            assertEquals(Bitmap.CompressFormat.PNG, iconFormat)
            assertArrayEquals(before, source.readBytes())
        } finally { root.deleteRecursively() }
    }
    @Test fun cancellationDuringEncoderNeverReportsPrepared() = runBlocking {
        val root=temporary()
        try {
            val source=File(root,"source.png"); image(source,100,50)
            var completed=false
            val job=launch(start=CoroutineStart.LAZY) {
                val owner=currentCoroutineContext().job
                StaticExportConverter { b,f,q,out -> owner.cancel(); b.compress(f,q,out) }.convert(source,File(root,"out.webp"))
                completed=true
            }
            job.start(); job.join()
            assertTrue(job.isCancelled); assertFalse(completed); assertTrue(source.isFile)
        } finally { root.deleteRecursively() }
    }
}
