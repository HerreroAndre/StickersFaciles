package com.dmc.stickersfaciles.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Geometría propia; Icon aplica el color semántico del tema.
object AppIcons {
    val Close = outline("Close") {
        moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f)
    }
    val More = outline("More") {
        moveTo(12f, 5f); lineTo(12f, 5.1f)
        moveTo(12f, 12f); lineTo(12f, 12.1f)
        moveTo(12f, 19f); lineTo(12f, 19.1f)
    }
    val Select = outline("Select") {
        moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(8f, 12f); lineTo(11f, 15f); lineTo(17f, 8f)
    }
    val Library = outline("Library") {
        moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        moveTo(4f, 9f); lineTo(20f, 9f)
        moveTo(9f, 9f); lineTo(9f, 20f)
    }
    val Packs = outline("Packs") {
        moveTo(3f, 8f); lineTo(12f, 3f); lineTo(21f, 8f); lineTo(12f, 13f); close()
        moveTo(3f, 12f); lineTo(12f, 17f); lineTo(21f, 12f)
        moveTo(3f, 16f); lineTo(12f, 21f); lineTo(21f, 16f)
    }
    val Create = outline("Create") {
        moveTo(12f, 4f); lineTo(12f, 20f)
        moveTo(4f, 12f); lineTo(20f, 12f)
    }
    val Chat = outline("Chat") {
        moveTo(5f, 3f); lineTo(19f, 3f); lineTo(21f, 5f); lineTo(21f, 16f)
        lineTo(19f, 18f); lineTo(9f, 18f); lineTo(3f, 22f); lineTo(3f, 5f); close()
        moveTo(7f, 8f); lineTo(17f, 8f)
        moveTo(7f, 12f); lineTo(14f, 12f)
    }
    val Settings = outline("Settings") {
        moveTo(4f, 6f); lineTo(20f, 6f)
        moveTo(4f, 12f); lineTo(20f, 12f)
        moveTo(4f, 18f); lineTo(20f, 18f)
        moveTo(8f, 3f); lineTo(8f, 9f)
        moveTo(16f, 9f); lineTo(16f, 15f)
        moveTo(10f, 15f); lineTo(10f, 21f)
    }
    val Back = outline("Back") {
        moveTo(14f, 5f); lineTo(7f, 12f); lineTo(14f, 19f)
    }
    val Search = outline("Search") {
        moveTo(16f, 10f)
        curveTo(16f, 18f, 4f, 18f, 4f, 10f)
        curveTo(4f, 2f, 16f, 2f, 16f, 10f)
        moveTo(15f, 15f); lineTo(21f, 21f)
    }
    val Favorite = outline("Favorite") {
        moveTo(12f, 21f)
        curveTo(6f, 16f, 2f, 12f, 3f, 7f)
        curveTo(4f, 2f, 9f, 2f, 12f, 7f)
        curveTo(15f, 2f, 20f, 2f, 21f, 7f)
        curveTo(22f, 12f, 18f, 16f, 12f, 21f)
        close()
    }
    val Image = outline("Image") {
        moveTo(3f, 3f); lineTo(21f, 3f); lineTo(21f, 21f); lineTo(3f, 21f); close()
        moveTo(3f, 17f); lineTo(9f, 11f); lineTo(14f, 16f); lineTo(17f, 13f); lineTo(21f, 17f)
        moveTo(16f, 7f); lineTo(17f, 7f)
    }
    val Motion = outline("Motion") {
        moveTo(9f, 4f); lineTo(21f, 12f); lineTo(9f, 20f); close()
        moveTo(3f, 7f); lineTo(3f, 17f)
        moveTo(6f, 5f); lineTo(6f, 19f)
    }
    val Sound = outline("Sound") {
        moveTo(3f, 9f); lineTo(7f, 9f); lineTo(12f, 4f); lineTo(12f, 20f)
        lineTo(7f, 15f); lineTo(3f, 15f); close()
        moveTo(16f, 8f); curveTo(19f, 10f, 19f, 14f, 16f, 16f)
        moveTo(19f, 4f); curveTo(24f, 8f, 24f, 16f, 19f, 20f)
    }

    private fun outline(name: String, draw: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = PathFillType.NonZero,
                pathBuilder = draw,
            )
        }.build()
}
