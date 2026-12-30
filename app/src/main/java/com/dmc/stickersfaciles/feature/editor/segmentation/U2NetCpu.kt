package com.dmc.stickersfaciles.feature.editor.segmentation

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.*
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.google.ai.edge.litert.TensorType
import com.dmc.stickersfaciles.feature.editor.*
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.*

/** One confined CPU session per explicit operation; all frames reuse its model and buffers. */
class U2NetCpu(context:Context) {
    private val app=context.applicationContext
    data class Result(val mask:SoftMask,val diagnostics:String)
    val available get()=android.os.Process.is64Bit() &&
        android.os.Build.SUPPORTED_ABIS.any { it=="arm64-v8a" || it=="x86_64" }
    private fun log(message:String) {
        if(app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0) Log.i(TAG,message)
    }
    suspend fun segment(file:File):Result=withSession { session ->
        val bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder,_,_ ->
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE;decoder.setTargetSize(320,320)
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));decoder.setOnPartialImageListener { false }
        }
        try { Result(session.infer(bitmap),"CPU; "+session.frames+" inference(s)") } finally { bitmap.recycle() }
    }
    suspend fun <T> withSession(block:suspend (Session)->T):T=withContext(worker) {
        if(!available) throw BackgroundFailure(BackgroundIssue.UNAVAILABLE)
        var stage="asset"
        try {
            ensureActive()
            val bytes=app.assets.open("segmentation/u2netp.tflite").use { input ->
                val bytes=ByteArray(SIZE);java.io.DataInputStream(input).readFully(bytes)
                require(input.read()==-1);bytes
            }
            if(SoftMask.hash(bytes)!=HASH) throw BackgroundFailure(BackgroundIssue.MODEL)
            stage="load"
            val options=CompiledModel.Options.CPU.apply { cpuOptions=CompiledModel.CpuOptions(numThreads=2) }
            val model=CompiledModel.create(app.assets,"segmentation/u2netp.tflite",options)
            val inputs=linkedMapOf<String,TensorBuffer>();val outputs=linkedMapOf<String,TensorBuffer>()
            try {
                val type=model.getInputTensorType("input.1","serving_default")
                require(type.elementType==TensorType.ElementType.FLOAT && type.layout?.dimensions==listOf(1,320,320,3))
                val out=model.getOutputTensorType("1959","serving_default")
                require(out.elementType==TensorType.ElementType.FLOAT && out.layout?.dimensions==listOf(1,320,320,1))
                inputs["input.1"]=model.createInputBuffer("input.1","serving_default")
                for(name in 1959..1965) outputs[name.toString()]=model.createOutputBuffer(name.toString(),"serving_default")
                stage="warmup"
                inputs.getValue("input.1").writeFloat(U2NetMath.input(IntArray(320*320) { -1 }))
                model.run(inputs,outputs,"serving_default");outputs.getValue("1959").readFloat()
                ensureActive()
                stage="inference"
                val session=Session(model,inputs,outputs) { log(it) }
                block(session)
            } finally {
                try { outputs.values.forEach { it.close() } }
                finally { try { inputs.values.forEach { it.close() } } finally { model.close() } }
            }
        } catch(e:CancellationException) { log("cancelled stage=$stage");throw e }
          catch(e:BackgroundFailure) { throw e }
          catch(e:OutOfMemoryError) { log("failed stage=$stage type=OutOfMemoryError");throw BackgroundFailure(BackgroundIssue.RESOURCES,e) }
          catch(e:LinkageError) { log("failed stage=$stage type="+e.javaClass.simpleName);throw BackgroundFailure(BackgroundIssue.UNAVAILABLE,e) }
          catch(e:java.io.IOException) { log("failed stage=$stage type="+e.javaClass.simpleName);throw BackgroundFailure(BackgroundIssue.MODEL,e) }
          catch(e:Exception) { log("failed stage=$stage type="+e.javaClass.simpleName);throw BackgroundFailure(BackgroundIssue.INFERENCE,e) }
    }
    class Session internal constructor(private val model:CompiledModel,private val inputs:Map<String,TensorBuffer>,
        private val outputs:Map<String,TensorBuffer>,private val log:(String)->Unit) {
        private val owner=Thread.currentThread()
        private val pixels=IntArray(320*320)
        private val input=FloatArray(320*320*3)
        var frames=0;private set
        suspend fun infer(bitmap:Bitmap):SoftMask {
            check(Thread.currentThread()===owner)
            currentCoroutineContext().ensureActive()
            val scaled=Bitmap.createScaledBitmap(bitmap,320,320,true)
            try { scaled.getPixels(pixels,0,320,0,0,320,320) } finally { if(scaled!==bitmap) scaled.recycle() }
            inputs.getValue("input.1").writeFloat(U2NetMath.input(pixels,input))
            val start=SystemClock.elapsedRealtime()
            model.run(inputs,outputs,"serving_default")
            val values=outputs.getValue("1959").readFloat()
            currentCoroutineContext().ensureActive()
            val mask=U2NetMath.output(values)
            frames++;log("inference CPU threads=2 frame=$frames elapsedMs="+(SystemClock.elapsedRealtime()-start))
            return mask
        }
    }
    companion object {
        const val TAG="StickerSegmentation"
        const val HASH="558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58"
        const val SIZE=4_575_464
        private val worker=Executors.newSingleThreadExecutor { r -> Thread(r,"sticker-segmentation") }.asCoroutineDispatcher()
    }
}
