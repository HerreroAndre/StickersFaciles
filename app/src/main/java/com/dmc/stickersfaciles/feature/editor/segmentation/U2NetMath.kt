package com.dmc.stickersfaciles.feature.editor.segmentation

import com.dmc.stickersfaciles.feature.editor.SoftMask

object U2NetMath {
    /** Upstream ToTensorLab(flag=0): per-image maximum, RGB ImageNet normalization.
     * Transparent pixels are composited over white for inference only; original alpha is retained by renderer. */
    fun input(argb: IntArray, rgb: FloatArray = FloatArray(320 * 320 * 3)): FloatArray {
        require(argb.size == 320 * 320 && rgb.size == argb.size * 3)
        var maximum = 0f
        argb.forEachIndexed { i, p ->
            val a = (p ushr 24) / 255f
            for (c in 0..2) {
                val v = ((p ushr (16 - 8 * c)) and 255) * a + 255f * (1 - a)
                rgb[i * 3 + c] = v; maximum = maxOf(maximum, v)
            }
        }
        val mean = floatArrayOf(.485f, .456f, .406f)
        val std = floatArrayOf(.229f, .224f, .225f)
        val divisor = maximum.coerceAtLeast(1f)
        for (i in rgb.indices) rgb[i] = (rgb[i] / divisor - mean[i % 3]) / std[i % 3]
        return rgb
    }
    fun output(values: FloatArray): SoftMask {
        require(values.size == 320 * 320 && values.all { it.isFinite() })
        val min = values.min(); val max = values.max()
        require(min >= -.0001f && max <= 1.0001f) { "Unexpected probability range" }
        require(max - min > 1e-6f) { "Degenerate mask" }
        return SoftMask(320, 320, ByteArray(values.size) {
            (((values[it] - min) / (max - min)).coerceIn(0f, 1f) * 255f + .5f).toInt().toByte()
        })
    }
}
class SegmentationRequestGate {
    private var generation = 0L
    fun begin(): Long = ++generation
    fun cancel() { generation++ }
    fun isCurrent(token: Long) = token == generation
    fun accepts(token: Long, id: String, revision: Long, currentId: String?, currentRevision: Long?) =
        token == generation && id == currentId && revision == currentRevision
}
