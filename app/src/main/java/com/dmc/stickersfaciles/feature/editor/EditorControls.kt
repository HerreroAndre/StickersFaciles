package com.dmc.stickersfaciles.feature.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.AppDimensions
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import java.util.UUID
import kotlin.math.*

@Composable
fun EditorSlider(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onCommit: (Float) -> Unit) {
    var draft by rememberSaveable(value) { mutableFloatStateOf(value) }
    val description = stringResource(label)
    Text(description + " · " + "%.2f".format(draft))
    Slider(draft.coerceIn(range.start, range.endInclusive), { draft = it },
        modifier = Modifier.semantics { contentDescription = description }, valueRange = range,
        onValueChangeFinished = { onCommit(draft) })
}
@Composable
private fun EditorColors(selected: Int, onChoose: (Int) -> Unit) {
    val colors = listOf(-1, 0xFF000000.toInt(), 0xFFEA4335.toInt(), 0xFF4285F4.toInt(), 0xFF34A853.toInt(), 0xFFFFC107.toInt())
    val names = listOf(R.string.edit_white, R.string.edit_black, R.string.edit_red, R.string.edit_blue, R.string.edit_green, R.string.edit_yellow)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        colors.forEachIndexed { index, color ->
            FilterChip(selected == color, { onChoose(color) }, label = { Text(stringResource(names[index])) })
        }
    }
}
fun rotatedSize(p: EditorProject, recipe: EditRecipe): EditRecipe {
    val cw = (recipe.crop.right - recipe.crop.left) * p.sourceWidth
    val ch = (recipe.crop.bottom - recipe.crop.top) * p.sourceHeight
    val rad = Math.toRadians(recipe.angle.toDouble())
    val bw = abs(cos(rad)) * cw + abs(sin(rad)) * ch
    val bh = abs(sin(rad)) * cw + abs(cos(rad)) * ch
    val edge = max(recipe.width, recipe.height).toDouble()
    val (w, h) = EditGeometry.dimensions(max(16, (bw / max(bw, bh) * edge).roundToInt()),
        max(16, (bh / max(bw, bh) * edge).roundToInt()))
    return recipe.copy(width = w, height = h)
}
@Composable
fun EditorControls(p: EditorProject, tool: Int, selected: String?, crop: EditCrop, onCrop: (EditCrop) -> Unit,
    onRatio: (Float?) -> Unit, onCropDone: (Boolean) -> Unit, brush: Float, softness: Float, restore: Boolean,
    onBrush: (Float) -> Unit, onSoftness: (Float) -> Unit, onRestore: (Boolean) -> Unit,
    onSelect: (String?) -> Unit, onChange: (EditRecipe) -> Unit, cropActions: Boolean = true) {
    val r = p.recipe
    var resetMask by remember { mutableStateOf(false) }
    if (resetMask) AlertDialog(onDismissRequest = { resetMask = false },
        title = { Text(stringResource(R.string.edit_reset)) },
        text = { Text(stringResource(R.string.edit_mask_reset_confirm)) },
        confirmButton = { TextButton(onClick = { onChange(r.copy(mask = null, temporalMask = null, strokes = emptyList())); resetMask = false }) { Text(stringResource(R.string.edit_apply)) } },
        dismissButton = { TextButton(onClick = { resetMask = false }) { Text(stringResource(R.string.cancel)) } })
    val layer = r.layers.firstOrNull { it.id == selected }
    fun update(l: EditLayer) = onChange(r.copy(layers = r.layers.map { if (it.id == l.id) l else it }))
    Column(Modifier.fillMaxWidth().padding(AppSpacing.compact), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
        when (tool) {
            0 -> {
                Text(stringResource(R.string.edit_crop_hint))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { onRatio(null); onCrop(EditCrop()) }) { Text(stringResource(R.string.edit_reset)) }
                    TextButton(onClick = { onRatio(null) }) { Text(stringResource(R.string.edit_free)) }
                    TextButton(onClick = { onRatio(1f) }) { Text(stringResource(R.string.edit_square)) }
                    TextButton(onClick = { onRatio(p.sourceWidth.toFloat() / p.sourceHeight) }) { Text(stringResource(R.string.edit_original_ratio)) }
                }
                Text(stringResource(R.string.studio_precision), style = MaterialTheme.typography.titleSmall)
                EditorSlider(R.string.edit_crop_left, crop.left, 0f..(crop.right - .01f)) { onCrop(crop.copy(left = it)) }
                EditorSlider(R.string.edit_crop_top, crop.top, 0f..(crop.bottom - .01f)) { onCrop(crop.copy(top = it)) }
                EditorSlider(R.string.edit_crop_right, crop.right, (crop.left + .01f)..1f) { onCrop(crop.copy(right = it)) }
                EditorSlider(R.string.edit_crop_bottom, crop.bottom, (crop.top + .01f)..1f) { onCrop(crop.copy(bottom = it)) }
                if (cropActions) Row {
                    Button(onClick = { onCropDone(true) }) { Text(stringResource(R.string.edit_apply)) }
                    TextButton(onClick = { onCropDone(false) }) { Text(stringResource(R.string.cancel)) }
                }
            }
            1 -> {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { onChange(rotatedSize(p, r.copy(angle = if (r.angle <= -270) 0f else r.angle - 90))) }) { Text(stringResource(R.string.edit_left90)) }
                    TextButton(onClick = { onChange(rotatedSize(p, r.copy(angle = if (r.angle >= 270) 0f else r.angle + 90))) }) { Text(stringResource(R.string.edit_right90)) }
                    TextButton(onClick = { onChange(r.copy(flipX = !r.flipX)) }) { Text(stringResource(R.string.edit_flip_x)) }
                    TextButton(onClick = { onChange(r.copy(flipY = !r.flipY)) }) { Text(stringResource(R.string.edit_flip_y)) }
                }
                EditorSlider(R.string.edit_angle, r.angle, -180f..180f) { onChange(rotatedSize(p, r.copy(angle = it))) }
                TextButton(onClick = {
                    val (originalW, originalH) = EditGeometry.dimensions(p.sourceWidth, p.sourceHeight)
                    val factor = if(p.animation==null) 1.0 else minOf(1.0,com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.LOCAL_MAX_SIDE.toDouble()/maxOf(originalW,originalH))
                    val w=maxOf(16,(originalW*factor).toInt());val h=maxOf(16,(originalH*factor).toInt())
                    onChange(r.copy(crop = EditCrop(), angle = 0f, flipX = false, flipY = false, width = w, height = h))
                }) { Text(stringResource(R.string.edit_reset_transform)) }
            }
            2 -> {
                var width by rememberSaveable(p.id, r.width) { mutableStateOf(r.width.toString()) }
                var height by rememberSaveable(p.id, r.height) { mutableStateOf(r.height.toString()) }
                var keep by rememberSaveable(p.id) { mutableStateOf(true) }
                OutlinedTextField(width, { value ->
                    width = value.filter(Char::isDigit).take(5)
                    if (keep) height = width.toIntOrNull()?.let { max(1, (it * r.height.toDouble() / r.width).roundToInt()).toString() }.orEmpty()
                }, label = { Text(stringResource(R.string.edit_width)) }, singleLine = true)
                OutlinedTextField(height, { value ->
                    height = value.filter(Char::isDigit).take(5)
                    if (keep) width = height.toIntOrNull()?.let { max(1, (it * r.width.toDouble() / r.height).roundToInt()).toString() }.orEmpty()
                }, label = { Text(stringResource(R.string.edit_height)) }, singleLine = true)
                Row(Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
                    .toggleable(keep, role = Role.Checkbox, onValueChange = { keep = it })) {
                    Checkbox(keep, null)
                    Text(stringResource(R.string.edit_keep_ratio), Modifier.weight(1f).padding(AppSpacing.small))
                }
                val maximum=if(p.animation==null) 4096 else com.dmc.stickersfaciles.feature.editor.animation.AnimationCapabilities.LOCAL_MAX_SIDE
                Text(if(p.animation==null) stringResource(R.string.edit_resolution_limit) else stringResource(R.string.anim_dimensions,maximum))
                val w = width.toIntOrNull() ?: 0; val h = height.toIntOrNull() ?: 0
                Button(enabled = w in 16..maximum && h in 16..maximum && w.toLong() * h <= EditRecipe.MAX_PIXELS,
                    onClick = { onChange(r.copy(width = w, height = h)) }) { Text(stringResource(R.string.edit_apply)) }
            }
            3 -> {
                if (p.animation == null) {
                    Text(stringResource(R.string.edit_mask_hint))
                    Row {
                        FilterChip(!restore, { onRestore(false) }, label = { Text(stringResource(R.string.edit_erase)) })
                        FilterChip(restore, { onRestore(true) }, label = { Text(stringResource(R.string.edit_restore)) })
                    }
                    EditorSlider(R.string.edit_brush, brush, .005f..0.2f, onBrush)
                    EditorSlider(R.string.edit_softness, softness, 0f..1f, onSoftness)
                } else Text(stringResource(R.string.background_manual_animation))
                TextButton(onClick = { resetMask = true }) { Text(stringResource(R.string.edit_keep_background)) }

            }
            4, 5 -> {
                Button(enabled = r.layers.size < 32, onClick = {
                    val l = EditLayer(UUID.randomUUID().toString(), if (tool == 5) LayerKind.EMOJI else LayerKind.TEXT,
                        if (tool == 5) "😀" else "", outline = if (tool == 5) 0f else .008f)
                    onChange(r.copy(layers = r.layers + l)); onSelect(l.id)
                }) { Text(stringResource(if (tool == 5) R.string.edit_add_emoji else R.string.edit_add_text)) }
                if (tool == 5) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("😀", "🥰", "👍🏽", "❤️", "👩‍👩‍👧‍👦", "🐶", "✨").forEach { emoji ->
                        TextButton(enabled = r.layers.size < 32, onClick = {
                            val l = EditLayer(UUID.randomUUID().toString(), LayerKind.EMOJI, emoji, size = .2f, outline = 0f)
                            onChange(r.copy(layers = r.layers + l)); onSelect(l.id)
                        }) { Text(emoji) }
                    }
                }
                if (layer != null) LayerControls(layer, ::update) else Text(stringResource(R.string.edit_select_layer))
                if (tool == 5) Text(stringResource(R.string.edit_emoji_notice))
            }
            6 -> {
                Row(Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
                    .toggleable(r.border > 0f, role = Role.Switch, onValueChange = { onChange(r.copy(border = if (it) .025f else 0f)) })) {
                    Switch(r.border > 0f, null)
                    Text(stringResource(R.string.edit_border_enable), Modifier.weight(1f).padding(AppSpacing.small))
                }
                EditorSlider(R.string.edit_border_width, r.border, 0f..0.08f) { onChange(r.copy(border = it)) }
                EditorColors(r.borderColor) { onChange(r.copy(borderColor = it)) }
                Text(stringResource(R.string.edit_border_hint))
                TextButton(onClick = { onChange(r.copy(border = 0f, borderColor = -1)) }) { Text(stringResource(R.string.edit_reset)) }
            }
            7 -> {
                if (r.layers.isEmpty()) Text(stringResource(R.string.studio_layers_empty))
                r.layers.forEach { l ->
                key(l.id) {
                val description = stringResource(R.string.studio_layer_actions, l.text.take(24).ifBlank { stringResource(R.string.edit_text) })
                Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = description }) {
                    FilterChip(selected == l.id, { onSelect(l.id) }, label = { Text(l.text.take(24).ifBlank { stringResource(R.string.edit_text) }) })
                    TextButton(enabled = r.layers.indexOf(l) < r.layers.lastIndex, onClick = {
                        val list = r.layers.toMutableList(); val i = list.indexOf(l)
                        if (i < list.lastIndex) { list.removeAt(i); list.add(i + 1, l); onChange(r.copy(layers = list)) }
                    }) { Text(stringResource(R.string.edit_forward)) }
                    TextButton(enabled = r.layers.indexOf(l) > 0, onClick = {
                        val list = r.layers.toMutableList(); val i = list.indexOf(l)
                        if (i > 0) { list.removeAt(i); list.add(i - 1, l); onChange(r.copy(layers = list)) }
                    }) { Text(stringResource(R.string.edit_backward)) }
                }
                }
                }
            }
        }
        if (layer != null && tool in listOf(4, 5, 7)) {
            EditorSlider(R.string.edit_x, layer.x, 0f..1f) { update(layer.copy(x = it)) }
            EditorSlider(R.string.edit_y, layer.y, 0f..1f) { update(layer.copy(y = it)) }
            Row {
                TextButton(enabled = r.layers.size < 32, onClick = {
                    val copy = layer.copy(id = UUID.randomUUID().toString(), x = (layer.x + .04f).coerceAtMost(1f))
                    onChange(r.copy(layers = r.layers + copy)); onSelect(copy.id)
                }) { Text(stringResource(R.string.edit_duplicate)) }
                TextButton(onClick = { onChange(r.copy(layers = r.layers.filter { it.id != layer.id })); onSelect(null) }) { Text(stringResource(R.string.delete)) }
            }
        }
    }
}
@Composable
private fun LayerControls(l: EditLayer, onChange: (EditLayer) -> Unit) {
    var text by rememberSaveable(l.id, l.text) { mutableStateOf(l.text) }
    OutlinedTextField(text, { text = it.take(512) }, label = { Text(stringResource(R.string.edit_content)) })
    TextButton(onClick = { onChange(l.copy(text = text)) }) { Text(stringResource(R.string.edit_apply)) }
    var transform by rememberSaveable(l.id) { mutableStateOf(false) }
    var style by rememberSaveable(l.id) { mutableStateOf(false) }
    TextButton(onClick = { transform = !transform }) { Text(stringResource(R.string.studio_layer_transform)) }
    Column(Modifier.heightIn(max = if (transform) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
        .clipToBounds().then(if (!transform) Modifier.clearAndSetSemantics {} else Modifier)) {
        EditorSlider(R.string.edit_layer_size, l.size, .02f..1f) { onChange(l.copy(size = it)) }
        EditorSlider(R.string.edit_angle, l.angle, -180f..180f) { onChange(l.copy(angle = it)) }
    }
    if (l.kind == LayerKind.TEXT) {
        TextButton(onClick = { style = !style }) { Text(stringResource(R.string.studio_layer_style)) }
        Column(Modifier.heightIn(max = if (style) androidx.compose.ui.unit.Dp.Infinity else 0.dp)
            .clipToBounds().then(if (!style) Modifier.clearAndSetSemantics {} else Modifier)) {
        EditorColors(l.color) { onChange(l.copy(color = it)) }
        Row(Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
            .toggleable(l.bold, role = Role.Checkbox, onValueChange = { onChange(l.copy(bold = it)) })) {
            Checkbox(l.bold, null)
            Text(stringResource(R.string.edit_bold), Modifier.weight(1f).padding(AppSpacing.small))
        }
        val fonts = listOf(R.string.edit_sans, R.string.edit_serif, R.string.edit_mono)
        Row(Modifier.horizontalScroll(rememberScrollState())) { fonts.forEachIndexed { index, label -> FilterChip(l.font == index, { onChange(l.copy(font = index)) }, label = { Text(stringResource(label)) }) } }
        val align = listOf(R.string.edit_align_left, R.string.edit_align_center, R.string.edit_align_right)
        Row(Modifier.horizontalScroll(rememberScrollState())) { align.forEachIndexed { index, label -> FilterChip(l.alignment == index, { onChange(l.copy(alignment = index)) }, label = { Text(stringResource(label)) }) } }
        Text(stringResource(R.string.edit_text_outline))
        EditorSlider(R.string.edit_border_width, l.outline, 0f..0.04f) { onChange(l.copy(outline = it)) }
        EditorColors(l.outlineColor) { onChange(l.copy(outlineColor = it)) }
        }
    }
}
