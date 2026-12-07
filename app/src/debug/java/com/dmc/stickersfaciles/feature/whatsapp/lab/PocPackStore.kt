package com.dmc.stickersfaciles.feature.whatsapp.lab

import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.AtomicFile
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.data.inspectMedia
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Solo arte propio generado en debug; jamás recibe rutas ni medios de la biblioteca. */
class PocPackStore(private val context: Context) {
    private val directory get() = File(context.noBackupFilesDir, "whatsapp-poc-package")
    private val pointer get() = AtomicFile(File(directory, "active"))
    companion object { private val lock = Any() }

    fun current(): Int = synchronized(lock) {
        try { pointer.openRead().use { it.read().takeIf { value -> value in 1..2 } ?: 0 } }
        catch (_: java.io.FileNotFoundException) { 0 }
    }
    fun prepareAndPublish(version: Int) = synchronized(lock) {
        require(version in 1..2)
        check(directory.isDirectory || directory.mkdirs())
        // Ambos conjuntos se construyen y validan antes de publicar. No se sobrescriben activos.
        for (v in 1..2) {
            PocContract.names(v).forEachIndexed { index, name -> generate(name, v, index, false) }
            generate(PocContract.icon(v), v, 0, true)
            validateVersion(v)
        }
        val output = pointer.startWrite()
        try {
            output.write(version)
            pointer.finishWrite(output)
        } catch (e: Exception) { pointer.failWrite(output); throw e }
    }
    fun file(name: String): File {
        require(name in PocContract.allFiles)
        return File(directory, name)
    }
    private fun generate(name: String, version: Int, index: Int, tray: Boolean) {
        val target = file(name)
        if (target.isFile) return
        val size = if (tray) 96 else 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / 512f, size / 512f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = intArrayOf(Color.rgb(29, 150, 120), Color.rgb(80, 95, 210), Color.rgb(235, 125, 40))[index] }
        val shape = Path().apply {
            when {
                index == 0 -> addCircle(256f, 240f, 170f, Path.Direction.CW)
                index == 1 -> { moveTo(256f, 60f); lineTo(450f, 410f); lineTo(62f, 410f); close() }
                version == 1 -> addRoundRect(90f, 80f, 422f, 410f, 40f, 40f, Path.Direction.CW)
                else -> { moveTo(256f, 40f); lineTo(450f, 240f); lineTo(256f, 440f); lineTo(62f, 240f); close() }
            }
        }
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 16f; paint.color = Color.WHITE
        canvas.drawPath(shape, paint)
        paint.style = Paint.Style.FILL
        paint.color = intArrayOf(Color.rgb(29, 150, 120), Color.rgb(80, 95, 210), Color.rgb(235, 125, 40))[index]
        canvas.drawPath(shape, paint)
        paint.color = Color.WHITE; paint.textSize = 72f; paint.textAlign = Paint.Align.CENTER
        canvas.drawText(context.getString(R.string.lab_art_text, index + 1), 256f, 282f, paint)
        val temporary = File.createTempFile("fixture-", ".part", directory)
        try {
            FileOutputStream(temporary).use { stream ->
                @Suppress("DEPRECATION")
                val format = if (tray) Bitmap.CompressFormat.PNG else if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                check(bitmap.compress(format, 100, stream))
                stream.fd.sync()
            }
            try { Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE) }
            catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(temporary.toPath(), target.toPath()) }
        } finally { bitmap.recycle(); temporary.delete() }
    }
    fun validateVersion(version: Int) {
        fun image(name: String): TestImage {
            val f = file(name)
            val info = inspectMedia(f)
            val bitmap = BitmapFactory.decodeFile(f.path) ?: error("Fixture decode")
            val transparent = bitmap.hasAlpha() && Color.alpha(bitmap.getPixel(0, 0)) == 0
            bitmap.recycle()
            return TestImage(name, info.mime, info.width, info.height, f.length(), transparent, info.animated)
        }
        PocContract.validate(PocContract.names(version).map(::image), image(PocContract.icon(version)), version)
    }
}
