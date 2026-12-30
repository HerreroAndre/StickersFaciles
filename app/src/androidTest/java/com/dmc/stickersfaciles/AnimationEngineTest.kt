package com.dmc.stickersfaciles

import android.graphics.*
import android.media.*
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import com.dmc.stickersfaciles.feature.editor.animation.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*

/** Prepared and compiled in 5A; NEVER executed by the agent. Exercises actual Android codecs/bitmaps. */
class AnimationEngineTest {
    private lateinit var root: File
    @Before fun setup() {
        root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "animation-test-" + UUID.randomUUID()).apply { mkdirs() }
    }
    @After fun cleanup() { root.deleteRecursively() }
    private fun fixture(type: String): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = context.assets.open("animation_poc/sample.$type.b64").use { Base64.decode(it.readBytes(), Base64.DEFAULT) }
        return File(root, "source.$type").apply { writeBytes(bytes) }
    }
    @Test fun truncatedInputAndUnavailableWorkspaceHaveSpecificErrors() = runBlocking {
        val truncated=File(root,"truncated").apply { writeBytes(byteArrayOf(1,2)) }
        try { AnimationEngine().inspect(truncated);fail("Truncated input accepted") }
        catch (e: AnimationFailure) { assertEquals(AnimationIssue.CORRUPT,e.issue) }
        try { AnimationWorkspace(truncated);fail("A file cannot contain a workspace") }
        catch (e: AnimationFailure) { assertEquals(AnimationIssue.INACCESSIBLE,e.issue) }
    }
    @Test fun gifDecodedFramesRetainTimingAndTransparency() = runBlocking {
        val source = fixture("gif"); val info = AnimationEngine().inspect(source)
        assertEquals(listOf(40_000L,120_000L,240_000L), info.frames.map { it.durationUs })
        openFrameReader(source,info).use { reader ->
            for (frame in info.frames) {
                val bitmap = reader.frame(frame.index,frame.timestampUs)
                try { assertEquals(64,bitmap.width); assertEquals(0,Color.alpha(bitmap.getPixel(0,0))) }
                finally { bitmap.recycle() }
            }
        }
    }
    @Test fun webpDecodedFramesRetainSoftAlphaAndComposition() = runBlocking {
        val source = fixture("webp"); val info = AnimationEngine().inspect(source)
        openFrameReader(source,info).use { reader ->
            val first = reader.frame(0,0)
            try { assertEquals(128,Color.alpha(first.getPixel(16,14))); assertEquals(0,Color.alpha(first.getPixel(0,0))) }
            finally { first.recycle() }
            val last = reader.frame(2,160_000)
            try { assertEquals(0,Color.alpha(last.getPixel(10,20))); assertTrue(Color.blue(last.getPixel(40,21)) > 200) }
            finally { last.recycle() }
        }
    }
    @Test fun realGifToAnimatedWebpPreservesOriginalAndDuration() = runBlocking {
        val engine = AnimationEngine(); val source = fixture("gif"); val before = source.readBytes()
        val info = engine.inspect(source)
        val result = engine.process(source,info,AnimationSelection(20_000,280_000),AnimationTarget.LOCAL,directory=root)
        assertEquals(260,result.info.durationMs()); assertTrue(result.info.frames.size>=2)
        assertArrayEquals(before,source.readBytes())
        assertTrue(result.file.length()>0); assertTrue(root.listFiles().orEmpty().none { it.extension=="part" })
    }
    @Test fun whatsappConversionUsesSeparateProfileAndKeepsDuration() = runBlocking {
        val engine = AnimationEngine(); val source = fixture("webp"); val info = engine.inspect(source)
        val progress=mutableListOf<AnimationProgress>()
        val result = engine.process(source,info,AnimationSelection(0,info.durationUs),AnimationTarget.WHATSAPP,directory=root,progress=progress::add)
        assertTrue(progress.any { it.stage==com.dmc.stickersfaciles.core.media.MediaStage.VALIDATING && it.total==0 })
        assertTrue(progress.any { it.stage==com.dmc.stickersfaciles.core.media.MediaStage.SAVING && it.total==0 })
        assertTrue(AnimatedWhatsAppProfile.validate(result.info,result.file.length()).isEmpty())
        assertEquals(512,result.info.width); assertEquals(400,result.info.durationMs())
    }
    @Test fun cropRotationFlipResizeRetainTransparentPadding() {
        val source=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888)
        Canvas(source).drawRect(20f,10f,60f,30f,Paint().apply { color=Color.RED })
        val result=AnimationFrameTransform.render(source,FrameTransform(angle=90f,flipX=true,maxSide=512,square=true))
        try { assertEquals(512,result.width); assertEquals(0,Color.alpha(result.getPixel(0,0))); assertEquals(Color.RED,result.getPixel(256,256)) }
        finally { source.recycle(); result.recycle() }
    }
    @Test fun opaqueSquareReceivesTransparentBorderWithoutCropping() {
        val source=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        val result=AnimationFrameTransform.render(source,FrameTransform(maxSide=512,square=true))
        try {
            assertEquals(0,Color.alpha(result.getPixel(0,0)))
            assertEquals(Color.RED,result.getPixel(256,256))
            assertEquals(Color.RED,result.getPixel(8,256))
            assertEquals(Color.RED,result.getPixel(503,256))
        } finally { source.recycle();result.recycle() }
    }
    @Test fun cancelledEncodingDoesNotPublishOrModifyOriginal() = runBlocking {
        val engine=AnimationEngine(); val source=fixture("webp"); val before=source.readBytes(); val info=engine.inspect(source)
        try {
            engine.process(source,info,AnimationSelection(0,info.durationUs),AnimationTarget.LOCAL,directory=root) { throw CancellationException() }
            fail()
        } catch (_: CancellationException) { }
        assertArrayEquals(before,source.readBytes())
        assertEquals(listOf(source.name),root.listFiles().orEmpty().map { it.name })
    }
    @Test fun gifReaderRejectsOutOfRangeInsteadOfWrappingFrames() = runBlocking {
        val source=fixture("gif");val info=AnimationEngine().inspect(source)
        openFrameReader(source,info).use { reader ->
            try { reader.frame(info.frames.size,0);fail("Out-of-range frame accepted") }
            catch (_: IllegalArgumentException) { }
            reader.frame(0,0).recycle()
        }
    }
    @Test fun realMp4MetadataAndOrientedFrameAreReadable() = runBlocking {
        val source=makeVideo(); val engine=AnimationEngine(); val info=engine.inspect(source)
        assertEquals(AnimationKind.MP4,info.kind); assertFalse(info.audio); assertEquals(90,info.orientation)
        assertTrue(info.frames.size>=2); assertTrue(info.durationUs>0)
        openFrameReader(source,info,128).use { reader ->
            val bitmap=reader.frame(0,0)
            try { assertTrue(bitmap.height>bitmap.width) } finally { bitmap.recycle() }
        }
        val end=minOf(info.durationUs,1_000_000L)
        val result=engine.process(source,info,AnimationSelection(0,end),AnimationTarget.LOCAL,directory=root)
        assertTrue(result.info.frames.size>=2)
    }
    private fun makeVideo(): File {
        val format=MediaFormat.createVideoFormat("video/avc",128,96).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_FRAME_RATE,10);setInteger(MediaFormat.KEY_BIT_RATE,120_000);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
        }
        val encoderName=MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
        Assume.assumeNotNull(encoderName)
        val codec=MediaCodec.createByCodecName(requireNotNull(encoderName))
        val file=File(root,"synthetic.mp4")
        val muxer=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started=false
        try {
            muxer.setOrientationHint(90);codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start()
            val bufferInfo=MediaCodec.BufferInfo();var submitted=0;var eos=false;var track=-1
            val deadline=System.nanoTime()+20_000_000_000L
            while(!eos) {
                check(System.nanoTime()<deadline)
                if(submitted<=20) {
                    val slot=codec.dequeueInputBuffer(1000)
                    if(slot>=0) {
                        val input=requireNotNull(codec.getInputBuffer(slot));input.clear()
                        if(submitted==20) codec.queueInputBuffer(slot,0,0,submitted*100_000L,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        else {
                            repeat(128*96){ input.put((32+submitted*8).toByte()) };repeat(128*96/2){ input.put(128.toByte()) }
                            codec.queueInputBuffer(slot,0,128*96*3/2,submitted*100_000L,0)
                        }
                        submitted++
                    }
                }
                when(val slot=codec.dequeueOutputBuffer(bufferInfo,1000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track=muxer.addTrack(codec.outputFormat);muxer.start();started=true }
                    else -> if(slot>=0) {
                        if(bufferInfo.size>0 && bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                            check(started);val output=requireNotNull(codec.getOutputBuffer(slot))
                            output.position(bufferInfo.offset);output.limit(bufferInfo.offset+bufferInfo.size)
                            muxer.writeSampleData(track,output,bufferInfo)
                        }
                        eos=bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        codec.releaseOutputBuffer(slot,false)
                    }
                }
            }
        } finally {
            try { codec.stop() } finally { codec.release();try { if(started)muxer.stop() } finally { muxer.release() } }
        }
        return file
    }
}
