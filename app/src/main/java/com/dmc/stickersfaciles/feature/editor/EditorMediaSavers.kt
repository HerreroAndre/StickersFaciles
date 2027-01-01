package com.dmc.stickersfaciles.feature.editor

import androidx.compose.runtime.saveable.listSaver

/** FloatRange no es un valor Bundle: guardar solo sus extremos evita perder el provisional. */
internal val MediaRangeSaver = listSaver<ClosedFloatingPointRange<Float>, Float>(
    save = { listOf(it.start, it.endInclusive) },
    restore = { it[0]..it[1] },
)
