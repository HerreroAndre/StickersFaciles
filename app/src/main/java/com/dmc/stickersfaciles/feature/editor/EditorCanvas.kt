package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.dmc.stickersfaciles.R
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.*

/** Gestures are committed once on release. Zoom/pan are viewport-only, never persisted as image pixels. */
@Composable
fun EditorCanvas(state: EditorUiState, tool: Int, selected: String?, brush: Float, softness: Float, restore: Boolean,
    crop: EditCrop, reset: Int, onCrop: (EditCrop) -> Unit, onSelect: (String?) -> Unit,
    onRecipe: (EditRecipe) -> Unit, modifier: Modifier = Modifier) {
    val p = state.project ?: return
    val r = p.recipe
    val viewRecipe = if (tool == 0) r.copy(crop = EditCrop()) else r
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    var zoom by remember(p.id) { mutableFloatStateOf(1f) }
    var pan by remember(p.id) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(reset) { zoom = 1f; pan = Offset.Zero }
    var ink by remember { mutableStateOf(listOf<EditPoint>()) }
    var moving by remember { mutableStateOf<EditPoint?>(null) }
    LaunchedEffect(size) { ink = emptyList(); moving = null }
    val aspect = r.width.toFloat() / r.height
    val fitWidth = min(size.width.toFloat(), size.height * aspect) * .88f
    val fitHeight = fitWidth / aspect
    val left = (size.width - fitWidth) / 2; val top = (size.height - fitHeight) / 2
    fun sourceAt(point: Offset): EditPoint {
        val x = (point.x - size.width / 2f - pan.x) / zoom + size.width / 2f
        val y = (point.y - size.height / 2f - pan.y) / zoom + size.height / 2f
        return EditGeometry.map(EditPoint((x - left) / fitWidth, (y - top) / fitHeight), viewRecipe, p.sourceWidth, p.sourceHeight, true, fit = p.animation != null)
    }
    fun display(point: EditPoint): Offset {
        val mapped = EditGeometry.map(point, viewRecipe, p.sourceWidth, p.sourceHeight, fit = p.animation != null)
        return Offset(left + mapped.x * fitWidth, top + mapped.y * fitHeight)
    }
    val latestCrop by rememberUpdatedState(crop)
    val description = stringResource(R.string.edit_preview)
    Canvas(modifier.semantics { contentDescription = description }.onSizeChanged { size = it }.pointerInput(p.id, tool, selected, r, brush, softness, restore, state.busy, state.rendering, size) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var start = sourceAt(down.position)
            var end = start
            var multi = false
            val canEdit = !state.busy && !state.rendering && (tool != 3 || p.animation == null)
            val currentLayer = r.layers.firstOrNull { it.id == selected }
            val cropCorner = if (tool == 0) listOf(
                EditPoint(latestCrop.left, latestCrop.top), EditPoint(latestCrop.right, latestCrop.top),
                EditPoint(latestCrop.right, latestCrop.bottom), EditPoint(latestCrop.left, latestCrop.bottom)
            ).indices.minBy { index ->
                val point = listOf(EditPoint(latestCrop.left, latestCrop.top), EditPoint(latestCrop.right, latestCrop.top),
                    EditPoint(latestCrop.right, latestCrop.bottom), EditPoint(latestCrop.left, latestCrop.bottom))[index]
                hypot(point.x - start.x, point.y - start.y)
            } else 0
            if (tool == 3 && canEdit) ink = listOf(EditPoint(start.x.coerceIn(0f, 1f), start.y.coerceIn(0f, 1f)))
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    multi = true; ink = emptyList(); moving = null
                    zoom = (zoom * event.calculateZoom()).coerceIn(1f, 6f)
                    pan += event.calculatePan()
                    event.changes.forEach { it.consume() }
                } else {
                    val change = event.changes.first()
                    end = sourceAt(change.position)
                    if (canEdit && !multi) {
                        if (tool == 3 && change.pressed && ink.size < 4096) {
                            val point = EditPoint(end.x.coerceIn(0f, 1f), end.y.coerceIn(0f, 1f))
                            if (ink.isEmpty() || hypot(point.x - ink.last().x, point.y - ink.last().y) > .001f) ink = ink + point
                        } else if (tool == 0 && change.pressed) {
                            val old = latestCrop
                            val x = end.x.coerceIn(0f, 1f); val y = end.y.coerceIn(0f, 1f)
                            onCrop(when (cropCorner) {
                                0 -> old.copy(left = min(x, old.right - .01f), top = min(y, old.bottom - .01f))
                                1 -> old.copy(right = max(x, old.left + .01f), top = min(y, old.bottom - .01f))
                                2 -> old.copy(right = max(x, old.left + .01f), bottom = max(y, old.top + .01f))
                                else -> old.copy(left = min(x, old.right - .01f), bottom = max(y, old.top + .01f))
                            })
                        } else if (currentLayer != null && change.pressed) {
                            moving = EditPoint((currentLayer.x + end.x - start.x).coerceIn(0f, 1f), (currentLayer.y + end.y - start.y).coerceIn(0f, 1f))
                        }
                    }
                    if (change.positionChanged()) change.consume()
                }
            } while (event.changes.any { it.pressed })
            if (canEdit && !multi) {
                if (tool == 3 && ink.isNotEmpty()) onRecipe(r.copy(strokes = r.strokes + MaskStroke(restore, brush, softness, ink)))
                else if (tool != 0 && moving != null && currentLayer != null) {
                    val position = moving!!
                    onRecipe(r.copy(layers = r.layers.map { if (it.id == currentLayer.id) it.copy(x = position.x, y = position.y) else it }))
                } else if (tool != 0 && tool != 3) {
                    onSelect(r.layers.asReversed().firstOrNull { hypot(it.x - end.x, it.y - end.y) < .25f }?.id)
                }
            }
            ink = emptyList(); moving = null
        }
    }) {
        withTransform({
            translate(size.width / 2f + pan.x, size.height / 2f + pan.y)
            scale(zoom, zoom, pivot = Offset.Zero); translate(-size.width / 2f, -size.height / 2f)
        }) {
            val tile = 14f
            for (y in 0..(fitHeight / tile).toInt()) for (x in 0..(fitWidth / tile).toInt()) {
                drawRect(if ((x + y) % 2 == 0) Color(0xFFD4D4D4) else Color.White,
                    Offset(left + x * tile, top + y * tile),
                    androidx.compose.ui.geometry.Size(min(tile, fitWidth - x * tile), min(tile, fitHeight - y * tile)))
            }
            state.preview?.let { drawImage(it.asImageBitmap(), dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(max(1, fitWidth.roundToInt()), max(1, fitHeight.roundToInt()))) }
            drawRect(Color.Gray, Offset(left, top), androidx.compose.ui.geometry.Size(fitWidth, fitHeight),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
            if (tool == 0) {
                val points = listOf(EditPoint(crop.left, crop.top), EditPoint(crop.right, crop.top),
                    EditPoint(crop.right, crop.bottom), EditPoint(crop.left, crop.bottom))
                points.forEachIndexed { index, point ->
                    drawLine(Color.Cyan, display(point), display(points[(index + 1) % 4]), 2f)
                    drawCircle(Color.Cyan, 7f, display(point))
                }
            }
            r.layers.firstOrNull { it.id == selected }?.let {
                drawCircle(Color.Magenta, 12f, display(moving ?: EditPoint(it.x, it.y)),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
            }
            ink.forEach { point ->
                drawCircle(if (restore) Color(0x6600CC88) else Color(0x66FF4444), max(2f, brush * min(fitWidth, fitHeight)), display(point))
            }
        }
    }
}
