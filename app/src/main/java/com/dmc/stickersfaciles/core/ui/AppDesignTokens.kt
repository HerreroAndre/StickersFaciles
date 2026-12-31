package com.dmc.stickersfaciles.core.ui

import androidx.compose.ui.unit.dp

object AppDimensions {
    val screenMargin = AppSpacing.medium
    val icon = 24.dp
    val minimumTouchTarget = 48.dp
}

// Los tween de Compose respetan la escala de animación del sistema (incluido 0).
// Para acciones futuras usar LocalHapticFeedback sin flags que ignoren ajustes del sistema;
// no añadir vibración a cada tap, desplazamiento o reproducción.
object AppMotion {
    const val navigationMillis = 180
    const val detailMillis = 250
    const val favoriteMillis = 160
    const val selectionMillis = 120
    const val panelMillis = 220
    const val dialogMillis = 180
    const val confirmationMillis = 200
}
