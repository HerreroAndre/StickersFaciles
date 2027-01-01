package com.dmc.stickersfaciles.feature.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Geometría propia de interfaz; nunca interviene en el contenido editable. */
internal object EditorStudioIcons {
    val Pause = outline("Pause") { moveTo(8f, 5f); lineTo(8f, 19f); moveTo(16f, 5f); lineTo(16f, 19f) }
    val Undo = outline("Undo") { moveTo(8f, 4f); lineTo(3f, 9f); lineTo(8f, 14f); moveTo(3f, 9f); lineTo(14f, 9f); curveTo(22f, 9f, 22f, 20f, 13f, 20f) }
    val Redo = outline("Redo") { moveTo(16f, 4f); lineTo(21f, 9f); lineTo(16f, 14f); moveTo(21f, 9f); lineTo(10f, 9f); curveTo(2f, 9f, 2f, 20f, 11f, 20f) }
    val Text = outline("Text") { moveTo(4f, 5f); lineTo(20f, 5f); moveTo(12f, 5f); lineTo(12f, 20f); moveTo(8f, 20f); lineTo(16f, 20f) }
    val Emoji = outline("Emoji") { moveTo(21f, 12f); curveTo(21f, 24f, 3f, 24f, 3f, 12f); curveTo(3f, 0f, 21f, 0f, 21f, 12f); moveTo(8f, 9f); lineTo(8f, 9.1f); moveTo(16f, 9f); lineTo(16f, 9.1f); moveTo(7f, 14f); curveTo(10f, 18f, 14f, 18f, 17f, 14f) }
    private fun outline(name: String, draw: PathBuilder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw)
        }.build()
}
