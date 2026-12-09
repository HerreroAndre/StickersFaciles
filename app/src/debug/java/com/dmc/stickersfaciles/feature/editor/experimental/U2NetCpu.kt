package com.dmc.stickersfaciles.feature.editor.experimental

import android.content.Context
import android.graphics.*
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.google.ai.edge.litert.TensorType
import com.dmc.stickersfaciles.feature.editor.SoftMask
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.*

/** Only one native call at a time, even when its requesting coroutine was cancelled.
 * CPU calls cannot be interrupted safely; cancellation discards their output. */
class U2NetCpu(private val context: Context) {
    data class Result(val mask: SoftMask, val diagnostics: String)
    suspend fun segment(file: File): Result = withContext(worker) {
        val started = SystemClock.elapsedRealtime()
        val heapBefore = usedHeap()
        val nativeBefore = Debug.getNativeHeapAllocatedSize()
        val pssBefore = Debug.getPss()
        var stage = "asset"
        try {
            ensureActive()
            val bytes = context.assets.open("segmentation/u2netp.tflite").use { it.readBytes() }
            require(bytes.size == 4_575_464 && SoftMask.hash(bytes) == HASH)
            stage = "decode"
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize(320, 320)
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                decoder.setOnPartialImageListener { false }
            }
            val input = try {
                val pixels = IntArray(320 * 320)
                bitmap.getPixels(pixels, 0, 320, 0, 0, 320, 320)
                U2NetMath.input(pixels)
            } finally { bitmap.recycle() }
            ensureActive()
            stage = "load"
            val loadStart = SystemClock.elapsedRealtime()
            val options = CompiledModel.Options.CPU.apply {
                cpuOptions = CompiledModel.CpuOptions(numThreads = 2)
            }
            val model = CompiledModel.create(context.assets, "segmentation/u2netp.tflite", options)
            val loadMs = SystemClock.elapsedRealtime() - loadStart
            val inputs = linkedMapOf<String, TensorBuffer>()
            val outputs = linkedMapOf<String, TensorBuffer>()
            try {
                val inputType = model.getInputTensorType("input.1", "serving_default")
                val outputType = model.getOutputTensorType("1959", "serving_default")
                require(inputType.elementType == TensorType.ElementType.FLOAT &&
                    inputType.layout?.dimensions == listOf(1, 320, 320, 3))
                require(outputType.elementType == TensorType.ElementType.FLOAT &&
                    outputType.layout?.dimensions == listOf(1, 320, 320, 1))
                Log.i(TAG, "loaded loadMs=$loadMs input=1x320x320x3 output=1x320x320x1")
                // Bind by signature/name: fused 1959 is NOT the first raw graph output.
                inputs["input.1"] = model.createInputBuffer("input.1", "serving_default")
                for (name in 1959..1965) outputs[name.toString()] = model.createOutputBuffer(name.toString(), "serving_default")
                inputs.getValue("input.1").writeFloat(input)
                ensureActive()
                stage = "warmup"
                val warmStart = SystemClock.elapsedRealtime()
                model.run(inputs, outputs, "serving_default")
                val warmMs = SystemClock.elapsedRealtime() - warmStart
                ensureActive()
                stage = "inference"
                val inferenceStart = SystemClock.elapsedRealtime()
                model.run(inputs, outputs, "serving_default")
                val values = outputs.getValue("1959").readFloat()
                val inferenceMs = SystemClock.elapsedRealtime() - inferenceStart
                ensureActive()
                stage = "postprocess"
                val mask = U2NetMath.output(values)
                val diagnostics = "runtime=LiteRT2.1.0 CPU threads=2 input=1x320x320x3 output=1x320x320x1 " +
                    "loadMs=$loadMs warmupMs=$warmMs inferenceMs=$inferenceMs totalMs=" +
                    (SystemClock.elapsedRealtime() - started) + " heapDeltaBytes=" + (usedHeap() - heapBefore) +
                    " nativeHeapDeltaBytes=" + (Debug.getNativeHeapAllocatedSize() - nativeBefore) +
                    " processPssDeltaKiB=" + (Debug.getPss() - pssBefore)
                Log.i(TAG, diagnostics)
                Result(mask, diagnostics)
            } finally {
                try { outputs.values.forEach { it.close() } } finally {
                    try { inputs.values.forEach { it.close() } } finally { model.close() }
                }
            }
        } catch (e: CancellationException) { Log.i(TAG, "cancelled stage=$stage"); throw e }
        catch (e: Throwable) {
            Log.e(TAG, "failed stage=$stage type=" + e.javaClass.simpleName)
            throw e
        }
    }
    companion object {
        const val TAG = "StickerSegmentation"
        const val HASH = "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58"
        // Process-lifetime dispatcher owns no model, bitmap or image data.
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "sticker-segmentation") }.asCoroutineDispatcher()
        private fun usedHeap() = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
    }
}
