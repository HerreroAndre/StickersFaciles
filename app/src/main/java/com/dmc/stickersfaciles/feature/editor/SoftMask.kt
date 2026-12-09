package com.dmc.stickersfaciles.feature.editor

import java.io.*
import java.security.MessageDigest

data class EditMaskRef(val hash: String, val width: Int, val height: Int) {
    fun validate() { require(hash.matches(Regex("[a-f0-9]{64}"))); require(width in 1..1024 && height in 1..1024) }
}
class SoftMask(val width: Int, val height: Int, pixels: ByteArray) {
    private val alpha = pixels.copyOf()
    init { require(width in 1..1024 && height in 1..1024 && alpha.size == width * height) }
    fun pixels() = alpha.copyOf()
    fun combinedAlpha(original: Int, index: Int) = original * (alpha[index].toInt() and 255) / 255
    fun encode(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { it.writeInt(0x53464d4b); it.writeInt(1); it.writeInt(width); it.writeInt(height); it.write(alpha) }
    }.toByteArray()
    companion object {
        fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        fun decode(bytes: ByteArray): SoftMask {
            require(bytes.size in 17..1_048_592)
            return DataInputStream(ByteArrayInputStream(bytes)).use {
                require(it.readInt() == 0x53464d4b && it.readInt() == 1)
                val w = it.readInt(); val h = it.readInt()
                require(w in 1..1024 && h in 1..1024 && it.available() == w * h)
                SoftMask(w, h, ByteArray(w * h).also(it::readFully))
            }
        }
    }
}
