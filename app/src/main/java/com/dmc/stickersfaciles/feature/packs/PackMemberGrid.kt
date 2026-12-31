package com.dmc.stickersfaciles.feature.packs

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.zIndex
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.library.Sticker
import com.dmc.stickersfaciles.core.ui.*
import com.dmc.stickersfaciles.feature.library.*


/** El orden temporal pertenece al gesto: solo el drop llama al movimiento transaccional existente. */
@Composable
internal fun PackMemberGrid(
    packId: String, members: List<Sticker>, vm: LibraryViewModel?, selecting: Boolean,
    selection: Set<String>, reordering: Boolean, busy: Boolean,
    onClick: (String) -> Unit, onSelect: (String) -> Unit,
    header: @Composable () -> Unit = {},
) {
    val persisted = members.map { it.id }
    var preview by remember(packId) { mutableStateOf<List<String>?>(null) }
    var dragged by remember(packId) { mutableStateOf<String?>(null) }
    var origin by remember(packId) { mutableStateOf(emptyList<String>()) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var grabOffset by remember { mutableStateOf(Offset.Zero) }
    var saving by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val currentPersisted by rememberUpdatedState(persisted)
    val currentOrder by rememberUpdatedState(preview ?: persisted)
    fun cancelDrag() { dragged = null; preview = null; origin = emptyList() }
    LaunchedEffect(persisted, reordering) {
        if (!saving && (dragged != null && origin != persisted || !reordering)) cancelDrag()
    }
    fun commit(id: String, target: Int, expected: List<String>) {
        if (busy || saving) return
        dragged = null
        if (target == expected.indexOf(id)) { preview = null; return }
        saving = true
        preview = movePackPreview(expected, id, target)
        if (vm == null) { saving = false; preview = null; return }
        vm.movePackSticker(packId, id, target, expected) { _ ->
            // Éxito: observar Room. Error: volver al último orden observado, nunca compensar a ciegas.
            preview = null
            saving = false
        }
    }
    val onStart by rememberUpdatedState<(String, Offset) -> Unit>({ id, local ->
        if (!busy && !saving) {
            val info = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
            if (info != null) {
                origin = currentPersisted; preview = currentPersisted; dragged = id
                grabOffset = Offset(local.x, info.size.width + local.y)
                pointer = Offset(info.offset.x.toFloat(), info.offset.y.toFloat()) + grabOffset
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    })
    val onDrag by rememberUpdatedState<(Offset) -> Unit>({ delta ->
        val id = dragged
        if (id != null && origin == currentPersisted) {
            pointer += delta
            val target = grid.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key in currentOrder && pointer.x >= it.offset.x && pointer.x < it.offset.x + it.size.width &&
                    pointer.y >= it.offset.y && pointer.y < it.offset.y + it.size.height
            }
            if (target != null) preview = movePackPreview(currentOrder, id, currentOrder.indexOf(target.key))

        } else if (id != null) cancelDrag()
    })
    val onEnd by rememberUpdatedState<() -> Unit>({
        dragged?.let { id ->
            if (origin == currentPersisted) commit(id, currentOrder.indexOf(id), origin)
            else cancelDrag()
        }
    })
    val edgeSize = with(LocalDensity.current) { AppDimensions.minimumTouchTarget.toPx() }
    LaunchedEffect(dragged) {
        while (dragged != null) {
            withFrameNanos { }
            val info = grid.layoutInfo
            val distance = when {
                pointer.y < info.viewportStartOffset + edgeSize -> -edgeSize / 6f
                pointer.y > info.viewportEndOffset - edgeSize -> edgeSize / 6f
                else -> 0f
            }
            if (distance != 0f) { grid.scrollBy(distance); onDrag(Offset.Zero) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = libraryGridColumns(2, maxWidth.value, LocalDensity.current.fontScale)
        val order = (preview ?: persisted).filter { id -> members.any { it.id == id } }
        val byId = members.associateBy { it.id }
        LazyVerticalGrid(GridCells.Fixed(columns), state = grid,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.small),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.small),
            contentPadding = PaddingValues(bottom = AppSpacing.medium),
            modifier = Modifier.testTag("pack_members")) {
            item(key = "pack_header", span = { GridItemSpan(maxLineSpan) }) { header() }
            items(order, key = { it }) { id ->
                val sticker = byId.getValue(id)
                val index = persisted.indexOf(id)
                val positionDescription = stringResource(R.string.pack_position, index + 1, persisted.size)
                Column(Modifier.animateItem(placementSpec = tween(AppMotion.selectionMillis))
                    .zIndex(if (dragged == id) 1f else 0f)
                    .graphicsLayer {
                        if (dragged == id) {
                            val info = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                            if (info != null) {
                                translationX = pointer.x - info.offset.x - grabOffset.x
                                translationY = pointer.y - info.offset.y - grabOffset.y
                            }
                            alpha = 0.85f
                            scaleX = 1.03f; scaleY = 1.03f
                        }
                    }) {
                    StickerThumbnail(sticker, vm, id in selection, selecting,
                        onClick = { onClick(id) }, onLongClick = { onSelect(id) })
                    if (reordering) {
                        Box(Modifier.fillMaxWidth().heightIn(min = AppDimensions.minimumTouchTarget)
                            .testTag("drag_" + id)
                            .pointerInput(id, reordering) {
                                detectDragGestures(
                                    onDragStart = { onStart(id, it) }, onDragCancel = { cancelDrag() },
                                    onDragEnd = { onEnd() },
                                    onDrag = { change, amount -> change.consume(); onDrag(amount) },
                                )
                            }.semantics {
                                contentDescription = sticker.name
                                stateDescription = positionDescription
                            }, contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.pack_drag), style = MaterialTheme.typography.labelLarge)
                        }
                        Column {
                            TextButton(enabled = !busy && !saving && dragged == null && index > 0, modifier = Modifier.fillMaxWidth()
                                .testTag("move_up_" + id).semantics { contentDescription = sticker.name },
                                onClick = { commit(id, index - 1, persisted) }) { Text(stringResource(R.string.move_up)) }
                            TextButton(enabled = !busy && !saving && dragged == null && index < persisted.lastIndex, modifier = Modifier.fillMaxWidth()
                                .testTag("move_down_" + id).semantics { contentDescription = sticker.name },
                                onClick = { commit(id, index + 1, persisted) }) { Text(stringResource(R.string.move_down)) }
                        }
                    }
                }
            }
        }
    }
}
